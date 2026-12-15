package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Native squad operations based on the 73ml save's observed squad_data layout.
 * order[i] maps player_list[i] to a match-plan slot: 0-10 starter,
 * 11-22 substitute, and 255 reserve.
 */
public final class NativeSquadRepository {
    public static final int RESERVE_SLOT = 255;
    public static final int STARTER_COUNT = 11;
    public static final int MAX_MATCH_SQUAD = 23;

    private final SaveFileCodec.SaveDocument document;
    private final JSONObject squadRecord;
    private final JSONObject squadData;
    private final JSONArray players;
    private final JSONObject gamePlan;
    private final JSONObject matchPlan;
    private final JSONArray order;

    public NativeSquadRepository(SaveFileCodec.SaveDocument document) throws JSONException {
        if (document == null) throw new IllegalArgumentException("SaveDocument kosong");
        this.document = document;
        JSONObject root = document.getData();
        JSONObject tables = root.optJSONObject("tables");
        JSONObject table = tables == null ? null : tables.optJSONObject("squads");
        JSONArray rows = table == null ? null : table.optJSONArray("rows");
        if (rows == null || rows.length() == 0) throw new JSONException("Tabel squads kosong");
        JSONArray row = rows.optJSONArray(0);
        if (row == null || row.length() <= 1) throw new JSONException("Baris squads tidak valid");
        Object raw = row.opt(1);
        this.squadRecord = raw instanceof JSONObject
                ? (JSONObject) raw : new JSONObject(String.valueOf(raw));
        this.squadData = squadRecord.optJSONObject("squad_data");
        if (squadData == null) throw new JSONException("squad_data tidak ditemukan");
        this.players = squadData.optJSONArray("player_list");
        if (players == null) throw new JSONException("player_list tidak ditemukan");
        this.gamePlan = squadData.optJSONObject("squad_gameplan");
        if (gamePlan == null) throw new JSONException("squad_gameplan tidak ditemukan");
        this.matchPlan = gamePlan.optJSONObject("match_plan_settings");
        if (matchPlan == null) throw new JSONException("match_plan_settings tidak ditemukan");
        this.order = matchPlan.optJSONArray("order");
        if (order == null) throw new JSONException("match_plan_settings.order tidak ditemukan");
    }

    public int getPlayerCount() { return players.length(); }

    public JSONObject getPlayerEntryCopy(int playerListIndex) throws JSONException {
        if (playerListIndex < 0 || playerListIndex >= players.length())
            throw new JSONException("Indeks pemain skuad tidak valid");
        JSONObject entry = players.optJSONObject(playerListIndex);
        if (entry == null) throw new JSONException("Data pemain skuad tidak valid");
        return new JSONObject(entry.toString());
    }

    public int getFormationCount() {
        JSONArray formations = gamePlan.optJSONArray("formation");
        return formations == null ? 0 : formations.length();
    }

    public int getFormationPointCount(int formationIndex, boolean defensive) throws JSONException {
        JSONArray formations = gamePlan.optJSONArray("formation");
        if (formations == null || formationIndex < 0 || formationIndex >= formations.length())
            throw new JSONException("Formasi tidak ditemukan");
        JSONObject selected = formations.getJSONObject(formationIndex);
        JSONArray points = selected.optJSONArray(defensive ? "formation_defensive" : "formation_offensive");
        return points == null ? 0 : points.length();
    }

    public String getFormationSummary(int formationIndex) throws JSONException {
        JSONArray formations = gamePlan.optJSONArray("formation");
        if (formations == null || formationIndex < 0 || formationIndex >= formations.length())
            throw new JSONException("Formasi tidak ditemukan");
        JSONObject selected = formations.getJSONObject(formationIndex);
        return "Titik ofensif: " + getFormationPointCount(formationIndex, false)
                + " • Titik defensif: " + getFormationPointCount(formationIndex, true)
                + " • " + selected.optString("team_style", "Gaya tim belum tersedia");
    }

    public String getSquadName() { return squadRecord.optString("name", ""); }

    public int getSlotForPlayer(int playerListIndex) {
        if (playerListIndex < 0 || playerListIndex >= players.length()
                || playerListIndex >= order.length()) return RESERVE_SLOT;
        return order.optInt(playerListIndex, RESERVE_SLOT);
    }

    public int findPlayerIndex(long gameplayerId, long serial) throws JSONException {
        for (int i = 0; i < players.length(); i++) {
            JSONObject entry = players.optJSONObject(i);
            JSONObject id = entry == null ? null : entry.optJSONObject("gameplayer_id");
            if (id != null && id.optLong("id", Long.MIN_VALUE) == gameplayerId
                    && id.optLong("serial", Long.MIN_VALUE) == serial) return i;
        }
        return -1;
    }

    /**
     * Assign a player to a match-plan slot. If occupied, the existing occupant
     * is moved to the player's former slot. This mirrors the editor's swap model.
     */
    public void assignPlayerToSlot(long gameplayerId, long serial, int targetSlot)
            throws JSONException {
        if (targetSlot < 0 || targetSlot >= MAX_MATCH_SQUAD)
            throw new IllegalArgumentException("Slot harus 0–22");
        int sourceIndex = findPlayerIndex(gameplayerId, serial);
        if (sourceIndex < 0) throw new JSONException("Pemain tidak ditemukan di player_list");
        ensureOrderLength();
        int sourceSlot = order.optInt(sourceIndex, RESERVE_SLOT);
        int occupantIndex = -1;
        for (int i = 0; i < players.length() && i < order.length(); i++) {
            if (i != sourceIndex && order.optInt(i, RESERVE_SLOT) == targetSlot) {
                occupantIndex = i;
                break;
            }
        }
        order.put(sourceIndex, targetSlot);
        if (occupantIndex >= 0) order.put(occupantIndex, sourceSlot);
        SaveIntegrity.mark(document, SaveIntegrity.SQUAD);
    }

    public void movePlayerToReserve(long gameplayerId, long serial) throws JSONException {
        int index = findPlayerIndex(gameplayerId, serial);
        if (index < 0) throw new JSONException("Pemain tidak ditemukan di player_list");
        ensureOrderLength();
        order.put(index, RESERVE_SLOT);
        SaveIntegrity.mark(document, SaveIntegrity.SQUAD);
    }

    public void setCaptain(long gameplayerId, long serial) throws JSONException {
        int index = findPlayerIndex(gameplayerId, serial);
        if (index < 0) throw new JSONException("Kapten tidak ditemukan di player_list");
        matchPlan.put("captain", index);
        SaveIntegrity.mark(document, SaveIntegrity.SQUAD);
    }

    public int getCaptainPlayerListIndex() { return matchPlan.optInt("captain", -1); }

    public JSONObject getFormationPoint(int formationIndex, boolean defensive, int pointIndex)
            throws JSONException {
        JSONArray formations = gamePlan.optJSONArray("formation");
        if (formations == null || formationIndex < 0 || formationIndex >= formations.length())
            throw new JSONException("Formasi tidak ditemukan");
        JSONObject selected = formations.getJSONObject(formationIndex);
        JSONArray points = selected.optJSONArray(defensive
                ? "formation_defensive" : "formation_offensive");
        if (points == null || pointIndex < 0 || pointIndex >= points.length())
            throw new JSONException("Titik formasi tidak ditemukan");
        return new JSONObject(points.getJSONObject(pointIndex).toString());
    }

    public void setFormationPosition(int formationIndex, boolean defensive, int pointIndex,
                                     int x, int y) throws JSONException {
        if (x < 0 || x > 100 || y < 0 || y > 100)
            throw new IllegalArgumentException("Koordinat formasi harus 0–100");
        JSONArray formations = gamePlan.optJSONArray("formation");
        if (formations == null || formationIndex < 0 || formationIndex >= formations.length())
            throw new JSONException("Formasi tidak ditemukan");
        JSONObject selected = formations.getJSONObject(formationIndex);
        String key = defensive ? "formation_defensive" : "formation_offensive";
        JSONArray points = selected.optJSONArray(key);
        if (points == null || pointIndex < 0 || pointIndex >= points.length())
            throw new JSONException("Titik formasi tidak ditemukan");
        JSONObject point = points.getJSONObject(pointIndex);
        point.put("position_x", x);
        point.put("position_y", y);
        JSONArray edited = selected.optJSONArray("is_position_edited");
        int editFlagIndex = defensive ? 1 : 0;
        if (edited != null && editFlagIndex < edited.length()) edited.put(editFlagIndex, "YES");
        SaveIntegrity.mark(document, SaveIntegrity.SQUAD);
    }

    public JSONObject getCoachReference() {
        try {
            JSONArray coach = squadData.optJSONArray("coach");
            if (coach == null || coach.length() == 0) return null;
            JSONObject item = coach.optJSONObject(0);
            return item == null ? null : new JSONObject(item.toString());
        } catch (JSONException exception) {
            return null;
        }
    }

    private void ensureOrderLength() {
        while (order.length() < players.length()) order.put(RESERVE_SLOT);
    }
}
