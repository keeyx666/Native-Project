package com.keey.x;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.Assert.*;

/** Regression checks for the responsive UI batch and Android 12 music-panel crash. */
public class ResponsiveUiBatchTest {
    private String source(String path) throws Exception {
        return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    }

    @Test public void musicPanelWaitsForDecorBeforeReadingInsetsController() throws Exception {
        String panel = source("src/main/java/com/keey/x/KxMusicPanelActivity.java");
        assertTrue(panel.contains("final View decor = window.getDecorView();"));
        assertTrue(panel.contains("decor.isAttachedToWindow()"));
        assertTrue(panel.contains("decor.getWindowInsetsController()"));
        assertFalse(panel.contains("window.getInsetsController()"));
    }

    @Test public void floatingVolumeHudUsesOneCompactOrbAndNormalizedVolumeMeter() throws Exception {
        String volume = source("src/main/java/com/keey/x/VolumeService.java");
        assertTrue(volume.contains("controlRow.setOrientation(LinearLayout.HORIZONTAL)"));
        assertTrue(volume.contains("controlRow.addView(volumeMeter);"));
        assertTrue(volume.contains("volumeMeter.addView(volumeSlider,"));
        assertTrue(volume.contains("volumeSlider.setOnSeekBarChangeListener"));
        assertTrue(volume.contains("volumeValue.setText(hudLevel + \"/15\")"));
        assertTrue(volume.contains("AudioVolumePolicy.hudLevel(safeCurrent, max)"));
        assertTrue(volume.contains("controlRow.addView(muteButton);"));
        assertTrue(volume.contains("musicButton = label(\"BUKA PANEL MUSIK\")"));
        assertTrue(volume.contains("closeButton = label(\"×\")"));
        assertTrue(volume.contains("toggleMute()"));
        assertTrue(volume.contains("openMusicOnHold"));
        assertTrue(volume.contains("h.postDelayed(openMusicOnHold, 520L)"));
        assertTrue(volume.contains("openMusicOverlay();"));
        assertTrue(volume.contains("new CombinedTouch()"));
        assertTrue(volume.contains("controlSizePx()"));
        assertTrue(volume.contains("sliderMinimum = dp(88)"));
        assertTrue(volume.contains("Math.min(screenWidth(), s * 3 + dp(88) + gap * 3)"));
        assertTrue(volume.contains("musicActionWidth = Math.max(dp(96), expandedWidth() - s - gap)"));
        assertTrue(volume.contains("setOpen(false)"));
    }

    @Test public void legacyCalendarResultsAndSquadUseDedicatedSidePanelBreakpoints() throws Exception {
        String ml = source("src/main/java/com/keey/x/KxMasterLeague.java");
        assertTrue(ml.contains("MusicPanelLayoutPolicy.useScheduleSidePanel("));
        assertTrue(ml.contains("if (calendarSidePanel)"));
        assertTrue(ml.contains("MusicPanelLayoutPolicy.useResultsSidePanel("));
        assertTrue(ml.contains("if (resultsSidePanel)"));
        assertTrue(ml.contains("MusicPanelLayoutPolicy.useSquadSidePanel("));
        assertTrue(ml.contains("if (!squadSidePanel)"));
    }

    @Test public void legacyDashboardOnlyUsesBalancedColumnsOnWideViewport() throws Exception {
        String ml = source("src/main/java/com/keey/x/KxMasterLeague.java");
        assertTrue(ml.contains("MusicPanelLayoutPolicy.useWideDashboardColumns("));
        assertTrue(ml.contains("if (wideDashboard)"));
        assertTrue(ml.contains(") ? 3 : 2;"));
        assertFalse(ml.contains("int cols = land() ? 3 : 2;"));
    }

    @Test public void legacyStandingsUsesWideSidePanelBreakpoint() throws Exception {
        String ml = source("src/main/java/com/keey/x/KxMasterLeague.java");
        assertTrue(ml.contains("MusicPanelLayoutPolicy.useStandingsSidePanel("));
        assertTrue(ml.contains("if (!sidePanel) box.setMinimumWidth(ui.dp(590));"));
        assertTrue(ml.contains("if (!sidePanel) {\n            HorizontalScrollView standingsScroll"));
    }

    @Test public void dataTablesHideOptionalColumnsUntilLandscapeHasEnoughWidth() throws Exception {
        String screens = source("src/main/java/com/keey/x/GameScreens.java");
        assertTrue(screens.contains("boolean visible(int i) { return wide || !((Boolean) cols.get(i)[4]); }"));
        assertTrue(screens.contains(".fixed(\"Pos\", wide ? 50 : 38"));
        assertTrue(screens.contains(".fixed(\"Usia\", wide ? 44 : 34"));
        assertTrue(screens.contains(".fixed(\"Gaji\", wide ? 72 : 56"));
        assertTrue(screens.contains(".fixed(\"Habis\", wide ? 70 : 54"));
    }

    @Test public void splashUsesResolvedKeeyXAccentAndTintsItsStadiumAsset() throws Exception {
        String splash = source("src/main/java/com/keey/x/KxSplash.java");
        assertTrue(splash.contains("kx_last_splash_accent"));
        assertTrue(splash.contains("recolorPurpleAccents(bitmap, brandAccent)"));
        assertFalse(splash.contains("int splashAccent = 0xFFB52BFF"));
    }

    @Test public void fullscreenPortraitMusicPanelRespectsSystemSafeInsetsAndNavyPalette() throws Exception {
        String music = source("src/main/java/com/keey/x/KxMusicOverlay.java");
        assertTrue(music.contains("cl.topMargin = in[1]"));
        assertTrue(music.contains("cl.bottomMargin = in[3]"));
        assertTrue(music.contains("int base = 0xFF0B1C35"));
        assertTrue(music.contains("int deep = 0xFF050914"));
    }

    @Test public void fullMusicPlayerUsesLargePortraitArtworkAndLandscapeComposition() throws Exception {
        String music = source("src/main/java/com/keey/x/KxMusicOverlay.java");
        assertTrue(music.contains("if (fullScreenPlayer && !land)"));
        assertTrue(music.contains("artworkSize = dp(Math.max(176f"));
        assertTrue(music.contains("if (fullScreenPlayer && land)"));
        assertTrue(music.contains("playerColumn.addView(top"));
        assertTrue(music.contains("playlistColumn.addView(pl"));
    }

    @Test public void KeeyXOnlineUiUsesKeeyXBrandingWithoutProviderNameInUserCopy() throws Exception {
        String screens = source("src/main/java/com/keey/x/GameScreens.java");
        assertTrue(screens.contains("KeeyX Online · katalog musik online"));
        assertTrue(screens.contains("KeeyX Online tidak dapat terhubung."));
        assertTrue(screens.contains("modul musik online milik KeeyX"));
        assertFalse(screens.contains("katalog streaming publik Audius"));
        assertFalse(screens.contains("disediakan oleh Audius"));
        assertFalse(screens.contains("Gagal terhubung ke Audius"));
        assertTrue(screens.contains("Ketentuan Layanan"));
        assertTrue(screens.contains("Kebijakan Privasi"));
    }

    @Test public void dashboardGridsUseMeasuredViewportWidth() throws Exception {
        String screens = source("src/main/java/com/keey/x/GameScreens.java");
        String policyCall = "UiLayoutPolicy.dashboardGridColumns(";
        assertTrue(screens.contains(policyCall));
        assertTrue(screens.contains("shell.availableContentWidthPx(), ui.density, land"));
        assertTrue(screens.contains("Math.min(tiles.length, columns)"));
    }

    @Test public void playerEditorFieldsUseTheSharedUsableWidthBreakpoint() throws Exception {
        String career = source("src/main/java/com/keey/x/CareerScreens.java");
        assertTrue(career.contains("boolean landscape = useLandscapeColumns();"));
        assertTrue(career.contains("row.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL)"));
        assertTrue(career.contains("MusicPanelLayoutPolicy.useLandscapeColumns("));
        assertFalse(career.contains("boolean landscape = host.availableContentWidthPx() > host.availableContentHeightPx();"));
    }
}
