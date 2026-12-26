package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class GameShellNavigationTest {
    @Test public void firstLaunchShowsWorldSelectorAndOnlyValidWorldsAreRestored() {
        assertEquals("mode-select", GameShell.startupSection((String) null));
        assertEquals("mode-select", GameShell.startupSection("not-a-world"));
        assertEquals("ml", GameShell.startupSection("ml"));
        assertEquals("league", GameShell.startupSection("x-league"));
        assertEquals("majesty", GameShell.startupSection("x-majesty"));
    }

    @Test public void backFromEveryWorldRootReturnsToWorldSelector() {
        assertEquals("mode-select", GameShell.worldRootBackTarget("ml"));
        assertEquals("mode-select", GameShell.worldRootBackTarget("league"));
        assertEquals("mode-select", GameShell.worldRootBackTarget("majesty"));
        org.junit.Assert.assertNull(GameShell.worldRootBackTarget("settings"));
        org.junit.Assert.assertNull(GameShell.worldRootBackTarget("mode-select"));
    }

    @Test public void legacyMoneyTabRoutesToNativeFinancePage() {
        assertEquals("finance", GameShell.canonicalSectionKey("money"));
    }

    @Test public void competitiveWorldsExposeIndependentSinglePageNavigation() {
        org.junit.Assert.assertArrayEquals(new String[]{"Beranda"}, GameShell.tabs("league"));
        org.junit.Assert.assertArrayEquals(new String[]{"Beranda"}, GameShell.tabs("majesty"));
    }

    @Test public void portraitWorldPagesReserveSpaceForTheirBottomDock() {
        assertEquals(68, GameShell.contentBottomInsetDp(false, "ml"));
        assertEquals(68, GameShell.contentBottomInsetDp(false, "league"));
        assertEquals(68, GameShell.contentBottomInsetDp(false, "majesty"));
        assertEquals(68, GameShell.contentBottomInsetDp(false, "x-legacy"));
    }

    @Test public void landscapeWorldPagesUseLeftRailWithoutBottomInset() {
        assertEquals(0, GameShell.contentBottomInsetDp(true, "ml"));
        assertEquals(0, GameShell.contentBottomInsetDp(true, "league"));
        assertEquals(0, GameShell.contentBottomInsetDp(true, "majesty"));
    }

    @Test public void regularPortraitPagesKeepTheirBottomDockInsetAndSelectorRemainsFullScreen() {
        assertEquals(88, GameShell.contentBottomInsetDp(false, "home"));
        assertEquals(88, GameShell.contentBottomInsetDp(false, "settings"));
        assertEquals(0, GameShell.contentBottomInsetDp(false, "mode-select"));
        assertEquals(0, GameShell.contentBottomInsetDp(true, "home"));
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

    @Test public void allNinePrimaryPagesOpenTheirIntendedLandingTab() {
        assertEquals("Ikhtisar", GameShell.defaultTab("home"));
        assertEquals("Menu", GameShell.defaultTab("ml"));
        assertEquals("Beranda", GameShell.defaultTab("league"));
        assertEquals("Beranda", GameShell.defaultTab("majesty"));
        assertEquals("Pemain", GameShell.defaultTab("players"));
        assertEquals("Data Pack", GameShell.defaultTab("database"));
        assertEquals("Mod Aset", GameShell.defaultTab("mods"));
        assertEquals("Taktik", GameShell.defaultTab("tactics"));
        assertEquals("Umum", GameShell.defaultTab("settings"));
        assertEquals("Beranda", GameShell.defaultTab("x-league"));
        assertEquals("Beranda", GameShell.defaultTab("x-majesty"));
    }

    @Test public void keeyxOnlineIsRegisteredAsASettingsDestination() {
        org.junit.Assert.assertTrue(
                java.util.Arrays.asList(GameShell.tabs("settings")).contains("KeeyX Online"));
    }

    @Test public void primaryPagesHaveOwnSubmenusAndLegacyAliasesRemainStable() {
        org.junit.Assert.assertArrayEquals(new String[]{"Data Pack"}, GameShell.tabs("database"));
        org.junit.Assert.assertArrayEquals(new String[]{"Mod Aset"}, GameShell.tabs("mods"));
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

    @Test public void everySectionNormalizesStaleTabKeysToAValidLandingTab() {
        for (String[] section : GameShell.SECTIONS) {
            String key = section[0];
            String[] tabs = GameShell.tabs(key);
            assertEquals(GameShell.defaultTab(key), GameShell.normalizeTab(key, null));
            assertEquals(GameShell.defaultTab(key), GameShell.normalizeTab(key, "stale-tab"));
            assertEquals(GameShell.defaultTab(key), GameShell.normalizeTab(key, GameShell.defaultTab(key)));
            for (String tab : tabs) {
                assertEquals(tab, GameShell.normalizeTab(key, tab));
            }
        }
        assertEquals("Menu", GameShell.normalizeTab("x-legacy", "stale-tab"));
        assertEquals("Ikhtisar", GameShell.normalizeTab("money", "stale-tab"));
    }
}
