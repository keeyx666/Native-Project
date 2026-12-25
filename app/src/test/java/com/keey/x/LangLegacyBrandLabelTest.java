package com.keey.x;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class LangLegacyBrandLabelTest {
    @Test public void stripsObsoleteNativeSuffixFromMenuLabels() {
        assertEquals("Lihat Daftar Pemain",
                Lang.cleanLegacyBrandLabel("Lihat Daftar Pemain Native"));
        assertEquals("Kelola Skuad & Formasi",
                Lang.cleanLegacyBrandLabel("Kelola Skuad & Formasi Native"));
        assertEquals("Musik & Audio",
                Lang.cleanLegacyBrandLabel("Musik & Audio Native"));
        assertEquals("Playlist kosong atau izin file lagu sudah tidak tersedia.",
                Lang.cleanLegacyBrandLabel("Playlist Native kosong atau izin file lagu sudah tidak tersedia."));
    }

    @Test public void normalizesObsoleteEditionAndOfflineBranding() {
        assertEquals("EDISI KEEYX", Lang.cleanLegacyBrandLabel("EDISI NATIVE"));
        assertEquals("KEEYX  /  OFFLINE",
                Lang.cleanLegacyBrandLabel("KEEYX NATIVE  /  OFFLINE"));
    }

    @Test public void leavesCurrentBrandingAndOrdinaryLabelsUntouched() {
        assertEquals("KEEYX  /  OFFLINE",
                Lang.cleanLegacyBrandLabel("KEEYX  /  OFFLINE"));
        assertEquals("Pemain", Lang.cleanLegacyBrandLabel("Pemain"));
    }

    @Test public void preservesWhitespaceUsedByExactTranslationKeys() {
        assertEquals("\\nYOUR CLUB POSITION\\n",
                Lang.cleanLegacyBrandLabel("\\nYOUR CLUB POSITION\\n"));
        assertEquals("Account number: ",
                Lang.cleanLegacyBrandLabel("Account number: "));
    }

    @Test public void handlesNullSafely() {
        assertNull(Lang.cleanLegacyBrandLabel(null));
    }
}
