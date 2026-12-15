package com.keey.x;

/**
 * Fail-closed gate for authenticated API calls. Call prepare() on a background executor
 * immediately before making a protected request. It refreshes expiring credentials and
 * returns a short-lived immutable request credential only for the same authenticated account.
 * This class does not perform network I/O for the protected endpoint itself.
 */
public final class NativeAuthenticatedRequestGuard {
    public interface SessionView {
        String accountId();
        String accessToken();
        long expiresAtEpochSeconds();
    }

    public static final class RequestCredential {
        public final String accountId;
        public final String authorizationHeader;
        public final long expiresAtEpochSeconds;
        private RequestCredential(String accountId, String token, long expiresAt) {
            this.accountId = accountId;
            this.authorizationHeader = "Bearer " + token;
            this.expiresAtEpochSeconds = expiresAt;
        }
    }

    private final NativeAccountTokenLifecycle lifecycle;
    private final SessionView session;
    private final NativeAccountTokenLifecycle.Clock clock;
    private final long refreshWindowSeconds;

    public NativeAuthenticatedRequestGuard(NativeAccountTokenLifecycle lifecycle,
            SessionView session, NativeAccountTokenLifecycle.Clock clock) {
        this(lifecycle, session, clock, 60L);
    }

    public NativeAuthenticatedRequestGuard(NativeAccountTokenLifecycle lifecycle,
            SessionView session, NativeAccountTokenLifecycle.Clock clock, long refreshWindowSeconds) {
        if (lifecycle == null || session == null || clock == null
                || refreshWindowSeconds < 0L || refreshWindowSeconds > 3600L) {
            throw new IllegalArgumentException("Request guard belum dikonfigurasi dengan benar");
        }
        this.lifecycle = lifecycle;
        this.session = session;
        this.clock = clock;
        this.refreshWindowSeconds = refreshWindowSeconds;
    }

    /** Returns null unless HTTPS and a current, refreshed account session are both valid. */
    public synchronized RequestCredential prepare(String endpoint) {
        if (!isHttps(endpoint)) return null;
        final String accountBefore = session.accountId();
        if (blank(accountBefore)) return null;
        if (!lifecycle.refreshIfNeeded(refreshWindowSeconds)) return null;
        final String accountAfter = session.accountId();
        final String token = session.accessToken();
        final long expiry = session.expiresAtEpochSeconds();
        if (blank(accountAfter) || !accountBefore.equals(accountAfter) || blank(token)
                || token.length() > 8192 || hasLineBreak(token)
                || expiry <= clock.nowEpochSeconds() + refreshWindowSeconds) return null;
        return new RequestCredential(accountAfter, token, expiry);
    }

    private static boolean isHttps(String endpoint) {
        if (endpoint == null || endpoint.length() > 2048 || hasLineBreak(endpoint)) return false;
        try {
            java.net.URL url = new java.net.URL(endpoint);
            return "https".equalsIgnoreCase(url.getProtocol()) && url.getHost() != null
                    && !url.getHost().trim().isEmpty() && url.getUserInfo() == null;
        } catch (Exception invalid) { return false; }
    }
    private static boolean blank(String value) { return value == null || value.trim().isEmpty(); }
    private static boolean hasLineBreak(String value) { return value != null && (value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0); }
}
