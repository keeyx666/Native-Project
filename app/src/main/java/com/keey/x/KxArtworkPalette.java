package com.keey.x;

import android.graphics.Bitmap;
import android.graphics.Color;

/**
 * Extracts a stable, saturated accent from album artwork without adding a UI dependency.
 * Sampling is intentionally bounded so large covers remain inexpensive on the UI thread.
 */
final class KxArtworkPalette {
    private static final int FALLBACK = 0xFF5AA2FF;
    private KxArtworkPalette() { }

    static int accent(Bitmap bitmap, int fallback) {
        if (bitmap == null || bitmap.isRecycled()) return fallback == 0 ? FALLBACK : fallback;
        int w = bitmap.getWidth(), h = bitmap.getHeight();
        if (w <= 0 || h <= 0) return fallback == 0 ? FALLBACK : fallback;
        int step = Math.max(1, Math.max(w, h) / 64);
        // Count dominant visual families rather than selecting one isolated saturated pixel.
        // This makes white/monochrome covers produce white/silver controls instead of default blue.
        final int HUE_BINS = 24;
        int[] hueCount = new int[HUE_BINS];
        long[] hueR = new long[HUE_BINS], hueG = new long[HUE_BINS], hueB = new long[HUE_BINS];
        long neutralCount = 0, neutralR = 0, neutralG = 0, neutralB = 0;
        long vividTotal = 0;
        float[] hsv = new float[3];
        for (int y = step / 2; y < h; y += step) {
            for (int x = step / 2; x < w; x += step) {
                int color;
                try { color = bitmap.getPixel(x, y); } catch (RuntimeException e) { continue; }
                if (Color.alpha(color) < 180) continue;
                Color.colorToHSV(color, hsv);
                float sat = hsv[1], val = hsv[2];
                if (sat < 0.30f && val >= 0.38f) {
                    neutralCount++;
                    neutralR += Color.red(color); neutralG += Color.green(color); neutralB += Color.blue(color);
                    continue;
                }
                if (sat < 0.30f || val < 0.18f || val > 0.97f) continue;
                int bin = Math.min(HUE_BINS - 1, (int)(hsv[0] / 360f * HUE_BINS));
                hueCount[bin]++;
                vividTotal++;
                hueR[bin] += Color.red(color); hueG[bin] += Color.green(color); hueB[bin] += Color.blue(color);
            }
        }
        int vividBest = -1;
        for (int i = 0; i < HUE_BINS; i++) if (vividBest < 0 || hueCount[i] > hueCount[vividBest]) vividBest = i;
        int vividCount = vividBest < 0 ? 0 : hueCount[vividBest];
        // Neutral artwork wins when it is genuinely the dominant surface; a small logo
        // or isolated saturated pixel must not force a permanent blue/red tint on the UI.
        if (neutralCount > 0 && neutralCount >= Math.max(1L, vividTotal) * 1.15f) {
            return Color.rgb((int)(neutralR / neutralCount), (int)(neutralG / neutralCount), (int)(neutralB / neutralCount));
        }
        if (vividBest >= 0 && vividCount > 0) {
            return Color.rgb((int)(hueR[vividBest] / vividCount),
                    (int)(hueG[vividBest] / vividCount), (int)(hueB[vividBest] / vividCount));
        }
        return fallback == 0 ? FALLBACK : fallback;
    }
}
