package com.keey.x;

/**
 * Connects the authenticated request guard to the VIP entitlement endpoint.
 * Call fetch() from a background executor. No token is cached by this adapter.
 */
public final class NativeGuardedVipEntitlementFetcher implements NativeVipSessionCoordinator.EntitlementFetcher {
    public interface EndpointClient {
        NativeVipEntitlement.EntitlementResponse fetch(String bearerToken);
    }

    private final String endpoint;
    private final NativeAuthenticatedRequestGuard guard;
    private final EndpointClient client;

    public NativeGuardedVipEntitlementFetcher(String endpoint,
            NativeAuthenticatedRequestGuard guard, NativeVipApiClient client) {
        this(endpoint, guard, client == null ? null : client::fetch);
    }

    NativeGuardedVipEntitlementFetcher(String endpoint,
            NativeAuthenticatedRequestGuard guard, EndpointClient client) {
        if (endpoint == null || !endpoint.startsWith("https://") || guard == null || client == null) {
            throw new IllegalArgumentException("VIP fetcher wajib memakai endpoint HTTPS dan guard aktif");
        }
        this.endpoint = endpoint;
        this.guard = guard;
        this.client = client;
    }

    @Override public NativeVipEntitlement.EntitlementResponse fetch(String ignoredCallerToken) {
        // Never trust a token passed by the caller; obtain the current credential from the guard.
        NativeAuthenticatedRequestGuard.RequestCredential credential = guard.prepare(endpoint);
        if (credential == null || credential.authorizationHeader == null
                || !credential.authorizationHeader.startsWith("Bearer ")) return null;
        String token = credential.authorizationHeader.substring("Bearer ".length());
        if (token.trim().isEmpty()) return null;
        return client.fetch(token);
    }
}
