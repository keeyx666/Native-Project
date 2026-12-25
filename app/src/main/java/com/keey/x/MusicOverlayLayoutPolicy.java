package com.keey.x;

/**
 * Bounds and glass opacity for the compact floating Music Player.
 * Dimensions are derived from the safe decor viewport, not the full display,
 * so status/navigation bars and cutouts remain outside the panel.
 */
public final class MusicOverlayLayoutPolicy {
    private MusicOverlayLayoutPolicy() { }

    public static int panelWidthPx(int safeWidthPx, boolean landscape, float density) {
        if (safeWidthPx <= 0 || density <= 0f || Float.isNaN(density) || Float.isInfinite(density)) return 1;
        // Keep the portrait overlay narrow enough to leave the active game visible.
        // Landscape matches the compact side panel shown in the floating-player reference.
        float ratio = landscape ? 0.31f : 0.50f;
        float maxWidthDp = landscape ? 420f : 340f;
        int preferred = Math.round(safeWidthPx * ratio);
        int maximum = Math.max(1, Math.round(maxWidthDp * density));
        return Math.max(1, Math.min(safeWidthPx, Math.min(preferred, maximum)));
    }

    public static int panelHeightPx(int safeHeightPx, boolean landscape, float density) {
        if (safeHeightPx <= 0 || density <= 0f || Float.isNaN(density) || Float.isInfinite(density)) return 1;
        float ratio = landscape ? 0.84f : 0.66f;
        float maxHeightDp = landscape ? 660f : 620f;
        int preferred = Math.round(safeHeightPx * ratio);
        int maximum = Math.max(1, Math.round(maxHeightDp * density));
        return Math.max(1, Math.min(safeHeightPx, Math.min(preferred, maximum)));
    }

    /** Alpha for the panel surface. Glass is VIP-only and uses the saved transparency slider. */
    public static int panelOpacityAlpha(boolean glassEnabled, int transparencyPercent) {
        if (!glassEnabled) return 255;
        int transparency = Math.max(0, Math.min(85, transparencyPercent));
        return Math.max(38, Math.min(255, Math.round(255f * (100 - transparency) / 100f)));
    }
}
