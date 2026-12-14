package com.x.keeyx2;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Native read/preview model for player contracts and renewal talks.
 * It intentionally does not accept or commit offers: the original game has
 * coupled renewal state, payroll caps and market/relationship side effects.
 */
public final class NativeContractRepository {
    private final JSONObject tables;
    private final JSONObject finance;
    private final JSONObject worldPlayers;
    private final JSONObject worldClubs;
    private final JSONObject renewalTalks;
    private final JSONObject relationships;

    public NativeContractRepository(SaveFileCodec.SaveDocument document)
            throws JSONException {
        if (document == null) throw new IllegalArgumentException("SaveDocument kosong");
        JSONObject root = document.getData();
        JSONObject meta = root.optJSONObject("meta");
        this.tables = root.optJSONObject("tables");
        if (meta == null || tables == null) throw new JSONException("Save tidak lengkap");
        JSONObject financeRoot = new JSONObject(meta.getString("iml_finance_v1"));
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        this.finance = financeRoot;
        this.worldPlayers = world.optJSONObject("players");
        this.worldClubs = world.optJSONObject("clubs");
        this.renewalTalks = financeRoot.optJSONObject("renewal_talks");
        this.relationships = financeRoot.optJSONObject("relationships");
        if (worldPlayers == null || worldClubs == null)
            throw new JSONException("Data pemain/klub tidak lengkap");
    }

    public JSONArray listSquadContracts() throws JSONException {
        JSONArray out = new JSONArray();
        JSONObject gameplayers = tables.optJSONObject("gameplayers");
        JSONArray rows = gameplayers == null ? null : gameplayers.optJSONArray("rows");
        if (rows == null) return out;
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = rows.optJSONArray(i);
            if (row == null || row.length() < 3) continue;
            String card = String.valueOf(row.opt(0));
            JSONObject playerData = parseObject(row.optString(2, ""));
            JSONObject contract = playerData.optJSONObject("_iml_contract");
            JSONObject worldPlayer = findWorldPlayerByCard(card);
            JSONObject item = new JSONObject();
            item.put("card_id", card);
            item.put("player_name", worldPlayer == null ? "" : worldPlayer.optString("name", ""));
            item.put("club_id", worldPlayer == null ? -1 : worldPlayer.optLong("club", -1));
            item.put("world_player_id", findWorldPlayerIdByCard(card));
            item.put("contract", contract == null ? JSONObject.NULL
                    : new JSONObject(contract.toString()));
            item.put("world_wage", worldPlayer == null ? JSONObject.NULL
                    : worldPlayer.opt("wage"));
            item.put("world_until", worldPlayer == null ? JSONObject.NULL
                    : worldPlayer.opt("until"));
            item.put("renewal_talk", renewalTalks == null
                    ? JSONObject.NULL : (renewalTalks.has(card) ? renewalTalks.opt(card) : JSONObject.NULL));
            out.put(item);
        }
        return out;
    }

    public JSONObject getContractByCard(String cardId) throws JSONException {
        if (cardId == null || cardId.trim().length() == 0)
            throw new IllegalArgumentException("ID kartu kosong");
        JSONObject gameplayers = tables.optJSONObject("gameplayers");
        JSONArray rows = gameplayers == null ? null : gameplayers.optJSONArray("rows");
        if (rows == null) return null;
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = rows.optJSONArray(i);
            if (row == null || row.length() < 3
                    || !cardId.equals(String.valueOf(row.opt(0)))) continue;
            JSONObject data = parseObject(row.optString(2, ""));
            JSONObject contract = data.optJSONObject("_iml_contract");
            JSONObject worldPlayer = findWorldPlayerByCard(cardId);
            JSONObject result = new JSONObject();
            result.put("card_id", cardId);
            result.put("contract", contract == null ? JSONObject.NULL
                    : new JSONObject(contract.toString()));
            result.put("world_player", worldPlayer == null ? JSONObject.NULL
                    : new JSONObject(worldPlayer.toString()));
            result.put("renewal_talk", renewalTalks == null
                    ? JSONObject.NULL : (renewalTalks.has(cardId) ? renewalTalks.opt(cardId) : JSONObject.NULL));
            return result;
        }
        return null;
    }

    /**
     * Produces a non-mutating renewal estimate. Wages use the same stored unit
     * as the save; no currency conversion is applied.
     */
    public JSONObject previewRenewal(String cardId, double proposedWeeklyWage,
                                     int proposedYears) throws JSONException {
        if (!Double.isFinite(proposedWeeklyWage) || proposedWeeklyWage < 0)
            throw new IllegalArgumentException("Gaji mingguan tidak valid");
        if (proposedYears < 1 || proposedYears > 5)
            throw new IllegalArgumentException("Durasi harus 1–5 tahun");

        JSONObject current = getContractByCard(cardId);
        if (current == null) throw new JSONException("Pemain tidak ditemukan");
        JSONObject contract = current.optJSONObject("contract");
        JSONObject player = current.optJSONObject("world_player");
        double oldWage = contract != null && contract.has("wage")
                ? contract.optDouble("wage", 0)
                : player == null ? 0 : player.optDouble("wage", 0);
        double delta = proposedWeeklyWage - oldWage;

        JSONObject club = player == null ? null
                : worldClubs.optJSONObject(String.valueOf(player.optLong("club", -1)));
        JSONObject out = new JSONObject();
        out.put("card_id", cardId);
        out.put("player_name", player == null ? "" : player.optString("name", ""));
        out.put("current_weekly_wage", oldWage);
        out.put("proposed_weekly_wage", proposedWeeklyWage);
        out.put("weekly_wage_delta", delta);
        out.put("annual_wage_delta_52_weeks", delta * 52.0);
        out.put("proposed_years", proposedYears);
        out.put("club_id", player == null ? -1 : player.optLong("club", -1));
        out.put("club_name", club == null ? "" : club.optString("name", ""));
        out.put("club_payroll_reference", club == null ? JSONObject.NULL
                : club.opt("payroll"));
        out.put("club_wage_cap_reference", club == null ? JSONObject.NULL
                : club.opt("wage_cap"));
        out.put("renewal_talk", (current.has("renewal_talk") ? current.opt("renewal_talk") : JSONObject.NULL));
        out.put("preview_only", true);
        out.put("committed", false);
        out.put("warning", "Estimasi saja. Belum mengubah kontrak, gaji, payroll, budget, atau riwayat negosiasi.");
        return out;
    }

    private JSONObject findWorldPlayerByCard(String card) {
        java.util.Iterator<String> keys = worldPlayers.keys();
        while (keys.hasNext()) {
            JSONObject p = worldPlayers.optJSONObject(keys.next());
            if (p != null && card.equals(String.valueOf(p.opt("card")))) return p;
        }
        return null;
    }

    private String findWorldPlayerIdByCard(String card) {
        java.util.Iterator<String> keys = worldPlayers.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject p = worldPlayers.optJSONObject(key);
            if (p != null && card.equals(String.valueOf(p.opt("card")))) return key;
        }
        return "";
    }

    private static JSONObject parseObject(String json) {
        try { return new JSONObject(json); }
        catch (Exception ignored) { return new JSONObject(); }
    }
}
