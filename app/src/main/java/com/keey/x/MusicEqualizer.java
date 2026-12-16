package com.keey.x;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;

/** Equalizer 5 pita + bass boost memakai efek audio bawaan Android, terpasang di sesi audio MediaPlayer. */
public final class MusicEqualizer {
    private static final String PREF = "kx_eq";
    private Equalizer eq;
    private BassBoost bass;

    private MusicEqualizer() { }

    // ---- Pengaturan tersimpan (dipakai UI dan service) ----
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREF, 0); }
    public static boolean enabled(Context c) { return prefs(c).getBoolean("on", true); }
    public static int[] gains(Context c) { return EqPresets.decode(prefs(c).getString("gains", "3,2,0,1,2")); }
    public static int bass(Context c) { return Math.max(0, Math.min(1000, prefs(c).getInt("bass", 300))); }
    /** Penguatan tambahan dinonaktifkan agar perpindahan lagu tidak menaikkan gain mendadak. */
    public static final int BOOST_MAX = 0, BOOST_DEFAULT = 0;
    public static int boost(Context c) { return 0; }
    public static void setBoost(Context c, int mb) { prefs(c).edit().putInt("boost", 0).apply(); notifyService(c); }
    public static int presetIndex(Context c) { return EqPresets.match(gains(c)); }

    public static void setEnabled(Context c, boolean on) { prefs(c).edit().putBoolean("on", on).apply(); notifyService(c); }
    public static void setGains(Context c, int[] g) { prefs(c).edit().putString("gains", EqPresets.encode(g)).apply(); notifyService(c); }
    public static void setBass(Context c, int strength) { prefs(c).edit().putInt("bass", Math.max(0, Math.min(1000, strength))).apply(); notifyService(c); }

    private static void notifyService(Context c) {
        // Hanya beri tahu service bila sedang jalan; tidak memulainya hanya untuk equalizer.
        try {
            if (MusicPlaybackService.isRunning()) MusicPlaybackService.command(c, MusicPlaybackService.ACTION_EQ);
        } catch (Throwable ignored) { }
    }

    // ---- Efek pada sesi audio ----
    /** Pasang efek di sesi audio ini; kembalikan objek (selalu non-null, efek bisa kosong bila perangkat tak mendukung). */
    public static MusicEqualizer attach(Context c, int audioSessionId) {
        MusicEqualizer m = new MusicEqualizer();
        try { m.eq = new Equalizer(0, audioSessionId); } catch (Throwable e) { m.eq = null; }
        try { m.bass = new BassBoost(0, audioSessionId); } catch (Throwable e) { m.bass = null; }
        m.apply(c);
        return m;
    }

    public void apply(Context c) {
        boolean on = enabled(c);
        try {
            if (eq != null) {
                eq.setEnabled(on);
                short n = eq.getNumberOfBands();
                int[] centers = new int[n];
                for (short i = 0; i < n; i++) centers[i] = eq.getCenterFreq(i) / 1000;
                int[] dev = EqPresets.toDevice(centers, gains(c));
                short[] range = eq.getBandLevelRange();
                for (short i = 0; i < n; i++) {
                    int mb = Math.max(range[0], Math.min(range[1], dev[i] * 100));
                    eq.setBandLevel(i, (short) mb);
                }
            }
        } catch (Throwable ignored) { }
        try {
            if (bass != null) {
                int s = bass(c);
                if (bass.getStrengthSupported()) bass.setStrength((short) s);
                bass.setEnabled(on && s > 0);
            }
        } catch (Throwable ignored) { }
    }

    /** Tidak ada post-gain/LoudnessEnhancer; level hanya mengikuti volume pengguna dan audio focus. */
    public void applyBoost(Context c) { /* intentionally disabled */ }

    public void release() {
        try { if (eq != null) eq.release(); } catch (Throwable ignored) { }
        try { if (bass != null) bass.release(); } catch (Throwable ignored) { }
        eq = null; bass = null;
    }
}
