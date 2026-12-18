package com.keey.x;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.view.Display;
import android.view.Window;
import android.view.WindowManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pengaturan frame rate. 0 = ikut sistem (default), selain itu Hz pilihan pemain (hanya yang didukung layar).
 * Diterapkan ke jendela aplikasi lewat preferredDisplayModeId (Android 6+). Laga langsung nanti juga membaca
 * {@link #target(Context)} untuk membatasi gambar; logika laga tetap tick tetap sehingga hasil tidak berubah.
 */
public final class KxFps {
    public static final String PREF = "kx_fps";
    private KxFps() { }

    /** -1 = maksimal (bawaan, refresh tertinggi layar), 0 = ikut sistem, lainnya = Hz pilihan. */
    public static final int MAX = -1;

    public static int chosen(Context c) {
        return c.getSharedPreferences(GameShell.PREFS, Context.MODE_PRIVATE).getInt(PREF, MAX);
    }

    public static void set(Activity a, int hz) {
        a.getSharedPreferences(GameShell.PREFS, Context.MODE_PRIVATE).edit().putInt(PREF, Math.max(MAX, hz)).apply();
        apply(a);
    }

    static Display display(Activity a) {
        return a.getWindowManager().getDefaultDisplay();
    }

    /** Refresh rate yang didukung layar ini (dibulatkan, unik, naik). */
    public static List<Integer> supported(Activity a) {
        List<Integer> out = new ArrayList<>();
        try {
            Display d = display(a);
            if (Build.VERSION.SDK_INT >= 23) {
                Display.Mode cur = d.getMode();
                for (Display.Mode m : d.getSupportedModes()) {
                    if (m.getPhysicalWidth() != cur.getPhysicalWidth() || m.getPhysicalHeight() != cur.getPhysicalHeight()) continue;
                    int hz = Math.round(m.getRefreshRate());
                    if (!out.contains(hz)) out.add(hz);
                }
            } else {
                out.add(Math.round(d.getRefreshRate()));
            }
        } catch (RuntimeException ignored) { }
        if (out.isEmpty()) out.add(60);
        Collections.sort(out);
        return out;
    }

    /** Fps sasaran nyata: pilihan pemain, atau refresh rate layar saat ini bila ikut sistem. */
    public static int target(Activity a) {
        int hz = chosen(a);
        if (hz > 0) return hz;
        if (hz == MAX) { List<Integer> s = supported(a); return s.get(s.size() - 1); }
        try { return Math.round(display(a).getRefreshRate()); } catch (RuntimeException e) { return 60; }
    }

    /** Panggil di onCreate/onResume. */
    public static void apply(Activity a) {
        try {
            Window w = a.getWindow();
            WindowManager.LayoutParams lp = w.getAttributes();
            int hz = chosen(a);
            if (hz == 0) {
                lp.preferredDisplayModeId = 0;
                lp.preferredRefreshRate = 0;
            } else if (Build.VERSION.SDK_INT >= 23) {
                Display d = display(a);
                Display.Mode cur = d.getMode(), best = null;
                for (Display.Mode m : d.getSupportedModes()) {
                    if (m.getPhysicalWidth() != cur.getPhysicalWidth() || m.getPhysicalHeight() != cur.getPhysicalHeight()) continue;
                    if (best == null) { best = m; continue; }
                    if (hz == MAX ? m.getRefreshRate() > best.getRefreshRate()
                            : Math.abs(m.getRefreshRate() - hz) < Math.abs(best.getRefreshRate() - hz)) best = m;
                }
                if (hz == MAX) hz = best == null ? 0 : Math.round(best.getRefreshRate());
                lp.preferredDisplayModeId = best == null ? 0 : best.getModeId();
                lp.preferredRefreshRate = hz;
            } else {
                lp.preferredRefreshRate = hz == MAX ? 0 : hz;
            }
            w.setAttributes(lp);
        } catch (RuntimeException ignored) { }
    }

    /**
     * Sama dengan {@link #apply} tetapi untuk jendela overlay (tanpa Activity), mis. piringan musik di luar aplikasi,
     * supaya putarannya ikut refresh rate layar HP (pilihan Frame rate; bawaan = tertinggi yang didukung layar).
     */
    public static void applyTo(Context c, WindowManager.LayoutParams lp) {
        try {
            int hz = chosen(c);
            if (hz == 0) { lp.preferredDisplayModeId = 0; lp.preferredRefreshRate = 0; return; }
            android.hardware.display.DisplayManager dm = (android.hardware.display.DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE);
            Display d = dm == null ? null : dm.getDisplay(Display.DEFAULT_DISPLAY);
            if (d == null) return;
            if (Build.VERSION.SDK_INT >= 23) {
                Display.Mode cur = d.getMode(), best = null;
                for (Display.Mode m : d.getSupportedModes()) {
                    if (m.getPhysicalWidth() != cur.getPhysicalWidth() || m.getPhysicalHeight() != cur.getPhysicalHeight()) continue;
                    if (best == null) { best = m; continue; }
                    if (hz == MAX ? m.getRefreshRate() > best.getRefreshRate()
                            : Math.abs(m.getRefreshRate() - hz) < Math.abs(best.getRefreshRate() - hz)) best = m;
                }
                if (hz == MAX) hz = best == null ? 0 : Math.round(best.getRefreshRate());
                lp.preferredDisplayModeId = best == null ? 0 : best.getModeId();
                lp.preferredRefreshRate = hz;
            } else {
                lp.preferredRefreshRate = hz == MAX ? 0 : hz;
            }
        } catch (RuntimeException ignored) { }
    }

    public static String describe(Activity a) {
        int hz = chosen(a);
        if (hz == MAX) return "Maksimal · " + target(a) + " Hz";
        return hz == 0 ? "Ikut sistem · layar sekarang " + target(a) + " Hz" : "Dikunci " + hz + " Hz";
    }
}
