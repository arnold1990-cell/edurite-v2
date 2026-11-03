package com.edurite.ai.service;
import com.edurite.ai.config.GeminiProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class TutorGroundingTest {
    final GeminiService service = new GeminiService(new ObjectMapper(), new GeminiProperties(), null);
    @Test void citationsComeFromMetadata() {
        String body = """
            {"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"Evidence-backed answer."}]},
            "groundingMetadata":{"groundingChunks":[{"web":{"uri":"https://example.org/evidence","title":"Evidence"}}]}}]}
            """;
        assertThat(service.researchedTutorText(body)).contains("[Evidence](<https://example.org/evidence>)");
    }
    @Test void missingSourcesCannotMasqueradeAsResearch() {
        assertThatThrownBy(() -> service.researchedTutorText("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"I searched the web\"}]}}]}"))
            .hasMessageContaining("no grounding sources");
    }
}
