package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class GameShellNavigationTest {
    @Test public void legacyMoneyTabRoutesToNativeFinancePage() {
        assertEquals("finance", GameShell.canonicalSectionKey("money"));
    }

    @Test public void competitiveWorldsExposeIndependentSinglePageNavigation() {
        org.junit.Assert.assertArrayEquals(new String[]{"Beranda"}, GameShell.tabs("league"));
        org.junit.Assert.assertArrayEquals(new String[]{"Beranda"}, GameShell.tabs("majesty"));
    }

    @Test public void legacyWorldKeepsItsOwnMasterLeagueNavigation() {
        org.junit.Assert.assertTrue(GameShell.tabs("ml").length > 1);
        org.junit.Assert.assertFalse(java.util.Arrays.asList(GameShell.tabs("ml")).contains("Ikhtisar"));
    }

    @Test public void primaryNavigationExposesAllNineIndependentPages() {
        org.junit.Assert.assertArrayEquals(
                new String[]{"home", "ml", "league", "majesty", "players", "database", "mods", "tactics", "settings"},
                GameShell.primaryNavigationKeys());
    }

    @Test public void primaryPagesHaveOwnSubmenusAndLegacyAliasesRemainStable() {
        org.junit.Assert.assertArrayEquals(new String[]{"Data Pack"}, GameShell.tabs("database"));
        org.junit.Assert.assertArrayEquals(new String[]{"Mod PES", "Aset 3D"}, GameShell.tabs("mods"));
        org.junit.Assert.assertArrayEquals(new String[]{"Taktik"}, GameShell.tabs("tactics"));
        assertEquals("ml", GameShell.canonicalSectionKey("x-legacy"));
        assertEquals("mods", GameShell.canonicalSectionKey("mod-assets"));
        assertEquals("Menu", GameShell.defaultTab("ml"));
    }

    @Test public void nativeSectionKeysRemainStable() {
        assertEquals("home", GameShell.canonicalSectionKey(null));
        assertEquals("players", GameShell.canonicalSectionKey("players"));
        assertEquals("settings", GameShell.canonicalSectionKey("settings"));
        assertEquals("finance", GameShell.canonicalSectionKey("finance"));
    }

    @Test public void legacyMoneyIdResolvesAllNativeSectionMetadata() {
        assertEquals(GameShell.sectionLabel("finance"), GameShell.sectionLabel("money"));
        org.junit.Assert.assertArrayEquals(GameShell.tabs("finance"), GameShell.tabs("money"));
    }
}
