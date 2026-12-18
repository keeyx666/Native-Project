package com.keey.x;

/**
 * Shared monotonic animation phase for every KeeyX music visual.
 * A global clock prevents the cassette reels and the in-app / floating discs
 * from jumping to different angles when their views are recreated.
 */
final class KxMusicAnimationClock {
    private static final long REVOLUTION_MS = 2400L;

    private KxMusicAnimationClock() { }

    static float angleDegrees() {
        long phase = Math.floorMod(android.os.SystemClock.uptimeMillis(), REVOLUTION_MS);
        return phase * 360f / REVOLUTION_MS;
    }
}
