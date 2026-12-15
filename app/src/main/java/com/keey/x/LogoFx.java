package com.keey.x;

/** Waktu animasi petir logo KeeyX.Musik (logika murni). */
final class LogoFx {
    static final float PERIOD = 3.8f;

    private LogoFx() { }

    /** {kilat 0..1, kilau 0..1, percikan 0..1 atau -1}. Murni, dites di KxMusikLogoTest. */
    static float[] fx(float seconds) {
        float t = seconds % PERIOD;
        float b;
        if (t < 0.05f) b = 1f;
        else if (t < 0.09f) b = 0f;
        else if (t < 0.20f) b = 1f;
        else if (t < 0.30f) b = 1f - (t - 0.20f) / 0.10f;
        else b = 0f;
        float flash = t < 0.03f ? t / 0.03f : Math.max(0f, 1f - (t - 0.03f) / 0.87f);
        float spark = (t >= 0.03f && t <= 0.60f) ? (t - 0.03f) / 0.57f : -1f;
        return new float[]{b, flash, spark};
    }
}
