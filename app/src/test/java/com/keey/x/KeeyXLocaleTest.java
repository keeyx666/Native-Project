package com.keey.x;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class KeeyXLocaleTest {
    @Test public void systemAndTwoExplicitLanguagesAreAvailable() {
        assertArrayEquals(new String[]{"system", "id", "en"}, KeeyXLocale.availableTags());
        assertEquals("Bahasa Indonesia", KeeyXLocale.displayName("id"));
        assertEquals("English", KeeyXLocale.displayName("en"));
    }

    @Test public void unsupportedOrMissingLanguageFallsBackToEnglish() {
        assertEquals("en", KeeyXLocale.normalizeTag(null));
        assertEquals("en", KeeyXLocale.normalizeTag(""));
        assertEquals("en", KeeyXLocale.normalizeTag("fr-FR"));
        assertEquals("en", KeeyXLocale.normalizeTag("ja"));
        assertEquals("id", KeeyXLocale.normalizeTag("id-ID"));
        assertEquals("id", KeeyXLocale.normalizeTag("in"));
    }

    @Test public void systemTracksDeviceChangesWhileExplicitChoicesStayFixed() {
        assertEquals("system", KeeyXLocale.preference(null));
        assertEquals("system", KeeyXLocale.preference("system"));
        assertEquals("id", KeeyXLocale.resolve(null, "id-ID"));
        assertEquals("id", KeeyXLocale.resolve("system", "in"));
        assertEquals("en", KeeyXLocale.resolve("system", "fr"));
        assertEquals("en", KeeyXLocale.resolve("system", null));
        assertEquals("en", KeeyXLocale.resolve("en", "id"));
        assertEquals("id", KeeyXLocale.resolve("id", "en"));
        assertEquals("en", KeeyXLocale.resolve("de", "id"));
    }

    @Test public void malformedRemotePreferencesCannotReplaceLocalSelection() {
        for (String tag : KeeyXLocale.availableTags()) org.junit.Assert.assertTrue(KeeyXLocale.validServerChoice(tag));
        org.junit.Assert.assertFalse(KeeyXLocale.validServerChoice(null));
        org.junit.Assert.assertFalse(KeeyXLocale.validServerChoice("fr"));
        org.junit.Assert.assertFalse(KeeyXLocale.validServerChoice(""));
    }

    @Test public void englishVariantsNormalizeToTheSingleEnglishChoice() {
        assertEquals("en", KeeyXLocale.normalizeTag("en"));
        assertEquals("en", KeeyXLocale.normalizeTag("en-US"));
        assertEquals("en", KeeyXLocale.normalizeTag("en-GB"));
    }
}
