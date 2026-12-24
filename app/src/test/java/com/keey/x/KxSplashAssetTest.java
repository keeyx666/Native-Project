package com.keey.x;

import org.junit.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.Assert.*;

public class KxSplashAssetTest {
    @Test public void stadiumBackdropIsACompleteWebpAsset() throws Exception {
        byte[] bytes = Files.readAllBytes(Paths.get("src/main/assets/splash/keeyx_stadium.webp"));
        assertTrue(bytes.length > 10_000);
        assertEquals("RIFF", new String(bytes, 0, 4, StandardCharsets.US_ASCII));
        assertEquals("WEBP", new String(bytes, 8, 4, StandardCharsets.US_ASCII));
        int riffSize = ByteBuffer.wrap(bytes, 4, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
        assertEquals(bytes.length - 8, riffSize);
    }


    @Test public void launcherRegularIconIsACompleteWebpAsset() throws Exception {
        assertWebp("src/main/res/drawable/keeyx_icon_regular.webp");
    }

    private void assertWebp(String path) throws Exception {
        byte[] bytes = Files.readAllBytes(Paths.get(path));
        assertTrue(bytes.length > 2_000);
        assertEquals("RIFF", new String(bytes, 0, 4, StandardCharsets.US_ASCII));
        assertEquals("WEBP", new String(bytes, 8, 4, StandardCharsets.US_ASCII));
    }

    @Test public void vipIconLayersCrownBadgeOverTheRegularBrand() throws Exception {
        String icon = new String(Files.readAllBytes(Paths.get("src/main/res/drawable/keeyx_icon_vip.xml")),
                StandardCharsets.UTF_8);
        String badge = new String(Files.readAllBytes(Paths.get("src/main/res/drawable/keeyx_vip_badge.xml")),
                StandardCharsets.UTF_8);
        assertTrue(icon.contains("@drawable/keeyx_icon_regular"));
        assertTrue(icon.contains("@drawable/keeyx_vip_badge"));
        assertTrue(icon.contains("android:width"));
        assertTrue(icon.contains("android:height"));
        assertTrue(badge.contains("android:strokeColor"));
    }

    @Test public void launcherAliasesHaveOneDefaultAndOneVipEntry() throws Exception {
        String manifest = new String(Files.readAllBytes(Paths.get("src/main/AndroidManifest.xml")),
                StandardCharsets.UTF_8);
        assertTrue(manifest.contains("android:name=\".LauncherDefault\""));
        assertTrue(manifest.contains("android:name=\".LauncherVip\""));
        assertTrue(manifest.contains("android:enabled=\"true\""));
        assertTrue(manifest.contains("android:enabled=\"false\""));
        assertTrue(manifest.contains("android:label=\"KeeyX\""));
        assertTrue(manifest.contains("@drawable/keeyx_icon_vip"));
    }

    @Test public void splashUsesCanonicalKeeyxSlogansAndVipThemeAccent() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get("src/main/java/com/keey/x/KxSplash.java")),
                StandardCharsets.UTF_8);
        assertTrue(source.contains("\"Three Worlds, One Universe\""));
        assertTrue(source.contains("\"Your Football, Your Control.\""));
        assertFalse(source.contains("\".Corp\""));
        assertTrue(source.contains("KxTheme.get(c, \"ac\")"));
        assertTrue(source.contains("R.drawable.keeyx_icon_vip"));
    }

    @Test public void splashUsesAFullCinematicIntroWindow() {
        assertTrue(KxSplash.TOTAL >= 4.0f);
        assertTrue(KxSplash.FADE >= 0.5f);
    }
}
