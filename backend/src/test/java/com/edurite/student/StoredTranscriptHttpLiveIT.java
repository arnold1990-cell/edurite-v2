package com.edurite.student;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Opt-in full HTTP journey using real storage, real Gemini OCR and an isolated local PostgreSQL database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@EnabledIfEnvironmentVariable(named="EDURITE_TRANSCRIPT_HTTP_DB", matches="jdbc:postgresql://127\\.0\\.0\\.1:5432/transcript_verify_[a-z0-9]+")
class StoredTranscriptHttpLiveIT {
    @DynamicPropertySource static void settings(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("EDURITE_TRANSCRIPT_HTTP_DB"));
        properties.add("spring.datasource.username", () -> System.getenv("EDURITE_TRANSCRIPT_HTTP_USER"));
        properties.add("spring.datasource.password", () -> System.getenv("EDURITE_TRANSCRIPT_HTTP_PASSWORD"));
        properties.add("spring.jpa.show-sql", () -> false);
        properties.add("spring.cache.type", () -> "none");
        properties.add("spring.data.redis.repositories.enabled", () -> false);
        properties.add("PERF_TEST_SEED_ENABLED", () -> false);
        properties.add("spring.task.scheduling.enabled", () -> false);
        properties.add("app.storage.directory", () -> Path.of("target/transcript-http-uploads").toAbsolutePath().toString());
    }
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    software.amazon.awssdk.services.sesv2.SesV2Client ses;
    @Autowired MockMvc http;
    @Autowired JdbcTemplate database;
    @Autowired ObjectMapper mapper;
    @Autowired com.edurite.subscription.service.SubscriptionService subscriptions;

    @Test void uploadPreviewConfirmAndReloadAffectedCertificate() throws Exception {
        UUID id = UUID.randomUUID(); String email = "transcript-" + id + "@example.test";
        database.update("INSERT INTO users (id,email,password_hash,first_name,last_name,status,email_verified,must_change_password,plan_type,created_at,updated_at) VALUES (?,?,'hash','Test','Learner','ACTIVE',true,false,'BASIC',now(),now())", id, email);
        database.update("INSERT INTO user_roles (user_id, role_id) SELECT ?, id FROM roles WHERE name = 'ROLE_STUDENT'", id);
        subscriptions.initializeStudentTrialIfAbsent(id);
        var actor = user(email).roles("STUDENT");
        var original = List.of(
            Map.of("subjectName", "English Home Language", "markPercentage", 99, "curriculum", "NSC"),
            Map.of("subjectName", "Mathematics", "achievementLevel", 6, "curriculum", "NSC"),
            Map.of("subjectName", "Physics", "letterGrade", "A*", "curriculum", "IGCSE", "gradingScale", "Letter"));
        http.perform(put("/api/student/profile").with(actor).contentType("application/json")
            .content(mapper.writeValueAsString(Map.of("selectedGrade", "Grade 12", "qualificationLevel", "High School", "interests", List.of("engineering"), "skills", List.of("problem solving"), "careerGoals", "Explore engineering", "subjectAchievements", original))))
            .andExpect(status().isOk());
        var baseline = mapper.readTree(http.perform(get("/api/student/profile").with(actor)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString()).path("subjectAchievements");
        assertThat(baseline.get(2).path("letterGrade").asText()).isEqualTo("A*");
        assertThat(baseline.get(2).path("achievementLevel").isNull()).isTrue();
        var active = mapper.readTree(http.perform(get("/api/student/profile").with(actor)).andReturn().getResponse().getContentAsString());
        String profileId = active.path("id").asText();
        var stored = mapper.readTree(database.queryForObject("select subject_achievements_json::text from students where user_id = ?", String.class, id));
        assertThat(stored).isEqualTo(baseline);
        var version = mapper.readTree(http.perform(post("/api/student/profile/saved").with(actor).contentType("application/json")
            .content(mapper.writeValueAsBytes(Map.of("name", "Manual test baseline")))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        http.perform(put("/api/student/profile").with(actor).contentType("application/json")
            .content("{\"subjectAchievements\":[{\"subjectName\":\"Mathematics\",\"markPercentage\":42}]}"))
            .andExpect(status().isOk());
        var applied = mapper.readTree(http.perform(post("/api/student/profile/saved/" + version.path("id").asText() + "/apply").with(actor))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        // Apply restores a saved version to the same active student, retaining exact result values.
        baseline = applied.path("subjectAchievements");
        assertThat(applied.path("id").asText()).isEqualTo(profileId);
        assertGuidance(actor, baseline, "A manual save / reload / active version");
        byte[] pdf = Files.readAllBytes(Path.of(System.getenv("EDURITE_TRANSCRIPT_PDF")));
        var uploaded = mapper.readTree(http.perform(multipart("/api/student/profile/transcript").file(
            new MockMultipartFile("file", "Certificate_A4_Fixed.pdf", "application/pdf", pdf)).with(actor))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(uploaded.path("subjectAchievements")).isEqualTo(baseline);
        var history = mapper.readTree(http.perform(get("/api/student/transcripts").with(actor)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString());
        var extraction = history.get(history.size() - 1).path("extraction");
        assertThat(extraction.path("errorCode").isNull()).isTrue();
        assertThat(extraction.path("subjects").size()).isEqualTo(7);
        assertThat(extraction.path("requestId").asText()).isNotBlank();
        System.out.println("Affected document extraction correlation: " + extraction.path("requestId").asText());
        assertThat(extraction.path("subjects").findValuesAsText("subjectName")).containsExactly(
            "English Home Language", "Afrikaans First Additional Language", "Mathematics", "Life Orientation", "Geography", "Life Sciences", "Physical Sciences");
        assertThat(extraction.path("subjects").findValuesAsText("markPercentage")).containsExactly("60", "35", "73", "67", "74", "64", "60");
        assertThat(extraction.path("subjects").findValuesAsText("achievementLevel")).containsExactly("5", "2", "6", "5", "6", "5", "5");
        var confirmation = mapper.createObjectNode(); confirmation.put("selectedGrade", "Grade 12");
        confirmation.set("subjectAchievements", extraction.path("subjects")); confirmation.set("expectedSubjectAchievements", baseline);
        var saved = mapper.readTree(http.perform(put("/api/student/profile").with(actor).contentType("application/json")
            .content(mapper.writeValueAsBytes(confirmation))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var reloaded = mapper.readTree(http.perform(get("/api/student/profile").with(user(email).roles("STUDENT")))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(reloaded.path("subjectAchievements")).isEqualTo(saved.path("subjectAchievements"));
        assertThat(reloaded.path("subjectAchievements").size()).isEqualTo(7);
        assertThat(reloaded.path("id").asText()).isEqualTo(profileId);
        assertThat(mapper.readTree(database.queryForObject("select subject_achievements_json::text from students where user_id = ?", String.class, id)))
            .isEqualTo(reloaded.path("subjectAchievements"));
        assertGuidance(actor, reloaded.path("subjectAchievements"), "B affected transcript confirmation / reload");
        byte[] download = http.perform(get("/api/student/documents/transcript/download").with(actor)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        assertThat(download).isEqualTo(pdf);
        var broken = mapper.readTree(http.perform(multipart("/api/student/profile/transcript").file(
            new MockMultipartFile("file", "unreadable.pdf", "application/pdf", new byte[]{1, 2, 3})).with(actor))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(broken.path("subjectAchievements")).isEqualTo(saved.path("subjectAchievements"));
        var failedHistory = mapper.readTree(http.perform(get("/api/student/transcripts").with(actor)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString());
        var failure = failedHistory.get(failedHistory.size() - 1).path("extraction");
        assertThat(failure.path("status").asText()).isEqualTo("RETRY_REQUIRED");
        assertThat(failure.path("subjects").size()).isZero();
        assertThat(failure.path("requestId").asText()).isNotBlank();
        var afterFailure = mapper.readTree(http.perform(get("/api/student/profile").with(actor)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString());
        assertThat(afterFailure.path("subjectAchievements")).isEqualTo(saved.path("subjectAchievements"));
        assertThat(afterFailure.path("id").asText()).isEqualTo(profileId);
        assertGuidance(actor, afterFailure.path("subjectAchievements"), "C failure preserves confirmed guidance");
        System.out.println("Failure correlation: " + failure.path("requestId").asText());
        System.out.println("Affected PDF HTTP journey passed: upload -> seven accurate preview marks -> explicit confirmation -> PostgreSQL reload; saved marks unchanged before confirmation; downloaded bytes match.");
        System.out.println("Unreadable PDF upload failed with correlated error; all seven saved marks survived failure and reload.");
    }

    private void assertGuidance(org.springframework.test.web.servlet.request.RequestPostProcessor actor,
            com.fasterxml.jackson.databind.JsonNode expected, String stage) throws Exception {
        http.perform(post("/api/ai/career-research").with(actor).contentType("application/json")
            .content(mapper.writeValueAsBytes(Map.of("requestKey", UUID.randomUUID().toString())))).andExpect(status().isAccepted());
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.MINUTES.toNanos(5);
        com.fasterxml.jackson.databind.JsonNode state;
        do {
            Thread.sleep(500);
            state = mapper.readTree(http.perform(get("/api/ai/career-research").with(actor)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        } while (Set.of("QUEUED", "RUNNING").contains(state.path("status").asText()) && System.nanoTime() < deadline);
        assertThat(state.path("status").asText()).as(stage + ": " + state.path("error").asText()).isEqualTo("SUCCEEDED");
        assertThat(state.path("report").path("academic").path("subjects")).isEqualTo(expected);
        assertThat(state.path("report").path("careers").isEmpty()).isFalse();
        var refreshed = mapper.readTree(http.perform(get("/api/ai/career-research").with(actor)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(refreshed.path("report")).isEqualTo(state.path("report"));
        System.out.println(stage + " passed: real guidance job=" + state.path("jobId").asText() + ", exact saved subjects=" + expected.size());
    }
}
