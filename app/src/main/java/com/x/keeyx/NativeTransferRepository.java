package com.x.keeyx2;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Native transfer-market read/search and proposal validation.
 *
 * Phase 7 deliberately remains non-mutating. The observed save contains
 * world.players, world.clubs, world.log and world.w2 (window/buys/sells),
 * but a safe complete transfer transaction must also update the gameplayer
 * row, finance relationship, player ownership, club payroll/budget, window
 * queues and history as one atomic operation.
 */
public final class NativeTransferRepository {
    private final JSONObject world;
    private final JSONObject worldPlayers;
    private final JSONObject worldClubs;
    private final JSONObject finance;
    private final JSONObject relationships;
    private final JSONObject window;
    private final JSONArray transferLog;

    public NativeTransferRepository(SaveFileCodec.SaveDocument document)
            throws JSONException {
        if (document == null) throw new IllegalArgumentException("SaveDocument kosong");
        JSONObject meta = document.getData().optJSONObject("meta");
        if (meta == null) throw new JSONException("Metadata save tidak ditemukan");
        this.world = new JSONObject(meta.getString("iml_world_v1"));
        this.finance = new JSONObject(meta.getString("iml_finance_v1"));
        this.worldPlayers = world.optJSONObject("players");
        this.worldClubs = world.optJSONObject("clubs");
        this.relationships = finance.optJSONObject("relationships") == null
                ? new JSONObject() : finance.optJSONObject("relationships").optJSONObject("players");
        JSONObject w = world.optJSONObject("w2");
        this.window = w == null ? new JSONObject() : w;
        this.transferLog = world.optJSONArray("log") == null
                ? new JSONArray() : world.optJSONArray("log");
        if (worldPlayers == null || worldClubs == null)
            throw new JSONException("Data transfer market tidak lengkap");
    }

    /** List available free agents (club ID 0), newest/strongest first. */
    public JSONArray listFreeAgents(int limit) throws JSONException {
        List<JSONObject> found = new ArrayList<>();
        java.util.Iterator<String> keys = worldPlayers.keys();
        while (keys.hasNext()) {
            String id = keys.next();
            JSONObject p = worldPlayers.optJSONObject(id);
            if (p == null || p.optLong("club", -1) != 0
                    || !isAvailable(p, true)) continue;
            JSONObject item = playerSummary(id, p);
            found.add(item);
        }
        Collections.sort(found, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) {
                int o = Double.compare(b.optDouble("ovr", 0), a.optDouble("ovr", 0));
                if (o != 0) return o;
                return Double.compare(b.optDouble("value", 0), a.optDouble("value", 0));
            }
        });
        JSONArray out = new JSONArray();
        int count = Math.min(Math.max(limit, 0), 500);
        for (int i = 0; i < found.size() && i < count; i++) out.put(found.get(i));
        return out;
    }

    /** List active players belonging to a club. */
    public JSONArray listClubPlayers(long clubId) throws JSONException {
        if (!worldClubs.has(String.valueOf(clubId)))
            throw new JSONException("Klub tidak ditemukan");
        JSONArray out = new JSONArray();
        java.util.Iterator<String> keys = worldPlayers.keys();
        while (keys.hasNext()) {
            String id = keys.next();
            JSONObject p = worldPlayers.optJSONObject(id);
            if (p != null && p.optLong("club", -1) == clubId) out.put(playerSummary(id, p));
        }
        return out;
    }

    /** Case-insensitive search over player name and position. */
    public JSONArray searchPlayers(String query, int limit) throws JSONException {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        JSONArray out = new JSONArray();
        if (q.length() == 0) return out;
        List<JSONObject> found = new ArrayList<>();
        java.util.Iterator<String> keys = worldPlayers.keys();
        while (keys.hasNext()) {
            String id = keys.next();
            JSONObject p = worldPlayers.optJSONObject(id);
            if (p == null) continue;
            String name = p.optString("name", "");
            String pos = p.optString("pos", "");
            if (name.toLowerCase(Locale.ROOT).contains(q)
                    || pos.toLowerCase(Locale.ROOT).contains(q)) {
                found.add(playerSummary(id, p));
            }
        }
        Collections.sort(found, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) {
                return Double.compare(b.optDouble("ovr", 0), a.optDouble("ovr", 0));
            }
        });
        int count = Math.min(Math.max(limit, 0), 500);
        for (int i = 0; i < found.size() && i < count; i++) out.put(found.get(i));
        return out;
    }

    /** Returns recent actual transfer entries from the save's world.log. */
    public JSONArray getTransferHistory(int limit) throws JSONException {
        JSONArray out = new JSONArray();
        int max = Math.min(Math.max(limit, 0), 500);
        for (int i = transferLog.length() - 1; i >= 0 && out.length() < max; i--) {
            JSONObject entry = transferLog.optJSONObject(i);
            if (entry != null && "transfer".equalsIgnoreCase(entry.optString("kind", "")))
                out.put(new JSONObject(entry.toString()));
        }
        return out;
    }

    public JSONObject getWindowStatus() throws JSONException {
        JSONObject out = new JSONObject();
        out.put("to", window.optString("to", ""));
        out.put("window_id", window.optString("win", ""));
        out.put("buys_count", objectSize(window.optJSONObject("buys")));
        out.put("sells_count", objectSize(window.optJSONObject("sells")));
        out.put("world_season", world.optInt("season", 0));
        out.put("read_only", true);
        return out;
    }

    /**
     * Builds a proposal and validates known budget/payroll references.
     * Amounts are compared in the exact units stored by this save.
     */
    public JSONObject previewOffer(String worldPlayerId, long buyingClubId,
                                   double transferFee, double weeklyWage,
                                   int contractYears) throws JSONException {
        if (worldPlayerId == null || worldPlayerId.trim().length() == 0)
            throw new IllegalArgumentException("ID pemain kosong");
        if (!Double.isFinite(transferFee) || transferFee < 0)
            throw new IllegalArgumentException("Biaya transfer tidak valid");
        if (!Double.isFinite(weeklyWage) || weeklyWage < 0)
            throw new IllegalArgumentException("Gaji tidak valid");
        if (contractYears < 1 || contractYears > 5)
            throw new IllegalArgumentException("Durasi kontrak harus 1–5 tahun");

        JSONObject player = worldPlayers.optJSONObject(worldPlayerId);
        if (player == null) throw new JSONException("Pemain dunia tidak ditemukan");
        long currentClubId = player.optLong("club", -1);
        JSONObject sourceClub = worldClubs.optJSONObject(String.valueOf(currentClubId));
        JSONObject targetClub = worldClubs.optJSONObject(String.valueOf(buyingClubId));
        if (targetClub == null) throw new JSONException("Klub tujuan tidak ditemukan");
        if (currentClubId == buyingClubId)
            throw new JSONException("Pemain sudah berada di klub tujuan");
        if (currentClubId != 0 && sourceClub == null)
            throw new JSONException("Klub asal tidak ditemukan");
        if (!isAvailable(player, currentClubId == 0))
            throw new JSONException("Pemain tidak tersedia untuk transfer");

        double clubBudget = targetClub.optDouble("budget", 0);
        double clubPayroll = targetClub.optDouble("payroll", 0);
        double wageCap = targetClub.optDouble("wage_cap", 0);
        double playerValue = player.optDouble("value", 0);
        double projectedPayroll = clubPayroll + weeklyWage;

        JSONObject proposal = new JSONObject();
        proposal.put("world_player_id", worldPlayerId);
        proposal.put("player_name", player.optString("name", ""));
        proposal.put("position", player.optString("pos", ""));
        proposal.put("overall", player.optInt("ovr", 0));
        proposal.put("market_value_reference", playerValue);
        proposal.put("current_weekly_wage", player.optDouble("wage", 0));
        proposal.put("contract_until", player.opt("until"));
        proposal.put("from_club_id", currentClubId);
        proposal.put("from_club", sourceClub == null ? "Free Agent" : sourceClub.optString("name", ""));
        proposal.put("to_club_id", buyingClubId);
        proposal.put("to_club", targetClub.optString("name", ""));
        proposal.put("fee", transferFee);
        proposal.put("weekly_wage", weeklyWage);
        proposal.put("contract_years", contractYears);
        proposal.put("target_club_budget_before", clubBudget);
        proposal.put("target_club_budget_after_preview", clubBudget - transferFee);
        proposal.put("club_budget_sufficient", clubBudget >= transferFee);
        proposal.put("target_club_payroll_before", clubPayroll);
        proposal.put("target_club_payroll_after_preview", projectedPayroll);
        proposal.put("target_club_wage_cap", wageCap);
        proposal.put("wage_cap_sufficient", wageCap <= 0 || projectedPayroll <= wageCap);
        proposal.put("finance_budget_reference", finance.optDouble("budget", 0));
        proposal.put("window_end_date_reference", window.optString("to", ""));
        proposal.put("window_id_reference", window.optString("win", ""));
        proposal.put("is_free_agent", currentClubId == 0);
        proposal.put("is_preview_only", true);
        proposal.put("committed", false);
        proposal.put("warning", "Proposal saja; belum mengubah save, kepemilikan pemain, kontrak, payroll, budget, antrean jendela transfer, atau riwayat.");
        return proposal;
    }

    public JSONObject getWorldPlayer(String worldPlayerId) throws JSONException {
        JSONObject p = worldPlayers.optJSONObject(worldPlayerId);
        return p == null ? null : playerSummary(worldPlayerId, p);
    }

    private JSONObject playerSummary(String id, JSONObject p) throws JSONException {
        JSONObject item = new JSONObject();
        item.put("world_player_id", id);
        item.put("name", p.optString("name", ""));
        item.put("position", p.optString("pos", ""));
        item.put("overall", p.optInt("ovr", 0));
        item.put("value", p.optDouble("value", 0));
        item.put("wage", p.optDouble("wage", 0));
        item.put("club_id", p.optLong("club", -1));
        item.put("contract_until", p.opt("until"));
        item.put("status", p.optString("status", "active"));
        item.put("card", p.opt("card"));
        JSONObject relation = relationships == null ? null
                : relationships.optJSONObject(id);
        item.put("finance_relationship", relation == null ? JSONObject.NULL
                : new JSONObject(relation.toString()));
        return item;
    }

    private static boolean isAvailable(JSONObject player, boolean allowFree) {
        String status = player.optString("status", "active");
        return "active".equalsIgnoreCase(status)
                || (allowFree && "free".equalsIgnoreCase(status));
    }

    private static int objectSize(JSONObject object) {
        return object == null ? 0 : object.length();
    }
}
