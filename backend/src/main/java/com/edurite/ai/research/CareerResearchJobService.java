package com.edurite.ai.research;

import static com.edurite.ai.research.CareerResearchDtos.*;

import com.edurite.security.service.CurrentUserService;
import com.edurite.student.repository.StudentProfileRepository;
import com.edurite.subscription.service.AiUsageService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import jakarta.annotation.PreDestroy;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.edurite.ai.exception.AiServiceException;

import java.security.Principal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;

/** Durable job metadata/report live in the existing versioned profile JSON; no new schema. */
@Service
public class CareerResearchJobService {
    private static final String ERROR_AUTH = "AUTH";
    private static final String ERROR_VALIDATION = "VALIDATION";
    private static final String ERROR_AI_PROVIDER = "AI_PROVIDER";
    private static final String ERROR_TIMEOUT = "TIMEOUT";
    private static final String ERROR_INTERRUPTED = "INTERRUPTED";
    private static final String ERROR_SYSTEM = "SYSTEM";

    private final StudentProfileRepository profiles;
    private final CurrentUserService users;
    private final AiUsageService usage;
    private final CareerResearchReportBuilder builder;
    private final ObjectMapper mapper;
    private final TransactionTemplate tx;

    @org.springframework.beans.factory.annotation.Autowired
    private com.edurite.student.service.ProfileGuidanceContext guidanceContext;

    private final ThreadPoolExecutor worker =
            new ThreadPoolExecutor(
                    1,
                    1,
                    0,
                    TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(2),
                    r -> {
                        Thread t = new Thread(r, "career-research");
                        t.setDaemon(true);
                        return t;
                    },
                    new ThreadPoolExecutor.AbortPolicy());

    public CareerResearchJobService(
            StudentProfileRepository profiles,
            CurrentUserService users,
            AiUsageService usage,
            CareerResearchReportBuilder builder,
            ObjectMapper mapper,
            PlatformTransactionManager transactions) {
        this.profiles = profiles;
        this.users = users;
        this.usage = usage;
        this.builder = builder;
        this.mapper = mapper;
        this.tx = new TransactionTemplate(transactions);
    }

    public JobStatus start(Principal principal) {
        return start(principal, null);
    }

    public JobStatus start(Principal principal, String requestKey) {
        if (requestKey != null)
            try {
                UUID.fromString(requestKey);
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Invalid research request key");
            }
        var user = users.requireUser(principal);
        UUID owner = user.getId();
        var state =
                edit(
                        owner,
                        root -> {
                            ObjectNode job = root.withObject("careerResearchJob");
                            if (requestKey != null
                                    && requestKey.equals(job.path("requestKey").asText())
                                    && "SUCCEEDED".equals(job.path("status").asText()))
                                return new StartDecision(job.deepCopy(), false);
                            if (active(job) && !expired(job))
                                return new StartDecision(job.deepCopy(), false);
                            releaseExpired(job);
                            UUID reservation = usage.reserve(owner);
                            job.removeAll();
                            job.put("jobId", UUID.randomUUID().toString());
                            if (requestKey != null) job.put("requestKey", requestKey);
                            job.put("reservation", reservation.toString());
                            job.put("status", "QUEUED");
                            job.put("stage", "Queued for research");
                            job.put("updatedAt", Instant.now().toString());
                            job.put("createdAt", Instant.now().toString());
                            job.put("evidenceHash", signature(owner));
                            return new StartDecision(job.deepCopy(), true);
                        });
        if (state.dispatch()) {
            String id = state.job().path("jobId").asText();
            try {
                worker.execute(
                        () ->
                                run(
                                        owner,
                                        user.getEmail(),
                                        id,
                                        UUID.fromString(state.job().path("reservation").asText())));
            } catch (RejectedExecutionException ex) {
                fail(
                        owner,
                        id,
                        "Research capacity is busy. Please retry shortly.",
                        ERROR_SYSTEM,
                        UUID.fromString(state.job().path("reservation").asText()));
            }
        }
        return status(principal);
    }

    private record StartDecision(ObjectNode job, boolean dispatch) {}

    public JobStatus status(Principal principal) {
        UUID owner = users.requireUser(principal).getId();
        return edit(
                owner,
                root -> {
                    ObjectNode job =
                            root.get("careerResearchJob") instanceof ObjectNode stored
                                    ? stored
                                    : mapper.createObjectNode();
                    if (active(job) && expired(job)) {
                        releaseExpired(job);
                        job.put("status", "FAILED");
                        job.put("error", "Research was interrupted or timed out. Please retry.");
                        job.put("errorCategory", ERROR_INTERRUPTED);
                    }
                    Report report = null;
                    boolean historicalReport = false;
                    if (job.path("status").asText().equals("SUCCEEDED")
                            && root.has("careerResearchReport"))
                        try {
                            if (!job.path("evidenceHash").asText().equals(signature(owner))
                                    || Instant.parse(
                                                    root.path("careerResearchReport")
                                                            .path("generatedAt")
                                                            .asText())
                                            .isBefore(Instant.now().minusSeconds(7 * 86400))) {
                                job.put("status", "STALE");
                                job.put(
                                        "error",
                                        "Your saved evidence changed or the research snapshot needs"
                                                + " refreshing. Generate a fresh report.");
                            } else
                                report =
                                        mapper.treeToValue(
                                                root.get("careerResearchReport"), Report.class);
                        } catch (Exception ex) {
                            job.put("status", "FAILED");
                            job.put(
                                    "error",
                                    "Saved research could not be read. Generate a fresh report.");
                            job.put("errorCategory", ERROR_SYSTEM);
                        }
                    if (("FAILED".equals(job.path("status").asText())
                                    || "STALE".equals(job.path("status").asText()))
                            && root.has("careerResearchReport"))
                        try {
                            report = mapper.treeToValue(root.get("careerResearchReport"), Report.class);
                            historicalReport = true;
                        } catch (Exception ignored) {
                            report = null;
                        }
                    return new JobStatus(
                            job.path("jobId").asText(null),
                            job.path("status").asText("IDLE"),
                            job.path("stage").asText(null),
                            job.path("updatedAt").asText(null),
                            job.path("error").asText(null),
                            job.path("errorCategory").asText(null),
                            historicalReport,
                            report);
                });
    }

    public List<Report> history(Principal principal) {
        var profile=profiles.findByUserId(users.requireUser(principal).getId()).orElseThrow();
        try {
            var root=mapper.readTree(profile.getPreferencesJson());
            var reports=new ArrayList<Report>();
            if(root.path("careerResearchHistory").isArray()) for(var entry:root.path("careerResearchHistory")) reports.add(mapper.treeToValue(entry,Report.class));
            if(reports.isEmpty() && root.has("careerResearchReport")) reports.add(mapper.treeToValue(root.get("careerResearchReport"),Report.class));
            Collections.reverse(reports); return List.copyOf(reports);
        } catch(Exception ex) { throw new IllegalArgumentException("Saved career research history is unavailable.",ex); }
    }

    private void run(UUID owner, String email, String id, UUID reservation) {
        boolean usageSettled = false;
        try {
            users.requireUserById(owner);
            update(owner, id, "Gathering evidence");
            Report report = builder.build(() -> email, stage -> update(owner, id, stage));
            validateReport(report);
            edit(
                    owner,
                    root -> {
                        var job = root.withObject("careerResearchJob");
                        requireActive(job, id);
                        if (!job.path("evidenceHash").asText().equals(signature(owner)))
                            throw new IllegalArgumentException("Evidence changed during research");
                        var encoded = mapper.valueToTree(report);
                        if (encoded.toString().length() > 2_000_000)
                            throw new IllegalArgumentException(
                                    "Research report exceeds the safe storage budget; narrow your"
                                            + " preferences.");
                        // Preserve prior successful evidence snapshots before replacing the current report.
                        if(!root.has("careerResearchHistory") && root.has("careerResearchReport")) root.withArray("careerResearchHistory").add(root.get("careerResearchReport").deepCopy());
                        root.withArray("careerResearchHistory").add(encoded.deepCopy());
                        root.set("careerResearchReport", encoded);
                        job.put("status", "SUCCEEDED");
                        job.put("stage", "Complete");
                        job.put("updatedAt", Instant.now().toString());
                        job.putNull("error");
                        job.putNull("errorCategory");
                        return null;
                    });
            usage.finish(reservation, true);
            usageSettled = true;
        } catch (Exception ex) {
            FailureDetails details = classifyFailure(ex);
            org.slf4j.LoggerFactory.getLogger(getClass()).warn(
                    "Career guidance failed: requestId={}, stage=CAREER_GUIDANCE, type={}, category={}",
                    id,
                    ex.getClass().getSimpleName(),
                    details.category(),
                    ex);
            try {
                fail(owner, id, details.message(), details.category(), reservation);
                usageSettled = true;
            } catch (Exception failEx) {
                org.slf4j.LoggerFactory.getLogger(getClass())
                        .error(
                                "Career guidance failure state persistence failed: requestId={}, category={}",
                                id,
                                details.category(),
                                failEx);
            }
        } finally {
            if (!usageSettled)
                try {
                    usage.finish(reservation, false);
                } catch (Exception finishEx) {
                    org.slf4j.LoggerFactory.getLogger(getClass())
                            .error(
                                    "Career guidance reservation release failed: requestId={}",
                                    id,
                                    finishEx);
                }
        }
    }

    private record FailureDetails(String category, String message) {}

    private FailureDetails classifyFailure(Exception ex) {
        if (ex instanceof ResponseStatusException rse) {
            if (rse.getStatusCode().value() == 401 || rse.getStatusCode().value() == 403)
                return new FailureDetails(
                        ERROR_AUTH,
                        "Authentication is required to generate guidance. Sign in again and retry.");
            if (rse.getStatusCode().value() == 408)
                return new FailureDetails(
                        ERROR_TIMEOUT,
                        "Research timed out before completion. Please retry.");
        }
        if (ex instanceof AiServiceException)
            return new FailureDetails(
                    ERROR_AI_PROVIDER,
                    "AI generation or web-grounded evidence retrieval was unavailable. Your previous"
                            + " successful report was retained; please retry.");
        if (ex instanceof TimeoutException)
            return new FailureDetails(
                    ERROR_TIMEOUT, "Research timed out before completion. Please retry.");
        if (ex instanceof CancellationException)
            return new FailureDetails(
                    ERROR_INTERRUPTED,
                    "Research was interrupted before completion. Your previous successful report"
                            + " was retained; please retry.");
        if (ex instanceof IllegalArgumentException || ex instanceof com.edurite.common.exception.ResourceConflictException)
            return new FailureDetails(
                    ERROR_VALIDATION,
                    "The new report could not be validated from current evidence. Your previous"
                            + " successful report was retained; review your profile and retry.");
        return new FailureDetails(
                ERROR_SYSTEM,
                "Research could not be completed. Your previous successful report was retained;"
                        + " please retry.");
    }

    static void validateReport(Report report) {
        if (report == null
                || !"career-research-v1".equals(report.schemaVersion())
                || report.academic() == null
                || report.careers() == null
                || report.careers().isEmpty()
                || report.programmes() == null
                || report.interpretation() == null
                || report.interpretation().nextSteps() == null
                || report.interpretation().nextSteps().isEmpty()
                || report.sources() == null
                || report.funding() == null
                || report.limitations() == null
                || report.careers().stream()
                        .anyMatch(
                                c ->
                                        c.id() == null
                                                || c.title() == null
                                                || c.title().isBlank()
                                                || c.explanation() == null
                                                || c.explanation().isBlank())) {
            throw new IllegalArgumentException("Incomplete research report");
        }
        Instant.parse(report.generatedAt());
    }

    private void update(UUID owner, String id, String stage) {
        edit(
                owner,
                root -> {
                    var job = root.withObject("careerResearchJob");
                    requireActive(job, id);
                    if (!job.path("evidenceHash").asText().equals(signature(owner)))
                        throw new IllegalArgumentException("Profile changed during research");
                    job.put("status", "RUNNING");
                    job.put("stage", stage);
                    job.put("updatedAt", Instant.now().toString());
                    return null;
                });
    }

    private void requireActive(ObjectNode job, String id) {
        if (!id.equals(job.path("jobId").asText()) || !active(job) || expired(job))
            throw new CancellationException("Research job no longer active");
    }

    private void fail(UUID owner, String id, String message, String category, UUID reservation) {
        edit(
                owner,
                root -> {
                    var job = root.withObject("careerResearchJob");
                    if (id.equals(job.path("jobId").asText())
                            && !job.path("status").asText().equals("SUCCEEDED")) {
                        job.put("status", "FAILED");
                        job.put("error", message);
                        job.put("errorCategory", category);
                        job.put("updatedAt", Instant.now().toString());
                    }
                    usage.finish(reservation, false);
                    return null;
                });
    }

    private boolean active(ObjectNode job) {
        return Set.of("QUEUED", "RUNNING").contains(job.path("status").asText());
    }

    private String signature(UUID owner) {
        var p = profiles.findByUserId(owner).orElseThrow();
        try {
            ObjectNode prefs = (ObjectNode) mapper.readTree(p.getPreferencesJson());
            prefs.remove(List.of("careerResearchJob", "careerResearchReport", "careerResearchHistory", "careerIntelligence", "careerIntelligenceHistory", "careerFavourites", "studyPlanInputs"));
            String evidence =
                    Objects.toString(p.getSelectedGrade(), "")
                            + "|"
                            + p.getQualificationLevel()
                            + "|"
                            + p.getSubjectAchievementsJson()
                            + "|"
                            + p.getInterests()
                            + "|"
                            + p.getSkills()
                            + "|"
                            + p.getCareerGoals()
                            + "|"
                            + p.getLocation()
                            + "|"
                            + p.getTranscriptFileUrl()
                            + "|"
                            + p.getTranscriptHistoryJson()
                            + "|"
                            + prefs
                            + "|"
                            + (guidanceContext == null ? "" : guidanceContext.describe(p));
            return java.util.HexFormat.of()
                    .formatHex(
                            java.security.MessageDigest.getInstance("SHA-256")
                                    .digest(
                                            evidence.getBytes(
                                                    java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Unable to fingerprint saved evidence", ex);
        }
    }

    private boolean expired(ObjectNode job) {
        try {
            return Instant.parse(job.path("createdAt").asText())
                    .isBefore(Instant.now().minusSeconds(600));
        } catch (Exception ex) {
            return true;
        }
    }

    private void releaseExpired(ObjectNode job) {
        if (active(job) && job.hasNonNull("reservation"))
            usage.finish(UUID.fromString(job.path("reservation").asText()), false);
    }

    private <T> T edit(UUID owner, Function<ObjectNode, T> operation) {
        return tx.execute(
                status -> {
                    var profile =
                            profiles.findByUserIdForUpdate(owner)
                                    .orElseThrow(
                                            () ->
                                                    new ResponseStatusException(
                                                            HttpStatus.NOT_FOUND,
                                                            "Student profile not found"));
                    ObjectNode root;
                    try {
                        var parsed = mapper.readTree(profile.getPreferencesJson());
                        if (!(parsed instanceof ObjectNode)) throw new IllegalArgumentException();
                        root = (ObjectNode) parsed;
                    } catch (Exception ex) {
                        throw new ResponseStatusException(
                                HttpStatus.CONFLICT, "Profile preferences cannot be read safely");
                    }
                    ObjectNode before = root.deepCopy();
                    T value = operation.apply(root);
                    if (!before.equals(root)) {
                        profile.setPreferencesJson(root.toString());
                        profiles.save(profile);
                    }
                    return value;
                });
    }

    @PreDestroy
    public void close() {
        worker.shutdownNow();
    }
}
