package com.keey.x;

/** Pure policy for choosing a render cadence aligned to the display refresh rate. */
final class FrameRatePolicy {
    static final float FALLBACK_REFRESH_HZ = 60f;
    private static final float MAX_VALID_REFRESH_HZ = 240f;

    private FrameRatePolicy() { }

    static float normalizeRefreshRate(float refreshHz) {
        return Float.isFinite(refreshHz) && refreshHz >= 20f && refreshHz <= MAX_VALID_REFRESH_HZ
                ? refreshHz : FALLBACK_REFRESH_HZ;
    }

    /**
     * HIGH follows the panel refresh rate. MID targets 60 fps for both matches and UI,
     * capped only by the panel refresh rate. LOW targets 30 fps for matches (24 for UI).
     */
    static float targetFps(float refreshHz, int tier, boolean match) {
        float refresh = normalizeRefreshRate(refreshHz);
        if (tier <= KxPerf.HIGH) return refresh;
        float desired = tier >= KxPerf.LOW ? (match ? 30f : 24f) : 60f;
        return Math.min(refresh, desired);
    }

    /** Milliseconds passed to postInvalidateDelayed; 0 means align to every display vsync. */
    static int frameGapMs(float refreshHz, int tier, boolean match) {
        float refresh = normalizeRefreshRate(refreshHz);
        float target = targetFps(refresh, tier, match);
        if (target >= refresh - 0.5f) return 0;
        return Math.max(1, Math.round(1000f / target));
    }
}
