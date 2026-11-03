package com.edurite.account.service;

import com.edurite.account.dto.PasswordChangeOtpDispatchResponse;
import com.edurite.auth.entity.EmailPasswordReset;
import com.edurite.auth.exception.InvalidOtpException;
import com.edurite.auth.exception.OtpDispatchException;
import com.edurite.auth.repository.EmailPasswordResetRepository;
import com.edurite.user.entity.User;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;
import software.amazon.awssdk.services.sesv2.model.SesV2Exception;

@Service
public class PasswordChangeEmailOtpService {
    private static final Logger log = LoggerFactory.getLogger(PasswordChangeEmailOtpService.class);
    private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();
    private static final int OTP_TTL_SECONDS = 600;
    private static final int RESEND_COOLDOWN_SECONDS = 60;
    private static final int MAX_VERIFY_ATTEMPTS = 5;
    private static final int MAX_RESENDS_PER_HOUR = 5;

    private final EmailPasswordResetRepository resets;
    private final PasswordEncoder passwordEncoder;
    private final SesV2Client ses;
    private final String from;
    private final String dummyOtpHash;

    public PasswordChangeEmailOtpService(
            EmailPasswordResetRepository resets,
            PasswordEncoder passwordEncoder,
            SesV2Client ses,
            @Value("${app.email-verification.from:}") String from
    ) {
        this.resets = resets;
        this.passwordEncoder = passwordEncoder;
        this.ses = ses;
        this.from = from == null ? "" : from.trim();
        this.dummyOtpHash = passwordEncoder.encode("000000");
    }

    @Transactional
    public PasswordChangeOtpDispatchResponse issueForUser(User user) {
        String requestId = UUID.randomUUID().toString();
        String normalizedEmail = normalizeEmail(user.getEmail());
        if (normalizedEmail == null) {
            throw new InvalidOtpException("No verified email is registered for this account.");
        }
        requireFromAddressConfigured();

        EmailPasswordReset record = resets.findByUserId(user.getId()).orElseGet(() -> {
            EmailPasswordReset value = new EmailPasswordReset();
            value.setUserId(user.getId());
            return value;
        });

        OffsetDateTime now = OffsetDateTime.now();
        if (record.getWindowStartedAt() == null || !record.getWindowStartedAt().isAfter(now.minusHours(1))) {
            record.setWindowStartedAt(now);
            record.setRequestCount(0);
        }
        if (record.getRequestCount() >= MAX_RESENDS_PER_HOUR) {
            throw new InvalidOtpException("Too many code requests. Please wait a few minutes and try again.");
        }
        if (record.getRequestedAt() != null && record.getRequestedAt().isAfter(now.minusSeconds(RESEND_COOLDOWN_SECONDS))) {
            throw new InvalidOtpException("Please wait before requesting another code.");
        }

        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        SendEmailRequest request = SendEmailRequest.builder()
                .fromEmailAddress(fromWithDisplayName())
                .destination(d -> d.toAddresses(normalizedEmail))
                .content(c -> c.simple(m -> m
                        .subject(s -> s.data("Your EduRite security code").charset("UTF-8"))
                        .body(b -> b.text(t -> t.data(
                                "Use this EduRite verification code to change your password: " + code
                                        + "\n\nThis code expires in 10 minutes. If you did not request a password change, secure your account immediately."
                        ).charset("UTF-8")))))
                .build();
        try {
            ses.sendEmail(request);
            log.info("[password-change-otp] ses accepted requestId={} userId={} outcome=accepted", requestId, user.getId());
        } catch (SesV2Exception ex) {
            log.warn("[password-change-otp] ses rejected requestId={} userId={} status={} code={} providerRequestId={}",
                    requestId,
                    user.getId(),
                    ex.statusCode(),
                    ex.awsErrorDetails() == null ? "unknown" : ex.awsErrorDetails().errorCode(),
                    ex.requestId());
            throw new OtpDispatchException("We could not send a verification email right now. Please try again.");
        } catch (SdkClientException ex) {
            log.warn("[password-change-otp] ses client failure requestId={} userId={} type={}", requestId, user.getId(), ex.getClass().getSimpleName());
            throw new OtpDispatchException("We could not send a verification email right now. Please try again.");
        }

        record.setOtpHash(passwordEncoder.encode(code));
        record.setExpiresAt(now.plusSeconds(OTP_TTL_SECONDS));
        record.setAttempts(0);
        record.setRequestedAt(now);
        record.setRequestCount(record.getRequestCount() + 1);
        record.setResetTokenHash(null);
        record.setResetTokenExpiresAt(null);
        resets.save(record);

        return new PasswordChangeOtpDispatchResponse(
                "Code sent to " + maskEmail(normalizedEmail),
                maskEmail(normalizedEmail),
                RESEND_COOLDOWN_SECONDS,
                OTP_TTL_SECONDS,
                record.getRequestCount() > 1
        );
    }

    @Transactional(noRollbackFor = InvalidOtpException.class)
    public void consumeForPasswordChange(User user, String code) {
        EmailPasswordReset record = resets.findByUserId(user.getId()).orElse(null);
        if (record == null || record.getOtpHash() == null || record.getExpiresAt() == null || !record.getExpiresAt().isAfter(OffsetDateTime.now())
                || record.getAttempts() >= MAX_VERIFY_ATTEMPTS) {
            passwordEncoder.matches(code, dummyOtpHash);
            throw invalidCode();
        }

        record.setAttempts(record.getAttempts() + 1);
        if (!passwordEncoder.matches(code, record.getOtpHash())) {
            if (record.getAttempts() >= MAX_VERIFY_ATTEMPTS) {
                record.setOtpHash(null);
                record.setExpiresAt(null);
            }
            resets.save(record);
            throw invalidCode();
        }

        record.setOtpHash(null);
        record.setExpiresAt(null);
        record.setAttempts(0);
        resets.save(record);
    }

    public void sendPasswordChangedNotification(User user) {
        String requestId = UUID.randomUUID().toString();
        String normalizedEmail = normalizeEmail(user.getEmail());
        if (normalizedEmail == null || from.isBlank()) {
            return;
        }
        SendEmailRequest request = SendEmailRequest.builder()
                .fromEmailAddress(fromWithDisplayName())
                .destination(d -> d.toAddresses(normalizedEmail))
                .content(c -> c.simple(m -> m
                        .subject(s -> s.data("Your EduRite password was changed").charset("UTF-8"))
                        .body(b -> b.text(t -> t.data(
                                "Your EduRite password was changed successfully. If you did not perform this action, contact support immediately."
                        ).charset("UTF-8")))))
                .build();
        try {
            ses.sendEmail(request);
            log.info("[password-change-notify] ses accepted requestId={} userId={} outcome=accepted", requestId, user.getId());
        } catch (SesV2Exception ex) {
            log.warn("[password-change-notify] ses rejected requestId={} userId={} status={} code={} providerRequestId={}",
                    requestId,
                    user.getId(),
                    ex.statusCode(),
                    ex.awsErrorDetails() == null ? "unknown" : ex.awsErrorDetails().errorCode(),
                    ex.requestId());
        } catch (SdkClientException ex) {
            log.warn("[password-change-notify] ses client failure requestId={} userId={} type={}", requestId, user.getId(), ex.getClass().getSimpleName());
        }
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private void requireFromAddressConfigured() {
        if (from.isBlank()) {
            throw new OtpDispatchException("Email sender is not configured. Set app.email-verification.from to your verified no-reply SES address.");
        }
    }

    private String fromWithDisplayName() {
        return "EduRite <" + from + ">";
    }

    private InvalidOtpException invalidCode() {
        return new InvalidOtpException("Invalid or expired email code.");
    }

    private String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        String local = email.substring(0, at);
        String domain = email.substring(at);
        if (local.length() <= 1) {
            return local.charAt(0) + "***" + domain;
        }
        return local.charAt(0) + "***" + domain;
    }
}
