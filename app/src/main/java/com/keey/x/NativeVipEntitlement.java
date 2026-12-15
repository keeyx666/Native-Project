package com.keey.x;

/**
 * Fail-closed account entitlement adapter. A backend adapter must construct an
 * EntitlementResponse from the authenticated server response and provide a
 * cryptographic verifier backed by the app's pinned server public key.
 * Local save metadata is never an input to this class.
 */
public final class NativeVipEntitlement implements NativeVipAccessPolicy.EntitlementSource {
    public interface Clock { long nowEpochSeconds(); }
    public interface SignatureVerifier {
        boolean verify(String accountId, boolean active, long expiresAtEpochSeconds,
                       String signatureBase64);
    }

    public static final class EntitlementResponse {
        public final String accountId;
        public final boolean active;
        public final long expiresAtEpochSeconds;
        public final String signatureBase64;

        public EntitlementResponse(String accountId, boolean active,
                                  long expiresAtEpochSeconds, String signatureBase64) {
            this.accountId = accountId;
            this.active = active;
            this.expiresAtEpochSeconds = expiresAtEpochSeconds;
            this.signatureBase64 = signatureBase64;
        }
    }

    private final String signedInAccountId;
    private final Clock clock;
    private final SignatureVerifier verifier;
    private volatile boolean activeVerified;
    private volatile long verifiedExpiry;

    public NativeVipEntitlement(String signedInAccountId, Clock clock,
                                SignatureVerifier verifier) {
        if (isBlank(signedInAccountId) || clock == null || verifier == null) {
            throw new IllegalArgumentException("Konfigurasi verifikasi VIP tidak lengkap");
        }
        this.signedInAccountId = signedInAccountId;
        this.clock = clock;
        this.verifier = verifier;
    }

    /** Accepts only a correctly signed response for the currently signed-in account. */
    public synchronized boolean acceptServerResponse(EntitlementResponse response) {
        activeVerified = false;
        verifiedExpiry = 0L;
        if (response == null || !signedInAccountId.equals(response.accountId)
                || response.expiresAtEpochSeconds <= clock.nowEpochSeconds()
                || isBlank(response.signatureBase64)) {
            return false;
        }
        boolean valid;
        try {
            valid = verifier.verify(response.accountId, response.active,
                    response.expiresAtEpochSeconds, response.signatureBase64);
        } catch (RuntimeException verificationFailure) {
            return false;
        }
        if (!valid || !response.active) return false;
        verifiedExpiry = response.expiresAtEpochSeconds;
        activeVerified = true;
        return true;
    }

    @Override public boolean hasActiveVip() {
        if (!activeVerified) return false;
        if (clock.nowEpochSeconds() >= verifiedExpiry) {
            activeVerified = false;
            verifiedExpiry = 0L;
            return false;
        }
        return true;
    }

    /** Call on logout/account switch so a previous account's entitlement cannot carry over. */
    public synchronized void clear() {
        activeVerified = false;
        verifiedExpiry = 0L;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
