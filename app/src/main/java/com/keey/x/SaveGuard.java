package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Pengaman versi save. Bila struktur save tidak dikenal (mis. game di-update dan format berubah), KeeyX masuk
 * MODE LIHAT SAJA: semua edit dan ekspor diblokir supaya save tidak rusak. Save asli tidak pernah disentuh.
 *
 * Naikkan {@link #KNOWN_SCHEMA_MAX} hanya setelah format versi baru diperiksa.
 */
public final class SaveGuard {
    /** Schema tertinggi yang sudah diuji (save 73ML saat ini = 6). */
    public static final int KNOWN_SCHEMA_MAX = 6;

    private SaveGuard() { }

    /** Untuk ekspor: tolak hanya save dari versi game yang lebih baru (struktur lain sudah dijaga saat edit). */
    public static String exportProblem(JSONObject root) {
        int schema = root == null ? -1 : root.optInt("schema", -1);
        return schema > KNOWN_SCHEMA_MAX ? "Save dari versi game yang lebih baru (schema " + schema + ")." : null;
    }

    /** null = aman diedit; selain itu alasan mode lihat saja. */
    public static String problem(JSONObject root) {
        if (root == null) return "Save kosong.";
        int schema = root.optInt("schema", -1);
        if (schema < 0) return "Schema save tidak diketahui. KeeyX hanya mengedit save dengan schema yang sudah dikenali.";
        if (schema > KNOWN_SCHEMA_MAX)
            return "Save dari versi game yang lebih baru (schema " + schema + "). KeeyX baru mengenal sampai schema " + KNOWN_SCHEMA_MAX + ".";
        JSONObject tables = root.optJSONObject("tables");
        if (tables == null) return "Bagian tables tidak ada.";
        String bad = needCols(tables, "gameplayers", "id", "serial", "json");
        if (bad != null) return bad;
        bad = needCols(tables, "squads", "json");
        if (bad != null) return bad;
        if (root.optJSONObject("meta") == null) return "Bagian meta tidak ada.";
        Object st = root.optJSONObject("meta").opt("my_league_state_v1");
        if (st instanceof String) {
            try { new JSONObject((String) st); } catch (Exception e) { return "Data liga (my_league_state_v1) tidak bisa dibaca."; }
        }
        return null;
    }

    private static String needCols(JSONObject tables, String table, String... cols) {
        JSONObject t = tables.optJSONObject(table);
        if (t == null) return "Tabel " + table + " tidak ada.";
        JSONArray c = t.optJSONArray("cols");
        if (c == null) return "Kolom tabel " + table + " tidak ada.";
        for (String want : cols) {
            boolean found = false;
            for (int i = 0; i < c.length() && !found; i++) found = want.equals(c.optString(i));
            if (!found) return "Kolom " + want + " di tabel " + table + " berubah.";
        }
        return null;
    }
}
