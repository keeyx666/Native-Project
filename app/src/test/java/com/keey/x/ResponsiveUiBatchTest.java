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

    @Test public void floatingVolumeHudStacksPortraitAndHasIndependentCloseAction() throws Exception {
        String volume = source("src/main/java/com/keey/x/VolumeService.java");
        assertTrue(volume.contains("controlRow.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL)"));
        assertTrue(volume.contains("actionRow.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL)"));
        assertTrue(volume.contains("closeButton = label(\"×\")"));
        assertTrue(volume.contains("Math.max(dp(168), s)"));
        assertTrue(volume.contains("setOpen(false)"));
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

    @Test public void playerEditorFieldsReflowFromPortraitStackToLandscapeColumns() throws Exception {
        String career = source("src/main/java/com/keey/x/CareerScreens.java");
        assertTrue(career.contains("host.availableContentWidthPx() > host.availableContentHeightPx()"));
        assertTrue(career.contains("row.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL)"));
    }
}
