package com.keey.x;

import org.junit.Test;

import static org.junit.Assert.*;

public class NativeEmailOtpApiClientTest {
    @Test public void wrongCodeAndInvalidChallengeHaveDifferentMessages() {
        String wrongCode = new NativeEmailOtpApiClient.OtpHttpException(401, "code_invalid").userMessage();
        String invalidChallenge = new NativeEmailOtpApiClient.OtpHttpException(401, "challenge_invalid").userMessage();

        assertTrue(wrongCode.contains("tidak cocok"));
        assertTrue(invalidChallenge.contains("kedaluwarsa"));
        assertTrue(invalidChallenge.contains("Kirim ulang"));
        assertNotEquals(wrongCode, invalidChallenge);
    }

    @Test public void rateLimitAndServerFailureAreExplainedWithoutEchoingResponseData() {
        String rateLimited = new NativeEmailOtpApiClient.OtpHttpException(429, "rate_limited").userMessage();
        String serverFailure = new NativeEmailOtpApiClient.OtpHttpException(503, "private-server-detail").userMessage();

        assertTrue(rateLimited.contains("Terlalu banyak permintaan"));
        assertTrue(serverFailure.contains("sedang bermasalah"));
        assertFalse(serverFailure.contains("private-server-detail"));
    }

    @Test public void unknownUnauthorizedCodeUsesGenericSessionMessage() {
        String message = new NativeEmailOtpApiClient.OtpHttpException(401, "unknown_internal_code").userMessage();

        assertTrue(message.contains("Server menolak sesi OTP"));
        assertFalse(message.contains("unknown_internal_code"));
    }
}
