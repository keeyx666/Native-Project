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
        long bestScore = Long.MIN_VALUE;
        int best = fallback == 0 ? FALLBACK : fallback;
        long neutralScore = Long.MIN_VALUE;
        int neutral = 0xFFE6EAF0;
        float[] hsv = new float[3];
        for (int y = step / 2; y < h; y += step) {
            for (int x = step / 2; x < w; x += step) {
                int color;
                try { color = bitmap.getPixel(x, y); } catch (RuntimeException e) { continue; }
                if (Color.alpha(color) < 180) continue;
                Color.colorToHSV(color, hsv);
                float sat = hsv[1], val = hsv[2];
                // Simpan kandidat netral juga: cover putih/abu tidak boleh jatuh ke fallback biru.
                if (sat < 0.28f && val >= 0.42f) {
                    long ns = (long)((1f - sat) * 1000f) * (long)(Math.min(val, 1f - Math.max(0f, val - 0.98f)) * 1000f);
                    if (ns > neutralScore) { neutralScore = ns; neutral = color | 0xFF000000; }
                }
                if (sat < 0.28f || val < 0.16f || val > 0.96f) continue;
                // Prefer vivid mid-tones; down-weight near-black and near-white pixels.
                long score = (long) (sat * 1000f) * (long) (Math.min(val, 1f - (float)Math.max(0, val - 0.72f)) * 1000f);
                if (score > bestScore) { bestScore = score; best = color | 0xFF000000; }
            }
        }
        // Bila cover dominan monokrom, ambil putih/abu dari artwork; jangan gunakan biru default.
        return bestScore == Long.MIN_VALUE && neutralScore != Long.MIN_VALUE ? neutral : best;
    }
}
