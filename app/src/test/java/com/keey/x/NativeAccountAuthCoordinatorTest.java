package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class NativeAccountAuthCoordinatorTest {
    private static final class Store implements NativeAccountAuthCoordinator.SessionWriter {
        String account; String token; long expiry;
        public boolean storeVerifiedSession(String a, String t, long e) { account=a; token=t; expiry=e; return true; }
        public void clear() { account=null; token=null; expiry=0; }
    }
    private static final class Vip implements NativeAccountAuthCoordinator.VipSessionInvalidator {
        int clears; public void clear() { clears++; }
    }

    @Test public void exchangesProviderTokenAndStoresBackendSession() {
        Store store = new Store(); Vip vip = new Vip();
        NativeAccountAuthCoordinator auth = new NativeAccountAuthCoordinator(Runnable::run,
                () -> "verified-id-token", (provider, token) -> {
                    assertEquals("google", provider); assertEquals("verified-id-token", token);
                    return new NativeAccountAuthCoordinator.SessionGrant("kx-1", "opaque-access", 9999999999L);
                }, store, vip);
        final String[] result = new String[1];
        auth.signIn("google", new NativeAccountAuthCoordinator.Callback() {
            public void onSuccess(String accountId) { result[0]=accountId; }
            public void onFailure(NativeAccountAuthCoordinator.Failure failure) { fail(failure.name()); }
        });
        assertEquals("kx-1", result[0]); assertEquals("opaque-access", store.token); assertEquals(1, vip.clears);
    }

    @Test public void rejectsUnsupportedProviderAndBackendFailureDoesNotCreateSession() {
        Store store = new Store(); Vip vip = new Vip();
        NativeAccountAuthCoordinator auth = new NativeAccountAuthCoordinator(Runnable::run,
                () -> "id-token", (provider, token) -> null, store, vip);
        final NativeAccountAuthCoordinator.Failure[] failure = new NativeAccountAuthCoordinator.Failure[1];
        auth.signIn("email_otp", new NativeAccountAuthCoordinator.Callback() {
            public void onSuccess(String accountId) { fail("unexpected success"); }
            public void onFailure(NativeAccountAuthCoordinator.Failure value) { failure[0]=value; }
        });
        assertEquals(NativeAccountAuthCoordinator.Failure.BACKEND_REJECTED, failure[0]);
        assertNull(store.account);
    }

    @Test public void logoutClearsAccountAndVipAndCancelsQueuedSignIn() {
        Store store = new Store(); Vip vip = new Vip(); final Runnable[] queued = new Runnable[1];
        NativeAccountAuthCoordinator auth = new NativeAccountAuthCoordinator(task -> queued[0]=task,
                () -> "id-token", (provider, token) -> new NativeAccountAuthCoordinator.SessionGrant("kx", "token", 9999999999L), store, vip);
        final NativeAccountAuthCoordinator.Failure[] failure = new NativeAccountAuthCoordinator.Failure[1];
        auth.signIn("google", new NativeAccountAuthCoordinator.Callback() {
            public void onSuccess(String accountId) { fail("unexpected success"); }
            public void onFailure(NativeAccountAuthCoordinator.Failure value) { failure[0]=value; }
        });
        auth.logout(); queued[0].run();
        assertEquals(NativeAccountAuthCoordinator.Failure.CANCELLED, failure[0]);
        assertNull(store.account); assertEquals(1, vip.clears);
    }
}
