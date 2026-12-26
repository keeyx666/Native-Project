package com.keey.x;

/** Pure volume scaling rules for the native music service. */
public final class AudioVolumePolicy {
    private AudioVolumePolicy() {}
    public static float left(int volume, boolean ducked) { return level(volume, ducked); }
    public static float right(int volume, boolean ducked) { return level(volume, ducked); }

    /** Map a device-specific media stream range to the consistent KeeyX 0–15 HUD scale. */
    public static int hudLevel(int current, int maximum) {
        if (maximum <= 0 || current <= 0) return 0;
        int safe = Math.min(current, maximum);
        return Math.max(1, Math.min(15, Math.round(safe * 15f / maximum)));
    }
    private static float level(int volume, boolean ducked) {
        int safe = Math.max(0, Math.min(100, volume));
        float normal = safe / 100f;
        return ducked ? normal * 0.2f : normal;
    }
}
