package com.keey.x;

import static org.junit.Assert.*;
import org.junit.Test;

public class NativeVipEntitlementTest {
    private static final class MutableClock implements NativeVipEntitlement.Clock {
        long now = 1_000L;
        @Override public long nowEpochSeconds() { return now; }
    }

    @Test public void vipRequiresSignedActiveResponseForCurrentAccount() {
        MutableClock clock = new MutableClock();
        NativeVipEntitlement entitlement = new NativeVipEntitlement("account-A", clock,
                (account, active, expiry, signature) -> "valid-signature".equals(signature));
        assertFalse(entitlement.hasActiveVip());
        assertTrue(entitlement.acceptServerResponse(new NativeVipEntitlement.EntitlementResponse(
                "account-A", true, 2_000L, "valid-signature")));
        assertTrue(entitlement.hasActiveVip());
    }

    @Test public void rejectsWrongAccountInvalidSignatureAndInactiveVip() {
        MutableClock clock = new MutableClock();
        NativeVipEntitlement entitlement = new NativeVipEntitlement("account-A", clock,
                (account, active, expiry, signature) -> "valid-signature".equals(signature));
        assertFalse(entitlement.acceptServerResponse(new NativeVipEntitlement.EntitlementResponse(
                "account-B", true, 2_000L, "valid-signature")));
        assertFalse(entitlement.acceptServerResponse(new NativeVipEntitlement.EntitlementResponse(
                "account-A", true, 2_000L, "tampered")));
        assertFalse(entitlement.acceptServerResponse(new NativeVipEntitlement.EntitlementResponse(
                "account-A", false, 2_000L, "valid-signature")));
        assertFalse(entitlement.hasActiveVip());
    }

    @Test public void expiryAndLogoutRevokeLocalEntitlement() {
        MutableClock clock = new MutableClock();
        NativeVipEntitlement entitlement = new NativeVipEntitlement("account-A", clock,
                (account, active, expiry, signature) -> true);
        assertTrue(entitlement.acceptServerResponse(new NativeVipEntitlement.EntitlementResponse(
                "account-A", true, 1_010L, "signature")));
        clock.now = 1_010L;
        assertFalse(entitlement.hasActiveVip());
        assertTrue(entitlement.acceptServerResponse(new NativeVipEntitlement.EntitlementResponse(
                "account-A", true, 2_000L, "signature")));
        entitlement.clear();
        assertFalse(entitlement.hasActiveVip());
    }

    @Test public void expiredResponseIsRejected() {
        MutableClock clock = new MutableClock();
        NativeVipEntitlement entitlement = new NativeVipEntitlement("account-A", clock,
                (account, active, expiry, signature) -> true);
        assertFalse(entitlement.acceptServerResponse(new NativeVipEntitlement.EntitlementResponse(
                "account-A", true, 999L, "signature")));
    }
}
