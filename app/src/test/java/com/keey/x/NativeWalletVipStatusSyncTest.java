package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class NativeWalletVipStatusSyncTest {
    private static final class FakeSession implements NativeWalletVipStatusSync.Session {
        String account = "account-A"; String token = "token-A";
        public String accountId() { return account; }
        public String accessToken() { return token; }
    }
    private NativeVipEntitlement.EntitlementResponse response(String account, boolean active, long expiry) {
        return new NativeVipEntitlement.EntitlementResponse(account, active, expiry, "signed");
    }
    private NativeWalletVipStatusSync sync(FakeSession session, NativeVipEntitlement.EntitlementResponse response,
                                            boolean signatureValid) {
        return new NativeWalletVipStatusSync(session, token -> response, () -> 1000L,
                (account, active, expiry, signature) -> signatureValid);
    }
    @Test public void acceptsSignedActiveEntitlementForSameAccount() {
        FakeSession s = new FakeSession();
        assertEquals(NativeWalletVipStatusSync.State.ACTIVE,
                sync(s, response("account-A", true, 2000L), true).refresh().state);
    }
    @Test public void signedInactiveEntitlementRemainsInactive() {
        FakeSession s = new FakeSession();
        assertEquals(NativeWalletVipStatusSync.State.INACTIVE,
                sync(s, response("account-A", false, 2000L), true).refresh().state);
    }
    @Test public void rejectsWrongAccountAndInvalidSignature() {
        FakeSession s = new FakeSession();
        assertEquals(NativeWalletVipStatusSync.State.UNAVAILABLE,
                sync(s, response("account-B", true, 2000L), true).refresh().state);
        assertEquals(NativeWalletVipStatusSync.State.UNAVAILABLE,
                sync(s, response("account-A", true, 2000L), false).refresh().state);
    }
    @Test public void rejectsExpiredEntitlementAndAccountSwitchDuringFetch() {
        FakeSession s = new FakeSession();
        assertEquals(NativeWalletVipStatusSync.State.INACTIVE,
                sync(s, response("account-A", true, 999L), true).refresh().state);
        NativeWalletVipStatusSync switched = new NativeWalletVipStatusSync(s, token -> {
            s.account = "account-B"; return response("account-A", true, 2000L);
        }, () -> 1000L, (a,b,c,d) -> true);
        assertEquals(NativeWalletVipStatusSync.State.UNAVAILABLE, switched.refresh().state);
    }
}
