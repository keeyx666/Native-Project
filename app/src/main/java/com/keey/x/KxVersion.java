package com.keey.x;

/** Label versi untuk tampilan: "1.0.0" (final) atau "1.0.0 Beta" (beta test). Nomor build tidak ditampilkan. */
public final class KxVersion {
    private KxVersion() { }

    public static boolean beta() { return BuildConfig.KEEYX_BETA; }

    public static String label() { return BuildConfig.VERSION_NAME + (beta() ? " Beta" : ""); }
}
