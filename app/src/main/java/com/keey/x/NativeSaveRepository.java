package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Native access layer for the 73ml-save schema used by KeeyX.
 *
 * The gameplayer table stores its player object as JSON in column 2:
 * [card, serial, json, source, acquired_at]. This repository keeps that
 * storage contract intact while exposing typed native operations.
 */
public final class NativeSaveRepository {
    private static final int GAMEPLAYER_JSON_COLUMN = 2;
    private static final int SQUAD_JSON_COLUMN = 1;
    private static final int PARAMETER_MIN = 0;
    private static final int PARAMETER_MAX = 999;

    private final SaveFileCodec.SaveDocument document;
    private final JSONObject root;
    private final JSONObject tables;
    private final JSONArray gameplayerRows;

    public NativeSaveRepository(SaveFileCodec.SaveDocument document) throws JSONException {
        if (document == null) throw new IllegalArgumentException("SaveDocument kosong");
        this.document = document;
        this.root = document.getData();
        this.tables = root.optJSONObject("tables");
        if (tables == null) throw new JSONException("Tabel save tidak ditemukan");
        JSONObject gameplayers = tables.optJSONObject("gameplayers");
        if (gameplayers == null || gameplayers.optJSONArray("rows") == null) {
            throw new JSONException("Tabel gameplayers tidak valid");
        }
        this.gameplayerRows = gameplayers.getJSONArray("rows");
    }

    private void guardWrite() {
        String problem = SaveGuard.problem(root);
        if (problem != null) throw new IllegalStateException("Save hanya dapat dibaca: " + problem);
    }

    public int getPlayerCount() {
        return gameplayerRows.length();
    }

    public int getSchemaVersion() {
        return document.getSchemaVersion();
    }

    public int getTotalRows() {
        return document.getTotalRows();
    }

    public JSONObject getSummary() {
        JSONObject summary = root.optJSONObject("summary");
        return summary == null ? new JSONObject() : summary;
    }

    public List<PlayerRecord> getPlayers() throws JSONException {
        if (gameplayerRows.length() == 0) return Collections.emptyList();
        ArrayList<PlayerRecord> result = new ArrayList<>(gameplayerRows.length());
        for (int i = 0; i < gameplayerRows.length(); i++) {
            result.add(readPlayerAt(i));
        }
        return Collections.unmodifiableList(result);
    }

    public PlayerRecord getPlayerByCard(String card) throws JSONException {
        int index = findPlayerIndex(card, null);
        return index < 0 ? null : readPlayerAt(index);
    }

    public PlayerRecord getPlayerByGameplayerId(long id, long serial) throws JSONException {
        int index = findPlayerIndex(null, new GameplayerId(id, serial));
        return index < 0 ? null : readPlayerAt(index);
    }

    /**
     * Update one player parameter. The editor's base snapshot is kept in sync,
     * matching the existing KeeyX editor's setFit() behavior.
     */
    public void setPlayerParameter(String card, int parameterIndex, int value)
            throws JSONException {
        guardWrite();
        if (parameterIndex < 0 || parameterIndex >= 256) {
            throw new IllegalArgumentException("Indeks parameter di luar batas");
        }
        if (value < PARAMETER_MIN || value > PARAMETER_MAX) {
            throw new IllegalArgumentException("Nilai parameter di luar batas aman");
        }
        JSONObject player = mutablePlayerJson(card);
        JSONArray parameters = player.optJSONArray("parameters");
        if (parameters == null || parameterIndex >= parameters.length()) {
            throw new JSONException("Parameter pemain tidak tersedia");
        }
        parameters.put(parameterIndex, value);
        JSONArray base = player.optJSONArray("_careerplan_base_parameters");
        if (base != null && parameterIndex < base.length()) base.put(parameterIndex, value);
        writePlayerJson(card, player);
    }

    public void setPlayerOverall(String card, int overall) throws JSONException {
        guardWrite();
        if (overall < 0 || overall > 150) {
            throw new IllegalArgumentException("Overall harus berada pada rentang 0–150");
        }
        JSONObject player = mutablePlayerJson(card);
        player.put("_overall", overall);
        writePlayerJson(card, player);
    }

    public void setPlayerLocked(String card, boolean locked) throws JSONException {
        guardWrite();
        JSONObject player = mutablePlayerJson(card);
        player.put("is_lock", locked ? "YES" : "NO");
        writePlayerJson(card, player);
    }

    public void setPlayerUniformNumber(String card, int uniformNumber) throws JSONException {
        guardWrite();
        if (uniformNumber < 0 || uniformNumber > 99) {
            throw new IllegalArgumentException("Nomor punggung harus 0–99");
        }
        JSONObject player = mutablePlayerJson(card);
        player.put("uniform_number", uniformNumber);
        writePlayerJson(card, player);
    }

    /** Returns a defensive copy of the native squad JSON, or null if absent. */
    public JSONObject getSquad() throws JSONException {
        JSONObject squadTable = tables.optJSONObject("squads");
        JSONArray rows = squadTable == null ? null : squadTable.optJSONArray("rows");
        if (rows == null || rows.length() == 0) return null;
        JSONArray row = rows.optJSONArray(0);
        if (row == null || row.length() <= SQUAD_JSON_COLUMN) return null;
        Object raw = row.opt(SQUAD_JSON_COLUMN);
        if (!(raw instanceof String)) return null;
        return new JSONObject((String) raw);
    }

    /** Replace the stored squad JSON while retaining its existing table row. */
    public void replaceSquad(JSONObject squad) throws JSONException {
        guardWrite();
        if (squad == null) throw new IllegalArgumentException("Squad kosong");
        JSONObject squadTable = tables.optJSONObject("squads");
        JSONArray rows = squadTable == null ? null : squadTable.optJSONArray("rows");
        if (rows == null || rows.length() == 0) {
            throw new JSONException("Baris squad tidak ditemukan");
        }
        JSONArray row = rows.optJSONArray(0);
        if (row == null || row.length() <= SQUAD_JSON_COLUMN) {
            throw new JSONException("Struktur baris squad tidak valid");
        }
        row.put(SQUAD_JSON_COLUMN, squad.toString());
        SaveIntegrity.mark(document, SaveIntegrity.SQUAD);
    }

    /** Dipanggil setelah layar lama mengubah data save; save ikut ditandai sudah diedit. */
    public void markDirty() {
        guardWrite();
        SaveIntegrity.mark(document, SaveIntegrity.OTHER);
    }

    private PlayerRecord readPlayerAt(int index) throws JSONException {
        JSONArray row = gameplayerRows.getJSONArray(index);
        if (row.length() <= GAMEPLAYER_JSON_COLUMN) {
            throw new JSONException("Baris gameplayers tidak lengkap: " + index);
        }
        String card = String.valueOf(row.get(0));
        long serial = row.optLong(1, 0L);
        Object raw = row.get(GAMEPLAYER_JSON_COLUMN);
        JSONObject player = raw instanceof JSONObject
                ? new JSONObject(raw.toString()) : new JSONObject(String.valueOf(raw));
        JSONObject gameplayerId = player.optJSONObject("gameplayer_id");
        long id = gameplayerId == null ? 0L : gameplayerId.optLong("id", 0L);
        String name = firstNonBlank(player, "name", "player_name", "name_en", "name_ja");
        if (name.isEmpty()) {
            // Nama asli pemain disimpan di data dunia (iml_world_*), bukan di JSON pemain.
            try { name = NativeCareerRepository.of(document).resolvedName(index); }
            catch (Exception ignored) { name = ""; }
        }
        JSONArray parameters = player.optJSONArray("parameters");
        return new PlayerRecord(index, card, id, serial, name,
                player.optInt("_overall", 0), parameters == null ? 0 : parameters.length(), player);
    }


    private static String firstNonBlank(JSONObject object, String... keys) {
        if (object == null) return "";
        for (String key : keys) {
            String value = object.optString(key, "");
            if (value != null && !value.trim().isEmpty() && !"null".equalsIgnoreCase(value.trim()))
                return value.trim();
        }
        return "";
    }

    private int findPlayerIndex(String card, GameplayerId id) throws JSONException {
        for (int i = 0; i < gameplayerRows.length(); i++) {
            JSONArray row = gameplayerRows.getJSONArray(i);
            if (card != null && card.equals(String.valueOf(row.opt(0)))) return i;
            if (id != null && row.length() > GAMEPLAYER_JSON_COLUMN) {
                JSONObject player = new JSONObject(String.valueOf(row.get(GAMEPLAYER_JSON_COLUMN)));
                JSONObject gameplayerId = player.optJSONObject("gameplayer_id");
                if (gameplayerId != null && gameplayerId.optLong("id", Long.MIN_VALUE) == id.id
                        && gameplayerId.optLong("serial", Long.MIN_VALUE) == id.serial) return i;
            }
        }
        return -1;
    }

    private JSONObject mutablePlayerJson(String card) throws JSONException {
        int index = findPlayerIndex(card, null);
        if (index < 0) throw new JSONException("Pemain tidak ditemukan: " + card);
        JSONArray row = gameplayerRows.getJSONArray(index);
        return new JSONObject(String.valueOf(row.get(GAMEPLAYER_JSON_COLUMN)));
    }

    private void writePlayerJson(String card, JSONObject player) throws JSONException {
        int index = findPlayerIndex(card, null);
        if (index < 0) throw new JSONException("Pemain tidak ditemukan: " + card);
        gameplayerRows.getJSONArray(index).put(GAMEPLAYER_JSON_COLUMN, player.toString());
        SaveIntegrity.mark(document, SaveIntegrity.PLAYER);
    }

    public static final class GameplayerId {
        public final long id;
        public final long serial;
        public GameplayerId(long id, long serial) { this.id = id; this.serial = serial; }
    }

    public static final class PlayerRecord {
        public final int rowIndex;
        public final String card;
        public final long id;
        public final long serial;
        public final String name;
        public final int overall;
        public final int parameterCount;
        private final JSONObject data;

        private PlayerRecord(int rowIndex, String card, long id, long serial, String name,
                             int overall, int parameterCount, JSONObject data) {
            this.rowIndex = rowIndex;
            this.card = card;
            this.id = id;
            this.serial = serial;
            this.name = name;
            this.overall = overall;
            this.parameterCount = parameterCount;
            this.data = data;
        }

        public JSONObject getDataCopy() throws JSONException {
            return new JSONObject(data.toString());
        }

        public int getParameter(int index) {
            JSONArray parameters = data.optJSONArray("parameters");
            return parameters == null ? 0 : parameters.optInt(index, 0);
        }
    }
}
