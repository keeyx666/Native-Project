package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Native contract lookup, renewal preview and atomic renewal commit. */
public final class NativeContractRepository {
    private final SaveFileCodec.SaveDocument document;
    private final JSONObject tables;
    private final JSONObject finance;
    private final JSONObject worldPlayers;
    private final JSONObject worldClubs;
    private final JSONObject renewalTalks;
    private final JSONObject relationships;

    public NativeContractRepository(SaveFileCodec.SaveDocument document)
            throws JSONException {
        if (document == null) throw new IllegalArgumentException("SaveDocument kosong");
        this.document = document;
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
        JSONArray matchingRows = new JSONArray();
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = rows.optJSONArray(i);
            if (row == null || row.length() < 3
                    || !cardId.equals(String.valueOf(row.opt(0)))) continue;
            matchingRows.put(row);
        }
        if (matchingRows.length() == 0) return null;
        if (matchingRows.length() != 1)
            throw new JSONException("ID kartu pemain muncul lebih dari satu kali di tabel gameplayers");
        JSONArray row = matchingRows.getJSONArray(0);
        JSONObject data;
        try {
            Object raw = row.get(2);
            data = raw instanceof JSONObject ? new JSONObject(raw.toString())
                    : new JSONObject(String.valueOf(raw));
        } catch (Exception malformed) {
            throw new JSONException("Data kartu pemain rusak; kontrak tidak dapat dibaca");
        }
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

    /**
     * Commits a renewal atomically: cloned save structures are validated and
     * updated before they replace the live document. Wage units are preserved
     * exactly as stored by the source save.
     */
    public JSONObject commitRenewal(String cardId, double proposedWeeklyWage,
                                    int proposedYears) throws JSONException {
        JSONObject preview = previewRenewal(cardId, proposedWeeklyWage, proposedYears);
        String worldPlayerId = findWorldPlayerIdByCard(cardId);
        if (worldPlayerId.length() == 0)
            throw new JSONException("Pemain dunia untuk kartu ini tidak ditemukan");

        JSONObject nextData = new JSONObject(document.getData().toString());
        JSONObject meta = nextData.optJSONObject("meta");
        JSONObject tablesCopy = nextData.optJSONObject("tables");
        if (meta == null || tablesCopy == null)
            throw new JSONException("Struktur save tidak lengkap");
        JSONObject nextWorld = new JSONObject(meta.getString("iml_world_v1"));
        JSONObject nextFinance = new JSONObject(meta.getString("iml_finance_v1"));
        JSONObject players = nextWorld.optJSONObject("players");
        JSONObject clubs = nextWorld.optJSONObject("clubs");
        JSONObject player = players == null ? null : players.optJSONObject(worldPlayerId);
        if (player == null || clubs == null)
            throw new JSONException("Data pemain/klub berubah; muat ulang save");

        // Revalidate identity and ownership against the live save snapshot. The
        // preview may have been created before a transfer or another editor write.
        if (!cardId.equals(String.valueOf(player.opt("card"))))
            throw new JSONException("Kepemilikan kartu berubah; muat ulang kontrak");
        java.util.Iterator<String> liveIds = players.keys();
        while (liveIds.hasNext()) {
            String candidateId = liveIds.next();
            if (!worldPlayerId.equals(candidateId)) {
                JSONObject candidate = players.optJSONObject(candidateId);
                if (candidate != null && cardId.equals(String.valueOf(candidate.opt("card"))))
                    throw new JSONException("Kartu pemain terhubung ke lebih dari satu pemain dunia");
            }
        }
        long clubId = player.optLong("club", -1);
        if (clubId != preview.optLong("club_id", -1))
            throw new JSONException("Klub pemain berubah; muat ulang kontrak");
        JSONObject club = clubs.optJSONObject(String.valueOf(clubId));
        if (club == null) throw new JSONException("Klub pemain tidak ditemukan");
        double oldWage = player.optDouble("wage", 0);
        double payroll = club.optDouble("payroll", 0);
        double wageCap = club.optDouble("wage_cap", 0);
        double nextPayroll = payroll - oldWage + proposedWeeklyWage;
        if (nextPayroll < 0) nextPayroll = proposedWeeklyWage;
        if (wageCap > 0 && nextPayroll > wageCap)
            throw new JSONException("Batas payroll klub terlampaui");

        JSONObject gameplayers = tablesCopy.optJSONObject("gameplayers");
        JSONArray rows = gameplayers == null ? null : gameplayers.optJSONArray("rows");
        if (rows == null) throw new JSONException("Data kartu pemain tidak ditemukan");
        int cardRowIndex = -1;
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = rows.optJSONArray(i);
            if (row == null || row.length() < 3
                    || !cardId.equals(String.valueOf(row.opt(0)))) continue;
            if (cardRowIndex >= 0)
                throw new JSONException("ID kartu pemain muncul lebih dari satu kali di tabel gameplayers");
            cardRowIndex = i;
        }
        if (cardRowIndex < 0) throw new JSONException("Baris kartu pemain tidak ditemukan");
        JSONArray cardRow = rows.getJSONArray(cardRowIndex);
        JSONObject cardData;
        try {
            Object rawCardData = cardRow.get(2);
            cardData = rawCardData instanceof JSONObject
                    ? new JSONObject(rawCardData.toString())
                    : new JSONObject(String.valueOf(rawCardData));
        } catch (Exception malformed) {
            throw new JSONException("Data kartu pemain rusak; perpanjangan dibatalkan");
        }
        JSONObject contract = cardData.optJSONObject("_iml_contract");
        if (contract != null && contract.has("wage")) {
            double cardWage = contract.optDouble("wage", Double.NaN);
            double worldWage = player.optDouble("wage", Double.NaN);
            if (!Double.isFinite(cardWage) || !Double.isFinite(worldWage)
                    || Math.abs(cardWage - worldWage) > 0.000001d)
                throw new JSONException("Data gaji kartu dan pemain dunia tidak sinkron");
        }
        if (contract == null) contract = new JSONObject();
        int contractEnd = nextWorld.optInt("season", 0) + proposedYears;
        contract.put("wage", proposedWeeklyWage);
        contract.put("until", contractEnd);
        cardData.put("_iml_contract", contract);
        cardRow.put(2, cardData.toString());

        int contractEnd = nextWorld.optInt("season", 0) + proposedYears;
        player.put("wage", proposedWeeklyWage);
        player.put("until", contractEnd);
        club.put("payroll", nextPayroll);

        JSONObject talks = nextFinance.optJSONObject("renewal_talks");
        if (talks == null) { talks = new JSONObject(); nextFinance.put("renewal_talks", talks); }
        JSONArray history = talks.optJSONArray(cardId);
        if (history == null) { history = new JSONArray(); talks.put(cardId, history); }
        JSONObject record = new JSONObject();
        record.put("kind", "renewal");
        record.put("card_id", cardId);
        record.put("world_player_id", worldPlayerId);
        record.put("club_id", clubId);
        record.put("old_weekly_wage", oldWage);
        record.put("new_weekly_wage", proposedWeeklyWage);
        record.put("contract_until", contractEnd);
        record.put("season", nextWorld.optInt("season", 0));
        record.put("committed", true);
        history.put(record);

        meta.put("iml_world_v1", nextWorld.toString());
        meta.put("iml_finance_v1", nextFinance.toString());
        nextData.put("meta", meta);
        nextData.put("tables", tablesCopy);
        document.getData().put("meta", meta);
        document.getData().put("tables", tablesCopy);
        SaveIntegrity.mark(document, SaveIntegrity.CONTRACT);

        JSONObject result = new JSONObject(record.toString());
        result.put("payroll_before", payroll);
        result.put("payroll_after", nextPayroll);
        result.put("preview_wage_delta", preview.optDouble("weekly_wage_delta", 0));
        return result;
    }

    private JSONObject findWorldPlayerByCard(String card) throws JSONException {
        JSONObject found = null;
        java.util.Iterator<String> keys = worldPlayers.keys();
        while (keys.hasNext()) {
            JSONObject p = worldPlayers.optJSONObject(keys.next());
            if (p == null || !card.equals(String.valueOf(p.opt("card")))) continue;
            if (found != null)
                throw new JSONException("Kartu terhubung ke lebih dari satu pemain dunia");
            found = p;
        }
        return found;
    }

    private String findWorldPlayerIdByCard(String card) throws JSONException {
        String found = "";
        java.util.Iterator<String> keys = worldPlayers.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject p = worldPlayers.optJSONObject(key);
            if (p == null || !card.equals(String.valueOf(p.opt("card")))) continue;
            if (!found.isEmpty())
                throw new JSONException("Kartu terhubung ke lebih dari satu ID pemain dunia");
            found = key;
        }
        return found;
    }

    private static JSONObject parseObject(String json) {
        try { return new JSONObject(json); }
        catch (Exception ignored) { return new JSONObject(); }
    }
}
