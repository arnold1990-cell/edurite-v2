package com.edurite.account.dto;

public record PasswordChangeOtpDispatchResponse(
        String message,
        String maskedDestination,
        int cooldownSeconds,
        int expiresInSeconds,
        boolean resend
) {
}
