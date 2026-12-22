package com.keey.x;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;

/**
 * Versioned, bounded snapshot for one completed match.
 * Player keys must be stable IDs scoped by team; slot indexes are never accepted as identity.
 */
public final class MatchStatsSnapshot {
    public static final int SCHEMA_VERSION = 1;
    public static final int MAX_JSON_CHARS = 65536;
    public static final String MODE_PLAYED = "played";
    public static final String MODE_ENGINE_SIM = "engine_sim";
    public static final String MODE_VISUAL_SIM = "visual_sim";
    public static final String ACTUAL = "actual";
    public static final String MODEL_ESTIMATE = "model_estimate";
    public static final String UNAVAILABLE = "unavailable";

    private MatchStatsSnapshot() {}

    public static JSONObject create(String matchId, String mode, String engineModel,
            long homeTeamId, long awayTeamId, long capturedAtEpochMs, int homeGoals, int awayGoals,
            JSONObject teamStats, JSONObject playerStats, JSONObject provenance)
            throws JSONException {
        requireText(matchId, "match_id");
        requireText(mode, "mode");
        requireText(engineModel, "engine_model");
        if (homeTeamId <= 0 || awayTeamId <= 0 || homeTeamId == awayTeamId || capturedAtEpochMs <= 0)
            throw new IllegalArgumentException("ID tim tidak valid");
        if (homeGoals < 0 || awayGoals < 0 || homeGoals > 30 || awayGoals > 30)
            throw new IllegalArgumentException("Skor tidak valid");
        JSONObject teams = teamStats == null ? new JSONObject() : new JSONObject(teamStats.toString());
        JSONObject players = playerStats == null ? new JSONObject() : new JSONObject(playerStats.toString());
        JSONObject sources = provenance == null ? new JSONObject() : new JSONObject(provenance.toString());
        validatePlayerKeys(players, homeTeamId, awayTeamId);
        JSONObject result = new JSONObject()
                .put("schema_version", SCHEMA_VERSION)
                .put("match_id", matchId)
                .put("mode", mode)
                .put("engine_model", engineModel)
                .put("home_team_id", homeTeamId)
                .put("away_team_id", awayTeamId)
                .put("captured_at_epoch_ms", capturedAtEpochMs)
                .put("score", new JSONObject().put("home", homeGoals).put("away", awayGoals))
                .put("team_stats", teams)
                .put("player_stats", players)
                .put("provenance", sources);
        if (result.toString().length() > MAX_JSON_CHARS)
            throw new IllegalArgumentException("Snapshot statistik melebihi batas ukuran");
        return result;
    }

    public static JSONObject parse(JSONObject raw) throws JSONException {
        if (raw == null) throw new IllegalArgumentException("Snapshot kosong");
        JSONObject snapshot = new JSONObject(raw.toString());
        if (snapshot.optInt("schema_version", -1) != SCHEMA_VERSION)
            throw new IllegalArgumentException("Versi snapshot statistik tidak didukung");
        requireText(snapshot.optString("match_id", ""), "match_id");
        requireText(snapshot.optString("mode", ""), "mode");
        requireText(snapshot.optString("engine_model", ""), "engine_model");
        long home = snapshot.optLong("home_team_id", 0);
        long away = snapshot.optLong("away_team_id", 0);
        if (home <= 0 || away <= 0 || home == away || snapshot.optLong("captured_at_epoch_ms", 0) <= 0) throw new IllegalArgumentException("ID tim snapshot tidak valid");
        JSONObject score = snapshot.optJSONObject("score");
        if (score == null) throw new IllegalArgumentException("Skor snapshot tidak ditemukan");
        int hg = score.optInt("home", -1), ag = score.optInt("away", -1);
        if (hg < 0 || ag < 0 || hg > 30 || ag > 30) throw new IllegalArgumentException("Skor snapshot tidak valid");
        if (snapshot.optJSONObject("team_stats") == null || snapshot.optJSONObject("player_stats") == null
                || snapshot.optJSONObject("provenance") == null)
            throw new IllegalArgumentException("Bagian statistik snapshot tidak lengkap");
        validatePlayerKeys(snapshot.getJSONObject("player_stats"), home, away);
        if (snapshot.toString().length() > MAX_JSON_CHARS)
            throw new IllegalArgumentException("Snapshot statistik melebihi batas ukuran");
        return snapshot;
    }

    private static void validatePlayerKeys(JSONObject players, long homeTeamId, long awayTeamId) {
        Iterator<String> keys = players.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            // Existing identity convention: teamId:normalizedPlayerId (e.g. 42:c123).
            int split = key.indexOf(':');
            if (split <= 0 || split == key.length() - 1)
                throw new IllegalArgumentException("Identitas pemain harus teamId:stablePlayerId");
            try {
                long teamId = Long.parseLong(key.substring(0, split));
                if (teamId != homeTeamId && teamId != awayTeamId)
                    throw new IllegalArgumentException("Statistik pemain berasal dari tim yang tidak terdaftar");
            } catch (NumberFormatException badTeam) {
                throw new IllegalArgumentException("ID tim pemain tidak valid");
            }
            String playerId = key.substring(split + 1);
            // Numeric-only IDs are legacy raw IDs; canonical snapshots must use normalized IDs
            // (for example n123), never slot numbers or unnormalized catalog IDs.
            if (playerId.matches("[0-9]+"))
                throw new IllegalArgumentException("ID pemain harus sudah dinormalisasi");
            JSONObject playerStats = players.optJSONObject(key);
            if (playerStats == null)
                throw new IllegalArgumentException("Statistik pemain harus berupa objek");
            if (playerStats.has("display_name")) {
                Object displayName = playerStats.opt("display_name");
                if (!(displayName instanceof String)
                        || ((String) displayName).trim().isEmpty()
                        || ((String) displayName).length() > 80)
                    throw new IllegalArgumentException("Nama historis pemain tidak valid");
            }
        }
    }

    private static void requireText(String value, String field) {
        if (value == null || value.trim().isEmpty() || "null".equalsIgnoreCase(value.trim()))
            throw new IllegalArgumentException(field + " wajib diisi");
    }
}
