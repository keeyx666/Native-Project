package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class NativeBackendConfigTest {
    @Test public void emptyConfigDisablesLiveFeatures() {
        NativeBackendConfig config = new NativeBackendConfig("", "");
        assertFalse(config.isAuthConfigured());
        assertFalse(config.isVipConfigured());
    }

    @Test public void validOriginBuildsExpectedEndpoints() {
        NativeBackendConfig config = new NativeBackendConfig("https://api.example.test/", "PUBLIC_KEY");
        assertEquals("https://api.example.test/v1/auth/session", config.authSessionEndpoint());
        assertEquals("https://api.example.test/v1/auth/email/otp/request", config.otpRequestEndpoint());
        assertEquals("https://api.example.test/v1/auth/email/otp/verify", config.otpVerifyEndpoint());
        assertEquals("https://api.example.test/v1/auth/refresh", config.refreshEndpoint());
        assertEquals("https://api.example.test/v1/auth/logout", config.logoutEndpoint());
        assertEquals("https://api.example.test/v1/me/entitlement", config.vipEntitlementEndpoint());
        assertEquals("https://api.example.test/v1/cloud/saves", config.cloudSavesEndpoint());
        assertEquals("https://api.example.test/v1/cloud/saves/career_1", config.cloudSaveEndpoint("career_1"));
        assertTrue(config.isVipConfigured());
    }

    @Test public void httpAndPathAreRejected() {
        assertRejected("http://api.example.test");
        assertRejected("https://api.example.test/backend");
        assertRejected("https://user:pass@api.example.test");
        assertRejected("https://api.example.test?debug=1");
    }

    @Test public void cloudSaveSlotRejectsPathTraversal() {
        try {
            new NativeBackendConfig("https://api.example.test", null).cloudSaveEndpoint("../other");
            fail("Expected invalid slot");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void endpointAccessWithoutConfigFailsClosed() {
        try { new NativeBackendConfig(null, null).authSessionEndpoint(); fail("Expected disabled config"); }
        catch (IllegalStateException expected) { }
    }

    private static void assertRejected(String url) {
        try { new NativeBackendConfig(url, null); fail("Expected invalid URL: " + url); }
        catch (IllegalArgumentException expected) { }
    }
}
