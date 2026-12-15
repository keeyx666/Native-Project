package com.keey.x;

/**
 * Binds VIP refresh to the currently authenticated account. Tokens are supplied by the
 * account layer and are never persisted by this class. Any missing/failed session clears VIP.
 */
public final class NativeVipSessionCoordinator {
    public interface SessionSource {
        String currentAccountId();
        String currentAccessToken();
    }

    public interface EntitlementFetcher {
        NativeVipEntitlement.EntitlementResponse fetch(String accessToken);
    }

    private final SessionSource session;
    private final EntitlementFetcher fetcher;
    private final NativeVipEntitlement.Clock clock;
    private final NativeVipEntitlement.SignatureVerifier verifier;
    private NativeVipEntitlement entitlement;
    private String boundAccountId;

    public NativeVipSessionCoordinator(SessionSource session, EntitlementFetcher fetcher,
                                       NativeVipEntitlement.Clock clock,
                                       NativeVipEntitlement.SignatureVerifier verifier) {
        if (session == null || fetcher == null || clock == null || verifier == null) {
            throw new IllegalArgumentException("Komponen sesi VIP tidak lengkap");
        }
        this.session = session;
        this.fetcher = fetcher;
        this.clock = clock;
        this.verifier = verifier;
    }

    /** Refreshes only for the current account; any failure leaves VIP locked. */
    public synchronized boolean refresh() {
        String accountId = session.currentAccountId();
        String token = session.currentAccessToken();
        clearInternal();
        if (isBlank(accountId) || isBlank(token)) return false;
        NativeVipEntitlement candidate = new NativeVipEntitlement(accountId, clock, verifier);
        NativeVipEntitlement.EntitlementResponse response;
        try {
            response = fetcher.fetch(token);
        } catch (RuntimeException failure) {
            return false;
        }
        if (!candidate.acceptServerResponse(response)) return false;
        // Do not bind an entitlement if the user changed accounts during the request.
        String accountAfterFetch = session.currentAccountId();
        if (!accountId.equals(accountAfterFetch)) return false;
        entitlement = candidate;
        boundAccountId = accountId;
        return true;
    }

    public synchronized boolean hasActiveVip() {
        if (entitlement == null || isBlank(boundAccountId)) return false;
        String current = session.currentAccountId();
        if (!boundAccountId.equals(current)) {
            clearInternal();
            return false;
        }
        if (!entitlement.hasActiveVip()) {
            clearInternal();
            return false;
        }
        return true;
    }

    /** Must be called on logout; account mismatch is also detected automatically. */
    public synchronized void clear() { clearInternal(); }

    private void clearInternal() {
        if (entitlement != null) entitlement.clear();
        entitlement = null;
        boundAccountId = null;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
