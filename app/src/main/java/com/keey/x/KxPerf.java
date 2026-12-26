package com.keey.x;

import android.app.ActivityManager;
import android.content.Context;

import java.util.Locale;

/**
 * Mode ringan untuk HP kentang.
 * - "auto" (bawaan): aktif bila HP ditandai RAM rendah oleh sistem, RAM total di bawah ±3,5 GB,
 *   batas memori aplikasi kecil, atau prosesor 4 inti ke bawah.
 * - "on" / "off": dipaksa dari Pengaturan › Tampilan.
 * Saat aktif: tanpa gradasi, bayangan, kilau, vinyet, dan glow; logo klub didekode setengah ukuran;
 * cache gambar lebih kecil. Fitur tidak ada yang hilang.
 */
public final class KxPerf {
    public static final String PREF = "kx_lite";
    public static final int HIGH = 0, MID = 1, LOW = 2;
    private static final String PREF_LEARNED = "kx_learned_tier";
    private static int learned = -1;
    private static Boolean mid;
    private static Boolean auto;
    private static String cachedMode;
    private static String reason = "";

    private KxPerf() { }

    public static String mode(Context c) {
        if (cachedMode == null) {
            String m = c.getSharedPreferences(GameShell.PREFS, Context.MODE_PRIVATE).getString(PREF, "auto");
            cachedMode = "off".equals(m) ? "full" : m; // "off" (versi lama) = penuh
        }
        return cachedMode;
    }

    public static void setMode(Context c, String mode) {
        String m = "on".equals(mode) || "auto".equals(mode) ? mode : "full";
        c.getSharedPreferences(GameShell.PREFS, Context.MODE_PRIVATE).edit().putString(PREF, m).apply();
        cachedMode = m;
    }

    public static boolean lite(Context c) {
        String m = mode(c);
        if ("on".equals(m)) return true;
        if (!"auto".equals(m)) return false; // penuh
        return autoDetect(c) || learned(c) >= LOW;
    }

    // ---- Tingkat kualitas: Tinggi / Sedang / Hemat ----
    /** Tingkat efektif: bawaan perangkat atau hasil belajar (mana yang lebih rendah kualitasnya). */
    public static int tier(Context c) {
        String m = mode(c);
        if ("on".equals(m)) return LOW;
        if (!"auto".equals(m)) return HIGH; // penuh: selalu Tinggi, tanpa penurunan otomatis
        int t = autoDetect(c) ? LOW : (detectMid(c) ? MID : HIGH);
        return Math.max(t, learned(c));
    }

    /** Device-specific conservative profile for Snapdragon 732G POCO X3 NFC (surya). */
    static boolean isMidTierDevice(String device) {
        return device != null && "surya".equalsIgnoreCase(device.trim());
    }

    static synchronized boolean detectMid(Context c) {
        if (mid != null) return mid;
        boolean m = isMidTierDevice(android.os.Build.DEVICE);
        try {
            if (android.os.Build.VERSION.SDK_INT < 28) m = true;
            ActivityManager am = (ActivityManager) c.getApplicationContext().getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                if (mi.totalMem > 0 && mi.totalMem < 5000L * 1024 * 1024) m = true;
            }
            if (Runtime.getRuntime().availableProcessors() <= 6) m = true;
        } catch (Exception ignored) { }
        mid = m;
        return m;
    }

    static int learned(Context c) {
        if (learned < 0) learned = c.getSharedPreferences(GameShell.PREFS, Context.MODE_PRIVATE).getInt(PREF_LEARNED, 0);
        return learned;
    }

    /** Turunkan satu tingkat dan ingat. Hanya mode Otomatis; true bila benar-benar turun. */
    public static boolean learnDegrade(Context c) {
        if (!"auto".equals(mode(c))) return false;
        int cur = tier(c);
        if (cur >= LOW) return false;
        learned = cur + 1;
        c.getSharedPreferences(GameShell.PREFS, Context.MODE_PRIVATE).edit().putInt(PREF_LEARNED, learned).apply();
        return true;
    }

    public static void resetLearned(Context c) {
        learned = 0;
        c.getSharedPreferences(GameShell.PREFS, Context.MODE_PRIVATE).edit().remove(PREF_LEARNED).apply();
    }

    public static boolean hasLearned(Context c) { return learned(c) > 0; }

    public static String tierName(int t) { return t >= LOW ? "Hemat" : t == MID ? "Sedang" : "Tinggi"; }

    /** Current physical display refresh rate. Falls back safely when Android cannot report it. */
    public static float displayRefreshRate(Context c) {
        try {
            android.view.WindowManager wm = (android.view.WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
            if (wm != null && wm.getDefaultDisplay() != null)
                return FrameRatePolicy.normalizeRefreshRate(wm.getDefaultDisplay().getRefreshRate());
        } catch (RuntimeException ignored) { }
        return FrameRatePolicy.FALLBACK_REFRESH_HZ;
    }

    /** Effective target FPS after combining display refresh and hardware quality tier. */
    public static float targetFrameRate(Context c, boolean match) {
        return FrameRatePolicy.targetFps(displayRefreshRate(c), tier(c), match);
    }

    /** Delay between renders; 0 follows every panel vsync, otherwise aligns to a sustainable divisor. */
    public static int frameGapMs(Context c, boolean match) {
        return FrameRatePolicy.frameGapMs(displayRefreshRate(c), tier(c), match);
    }

    /** Schedule rendering to the device's current refresh/performance tier. */
    public static void nextFrame(android.view.View v, boolean match) {
        int gap = frameGapMs(v.getContext(), match);
        if (gap <= 0) v.postInvalidateOnAnimation(); else v.postInvalidateDelayed(gap);
    }

    public static synchronized boolean autoDetect(Context c) {
        if (auto != null) return auto;
        boolean low = false;
        StringBuilder why = new StringBuilder();
        try {
            ActivityManager am = (ActivityManager) c.getApplicationContext().getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                if (am.isLowRamDevice()) { low = true; why.append("HP RAM rendah"); }
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                if (mi.totalMem > 0 && mi.totalMem < 3584L * 1024 * 1024) {
                    low = true;
                    if (why.length() > 0) why.append(", ");
                    why.append(String.format(Locale.US, "RAM %.1f GB", mi.totalMem / 1073741824.0));
                }
                if (am.getMemoryClass() <= 192) {
                    low = true;
                    if (why.length() > 0) why.append(", ");
                    why.append("memori aplikasi ").append(am.getMemoryClass()).append(" MB");
                }
            }
            int cores = Runtime.getRuntime().availableProcessors();
            if (cores <= 4) {
                low = true;
                if (why.length() > 0) why.append(", ");
                why.append(cores).append(" inti");
            }
        } catch (Exception ignored) {
            // anggap HP normal
        }
        reason = why.toString();
        auto = low;
        return low;
    }

    /** true = Performa penuh; mode bawaan baru adalah Otomatis. */
    public static boolean full(Context c) { return !"on".equals(mode(c)) && !"auto".equals(mode(c)); }

    /** Nama perangkat yang mudah dibaca, mis. "POCO X3 NFC". */
    public static String deviceName() {
        String d = android.os.Build.DEVICE == null ? "" : android.os.Build.DEVICE.toLowerCase(Locale.ROOT);
        if ("surya".equals(d)) return "POCO X3 NFC";
        if ("karna".equals(d)) return "POCO X3";
        if ("vayu".equals(d) || "bhima".equals(d)) return "POCO X3 Pro";
        String man = android.os.Build.MANUFACTURER == null ? "" : android.os.Build.MANUFACTURER;
        String model = android.os.Build.MODEL == null ? "" : android.os.Build.MODEL;
        if (!man.isEmpty() && model.toLowerCase(Locale.ROOT).startsWith(man.toLowerCase(Locale.ROOT))) return model;
        String m = man.isEmpty() ? "" : Character.toUpperCase(man.charAt(0)) + man.substring(1);
        return (m + " " + model).trim();
    }

    /** Penjelasan singkat untuk Pengaturan. */
    public static String describe(Context c) {
        String m = mode(c);
        if ("on".equals(m)) return "Hemat · kualitas " + tierName(LOW);
        if (full(c)) return "Penuh · kualitas " + tierName(HIGH);
        boolean on = autoDetect(c);
        String base = on ? "Otomatis: aktif (" + reason + ")" : "Otomatis: tidak perlu di HP ini";
        return base + " · tingkat " + tierName(tier(c)) + (hasLearned(c) ? " (diturunkan otomatis karena layar tersendat)" : "");
    }
}
