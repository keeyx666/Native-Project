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

    @Test public void splashUsesAFullCinematicIntroWindow() {
        assertTrue(KxSplash.TOTAL >= 4.0f);
        assertTrue(KxSplash.FADE >= 0.5f);
    }
}
