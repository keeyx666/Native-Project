package com.keey.x;

/** Pure volume scaling rules for the native music service. */
public final class AudioVolumePolicy {
    private AudioVolumePolicy() {}
    public static float left(int volume, boolean ducked) { return level(volume, ducked); }
    public static float right(int volume, boolean ducked) { return level(volume, ducked); }
    private static float level(int volume, boolean ducked) {
        int safe = Math.max(0, Math.min(100, volume));
        float normal = safe / 100f;
        return ducked ? normal * 0.2f : normal;
    }
}
