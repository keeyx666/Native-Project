package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Penanda asal-usul di dalam save: begitu KeeyX mengubah isi save, save itu tidak lagi layak untuk mode
 * kompetitif/online (fail-closed, lanjutan Fase 176).
 *
 * Format (di akar data save):
 * <pre>
 * keeyx_integrity: {
 *   player_editor_used: true,      // dibaca server (competitive-save-policy); true untuk SEMUA jenis perubahan
 *   editor_used: true,
 *   competitive_eligible: false,
 *   reason: "FINANCE_MODIFIED",    // perubahan terakhir (kompatibel dengan format lama)
 *   reasons: ["PLAYER_EDITOR_MODIFIED", "FINANCE_MODIFIED"]
 * }
 * </pre>
 * Batasan: ini penanda di sisi aplikasi, bukan anti-curang. Klien yang dimodifikasi bisa menghapusnya;
 * kelayakan sebenarnya tetap harus diputuskan server.
 */
public final class SaveIntegrity {
    public static final String PLAYER = "PLAYER_EDITOR_MODIFIED";
    public static final String FINANCE = "FINANCE_MODIFIED";
    public static final String COACH = "COACH_MODIFIED";
    public static final String SQUAD = "SQUAD_MODIFIED";
    public static final String HISTORY = "HISTORY_MODIFIED";
    public static final String HEALTH = "HEALTH_MODIFIED";
    public static final String WORLD = "WORLD_MODIFIED";
    public static final String TRANSFER = "TRANSFER_MODIFIED";
    public static final String CONTRACT = "CONTRACT_MODIFIED";
    public static final String ACADEMY = "ACADEMY_RECRUITMENT_MODIFIED";
    public static final String MATCH = "MATCH_SIMULATED";
    public static final String OTHER = "SAVE_MODIFIED";

    private SaveIntegrity() { }

    public static void mark(JSONObject data, String reason) throws JSONException {
        if (data == null) return;
        String r = reason == null || reason.isEmpty() ? OTHER : reason;
        JSONObject integrity = data.optJSONObject("keeyx_integrity");
        if (integrity == null) integrity = new JSONObject();
        integrity.put("player_editor_used", true);
        integrity.put("editor_used", true);
        integrity.put("competitive_eligible", false);
        integrity.put("reason", r);
        JSONArray reasons = integrity.optJSONArray("reasons");
        if (reasons == null) reasons = new JSONArray();
        boolean seen = false;
        for (int i = 0; i < reasons.length(); i++) if (r.equals(reasons.optString(i))) { seen = true; break; }
        if (!seen) reasons.put(r);
        integrity.put("reasons", reasons);
        data.put("keeyx_integrity", integrity);
    }

    /** Tandai lalu set dirty. Kegagalan menulis penanda tidak boleh membatalkan perubahan yang sudah terjadi. */
    public static void mark(SaveFileCodec.SaveDocument document, String reason) {
        try {
            mark(document.getData(), reason);
        } catch (JSONException ignored) {
            // data save bukan objek yang bisa ditulisi; perubahan tetap ditandai dirty
        }
        document.markDirty();
    }

    /** Alasan berdasarkan kunci meta yang diubah. */
    public static String reasonForMeta(String key) {
        if (key == null) return OTHER;
        if (key.startsWith("iml_finance")) return FINANCE;
        if (key.startsWith("iml_coach")) return COACH;
        if (key.startsWith("iml_honors") || key.startsWith("my_league_history") || key.startsWith("iml_news")) return HISTORY;
        if (key.startsWith("iml_health") || key.startsWith("iml_form")) return HEALTH;
        if (key.startsWith("iml_world")) return WORLD;
        if (key.startsWith("my_league_state")) return MATCH;
        return OTHER;
    }

    /** true bila alasan ini pernah dicatat (mis. PLAYER = editor pemain dipakai). */
    public static boolean hasReason(JSONObject data, String reason) {
        JSONObject i = data == null ? null : data.optJSONObject("keeyx_integrity");
        JSONArray r = i == null ? null : i.optJSONArray("reasons");
        if (r == null) return false;
        for (int k = 0; k < r.length(); k++) if (reason.equals(r.optString(k))) return true;
        return false;
    }

    /** true bila save sudah pernah diubah KeeyX (untuk ditampilkan di Save Manager). */
    public static boolean isMarked(JSONObject data) {
        JSONObject i = data == null ? null : data.optJSONObject("keeyx_integrity");
        return i != null && (i.optBoolean("player_editor_used", false) || i.optBoolean("editor_used", false));
    }
}
