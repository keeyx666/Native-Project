package com.keey.x;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class KeeyXLocaleTest {
    @Test public void onlyIndonesianAndEnglishAreAvailable() {
        assertArrayEquals(new String[]{"id", "en"}, KeeyXLocale.availableTags());
        assertEquals("Bahasa Indonesia", KeeyXLocale.displayName("id"));
        assertEquals("English", KeeyXLocale.displayName("en"));
    }

    @Test public void unsupportedOrMissingLanguageFallsBackToIndonesian() {
        assertEquals("id", KeeyXLocale.normalizeTag(null));
        assertEquals("id", KeeyXLocale.normalizeTag(""));
        assertEquals("id", KeeyXLocale.normalizeTag("fr-FR"));
        assertEquals("id", KeeyXLocale.normalizeTag("ja"));
        assertEquals("id", KeeyXLocale.normalizeTag("id-ID"));
        assertEquals("id", KeeyXLocale.normalizeTag("in"));
    }

    @Test public void englishVariantsNormalizeToTheSingleEnglishChoice() {
        assertEquals("en", KeeyXLocale.normalizeTag("en"));
        assertEquals("en", KeeyXLocale.normalizeTag("en-US"));
        assertEquals("en", KeeyXLocale.normalizeTag("en-GB"));
    }
}
