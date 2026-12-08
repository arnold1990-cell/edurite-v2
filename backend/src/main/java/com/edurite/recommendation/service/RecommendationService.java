package com.edurite.recommendation.service;

import com.edurite.recommendation.dto.*;
import com.edurite.psychometric.service.PsychometricService;
import com.edurite.student.service.StudentService;
import com.edurite.subscription.service.StudentPlanAccessService;
import com.edurite.career.repository.CareerRepository;
import com.edurite.course.repository.CourseRepository;
import com.edurite.ai.service.GeminiService;
import com.edurite.student.service.ProfileGuidanceContext;
import com.edurite.ai.dto.CareerAdviceRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.edurite.student.repository.StudentPreferenceRepository;
import java.security.Principal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.*;
import org.springframework.stereotype.Service;

@Service
public class RecommendationService {
    private final GeminiService gemini;
    private final ProfileGuidanceContext guidanceContext;
    private final StudentService students;
    private final StudentPlanAccessService access;
    private final PsychometricService psychometric;
    private final CareerRepository careers;
    private final CourseRepository courses;
    private final StudentPreferenceRepository preferences;
    private final ObjectMapper mapper;

    public RecommendationService(
            StudentService students,
            StudentPlanAccessService access,
            PsychometricService psychometric,
            CareerRepository careers,
            CourseRepository courses,
            StudentPreferenceRepository preferences,
            ObjectMapper mapper,
            GeminiService gemini,
            ProfileGuidanceContext guidanceContext) {
        this.students = students;
        this.access = access;
        this.psychometric = psychometric;
        this.careers = careers;
        this.courses = courses;
        this.preferences = preferences;
        this.mapper = mapper;
        this.gemini = gemini;
        this.guidanceContext = guidanceContext;
    }

    public RecommendationResultDto generateForStudent(Principal principal) {
        var profile = students.getProfile(principal);
        var entity = students.getProfileEntity(principal);
        var plan = access.resolveByUserId(entity.getUserId());

        List<String> inputs = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        List<String> limitations = new ArrayList<>();

        limitations.add(
                "Career exploration only: not a diagnosis, admission decision or guaranteed career outcome. "
                + "Gemini suggestions use current saved results; programme eligibility requires separate sourced rules.");

        List<String> assessmentStrengths = List.of();

        try {
            if (psychometric.hasSubmissionForStudentProfileId(entity.getId())) {
                assessmentStrengths =
                        psychometric.findStrengthAreasByStudentProfileId(entity.getId());

                inputs.add("Saved psychometric responses"
                        + (assessmentStrengths.isEmpty()
                        ? " (no high-rated dimensions)"
                        : ": " + String.join(", ", assessmentStrengths)));
            } else {
                missing.add("Psychometric assessment (optional)");
            }
        } catch (org.springframework.dao.DataAccessException
                | com.edurite.common.exception.ResourceConflictException ex) {
            missing.add(
                    "Psychometric results are temporarily unavailable; recommendations use the other saved inputs.");
        }

        List<String> choices = new ArrayList<>();

        if (!safe(profile.careerGoals()).isBlank()) {
            choices.add(profile.careerGoals());
        }

        preferences.findByStudentId(entity.getId()).ifPresent(p -> {
            if (!safe(p.getPreferredIndustries()).isBlank()) {
                choices.addAll(Arrays.asList(p.getPreferredIndustries().split(",")));
            }
            if (!safe(p.getPreferredLocations()).isBlank()) {
                limitations.add("Preferred locations: " + p.getPreferredLocations()
                        + ". Career catalogue matching does not verify local availability.");
            }
        });

        try {
            var saved = mapper.readTree(entity.getPreferencesJson());
            for (var choice : saved.path("profileAssociations")) {
                if (!choice.path("title").asText().isBlank()) {
                    choices.add(choice.path("title").asText());
                }
            }
        } catch (Exception ex) {
            limitations.add(
                    "Saved course and career links could not be read; update or retry your profile.");
        }

        if (choices.isEmpty()) {
            missing.add("Career goals or saved preferences");
        } else {
            inputs.add("Career goals and preferences: " + String.join(", ", choices));
        }

        if (profile.interests().isEmpty()) {
            missing.add("Interests");
        } else {
            inputs.add("Interests: " + String.join(", ", profile.interests()));
        }

        if (profile.skills().isEmpty()) {
            missing.add("Skills");
        } else {
            inputs.add("Skills: " + String.join(", ", profile.skills()));
        }

        var academic = profile.subjectAchievements().stream()
                .filter(s -> s.markPercentage() != null
                        || s.achievementLevel() != null
                        || s.letterGrade() != null)
                .toList();

        if (academic.isEmpty()) {
            missing.add("Academic subjects and marks");
        } else {
            inputs.add("Saved academic results: "
                    + academic.stream()
                    .map(s -> s.subjectName()
                            + (s.markPercentage() != null
                            ? " " + s.markPercentage() + "%"
                            : s.letterGrade() != null
                            ? " grade " + s.letterGrade()
                            : " level " + s.achievementLevel()))
                    .collect(Collectors.joining(", ")));
        }

        String evidence;
        try {
            evidence = safe(guidanceContext.describe(entity));
        } catch (RuntimeException ex) {
            evidence = "";
            limitations.add("Some profile guidance evidence could not be loaded; available recorded evidence was used.");
        }

        if (evidence.isBlank()) {
            evidence = String.join("; ", inputs);
        }

        String evidenceVersion = "gemini-profile-v1:"
                + UUID.nameUUIDFromBytes(
                        evidence.getBytes(StandardCharsets.UTF_8));

        List<String> tips = new ArrayList<>();
        if (profile.interests().isEmpty()) {
            tips.add("Add interests to improve your top matches.");
        }
        if (profile.skills().isEmpty()) {
            tips.add("Add your skills to improve matching.");
        }
        if (profile.subjectAchievements().isEmpty()) {
            tips.add("Add subjects and results to check academic fit.");
        }
        if (profile.transcriptFileUrl() == null) {
            tips.add("Upload a transcript to complete your academic documents.");
        }

        // No evidence means no AI-generated career matches.
        // Academic results are useful, but are not mandatory for exploration.
        if (inputs.isEmpty()) {
            return new RecommendationResultDto(
                    List.of(), List.of(), List.of(), tips,
                    evidenceVersion,
                    plan.planCode(),
                    plan.premium(),
                    plan.careerSuggestionLimit(),
                    false,
                    plan.upgradeMessage(),
                    inputs,
                    missing,
                    limitations);
        }

        var catalogue = careers.findAll();

        String promptEvidence = evidence
                + "\nRecorded evidence available to consider: "
                + String.join("; ", inputs)
                + "\nAvailable career titles (reference taxonomy only, not learner evidence): "
                + mapper.valueToTree(catalogue.stream()
                        .map(c -> c.getTitle()).toList())
                + "\nSelect suitable titles from this taxonomy. Use any relevant recorded interests, "
                + "skills, preferences, psychometric responses and academic results. Academic marks "
                + "are not compulsory for exploratory career suggestions. Explain which actual "
                + "recorded evidence supports each suggestion. Never invent marks, qualifications, "
                + "subject requirements, admission criteria or programme eligibility.";

        var generated = gemini.getCareerAdvice(
                new CareerAdviceRequest(
                        promptEvidence,
                        profile.interests().isEmpty()
                                ? "None recorded"
                                : String.join(", ", profile.interests()),
                        profile.skills().isEmpty()
                                ? "None recorded"
                                : String.join(", ", profile.skills()),
                        "not required"));

        var ranked = generated.recommendedCareers().stream()
                .map(result -> catalogue.stream()
                        .filter(c -> c.getTitle().equalsIgnoreCase(result.name()))
                        .findFirst()
                        .map(c -> new RecommendationItemDto(
                                c.getId().toString(),
                                c.getTitle(),
                                0,
                                safe(result.reason())
                                        + " "
                                        + safe(String.valueOf(result.improvements()))
                                        + " Recorded evidence considered: "
                                        + String.join("; ", inputs)))
                        .orElse(null))
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        if (ranked.isEmpty()) {
            throw new com.edurite.common.exception.ResourceConflictException(
                    "Gemini returned no usable career suggestions. Retry guidance generation.");
        }

        int limit = plan.careerSuggestionLimit() == null
                ? Integer.MAX_VALUE
                : plan.careerSuggestionLimit();

        var visible = ranked.stream().limit(limit).toList();
        List<String> topTitles = visible.stream()
                .map(RecommendationItemDto::title)
                .toList();

        var study = courses.findAll().stream()
                .map(course -> {
                    var related = matches(
                            topTitles,
                            safe(course.getName()).toLowerCase(Locale.ROOT));

                    return new RecommendationItemDto(
                            "course-" + course.getId(),
                            course.getName(),
                            related.size() * 25,
                            "Study pathway related to your career matches: "
                                    + String.join(", ", related)
                                    + ". Check programme entry requirements.");
                })
                .filter(c -> c.score() > 0)
                .sorted(Comparator.comparingInt(
                        RecommendationItemDto::score).reversed())
                .limit(limit)
                .toList();

        return new RecommendationResultDto(
                visible,
                List.of(),
                study,
                tips,
                evidenceVersion,
                plan.planCode(),
                plan.premium(),
                plan.careerSuggestionLimit(),
                ranked.size() > visible.size(),
                plan.upgradeMessage(),
                inputs,
                missing,
                limitations);
    }

    static List<String> matches(List<String> values, String text) {
        if (values == null) {
            return List.of();
        }

        return values.stream()
                .filter(Objects::nonNull)
                .filter(value -> tokens(value).stream().anyMatch(text::contains))
                .toList();
    }

    private static List<String> tokens(String text) {
        return Arrays.stream(safe(text).toLowerCase(Locale.ROOT).split("[^a-z]+"))
                .filter(t -> t.length() > 3
                        && !Set.of("studies", "level", "language", "career",
                                "science", "general").contains(t))
                .toList();
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
