package com.edurite.ai.service;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.edurite.ai.config.GeminiProperties;
import com.edurite.ai.exception.AiServiceException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
class CareerResearchProviderBindingTest {
    @Test void geminiLabelNeverUsesAnotherProviderEvenOnFailure() {
        var fallback=mock(AiProviderOrchestratorService.class);
        var service=spy(new GeminiService(new ObjectMapper(),new GeminiProperties(),fallback));
        doReturn("real-provider-content").when(service).generateContent(anyString());
        assertThat(service.getCareerResearchNarrative("{}")).isEqualTo("real-provider-content");
        verifyNoInteractions(fallback);
        doThrow(new AiServiceException(HttpStatus.SERVICE_UNAVAILABLE,"Unavailable")).when(service).generateContent(anyString());
        assertThatThrownBy(()->service.getCareerResearchNarrative("{}")).isInstanceOf(AiServiceException.class);
        verifyNoInteractions(fallback);
    }
}
