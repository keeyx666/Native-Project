package com.keey.x;

import java.util.concurrent.Executor;

/**
 * Single composition root for the authenticated account + VIP runtime.
 * Construct only after production HTTPS endpoint and RSA public key are supplied.
 * All network operations are dispatched through the injected background executor.
 */
public final class NativeAccountVipRuntime {
    public interface Callback<T> { void onComplete(T result); }

    private final NativeAccountTokenLifecycle tokenLifecycle;
    private final NativeVipSessionCoordinator vipCoordinator;
    private final NativeAuthenticatedRequestGuard requestGuard;
    private final NativeGuardedVipEntitlementFetcher vipFetcher;
    private final Executor background;

    public NativeAccountVipRuntime(
            NativeAccountTokenLifecycle.TokenStore tokenStore,
            NativeAccountTokenLifecycle.Backend tokenBackend,
            NativeAccountTokenLifecycle.VipInvalidator additionalVipInvalidator,
            NativeAccountTokenLifecycle.Clock tokenClock,
            NativeVipEntitlement.Clock vipClock,
            String vipEndpoint,
            String vipRsaPublicKeyBase64,
            NativeVipApiClient vipApiClient,
            Executor backgroundExecutor) {
        if (tokenStore == null || tokenBackend == null || additionalVipInvalidator == null
                || tokenClock == null || vipClock == null || backgroundExecutor == null) {
            throw new IllegalArgumentException("Komponen runtime akun belum lengkap");
        }
        if (vipEndpoint == null || !vipEndpoint.startsWith("https://")
                || vipRsaPublicKeyBase64 == null || vipRsaPublicKeyBase64.trim().isEmpty()
                || vipApiClient == null) {
            throw new IllegalArgumentException("Konfigurasi backend VIP produksi belum lengkap");
        }
        this.background = backgroundExecutor;

        final NativeVipSessionCoordinator[] vipHolder = new NativeVipSessionCoordinator[1];
        NativeAccountTokenLifecycle.VipInvalidator invalidator = () -> {
            if (vipHolder[0] != null) vipHolder[0].clear();
            additionalVipInvalidator.clear();
        };
        this.tokenLifecycle = new NativeAccountTokenLifecycle(tokenStore, tokenBackend,
                invalidator, tokenClock);

        NativeAuthenticatedRequestGuard.SessionView view = new NativeAuthenticatedRequestGuard.SessionView() {
            @Override public String accountId() { return tokenStore.accountId(); }
            @Override public String accessToken() { return tokenStore.accessToken(); }
            @Override public long expiresAtEpochSeconds() { return tokenStore.accessExpiresAt(); }
        };
        this.requestGuard = new NativeAuthenticatedRequestGuard(tokenLifecycle, view, tokenClock);
        this.vipFetcher = new NativeGuardedVipEntitlementFetcher(vipEndpoint, requestGuard, vipApiClient);

        NativeVipSessionCoordinator.SessionSource source = new NativeVipSessionCoordinator.SessionSource() {
            @Override public String currentAccountId() { return tokenStore.accountId(); }
            @Override public String currentAccessToken() { return tokenStore.accessToken(); }
        };
        NativeVipRsaSignatureVerifier verifier = new NativeVipRsaSignatureVerifier(vipRsaPublicKeyBase64);
        this.vipCoordinator = new NativeVipSessionCoordinator(source, vipFetcher, vipClock, verifier);
        vipHolder[0] = this.vipCoordinator;
    }

    /** Fetches and verifies VIP off the UI thread. A failed request always leaves VIP locked. */
    public void refreshVip(Callback<Boolean> callback) {
        background.execute(() -> {
            boolean active = vipCoordinator.refresh() && vipCoordinator.hasActiveVip();
            if (callback != null) callback.onComplete(active);
        });
    }

    /** Synchronous, local-only check; safe to use at a feature-entry boundary. */
    public boolean hasActiveVip() { return vipCoordinator.hasActiveVip(); }

    /** Call immediately after a successful account switch or identity replacement. */
    public void onAccountChanged() { vipCoordinator.clear(); }

    /** Attempts server revoke off the UI thread; local credentials and VIP are always cleared. */
    public void logout(Callback<Boolean> callback) {
        background.execute(() -> {
            boolean revoked = tokenLifecycle.logoutFromServer();
            vipCoordinator.clear();
            if (callback != null) callback.onComplete(revoked);
        });
    }

    /** Revokes the account's active sessions on every device, then clears local state. */
    public void logoutAll(Callback<Boolean> callback) {
        background.execute(() -> {
            boolean revoked = tokenLifecycle.logoutAllFromServer();
            vipCoordinator.clear();
            if (callback != null) callback.onComplete(revoked);
        });
    }

    /** Invalidates cached VIP without changing the authenticated account session. */
    public void invalidateVip() { vipCoordinator.clear(); }
}
