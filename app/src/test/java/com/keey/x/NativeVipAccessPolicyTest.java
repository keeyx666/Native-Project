package com.keey.x;

import static org.junit.Assert.*;

import org.junit.Test;

public class NativeVipAccessPolicyTest {
    @Test public void freeAccountCanImportAndExportSaveButCannotUseVipFeature() {
        NativeVipAccessPolicy policy = new NativeVipAccessPolicy(() -> false);
        assertEquals(NativeVipAccessPolicy.Decision.ALLOWED_FREE,
                policy.checkSaveImportExport());
        assertEquals(NativeVipAccessPolicy.Decision.VIP_REQUIRED,
                policy.check(NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR));
    }

    @Test public void verifiedVipAccountCanUseVipFeature() {
        NativeVipAccessPolicy policy = new NativeVipAccessPolicy(() -> true);
        assertEquals(NativeVipAccessPolicy.Decision.ALLOWED_VIP,
                policy.check(NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR));
    }

    @Test public void themeCustomizationIsVipOnly() {
        assertEquals(NativeVipAccessPolicy.Decision.VIP_REQUIRED,
                new NativeVipAccessPolicy(() -> false).check(NativeVipAccessPolicy.Feature.THEME_CUSTOMIZATION));
        assertEquals(NativeVipAccessPolicy.Decision.ALLOWED_VIP,
                new NativeVipAccessPolicy(() -> true).check(NativeVipAccessPolicy.Feature.THEME_CUSTOMIZATION));
        assertEquals("Mengganti warna tema", VipStatus.describe(NativeVipAccessPolicy.Feature.THEME_CUSTOMIZATION));
    }

    @Test public void saveMetadataCanNeverGrantVip() {
        NativeVipAccessPolicy policy = new NativeVipAccessPolicy(() -> false);
        assertFalse(policy.canUnlockVipFromSaveMetadata("vip=true"));
        assertEquals(NativeVipAccessPolicy.Decision.VIP_REQUIRED,
                policy.check(NativeVipAccessPolicy.Feature.CUSTOM_DATABASE_AND_MODS));
    }

    @Test public void nullFeatureIsRejected() {
        NativeVipAccessPolicy policy = new NativeVipAccessPolicy(() -> false);
        try {
            policy.check(null);
            fail("Expected invalid feature to be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Fitur"));
        }
    }
}
