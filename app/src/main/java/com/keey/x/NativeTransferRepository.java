package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Native transfer-market search and atomic transfer transactions.
 * The save contains world.players, world.clubs, world.log and world.w2
 * (window/buys/sells); committed operations update player ownership, club
 * payroll/budget, window queues, matching gameplayer contract data, squad
 * membership and history together on a cloned save document.
 */
public final class NativeTransferRepository {
    private final SaveFileCodec.SaveDocument document;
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
        this.document = document;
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
            // Free-agent list must match the dedicated signing path exactly:
            // club ID 0 alone is not enough; status must explicitly be "free".
            if (p == null || p.optLong("club", -1) != 0
                    || !"free".equalsIgnoreCase(p.optString("status", ""))) continue;
            JSONObject item = playerSummary(id, p);
            found.add(item);
        }
        Collections.sort(found, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) {
                int o = Double.compare(b.optDouble("overall", 0), a.optDouble("overall", 0));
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
            if (p != null && p.optLong("club", -1) == clubId
                    && isAvailable(p, false)) out.put(playerSummary(id, p));
        }
        return out;
    }

    /** Semua pemain berkontrak yang bisa dibeli (kecuali klub sendiri), OVR tertinggi dulu. */
    public JSONArray listMarket(long excludeClubId, int limit) throws JSONException {
        List<JSONObject> found = new ArrayList<>();
        java.util.Iterator<String> keys = worldPlayers.keys();
        while (keys.hasNext()) {
            String id = keys.next();
            JSONObject p = worldPlayers.optJSONObject(id);
            if (p == null || !isAvailable(p, false) || p.optLong("club", -1) == excludeClubId) continue;
            found.add(playerSummary(id, p));
        }
        Collections.sort(found, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) {
                return Double.compare(b.optDouble("overall", 0), a.optDouble("overall", 0));
            }
        });
        JSONArray out = new JSONArray();
        int count = Math.min(Math.max(limit, 0), 3000);
        for (int i = 0; i < found.size() && i < count; i++) out.put(found.get(i));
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
            // The transfer-market search lists contracted/active players only.
            // Free agents are surfaced through listFreeAgents(), while retired
            // and otherwise unavailable players must not appear as targets.
            if (p == null || !isAvailable(p, false)) continue;
            String name = p.optString("name", "");
            String pos = p.optString("pos", "");
            if (name.toLowerCase(Locale.ROOT).contains(q)
                    || pos.toLowerCase(Locale.ROOT).contains(q)) {
                found.add(playerSummary(id, p));
            }
        }
        Collections.sort(found, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) {
                return Double.compare(b.optDouble("overall", 0), a.optDouble("overall", 0));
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
            if (entry != null) {
                String kind = entry.optString("kind", "");
                if ("transfer".equalsIgnoreCase(kind)
                        || "player_sale".equalsIgnoreCase(kind)
                        || "free_agent_signing".equalsIgnoreCase(kind)) {
                    out.put(new JSONObject(entry.toString()));
                }
            }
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
        out.put("read_only", false);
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
        if (buyingClubId <= 0)
            throw new JSONException("Klub tujuan tidak valid; ID 0 khusus untuk free agent");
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
        validateWindowEndDate(world, window);

        double clubBudget = targetClub.optDouble("budget", 0);
        double clubPayroll = targetClub.optDouble("payroll", 0);
        double wageCap = targetClub.optDouble("wage_cap", 0);
        double playerValue = player.optDouble("value", 0);
        double projectedPayroll = clubPayroll + weeklyWage;

        JSONObject proposal = new JSONObject();
        proposal.put("world_player_id", worldPlayerId);
        proposal.put("player_name", firstNonBlank(player, "name", "player_name", "name_en", "name_ja"));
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

    /**
     * Signs a player who is currently unattached. Free-agent recruitment has
     * no transfer fee; salary, contract, club payroll, ownership, window
     * counters, history and matching player-card contract are committed by
     * the same atomic path as a normal transfer.
     */
    public JSONObject signFreeAgent(String worldPlayerId, long buyingClubId,
                                    double weeklyWage, int contractYears)
            throws JSONException {
        if (worldPlayerId == null || worldPlayerId.trim().length() == 0)
            throw new IllegalArgumentException("ID pemain kosong");
        JSONObject player = worldPlayers.optJSONObject(worldPlayerId);
        if (player == null) throw new JSONException("Pemain dunia tidak ditemukan");
        if (player.optLong("club", -1) != 0
                || !"free".equalsIgnoreCase(player.optString("status", ""))) {
            throw new JSONException("Pemain bukan free agent yang tersedia");
        }
        JSONObject result = commitTransfer(worldPlayerId, buyingClubId,
                0.0, weeklyWage, contractYears, "free_agent_signing", null);
        result.put("transfer_fee", 0.0);
        return result;
    }

    /** Lists players owned by the current club for the sell-player flow. */
    public JSONObject sellPlayer(String worldPlayerId, long sellingClubId,
                                 long buyingClubId, double transferFee,
                                 double weeklyWage, int contractYears)
            throws JSONException {
        if (worldPlayerId == null || worldPlayerId.trim().isEmpty())
            throw new IllegalArgumentException("ID pemain kosong");
        if (!Double.isFinite(transferFee) || transferFee <= 0)
            throw new IllegalArgumentException("Biaya jual harus lebih dari 0");
        JSONObject player = worldPlayers.optJSONObject(worldPlayerId);
        if (player == null) throw new JSONException("Pemain dunia tidak ditemukan");
        if (player.optLong("club", -1) != sellingClubId || sellingClubId == 0)
            throw new JSONException("Pemain bukan milik klub aktif");
        JSONObject result = commitTransfer(worldPlayerId, buyingClubId,
                transferFee, weeklyWage, contractYears, "player_sale", sellingClubId);
        result.put("seller_club_id", sellingClubId);
        return result;
    }

    /** Commits a validated transfer as one atomic save-document mutation. */
    public JSONObject commitTransfer(String worldPlayerId, long buyingClubId,
                                     double transferFee, double weeklyWage,
                                     int contractYears) throws JSONException {
        return commitTransfer(worldPlayerId, buyingClubId, transferFee,
                weeklyWage, contractYears, "transfer", null);
    }

    private JSONObject commitTransfer(String worldPlayerId, long buyingClubId,
                                      double transferFee, double weeklyWage,
                                      int contractYears, String transactionKind,
                                      Long expectedSellerClubId)
            throws JSONException {
        JSONObject preview = previewOffer(worldPlayerId, buyingClubId,
                transferFee, weeklyWage, contractYears);
        if (!preview.optBoolean("club_budget_sufficient"))
            throw new JSONException("Anggaran klub tujuan tidak mencukupi");
        if (!preview.optBoolean("wage_cap_sufficient"))
            throw new JSONException("Batas payroll klub tujuan terlampaui");

        JSONObject nextData = new JSONObject(document.getData().toString());
        JSONObject nextMeta = nextData.optJSONObject("meta");
        if (nextMeta == null) throw new JSONException("Metadata save tidak ditemukan");
        JSONObject nextWorld = new JSONObject(nextMeta.getString("iml_world_v1"));
        // Revalidate the transfer-window expiry against the latest cloned save,
        // not only the repository snapshot used to build the preview.
        JSONObject currentWindow = nextWorld.optJSONObject("w2");
        if (currentWindow == null) currentWindow = new JSONObject();
        validateWindowEndDate(nextWorld, currentWindow);
        JSONObject players = nextWorld.optJSONObject("players");
        JSONObject clubs = nextWorld.optJSONObject("clubs");
        JSONObject player = players == null ? null : players.optJSONObject(worldPlayerId);
        if (player == null || clubs == null)
            throw new JSONException("Data transfer berubah; muat ulang save");

        long fromId = player.optLong("club", -1);
        // The repository's initial world snapshot may be stale. Require the
        // cloned save to still have the same source club and availability that
        // were previewed; otherwise a second/stale transaction could debit or
        // credit the wrong clubs.
        long previewFromId = preview.optLong("from_club_id", Long.MIN_VALUE);
        if (fromId != previewFromId) {
            throw new JSONException("Kepemilikan pemain berubah; muat ulang daftar transfer");
        }
        String currentStatus = player.optString("status", "active");
        if (!("active".equalsIgnoreCase(currentStatus)
                || (fromId == 0 && "free".equalsIgnoreCase(currentStatus)))) {
            throw new JSONException("Pemain tidak lagi tersedia untuk transfer");
        }
        if ("free_agent_signing".equals(transactionKind)
                && (fromId != 0 || !"free".equalsIgnoreCase(currentStatus))) {
            throw new JSONException("Pemain bukan free agent yang tersedia");
        }
        // Keep free-agent recruitment on its dedicated transaction path so
        // callers cannot disguise a free-agent signing as a paid transfer.
        if (fromId == 0 && !"free_agent_signing".equals(transactionKind)) {
            throw new JSONException("Free agent harus direkrut melalui jalur khusus");
        }
        // Re-check seller ownership against the cloned document immediately
        // before mutation, not only against the repository's initial snapshot.
        if (expectedSellerClubId != null
                && (fromId != expectedSellerClubId.longValue() || fromId == 0)) {
            throw new JSONException("Kepemilikan pemain berubah; muat ulang daftar klub");
        }
        JSONObject fromClub = fromId == 0 ? null : clubs.optJSONObject(String.valueOf(fromId));
        JSONObject toClub = clubs.optJSONObject(String.valueOf(buyingClubId));
        if (toClub == null || fromId == buyingClubId)
            throw new JSONException("Klub tujuan tidak valid atau pemain sudah berada di klub tersebut");
        if (fromId != 0 && fromClub == null) throw new JSONException("Klub asal tidak ditemukan");

        double oldWage = player.optDouble("wage", 0);
        int oldContractUntil = player.optInt("until", Integer.MIN_VALUE);
        double buyerBudget = toClub.optDouble("budget", 0);
        double buyerPayroll = toClub.optDouble("payroll", 0);
        double wageCap = toClub.optDouble("wage_cap", 0);
        if (buyerBudget < transferFee || (wageCap > 0 && buyerPayroll + weeklyWage > wageCap))
            throw new JSONException("Kondisi anggaran berubah; periksa ulang penawaran");

        toClub.put("budget", buyerBudget - transferFee);
        toClub.put("payroll", buyerPayroll + weeklyWage);
        if (fromClub != null) {
            fromClub.put("budget", fromClub.optDouble("budget", 0) + transferFee);
            fromClub.put("payroll", Math.max(0, fromClub.optDouble("payroll", 0) - oldWage));
        }

        int contractEnd = nextWorld.optInt("season", 0) + contractYears;
        player.put("club", buyingClubId);
        player.put("wage", weeklyWage);
        player.put("until", contractEnd);
        player.put("status", "active");
        String date = transferDate(nextWorld);
        player.put("moved", date);

        JSONObject nextWindow = nextWorld.optJSONObject("w2");
        if (nextWindow == null) { nextWindow = new JSONObject(); nextWorld.put("w2", nextWindow); }
        incrementWindowCount(nextWindow, "buys", worldPlayerId);
        if (fromId != 0) incrementWindowCount(nextWindow, "sells", worldPlayerId);

        JSONArray nextLog = nextWorld.optJSONArray("log");
        if (nextLog == null) { nextLog = new JSONArray(); nextWorld.put("log", nextLog); }
        JSONObject entry = new JSONObject();
        entry.put("season", nextWorld.optInt("season", 0));
        entry.put("kind", transactionKind);
        entry.put("id", worldPlayerId);
        entry.put("name", firstNonBlank(player, "name", "player_name", "name_en", "name_ja"));
        entry.put("club", buyingClubId);
        entry.put("from", fromId);
        entry.put("fee", transferFee);
        entry.put("date", date);
        nextLog.put(entry);

        // Update squad membership as part of the same cloned transaction.
        // The observed squad schema stores player_list[*].gameplayer_id.id and
        // match_plan_settings.order in parallel arrays. The world player's
        // card value is the gameplayer row ID, so remove that card from every
        // squad row and keep order/captain indexes aligned.
        JSONObject tables = nextData.optJSONObject("tables");
        Object card = player.opt("card");
        int squadEntriesRemoved = removeCardFromSquads(tables, card);

        // Update the matching card contract when the save contains that card row.
        JSONObject gameplayers = tables == null ? null : tables.optJSONObject("gameplayers");
        JSONArray rows = gameplayers == null ? null : gameplayers.optJSONArray("rows");
        boolean cardUpdated = false;
        if (card != null && card != JSONObject.NULL) {
            java.util.Iterator<String> playerIds = players.keys();
            while (playerIds.hasNext()) {
                String candidateId = playerIds.next();
                if (worldPlayerId.equals(candidateId)) continue;
                JSONObject candidate = players.optJSONObject(candidateId);
                if (candidate != null && String.valueOf(card).equals(String.valueOf(candidate.opt("card"))))
                    throw new JSONException("Kartu pemain terhubung ke lebih dari satu pemain dunia; transfer dibatalkan");
            }
            if (rows == null) throw new JSONException("Tabel kartu pemain tidak ditemukan");
            int cardRowIndex = -1;
            for (int i = 0; i < rows.length(); i++) {
                JSONArray row = rows.optJSONArray(i);
                if (row == null || row.length() < 3
                        || !String.valueOf(card).equals(String.valueOf(row.opt(0)))) continue;
                if (cardRowIndex >= 0)
                    throw new JSONException("ID kartu pemain muncul lebih dari satu kali di tabel gameplayers");
                cardRowIndex = i;
            }
            if (cardRowIndex < 0)
                throw new JSONException("Baris kartu pemain tidak ditemukan; transfer dibatalkan");
            JSONArray cardRow = rows.getJSONArray(cardRowIndex);
            JSONObject cardData;
            try {
                Object rawCardData = cardRow.get(2);
                cardData = rawCardData instanceof JSONObject
                        ? new JSONObject(rawCardData.toString())
                        : new JSONObject(String.valueOf(rawCardData));
            } catch (Exception malformed) {
                throw new JSONException("Data kartu pemain rusak; transfer dibatalkan");
            }
            JSONObject contract = cardData.optJSONObject("_iml_contract");
            if (contract != null && contract.has("wage")) {
                double cardWage = contract.optDouble("wage", Double.NaN);
                if (!Double.isFinite(cardWage) || Math.abs(cardWage - oldWage) > 0.000001d)
                    throw new JSONException("Data gaji kartu dan pemain dunia tidak sinkron; transfer dibatalkan");
            }
            if (contract != null && contract.has("until")
                    && contract.optInt("until", Integer.MIN_VALUE) != oldContractUntil)
                throw new JSONException("Masa kontrak kartu dan pemain dunia tidak sinkron; transfer dibatalkan");
            if (contract == null) contract = new JSONObject();
            contract.put("wage", weeklyWage);
            contract.put("until", contractEnd);
            cardData.put("_iml_contract", contract);
            cardRow.put(2, cardData.toString());
            cardUpdated = true;
        }

        // Commit only after all cloned structures have been updated successfully.
        nextMeta.put("iml_world_v1", nextWorld.toString());
        document.getData().put("meta", nextMeta);
        if (tables != null) document.getData().put("tables", tables);
        SaveIntegrity.mark(document, SaveIntegrity.TRANSFER);

        JSONObject result = new JSONObject(entry.toString());
        result.put("kind", transactionKind);
        result.put("committed", true);
        result.put("card_contract_updated", cardUpdated);
        result.put("squad_entries_removed", squadEntriesRemoved);
        result.put("buyer_budget_after", toClub.optDouble("budget", 0));
        result.put("buyer_payroll_after", toClub.optDouble("payroll", 0));
        return result;
    }

    /**
     * Removes a transferred gameplayer card from squad player_list arrays.
     * Unknown/malformed squad rows are left untouched rather than rewritten.
     */
    private static int removeCardFromSquads(JSONObject tables, Object cardId) throws JSONException {
        if (tables == null || cardId == null || cardId == JSONObject.NULL) return 0;
        JSONObject squadTable = tables.optJSONObject("squads");
        JSONArray rows = squadTable == null ? null : squadTable.optJSONArray("rows");
        if (rows == null) return 0;
        int removed = 0;
        String targetId = String.valueOf(cardId);
        for (int r = 0; r < rows.length(); r++) {
            JSONArray row = rows.optJSONArray(r);
            if (row == null || row.length() < 2) continue;
            Object raw = row.opt(1);
            JSONObject squad;
            try {
                squad = raw instanceof JSONObject ? (JSONObject) raw : new JSONObject(String.valueOf(raw));
            } catch (Exception malformed) { continue; }
            JSONObject data = squad.optJSONObject("squad_data");
            JSONArray playerList = data == null ? null : data.optJSONArray("player_list");
            JSONObject gamePlan = data == null ? null : data.optJSONObject("squad_gameplan");
            JSONObject match = gamePlan == null ? null : gamePlan.optJSONObject("match_plan_settings");
            JSONArray order = match == null ? null : match.optJSONArray("order");
            if (playerList == null) continue;
            int removedFromRow = 0;
            for (int i = playerList.length() - 1; i >= 0; i--) {
                JSONObject entry = playerList.optJSONObject(i);
                JSONObject gameplayerId = entry == null ? null : entry.optJSONObject("gameplayer_id");
                if (gameplayerId == null || !targetId.equals(String.valueOf(gameplayerId.opt("id")))) continue;
                playerList.remove(i);
                if (order != null && i < order.length()) order.remove(i);
                if (match != null) {
                    int captain = match.optInt("captain", -1);
                    if (captain == i) match.put("captain", -1);
                    else if (captain > i) match.put("captain", captain - 1);
                }
                removed++;
                removedFromRow++;
            }
            if (removedFromRow > 0) row.put(1, squad.toString());
        }
        return removed;
    }

    /**
     * Rejects transactions after the observed w2.to date when both calendar
     * and end date use the save's ISO yyyy-MM-dd representation. The schema
     * does not expose a reliable opening date, so this deliberately checks
     * expiry only and does not invent a start-date rule.
     */
    private static void validateWindowEndDate(JSONObject world, JSONObject window)
            throws JSONException {
        String endDate = window.optString("to", "").trim();
        JSONObject calendar = world.optJSONObject("cal");
        String currentDate = calendar == null ? "" : calendar.optString("date", "").trim();
        if (endDate.length() == 0 || currentDate.length() == 0) return;
        if (!isIsoDate(endDate) || !isIsoDate(currentDate)) return;
        if (currentDate.compareTo(endDate) > 0) {
            throw new JSONException("Jendela transfer sudah berakhir pada " + endDate);
        }
    }

    private static boolean isIsoDate(String value) {
        if (value == null || !value.matches("\\d{4}-\\d{2}-\\d{2}")) return false;
        try {
            java.time.LocalDate.parse(value);
            return true;
        } catch (java.time.DateTimeException invalidDate) {
            return false;
        }
    }

    private static void incrementWindowCount(JSONObject window, String key, String playerId)
            throws JSONException {
        JSONObject counts = window.optJSONObject(key);
        if (counts == null) { counts = new JSONObject(); window.put(key, counts); }
        counts.put(playerId, counts.optInt(playerId, 0) + 1);
    }

    private static String transferDate(JSONObject world) {
        JSONObject calendar = world.optJSONObject("cal");
        return calendar == null ? "" : calendar.optString("date", "");
    }

    private static JSONObject parseObject(String json) {
        try { return new JSONObject(json); }
        catch (Exception ignored) { return new JSONObject(); }
    }

    public JSONObject getWorldPlayer(String worldPlayerId) throws JSONException {
        JSONObject p = worldPlayers.optJSONObject(worldPlayerId);
        return p == null ? null : playerSummary(worldPlayerId, p);
    }

    private JSONObject playerSummary(String id, JSONObject p) throws JSONException {
        JSONObject item = new JSONObject();
        item.put("world_player_id", id);
        String name = firstNonBlank(p, "name", "player_name", "name_en", "name_ja");
        if (name.isEmpty()) {
            Object card = p.opt("card");
            name = card == null || card == JSONObject.NULL ? "Pemain " + id : "Pemain • Card " + card;
        }
        item.put("name", name);
        item.put("position", p.optString("pos", ""));
        item.put("overall", p.optInt("ovr", 0));
        item.put("value", p.optDouble("value", 0));
        item.put("wage", p.optDouble("wage", 0));
        item.put("club_id", p.optLong("club", -1));
        item.put("contract_until", p.opt("until"));
        item.put("status", p.optString("status", "active"));
        item.put("card", p.opt("card"));
        item.put("born", p.optString("born", ""));
        item.put("ca", p.optInt("ca", 0));
        item.put("pa", p.optInt("pa", 0));
        JSONObject relation = relationships == null ? null
                : relationships.optJSONObject(id);
        item.put("finance_relationship", relation == null ? JSONObject.NULL
                : new JSONObject(relation.toString()));
        return item;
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

    private static boolean isAvailable(JSONObject player, boolean allowFree) {
        String status = player.optString("status", "active");
        return "active".equalsIgnoreCase(status)
                || (allowFree && "free".equalsIgnoreCase(status));
    }

    private static int objectSize(JSONObject object) {
        return object == null ? 0 : object.length();
    }
}
