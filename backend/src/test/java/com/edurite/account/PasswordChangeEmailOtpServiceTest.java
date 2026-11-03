package com.edurite.account;

import com.edurite.account.service.PasswordChangeEmailOtpService;
import com.edurite.auth.entity.EmailPasswordReset;
import com.edurite.auth.exception.InvalidOtpException;
import com.edurite.auth.exception.OtpDispatchException;
import com.edurite.auth.repository.EmailPasswordResetRepository;
import com.edurite.user.entity.User;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PasswordChangeEmailOtpServiceTest {
    private final EmailPasswordResetRepository resets = mock(EmailPasswordResetRepository.class);
    private final SesV2Client ses = mock(SesV2Client.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final PasswordChangeEmailOtpService service = new PasswordChangeEmailOtpService(resets, encoder, ses, "no-reply@edurite.co.za");
    private EmailPasswordReset record;

    private User user() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("student@example.com");
        when(resets.findByUserId(user.getId())).thenAnswer(i -> Optional.ofNullable(record));
        when(resets.save(any())).thenAnswer(i -> {
            record = i.getArgument(0);
            return record;
        });
        return user;
    }

    @Test
    void sendsAndConsumesSingleUseCode() {
        User user = user();
        var dispatch = service.issueForUser(user);
        assertThat(dispatch.maskedDestination()).isEqualTo("s***@example.com");
        assertThat(dispatch.cooldownSeconds()).isEqualTo(60);
        assertThat(record.getOtpHash()).isNotBlank();
        assertThat(record.getExpiresAt()).isAfter(OffsetDateTime.now().plusMinutes(9));
        ArgumentCaptor<SendEmailRequest> captor = ArgumentCaptor.forClass(SendEmailRequest.class);
        verify(ses).sendEmail(captor.capture());
        String body = captor.getValue().content().simple().body().text().data();
        String code = body.split(": ")[1].substring(0, 6);
        service.consumeForPasswordChange(user, code);
        assertThat(record.getOtpHash()).isNull();
    }

    @Test
    void rejectsWhenProviderFails() {
        User user = user();
        when(ses.sendEmail(any(SendEmailRequest.class))).thenThrow(SdkClientException.create("network"));
        assertThatThrownBy(() -> service.issueForUser(user)).isInstanceOf(OtpDispatchException.class);
    }

    @Test
    void blocksInvalidAndExpiredCodes() {
        User user = user();
        service.issueForUser(user);
        assertThatThrownBy(() -> service.consumeForPasswordChange(user, "000000")).isInstanceOf(InvalidOtpException.class);
        record.setExpiresAt(OffsetDateTime.now().minusSeconds(1));
        assertThatThrownBy(() -> service.consumeForPasswordChange(user, "000000")).isInstanceOf(InvalidOtpException.class);
        verify(ses, times(1)).sendEmail(any(SendEmailRequest.class));
    }
}
