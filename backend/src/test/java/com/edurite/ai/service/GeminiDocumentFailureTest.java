package com.edurite.ai.service;

import com.edurite.ai.exception.AiServiceException;
import java.io.IOException;
import javax.net.ssl.SSLHandshakeException;
import okhttp3.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GeminiDocumentFailureTest {
    @Test void tlsFailurePreservesOriginalCauseAndDoesNotClaimTimeout() throws Exception {
        assertFailure(new SSLHandshakeException("Untrusted certificate chain"), "AI_PROVIDER_TLS_FAILED");
    }
    @Test void transportFailurePreservesOriginalCause() throws Exception {
        assertFailure(new java.net.SocketTimeoutException("Read timed out"), "AI_PROVIDER_TIMEOUT");
    }
    private void assertFailure(IOException cause, String code) throws Exception {
        var service = GeminiServiceTestFactory.service("test-key");
        var client = mock(OkHttpClient.class); var call = mock(Call.class);
        when(client.newCall(any(Request.class))).thenReturn(call); when(call.execute()).thenThrow(cause);
        ReflectionTestUtils.setField(service, "okHttpClient", client);
        assertThatThrownBy(() -> service.extractDocument("Read marks", new byte[]{1}, "application/pdf"))
            .isInstanceOfSatisfying(AiServiceException.class, failure -> {
                assertThat(failure.getErrorCode()).isEqualTo(code);
                assertThat(failure.getCause()).isSameAs(cause);
            });
    }
}
