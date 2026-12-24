package com.keey.x;

import static org.junit.Assert.assertEquals;

import java.lang.reflect.Field;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class LangTest {
    private static void use(String tag) throws Exception {
        Field f = Lang.class.getDeclaredField("cur");
        f.setAccessible(true);
        f.set(null, tag);
    }

    @Before public void english() throws Exception { use("en"); }

    @After public void reset() throws Exception { use("id"); }

    @Test public void composedTextsAreTranslated() {
        assertEquals("Rank 11", Lang.t("Peringkat 11"));
        assertEquals("La Liga  ·  Week 1 of 38", Lang.t("La Liga  ·  Pekan 1 dari 38"));
        assertEquals("Season 9 · La Liga", Lang.t("Musim 9 · La Liga"));
        assertEquals("1 contract(s) expiring this season", Lang.t("1 kontrak habis musim ini"));
        assertEquals("Points", Lang.t("Poin"));
    }

    @Test public void worldSelectorCopyIsTranslatedButCanonicalBrandingStaysExact() {
        assertEquals("CHOOSE YOUR WORLD", Lang.t("PILIH DUNIA"));
        assertEquals("ENTER  ↗", Lang.t("MASUK  ↗"));
        assertEquals("One gateway. Three ways to experience football.",
                Lang.t("Satu gerbang. Tiga cara menjalani sepak bola."));
        assertEquals("Build a club from the ground up, shape your squad, set your tactics, and write your career history in a .Xsave file.",
                Lang.t("Bangun klub dari nol, bentuk skuad, atur taktik, dan tulis sejarah kariermu dalam file .Xsave."));
        assertEquals("Three Worlds, One Universe", Lang.t("Three Worlds, One Universe"));
        assertEquals("Your Football, Your Control.", Lang.t("Your Football, Your Control."));
    }

    @Test public void indonesianIsUntouched() throws Exception {
        use("id");
        assertEquals("Peringkat 11", Lang.t("Peringkat 11"));
    }

    @Test public void androidLegacyIndonesianCodeIsNormalised() {
        org.junit.Assert.assertEquals("id", Lang.normalize("in"));
        org.junit.Assert.assertEquals("id", Lang.normalize("id"));
        org.junit.Assert.assertEquals("id", Lang.normalize(""));
        org.junit.Assert.assertEquals("en", Lang.normalize("EN"));
    }
}
