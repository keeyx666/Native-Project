package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class NativeVipSessionCoordinatorTest {
    private static final class FakeSession implements NativeVipSessionCoordinator.SessionSource {
        String account = "acct-A";
        String token = "short-lived-token";
        public String currentAccountId() { return account; }
        public String currentAccessToken() { return token; }
    }

    @Test public void verifiedEntitlementIsBoundToCurrentAccount() {
        FakeSession session = new FakeSession();
        NativeVipSessionCoordinator coordinator = new NativeVipSessionCoordinator(session,
                token -> new NativeVipEntitlement.EntitlementResponse("acct-A", true, 2000, "sig"),
                () -> 1000, (id, active, expiry, sig) -> "acct-A".equals(id) && "sig".equals(sig));
        assertTrue(coordinator.refresh());
        assertTrue(coordinator.hasActiveVip());
        session.account = "acct-B";
        assertFalse(coordinator.hasActiveVip());
    }

    @Test public void missingTokenFailsClosedAndDoesNotCallFetcher() {
        FakeSession session = new FakeSession();
        session.token = " ";
        final boolean[] called = {false};
        NativeVipSessionCoordinator coordinator = new NativeVipSessionCoordinator(session,
                token -> { called[0] = true; return null; }, () -> 1000,
                (id, active, expiry, sig) -> true);
        assertFalse(coordinator.refresh());
        assertFalse(called[0]);
        assertFalse(coordinator.hasActiveVip());
    }

    @Test public void accountChangeDuringFetchDoesNotBindVip() {
        FakeSession session = new FakeSession();
        NativeVipSessionCoordinator coordinator = new NativeVipSessionCoordinator(session,
                token -> {
                    session.account = "acct-B";
                    return new NativeVipEntitlement.EntitlementResponse("acct-A", true, 2000, "sig");
                }, () -> 1000, (id, active, expiry, sig) -> true);
        assertFalse(coordinator.refresh());
        assertFalse(coordinator.hasActiveVip());
    }

    @Test public void logoutClearRemovesVip() {
        FakeSession session = new FakeSession();
        NativeVipSessionCoordinator coordinator = new NativeVipSessionCoordinator(session,
                token -> new NativeVipEntitlement.EntitlementResponse("acct-A", true, 2000, "sig"),
                () -> 1000, (id, active, expiry, sig) -> true);
        assertTrue(coordinator.refresh());
        coordinator.clear();
        assertFalse(coordinator.hasActiveVip());
    }
}
