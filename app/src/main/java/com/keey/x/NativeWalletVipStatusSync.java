package com.keey.x;

/**
 * One-shot, account-scoped VIP status synchronization for Wallet UI.
 * A status is accepted only when the backend signature is valid and the account
 * still matches after the network request. This class does not replace feature gates.
 */
public final class NativeWalletVipStatusSync {
    public enum State { ACTIVE, INACTIVE, UNAVAILABLE }

    public static final class Result {
        public final State state;
        public final long expiresAtEpochSeconds;
        private Result(State state, long expiresAtEpochSeconds) {
            this.state = state;
            this.expiresAtEpochSeconds = expiresAtEpochSeconds;
        }
        public static Result active(long expiry) { return new Result(State.ACTIVE, expiry); }
        public static Result inactive(long expiry) { return new Result(State.INACTIVE, expiry); }
        public static Result unavailable() { return new Result(State.UNAVAILABLE, 0L); }
    }

    public interface Session {
        String accountId();
        String accessToken();
    }
    public interface Fetcher {
        NativeVipEntitlement.EntitlementResponse fetch(String accessToken);
    }

    private final Session session;
    private final Fetcher fetcher;
    private final NativeVipEntitlement.Clock clock;
    private final NativeVipEntitlement.SignatureVerifier verifier;

    public NativeWalletVipStatusSync(Session session, Fetcher fetcher,
                                     NativeVipEntitlement.Clock clock,
                                     NativeVipEntitlement.SignatureVerifier verifier) {
        if (session == null || fetcher == null || clock == null || verifier == null)
            throw new IllegalArgumentException("Komponen sinkronisasi VIP tidak lengkap");
        this.session = session;
        this.fetcher = fetcher;
        this.clock = clock;
        this.verifier = verifier;
    }

    /** Must be called off the UI thread. Any mismatch, invalid signature, or network error fails closed. */
    public Result refresh() {
        String accountBefore = session.accountId();
        String token = session.accessToken();
        if (blank(accountBefore) || blank(token)) return Result.unavailable();
        final NativeVipEntitlement.EntitlementResponse response;
        try { response = fetcher.fetch(token); }
        catch (RuntimeException failure) { return Result.unavailable(); }
        if (response == null || !accountBefore.equals(response.accountId)
                || response.expiresAtEpochSeconds <= 0L || blank(response.signatureBase64))
            return Result.unavailable();
        final boolean signatureValid;
        try {
            signatureValid = verifier.verify(response.accountId, response.active,
                    response.expiresAtEpochSeconds, response.signatureBase64);
        } catch (RuntimeException failure) { return Result.unavailable(); }
        if (!signatureValid || !accountBefore.equals(session.accountId())) return Result.unavailable();
        if (response.active && response.expiresAtEpochSeconds > clock.nowEpochSeconds())
            return Result.active(response.expiresAtEpochSeconds);
        return Result.inactive(response.expiresAtEpochSeconds);
    }

    private static boolean blank(String value) { return value == null || value.trim().isEmpty(); }
}
