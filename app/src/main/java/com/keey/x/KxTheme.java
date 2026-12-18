package com.keey.x;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

import org.json.JSONArray;
import org.json.JSONObject;

/** Warna bebas pilihan pemain: aksen, latar, panel, teks (0 = bawaan). Preset bernama disimpan sebagai JSON. */
public final class KxTheme {
    static final String PREFS = "kx_theme";
    public static final String[] KEYS = {"ac", "bg", "panel", "text"};
    public static final String[] LABELS = {"Aksen", "Latar", "Panel", "Teks"};
    public static final int[] QUICK = {0xFFFFC94A, 0xFFFF8F00, 0xFFE53935, 0xFFD81B60, 0xFF8E24AA, 0xFF3949AB,
            0xFF1E88E5, 0xFF00ACC1, 0xFF00897B, 0xFF43A047, 0xFFFFFFFF, 0xFF0B1220};

    private KxTheme() { }

    static SharedPreferences p(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    public static int get(Context c, String key) { return p(c).getInt(key, 0); }

    public static void set(Context c, String key, int color) { p(c).edit().putInt(key, color).apply(); }

    public static void reset(Context c) {
        SharedPreferences.Editor e = p(c).edit();
        for (String k : KEYS) e.remove(k);
        e.apply();
    }

    public static JSONArray presets(Context c) {
        try { return new JSONArray(p(c).getString("presets", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    public static void savePreset(Context c, String name) {
        try {
            JSONArray arr = presets(c), out = new JSONArray();
            for (int i = 0; i < arr.length(); i++) if (!name.equals(arr.getJSONObject(i).optString("name"))) out.put(arr.getJSONObject(i));
            JSONObject o = new JSONObject().put("name", name);
            for (String k : KEYS) o.put(k, get(c, k));
            out.put(o);
            p(c).edit().putString("presets", out.toString()).apply();
        } catch (Exception ignored) { }
    }

    public static void applyPreset(Context c, JSONObject o) { for (String k : KEYS) set(c, k, o.optInt(k, 0)); }

    public static void deletePreset(Context c, String name) {
        try {
            JSONArray arr = presets(c), out = new JSONArray();
            for (int i = 0; i < arr.length(); i++) if (!name.equals(arr.getJSONObject(i).optString("name"))) out.put(arr.getJSONObject(i));
            p(c).edit().putString("presets", out.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** Rasio kontras WCAG (1..21). */
    public static double contrast(int a, int b) {
        double la = KxUi.luminance(a) + 0.05, lb = KxUi.luminance(b) + 0.05;
        return la > lb ? la / lb : lb / la;
    }

    public static String hex(int c) { return String.format("#%06X", c & 0xFFFFFF); }

    public static int parse(String s) {
        String t = s.trim();
        if (!t.startsWith("#")) t = "#" + t;
        return Color.parseColor(t) | 0xFF000000;
    }

    /** Terapkan override ke KxUi (dipanggil di akhir konstruktor). */
    static void apply(KxUi ui, Context c) {
        int ac = get(c, "ac"), bg = get(c, "bg"), panel = get(c, "panel"), text = get(c, "text");
        if (ac != 0) {
            ui.ACCENT = ac;
            // Derive the secondary accent from the selected color so gradients and active states stay coherent.
            ui.ACCENT2 = KxUi.mix(ac, 0xFF070B14, 0.28f);
            ui.ON_ACCENT = ThemeManager.onColor(ac);
            ui.BG = KxUi.mix(ac, 0xFF070B14, 0.05f);
            ui.BG2 = KxUi.mix(ac, 0xFF0B1220, 0.06f);
            ui.PANEL = KxUi.mix(ac, 0xFF111A2B, 0.07f);
            ui.PANEL2 = KxUi.mix(ac, 0xFF17233A, 0.08f);
            ui.LINE = KxUi.mix(ac, 0xFF22304A, 0.06f);
        }
        if (bg != 0) { ui.BG = bg; ui.BG2 = KxUi.mix(0xFFFFFFFF, bg, 0.03f); }
        if (panel != 0) { ui.PANEL = panel; ui.PANEL2 = KxUi.mix(0xFFFFFFFF, panel, 0.04f); ui.LINE = KxUi.mix(0xFFFFFFFF, panel, 0.10f); }
        if (text != 0) { ui.TEXT = text; ui.MUTED = KxUi.mix(text, ui.BG, 0.55f); ui.DIM = KxUi.mix(text, ui.BG, 0.38f); }
    }
}
