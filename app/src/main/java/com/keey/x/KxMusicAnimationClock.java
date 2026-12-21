package com.keey.x;

/**
 * Shared animation phase for every KeeyX music visual.
 * The phase is frozen while playback is paused and resumes without a jump.
 */
final class KxMusicAnimationClock {
    private static final long REVOLUTION_MS = 2400L;
    private static long accumulatedMs;
    private static long lastTickMs = android.os.SystemClock.uptimeMillis();
    private static boolean playing;

    private KxMusicAnimationClock() { }

    static synchronized void setPlaying(boolean value) {
        long now = android.os.SystemClock.uptimeMillis();
        if (playing) accumulatedMs += Math.max(0L, now - lastTickMs);
        lastTickMs = now;
        playing = value;
    }

    static synchronized float angleDegrees() {
        long elapsed = accumulatedMs;
        if (playing) elapsed += Math.max(0L, android.os.SystemClock.uptimeMillis() - lastTickMs);
        return Math.floorMod(elapsed, REVOLUTION_MS) * 360f / REVOLUTION_MS;
    }
}