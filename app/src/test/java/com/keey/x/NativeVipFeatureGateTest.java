package com.keey.x;

import static org.junit.Assert.*;
import org.junit.Test;

public class NativeVipFeatureGateTest {
    @Test public void freeAccountIsDeniedVipFeatureAndHandlerRuns() {
        final boolean[] prompted = {false};
        NativeVipFeatureGate gate = new NativeVipFeatureGate(() -> false);
        assertFalse(gate.enter(NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR,
                feature -> prompted[0] = feature == NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR));
        assertTrue(prompted[0]);
    }

    @Test public void verifiedVipCanEnterVipFeature() {
        NativeVipFeatureGate gate = new NativeVipFeatureGate(() -> true);
        assertTrue(gate.enter(NativeVipAccessPolicy.Feature.ADVANCED_SCOUTING, feature -> fail("Should not prompt")));
    }

    @Test public void saveImportExportRemainsFree() {
        NativeVipFeatureGate gate = new NativeVipFeatureGate(() -> false);
        assertTrue(gate.canUseSaveImportExport());
    }

    @Test public void missingEntitlementSourceFailsClosed() {
        try {
            new NativeVipFeatureGate(null);
            fail("Expected missing source to be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("entitlement"));
        }
    }
}
