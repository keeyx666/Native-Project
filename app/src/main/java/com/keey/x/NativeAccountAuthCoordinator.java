package com.keey.x;

import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Provider-neutral account sign-in orchestration. A trusted identity provider supplies an
 * ID token; the KeeyX backend exchanges it for a KeeyX account session. No password is handled here.
 * This class deliberately contains no fake Google/email implementation or production endpoint.
 */
public final class NativeAccountAuthCoordinator {
    public interface IdentityTokenProvider {
        /** Must obtain a fresh ID token from a real, verified identity-provider SDK. */
        String acquireIdToken() throws Exception;
    }

    public interface BackendSessionExchange {
        SessionGrant exchange(String providerId, String identityIdToken) throws Exception;
    }

    public interface SessionWriter {
        boolean storeVerifiedSession(String accountId, String accessToken, long expiresAtEpochSeconds);
        default boolean storeVerifiedSession(String accountId, String accessToken, String refreshToken, long expiresAtEpochSeconds) {
            return storeVerifiedSession(accountId, accessToken, expiresAtEpochSeconds);
        }
        void clear();
    }

    public interface VipSessionInvalidator { void clear(); }

    public interface Callback {
        void onSuccess(String accountId);
        void onFailure(Failure failure);
    }

    public enum Failure { PROVIDER_TOKEN_UNAVAILABLE, BACKEND_REJECTED, SESSION_STORE_FAILED, CANCELLED }

    public static final class SessionGrant {
        public final String accountId;
        public final String accessToken;
        public final String refreshToken;
        public final long expiresAtEpochSeconds;
        public SessionGrant(String accountId, String accessToken, long expiresAtEpochSeconds) { this(accountId, accessToken, null, expiresAtEpochSeconds); }
        public SessionGrant(String accountId, String accessToken, String refreshToken, long expiresAtEpochSeconds) {
            this.accountId = accountId; this.accessToken = accessToken; this.refreshToken = refreshToken;
            this.expiresAtEpochSeconds = expiresAtEpochSeconds;
        }
    }

    private final Executor backgroundExecutor;
    private final IdentityTokenProvider identityProvider;
    private final BackendSessionExchange backend;
    private final SessionWriter sessions;
    private final VipSessionInvalidator vipInvalidator;
    private final AtomicLong operationId = new AtomicLong();

    public NativeAccountAuthCoordinator(Executor backgroundExecutor, IdentityTokenProvider identityProvider,
                                        BackendSessionExchange backend, SessionWriter sessions,
                                        VipSessionInvalidator vipInvalidator) {
        if (backgroundExecutor == null || identityProvider == null || backend == null
                || sessions == null || vipInvalidator == null) {
            throw new IllegalArgumentException("Komponen autentikasi KeeyX belum lengkap");
        }
        this.backgroundExecutor = backgroundExecutor;
        this.identityProvider = identityProvider;
        this.backend = backend;
        this.sessions = sessions;
        this.vipInvalidator = vipInvalidator;
    }

    /** Runs provider and network work on the supplied background executor, never on the caller thread. */
    public void signIn(String providerId, Callback callback) {
        if (!validProvider(providerId) || callback == null) throw new IllegalArgumentException("Provider atau callback tidak valid");
        final long id;
        synchronized (this) {
            id = operationId.incrementAndGet();
        }
        backgroundExecutor.execute(() -> {
            String identityToken;
            try {
                identityToken = identityProvider.acquireIdToken();
            } catch (Exception failure) {
                failIfCurrent(id, callback, Failure.PROVIDER_TOKEN_UNAVAILABLE);
                return;
            }
            if (!current(id)) { callback.onFailure(Failure.CANCELLED); return; }
            if (blank(identityToken) || identityToken.length() > 16_384) {
                failIfCurrent(id, callback, Failure.PROVIDER_TOKEN_UNAVAILABLE);
                return;
            }
            SessionGrant grant;
            try {
                grant = backend.exchange(providerId, identityToken);
            } catch (Exception failure) {
                failIfCurrent(id, callback, Failure.BACKEND_REJECTED);
                return;
            }
            if (!current(id)) { callback.onFailure(Failure.CANCELLED); return; }
            if (!validGrant(grant)) {
                failIfCurrent(id, callback, Failure.BACKEND_REJECTED);
                return;
            }
            // Commit the verified session atomically with the generation check. A stale sign-in
            // must never clear or overwrite a newer account session (including one created by
            // another sign-in or logout while this provider exchange was in flight).
            synchronized (this) {
                if (operationId.get() != id) {
                    callback.onFailure(Failure.CANCELLED);
                    return;
                }
                if (!sessions.storeVerifiedSession(grant.accountId, grant.accessToken, grant.refreshToken, grant.expiresAtEpochSeconds)) {
                    callback.onFailure(Failure.SESSION_STORE_FAILED);
                    return;
                }
                vipInvalidator.clear();
            }
            callback.onSuccess(grant.accountId);
        });
    }

    /** Invalidates in-flight sign-in, local account session, and any cached VIP entitlement. */
    public synchronized void logout() {
        operationId.incrementAndGet();
        sessions.clear();
        vipInvalidator.clear();
    }

    private synchronized boolean current(long id) { return operationId.get() == id; }
    private void failIfCurrent(long id, Callback callback, Failure failure) {
        if (current(id)) callback.onFailure(failure);
        else callback.onFailure(Failure.CANCELLED);
    }
    private static boolean validProvider(String provider) {
        return "google".equals(provider) || "email_otp".equals(provider);
    }
    private static boolean validGrant(SessionGrant grant) {
        return grant != null && !blank(grant.accountId) && !blank(grant.accessToken)
                && grant.accountId.length() <= 256 && grant.accessToken.length() <= 8192
                && grant.accountId.indexOf('\n') < 0 && grant.accountId.indexOf('\r') < 0
                && grant.accessToken.indexOf('\n') < 0 && grant.accessToken.indexOf('\r') < 0
                && (grant.refreshToken == null || (!blank(grant.refreshToken) && grant.refreshToken.length() <= 8192
                && grant.refreshToken.indexOf('\n') < 0 && grant.refreshToken.indexOf('\r') < 0))
                && grant.expiresAtEpochSeconds > 0L;
    }
    private static boolean blank(String value) { return value == null || value.trim().isEmpty(); }
}
