package com.edurite.student;

import com.edurite.student.service.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

class TranscriptExtractionServiceTest {
    @Test void fullCertificateAdmissionDeclarationDoesNotDiscardValidMarks() throws Exception {
        String outcome = "This candidate is awarded the National Senior Certificate and has met the minimum requirements for admission to bachelor's degree, diploma or higher certificate study as gazetted for admission to higher education, subject to the admission requirements of the higher education institution concerned.";
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        String json = mapper.writeValueAsString(java.util.Map.of("passOutcome", outcome, "subjects", List.of(
            java.util.Map.of("subjectName", "Mathematics", "markPercentage", 73, "achievementLevel", 6, "confidence", .99))));
        var result = service().parseModel(json, "certificate.pdf");
        assertThat(result.passOutcome()).isEqualTo(outcome);
        assertThat(result.subjects()).singleElement().satisfies(row -> assertThat(row.markPercentage()).isEqualTo(73));
        var partial = service().parseModel(json.replace(outcome, "x".repeat(2001)), "doc");
        assertThat(partial.subjects()).hasSize(1);
        assertThat(partial.passOutcome()).isNull();
        assertThat(partial.status()).isEqualTo("REVIEW_REQUIRED");
        assertThat(partial.message()).contains("Invalid optional metadata omitted: passOutcome");
        assertThat(partial.requestId()).isNotBlank();
    }
    @Test void invalidOptionalMetadataNeverDiscardsSubjects() throws Exception {
        var result = service().parseModel("""
            {"qualification":42,"year":{},"school":[],"passOutcome":false,
             "subjects":[{"subjectName":"Mathematics","markPercentage":73,"confidence":0.99}]}
            """, "doc");
        assertThat(result.subjects()).singleElement().satisfies(row -> {
            assertThat(row.markPercentage()).isEqualTo(73);
            assertThat(row.curriculum()).isNull();
            assertThat(row.academicYear()).isNull();
        });
        assertThat(result.status()).isEqualTo("REVIEW_REQUIRED");
        assertThat(result.message()).contains("qualification", "year", "school", "passOutcome");
    }
    private TranscriptExtractionService service() {
        var catalogue = mock(StudentSubjectCatalogue.class);
        when(catalogue.subjects()).thenReturn(List.of(new StudentSubjectCatalogue.Subject("Mathematics", "FET", false, null)));
        when(catalogue.canonicalize(anyString())).thenAnswer(i -> i.getArgument(0));
        return new TranscriptExtractionService(catalogue);
    }
    @Test void extractsOnlyUnambiguousPercentagesWithProvenance() {
        var result = service().parse("Grade 12 2026\nMathematics 68%\nUnknown Subject 90%", "document-1");
        assertThat(result.subjects()).hasSize(1);
        var mark = result.subjects().getFirst();
        assertThat(mark.markPercentage()).isEqualTo(68);
        assertThat(mark.achievementLevel()).isEqualTo(5);
        assertThat(mark.source()).isEqualTo("TRANSCRIPT");
        assertThat(mark.documentId()).isEqualTo("document-1");
        assertThat(mark.verified()).isFalse();
        assertThat(result.grade()).isEqualTo("Grade 12");
    }
    @Test void refusesAmbiguousTermsAndConflictingDuplicateRows() {
        assertThat(service().parse("Mathematics 75%\nMathematics 68%", "doc").subjects()).isEmpty();
        assertThat(service().parse("Mathematics 75 68 70", "doc").subjects()).isEmpty();
    }
    @Test void preservesContextAndReadsPercentagesWithExplicitHeader() {
        var result = service().parse("Grade 12 2026\nCurriculum: CAPS\nGrading scale: NSC percentage\nExamination: Final\nMathematics 72", "doc");
        assertThat(result.subjects()).hasSize(1);
        var row = result.subjects().getFirst();
        assertThat(row.curriculum()).isEqualTo("CAPS");
        assertThat(row.academicYear()).isEqualTo("2026");
        assertThat(row.gradingScale()).isEqualTo("NSC percentage");
        assertThat(row.examination()).isEqualTo("Final");
        assertThat(service().parse("Mathematics 7", "doc").subjects()).isEmpty();
    }
    @Test void readsActualPdfBytesAndDocxTable() throws Exception {
        byte[] pdfBytes;
        try (var pdf = new org.apache.pdfbox.pdmodel.PDDocument(); var output = new java.io.ByteArrayOutputStream()) {
            var page = new org.apache.pdfbox.pdmodel.PDPage(); pdf.addPage(page);
            try (var content = new org.apache.pdfbox.pdmodel.PDPageContentStream(pdf, page)) {
                content.beginText(); content.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 700); content.showText("Mathematics 68%"); content.endText();
            }
            pdf.save(output); pdfBytes = output.toByteArray();
        }
        assertThat(service().extract(pdfBytes, "report.pdf").subjects().getFirst().markPercentage()).isEqualTo(68);
        var output = new java.io.ByteArrayOutputStream();
        try (var zip = new java.util.zip.ZipOutputStream(output)) {
            zip.putNextEntry(new java.util.zip.ZipEntry("word/document.xml"));
            zip.write(("<w:document xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'><w:body><w:tbl><w:tr>"
                    + "<w:tc><w:p><w:r><w:t>Mathematics</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>75%</w:t></w:r></w:p></w:tc>"
                    + "</w:tr></w:tbl></w:body></w:document>").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        assertThat(service().extract(output.toByteArray(), "report.docx").subjects().getFirst().markPercentage()).isEqualTo(75);
    }
    @Test void unreadableDocumentNeedsReviewWithoutInventedMarks() {
        var result = service().extract(new byte[]{1, 2, 3}, "report.pdf");
        assertThat(result.status()).isEqualTo("RETRY_REQUIRED");
        assertThat(result.requestId()).isNotBlank();
        assertThat(result.subjects()).isEmpty();
    }


    @Test void validatesStructuredReadingsAndNeverInventsPercentages() throws Exception {
        var result = service().parseModel("""
            {"subjects":[{"subjectName":"Mathematical Literacy","achievementLevel":5,"confidence":0.99},
            {"subjectName":"isiZulu Home Language","markPercentage":71,"confidence":0.98}], "learnerName":"Test Student"}
            """, "doc");
        assertThat(result.subjects().getFirst().markPercentage()).isNull();
        assertThat(result.subjects()).extracting(s -> s.subjectName()).containsExactly("Mathematical Literacy", "isiZulu Home Language");
        assertThatThrownBy(() -> service().parseModel("{\"subjects\":[{\"subjectName\":\"Mathematics\",\"markPercentage\":101}]}", "doc")).isInstanceOf(IllegalArgumentException.class);
        assertThat(service().parseModel("{\"subjects\":[{\"subjectName\":\"Mathematics\",\"markPercentage\":70},{\"subjectName\":\"Mathematics\",\"markPercentage\":80}]}", "doc").subjects()).isEmpty();
    }
    @Test void scansAndImagesAttemptGeminiAndProviderFailuresRemainRetryable() throws Exception {
        var service = service();
        var gemini = mock(com.edurite.ai.service.GeminiService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "gemini", gemini);
        when(gemini.extractDocument(anyString(), any(byte[].class), anyString())).thenReturn("{\"subjects\":[{\"subjectName\":\"Mathematics\",\"markPercentage\":68,\"confidence\":0.99}]}");
        byte[] pdfBytes;
        try (var pdf = new org.apache.pdfbox.pdmodel.PDDocument(); var output = new java.io.ByteArrayOutputStream()) {
            pdf.addPage(new org.apache.pdfbox.pdmodel.PDPage()); pdf.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            pdf.save(output); pdfBytes = output.toByteArray();
        }
        assertThat(service.extract(pdfBytes, "scanned.pdf").subjects()).hasSize(1);
        verify(gemini).extractDocument(anyString(), eq(pdfBytes), eq("application/pdf"));
        for (String format : List.of("png", "jpg")) {
            var output = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(10, 10, java.awt.image.BufferedImage.TYPE_INT_RGB), format, output);
            assertThat(service.extract(output.toByteArray(), "scan." + format).subjects()).hasSize(1);
        }
        when(gemini.extractDocument(anyString(), any(byte[].class), anyString())).thenThrow(new IllegalStateException("unavailable"));
        assertThat(service.extract(pdfBytes, "scan.pdf").status()).isEqualTo("RETRY_REQUIRED");
        assertThat(service.extract(pdfBytes, "scan.pdf").subjects()).isEmpty();
    }

    @Test void textPdfExtractionDoesNotFailWhenGeminiUnavailable() throws Exception {
        var service = service();
        var gemini = mock(com.edurite.ai.service.GeminiService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "gemini", gemini);
        when(gemini.extractDocument(anyString(), any(byte[].class), anyString())).thenThrow(new IllegalStateException("unavailable"));
        byte[] pdfBytes;
        try (var pdf = new org.apache.pdfbox.pdmodel.PDDocument(); var output = new java.io.ByteArrayOutputStream()) {
            var page = new org.apache.pdfbox.pdmodel.PDPage(); pdf.addPage(page);
            try (var content = new org.apache.pdfbox.pdmodel.PDPageContentStream(pdf, page)) {
                content.beginText();
                content.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 700);
                content.showText("Mathematics 68%");
                content.endText();
            }
            pdf.save(output);
            pdfBytes = output.toByteArray();
        }
        var result = service.extract(pdfBytes, "text.pdf");
        assertThat(result.subjects()).hasSize(1);
        verify(gemini, never()).extractDocument(anyString(), any(byte[].class), anyString());
    }

    @Test void unclearOrInconsistentReadingsRequireReview() throws Exception {
        var result = service().parseModel("{\"subjects\":[{\"subjectName\":\"Mathematics\",\"markPercentage\":70,\"achievementLevel\":2,\"confidence\":0.99}]}", "doc");
        assertThat(result.status()).isEqualTo("REVIEW_REQUIRED");
        assertThat(result.confidence().get("Mathematics")).isZero();
        assertThat(service().parseModel("{\"subjects\":[{\"subjectName\":\"Mathematics\",\"markPercentage\":70,\"confidence\":0.4}]}", "doc").status()).isEqualTo("REVIEW_REQUIRED");
    }
}
