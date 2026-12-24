package com.keey.x;

/** Shared docking math for native music discs and index.html's mdock() behaviour. */
final class MusicOverlayPositionPolicy {
    private MusicOverlayPositionPolicy() { }

    static int hiddenPixels(int diameterPx, int visiblePercent) {
        if (diameterPx <= 0) return 0;
        int visible = Math.max(30, Math.min(100, visiblePercent));
        return Math.round(diameterPx * (1f - visible / 100f));
    }

    static int dockX(int viewportWidth, int diameterPx, int hiddenPx, boolean right) {
        int hidden = Math.max(0, hiddenPx);
        return right ? viewportWidth - diameterPx + hidden : -hidden;
    }

    static int defaultTop(int viewportHeight, int halfButtonPx) {
        return Math.round(viewportHeight * 0.79f - halfButtonPx);
    }

    static int clampTop(int requestedTop, int viewportHeight, int diameterPx) {
        int maxTop = Math.max(4, viewportHeight - Math.max(0, diameterPx) - 4);
        return Math.max(4, Math.min(maxTop, requestedTop));
    }
}
