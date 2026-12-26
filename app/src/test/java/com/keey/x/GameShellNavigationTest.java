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

    @Test public void landscapeNavigationExposesTenPagesIncludingMore() {
        org.junit.Assert.assertArrayEquals(
                new String[]{"home", "ml", "league", "majesty", "players", "database", "mods", "tactics", "more", "settings"},
                GameShell.primaryNavigationKeys());
    }

    @Test public void portraitDockMatchesSixReferenceDestinations() {
        org.junit.Assert.assertArrayEquals(
                new String[]{"home", "players", "database", "mods", "tactics", "settings"},
                GameShell.portraitNavigationKeys());
        assertEquals("Lainnya", GameShell.defaultTab("more"));
        org.junit.Assert.assertArrayEquals(new String[]{"Lainnya"}, GameShell.tabs("more"));
    }

    @Test public void everyMoreMenuTilePointsToARealTabRoute() {
        for (String route : KxMoreMenu.routes()) {
            String[] parts = route.split("/", 2);
            org.junit.Assert.assertEquals("Route harus section/tab", 2, parts.length);
            org.junit.Assert.assertTrue("Section tidak dikenal: " + route,
                    java.util.Arrays.asList(GameShell.SECTIONS).stream().anyMatch(x -> x[0].equals(parts[0])));
            org.junit.Assert.assertTrue("Tab tidak dikenal: " + route,
                    java.util.Arrays.asList(GameShell.tabs(parts[0])).contains(parts[1]));
        }
    }

    @Test public void worldChatRemainsAvailableAlongsideTheNewMoreRoute() {
        assertEquals("Dunia", GameShell.defaultTab("chat"));
        org.junit.Assert.assertArrayEquals(new String[]{"Dunia"}, GameShell.tabs("chat"));
    }

    @Test public void allTenPrimaryPagesOpenTheirIntendedLandingTab() {
        assertEquals("Ikhtisar", GameShell.defaultTab("home"));
        assertEquals("Menu", GameShell.defaultTab("ml"));
        assertEquals("Beranda", GameShell.defaultTab("league"));
        assertEquals("Beranda", GameShell.defaultTab("majesty"));
        assertEquals("Dunia", GameShell.defaultTab("chat"));
        assertEquals("Pemain", GameShell.defaultTab("players"));
        assertEquals("Pemain", GameShell.defaultTab("database"));
        assertEquals("Mod PES", GameShell.defaultTab("mods"));
        assertEquals("Taktik", GameShell.defaultTab("tactics"));
        assertEquals("Umum", GameShell.defaultTab("settings"));
        assertEquals("Beranda", GameShell.defaultTab("x-league"));
        assertEquals("Beranda", GameShell.defaultTab("x-majesty"));
    }

    @Test public void settingsExposeReferenceSectionsWithoutRemovingExistingFeatureRoutes() {
        org.junit.Assert.assertArrayEquals(
                new String[]{"Umum", "Tampilan", "Kontrol", "Audio", "Penyimpanan", "Online",
                        "Update", "Tentang", "VIP", "Tema", "Aset", "Musik", "Tombol volume",
                        "Akun", "Wallet"},
                GameShell.tabs("settings"));
        assertEquals("Umum", GameShell.defaultTab("settings"));
    }

    @Test public void primaryPagesHaveOwnSubmenusAndLegacyAliasesRemainStable() {
        org.junit.Assert.assertArrayEquals(new String[]{"Pemain", "Tim", "Liga", "Kompetisi", "Lainnya"}, GameShell.tabs("database"));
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
