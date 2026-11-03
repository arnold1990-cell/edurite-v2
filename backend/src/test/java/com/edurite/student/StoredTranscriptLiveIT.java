package com.edurite.student;

import com.edurite.ai.config.GeminiProperties;
import com.edurite.ai.service.GeminiService;
import com.edurite.school.portal.entity.SubjectCatalogue;
import com.edurite.school.portal.repository.SubjectCatalogueRepository;
import com.edurite.student.service.*;
import com.edurite.upload.service.StorageService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.sql.DriverManager;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Opt-in diagnostic: reads local DB/storage; calls the real OCR provider; never writes learner data. */
class StoredTranscriptLiveIT {
    @Test @EnabledIfEnvironmentVariable(named="EDURITE_STORED_TRANSCRIPT_LIVE", matches="true")
    void extractsAffectedStoredPdf() throws Exception {
        var settings = new Properties();
        try (var reader = Files.newBufferedReader(Path.of("../.env"))) { settings.load(reader); }
        var subjects = new ArrayList<SubjectCatalogue>();
        String location = null;
        try (var connection = DriverManager.getConnection(settings.getProperty("SPRING_DATASOURCE_URL"),
                settings.getProperty("SPRING_DATASOURCE_USERNAME"), settings.getProperty("SPRING_DATASOURCE_PASSWORD"))) {
            connection.setReadOnly(true);
            try (var statement = connection.prepareStatement("select e->>'documentId' from students, jsonb_array_elements(transcript_history_json) e where e->'extraction'->>'requestId' = ?")) {
                statement.setString(1, "1c86996f-6f35-4609-8613-60bf977f202b");
                try (var rows = statement.executeQuery()) { assertThat(rows.next()).isTrue(); location = rows.getString(1); }
            }
            try (var statement = connection.createStatement(); var rows = statement.executeQuery("select name, phase, is_language, language_level from subject_catalogue where active = true")) {
                while (rows.next()) {
                    var subject = new SubjectCatalogue(); subject.setName(rows.getString(1)); subject.setPhase(rows.getString(2));
                    subject.setLanguage(rows.getBoolean(3)); subject.setLanguageLevel(rows.getString(4)); subjects.add(subject);
                }
            }
        }
        var repository = mock(SubjectCatalogueRepository.class);
        when(repository.findByActiveTrueOrderByPhaseAscNameAsc()).thenReturn(subjects);
        var service = new TranscriptExtractionService(new StudentSubjectCatalogue(repository));
        var config = new GeminiProperties(); config.setApiKey(settings.getProperty("GEMINI_API_KEY", ""));
        config.setModel(settings.getProperty("GEMINI_MODEL", config.getModel()));
        config.setBaseUrl(settings.getProperty("GEMINI_BASE_URL", config.getBaseUrl()));
        ReflectionTestUtils.setField(service, "gemini", new GeminiService(new ObjectMapper(), config, null) {
            @Override public String extractDocument(String prompt, byte[] bytes, String mime) {
                String response = super.extractDocument(prompt, bytes, mime);
                try {
                    Files.writeString(Path.of("target/stored-transcript-provider-response.json"), response);
                    var root = new ObjectMapper().readTree(response);
                    for (String field : List.of("learnerName", "qualification", "school", "grade", "year", "passOutcome"))
                        System.out.printf("OCR field shape: %s=%s%n", field, root.path(field).getNodeType());
                } catch (java.io.IOException ex) { throw new java.io.UncheckedIOException(ex); }
                return response;
            }
        });
        var storage = new StorageService();
        ReflectionTestUtils.setField(storage, "directory", settings.getProperty("DOCUMENT_STORAGE_DIRECTORY", "../data/uploads"));
        var bytes = storage.getObject(location);
        try (var pdf = org.apache.pdfbox.Loader.loadPDF(bytes)) {
            System.out.printf("Stored PDF readable: bytes=%d pages=%d textCharacters=%d%n", bytes.length,
                pdf.getNumberOfPages(), new org.apache.pdfbox.text.PDFTextStripper().getText(pdf).length());
            javax.imageio.ImageIO.write(new org.apache.pdfbox.rendering.PDFRenderer(pdf).renderImageWithDPI(0, 140),
                "png", Path.of("target/stored-transcript-preview.png").toFile());
        }
        var result = service.extract(bytes, location);
        System.out.printf("Stored PDF extraction: status=%s errorCode=%s requestId=%s subjects=%d%n",
            result.status(), result.errorCode(), result.requestId(), result.subjects().size());
        assertThat(result.errorCode()).isNull();
        assertThat(result.subjects()).hasSize(7);
        assertThat(result.subjects()).extracting(s -> s.markPercentage()).containsExactly(60, 35, 73, 67, 74, 64, 60);
        Files.writeString(Path.of("target/stored-transcript-extraction.json"), new ObjectMapper().writeValueAsString(result));
    }
}
