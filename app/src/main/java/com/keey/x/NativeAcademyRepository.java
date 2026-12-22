package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;

/**
 * Transaksi rekrutmen Akademi.
 *
 * Kandidat waiting disimpan sebagai {doc, gap} di iml_youth_v1.seasons[*].waiting.
 * Seluruh perubahan dihitung pada salinan data terlebih dahulu; dokumen aktif hanya
 * disentuh setelah gameplayers, squad, World, finance, health, dan youth tervalidasi.
 */
public final class NativeAcademyRepository {
    private static final String YOUTH_META = "iml_youth_v1";
    private static final String WORLD_META = "iml_world_v1";
    private static final String FINANCE_META = "iml_finance_v1";
    private static final String HEALTH_META = "iml_health_v1";
    private final SaveFileCodec.SaveDocument document;

    public NativeAcademyRepository(SaveFileCodec.SaveDocument document) {
        if (document == null) throw new IllegalArgumentException("SaveDocument kosong");
        this.document = document;
    }

    /** Daftar kandidat yang benar-benar masih menunggu; tidak mengubah save. */
    public JSONArray listWaitingCandidates() throws JSONException {
        JSONObject meta = document.getData().optJSONObject("meta");
        JSONObject youth = parseMeta(meta, YOUTH_META, false);
        JSONObject seasons = youth == null ? null : youth.optJSONObject("seasons");
        JSONArray out = new JSONArray();
        if (seasons == null) return out;
        Iterator<String> seasonKeys = seasons.keys();
        while (seasonKeys.hasNext()) {
            String seasonKey = seasonKeys.next();
            JSONObject season = seasons.optJSONObject(seasonKey);
            JSONObject waiting = season == null ? null : season.optJSONObject("waiting");
            if (waiting == null) continue;
            Iterator<String> candidateKeys = waiting.keys();
            while (candidateKeys.hasNext()) {
                String candidateId = candidateKeys.next();
                JSONObject wrapper = waiting.optJSONObject(candidateId);
                JSONObject player = wrapper == null ? null : wrapper.optJSONObject("doc");
                if (player == null) continue;
                JSONArray params = player.optJSONArray("parameters");
                JSONObject ca = player.optJSONObject("_iml_ca");
                JSONObject item = new JSONObject();
                item.put("season_key", seasonKey);
                item.put("candidate_id", candidateId);
                item.put("card", player.optJSONObject("gameplayer_id") == null
                        ? candidateId : player.getJSONObject("gameplayer_id").opt("id"));
                item.put("name", player.optString("name", ""));
                item.put("position", position(params));
                item.put("overall", player.optInt("_overall", 0));
                item.put("ca", ca == null ? 0 : ca.optInt("ca", 0));
                item.put("pa", ca == null ? 0 : ca.optInt("pa", 0));
                item.put("gap", wrapper.optDouble("gap", 0));
                JSONObject playerContract = player.optJSONObject("_iml_contract");
                boolean recruitable = !player.optString("name", "").trim().isEmpty()
                        && params != null && params.length() >= 49
                        && !"?".equals(position(params))
                        && ca != null && ca.optInt("ca", 0) > 0 && ca.optInt("pa", 0) > 0
                        && playerContract != null && playerContract.optDouble("wage", -1) >= 0;
                item.put("recruitable", recruitable);
                if (!recruitable) item.put("blocked_reason", "Data identitas atau atribut kandidat belum lengkap");
                out.put(item);
            }
        }
        return out;
    }

    /**
     * Rekrut satu kandidat ke klub karier aktif. candidateId adalah key map waiting,
     * bukan asumsi bahwa ID PESDB, person ID, dan world ID selalu sama.
     */
    public JSONObject recruit(String seasonKey, String candidateId, long clubId)
            throws JSONException {
        if (seasonKey == null || seasonKey.trim().isEmpty()
                || candidateId == null || candidateId.trim().isEmpty())
            throw new IllegalArgumentException("Identitas kandidat Akademi kosong");
        if (clubId <= 0) throw new JSONException("ID klub aktif tidak valid");

        JSONObject current = document.getData();
        String readOnly = SaveGuard.problem(current);
        if (readOnly != null) throw new JSONException("Save hanya bisa dibaca: " + readOnly);

        // Semua operasi berikut berjalan pada salinan. Tidak ada mutasi parsial pada save aktif.
        JSONObject next = new JSONObject(current.toString());
        JSONObject meta = next.optJSONObject("meta");
        JSONObject tables = next.optJSONObject("tables");
        if (meta == null || tables == null) throw new JSONException("Struktur save tidak lengkap");

        JSONObject youth = parseMeta(meta, YOUTH_META, true);
        JSONObject seasons = youth.optJSONObject("seasons");
        JSONObject season = seasons == null ? null : seasons.optJSONObject(seasonKey);
        JSONObject waiting = season == null ? null : season.optJSONObject("waiting");
        JSONObject wrapper = waiting == null ? null : waiting.optJSONObject(candidateId);
        JSONObject candidate = wrapper == null ? null : wrapper.optJSONObject("doc");
        if (candidate == null) throw new JSONException("Kandidat tidak lagi tersedia; muat ulang Akademi");

        JSONObject gameplayerId = candidate.optJSONObject("gameplayer_id");
        if (gameplayerId == null) throw new JSONException("Identitas gameplayer kandidat tidak lengkap");
        Object cardValue = gameplayerId.opt("id");
        if (cardValue == null || cardValue == JSONObject.NULL
                || !candidateId.equals(String.valueOf(cardValue)))
            throw new JSONException("ID kandidat tidak cocok dengan ID kartu; rekrutmen dibatalkan");
        long card;
        try { card = Long.parseLong(String.valueOf(cardValue)); }
        catch (NumberFormatException e) { throw new JSONException("ID kartu kandidat tidak valid"); }
        if (card <= 0) throw new JSONException("ID kartu kandidat tidak valid");

        String name = candidate.optString("name", "").trim();
        if (name.isEmpty()) throw new JSONException("Nama kandidat belum tersedia; kandidat tidak dapat direkrut");
        JSONArray parameters = candidate.optJSONArray("parameters");
        if (parameters == null || parameters.length() < 49)
            throw new JSONException("Data atribut kandidat tidak lengkap");
        int positionId = parameters.optInt(0, -1);
        if (positionId < 0 || positionId >= GameData.POS.length)
            throw new JSONException("Posisi kandidat tidak valid");
        JSONObject ca = candidate.optJSONObject("_iml_ca");
        JSONObject contract = candidate.optJSONObject("_iml_contract");
        if (ca == null || ca.optInt("ca", 0) <= 0 || ca.optInt("pa", 0) <= 0)
            throw new JSONException("Data CA/PA kandidat tidak valid");
        if (contract == null || contract.optDouble("wage", -1) < 0)
            throw new JSONException("Data kontrak kandidat tidak valid");

        JSONObject gameplayers = tables.optJSONObject("gameplayers");
        JSONArray columns = gameplayers == null ? null : gameplayers.optJSONArray("cols");
        JSONArray rows = gameplayers == null ? null : gameplayers.optJSONArray("rows");
        if (columns == null || rows == null) throw new JSONException("Tabel gameplayers tidak lengkap");
        int idCol = column(columns, "id"), serialCol = column(columns, "serial"), jsonCol = column(columns, "json");
        if (idCol < 0 || serialCol < 0 || jsonCol < 0)
            throw new JSONException("Kolom gameplayers berubah; rekrutmen ditolak");
        if (findCard(rows, idCol, String.valueOf(card)) >= 0)
            throw new JSONException("Kartu kandidat sudah ada di gameplayers");
        long serial = nextSerial(rows, serialCol);
        candidate = new JSONObject(candidate.toString());
        candidate.getJSONObject("gameplayer_id").put("serial", serial);

        JSONObject world = parseMeta(meta, WORLD_META, true);
        JSONObject worldPlayers = world.optJSONObject("players");
        JSONObject worldClubs = world.optJSONObject("clubs");
        JSONObject club = worldClubs == null ? null : worldClubs.optJSONObject(String.valueOf(clubId));
        if (worldPlayers == null || club == null)
            throw new JSONException("Data World klub aktif tidak ditemukan");
        if (findWorldCard(worldPlayers, String.valueOf(card)) != null)
            throw new JSONException("Kartu kandidat sudah terdaftar di World");

        double wage = contract.optDouble("wage", 0);
        double payroll = club.optDouble("payroll", 0);
        double wageCap = club.optDouble("wage_cap", 0);
        if (wageCap > 0 && payroll + wage > wageCap)
            throw new JSONException("Batas payroll klub tidak mencukupi untuk merekrut kandidat");
        long worldId = nextWorldId(worldPlayers);
        int shirt = nextShirtNumber(tables, card);
        candidate.put("uniform_number", shirt);

        JSONObject squadTable = tables.optJSONObject("squads");
        JSONArray squadRows = squadTable == null ? null : squadTable.optJSONArray("rows");
        JSONObject squad = findSquad(squadTable);
        if (squad == null) throw new JSONException("Data skuad tidak ditemukan; transaksi dibatalkan");
        JSONObject squadData = squad.optJSONObject("squad_data");
        JSONArray playerList = squadData == null ? null : squadData.optJSONArray("player_list");
        if (playerList == null) throw new JSONException("Daftar pemain skuad tidak valid");
        int previousPlayerCount = playerList.length();

        // Bentuk baris gameplayers dengan urutan kolom yang dideklarasikan save.
        JSONArray newRow = new JSONArray();
        for (int i = 0; i < columns.length(); i++) newRow.put(JSONObject.NULL);
        newRow.put(idCol, card);
        newRow.put(serialCol, serial);
        newRow.put(jsonCol, candidate.toString());
        rows.put(newRow);

        // World record dibuat dari data kandidat sendiri; tidak menyalin identitas pemain template.
        JSONObject worldPlayer = makeWorldPlayer(candidate, card, worldId, clubId, shirt);
        worldPlayers.put(String.valueOf(worldId), worldPlayer);
        club.put("payroll", payroll + wage);

        // Hubungkan kartu dengan relasi finance tanpa mewarisi relasi pemain lain.
        JSONObject relationships = financeRelationships(meta, FINANCE_META);
        relationships.put(String.valueOf(worldId), new JSONObject().put("card", card));
        JSONObject finance = parseMeta(meta, FINANCE_META, true);
        JSONObject relRoot = finance.optJSONObject("relationships");
        if (relRoot == null) { relRoot = new JSONObject(); finance.put("relationships", relRoot); }
        relRoot.put("players", relationships);

        // Kondisi awal pemain baru.
        JSONObject health = parseMeta(meta, HEALTH_META, false);
        if (health == null) health = new JSONObject();
        JSONObject healthCards = health.optJSONObject("cards");
        if (healthCards == null) { healthCards = new JSONObject(); health.put("cards", healthCards); }
        healthCards.put(String.valueOf(card), new JSONObject().put("fatigue", 0).put("injury", JSONObject.NULL));

        // Tambahkan sebagai pemain cadangan; order 255 berarti tidak mengambil slot starting XI.
        JSONObject entry = new JSONObject()
                .put("gameplayer_id", new JSONObject().put("id", card).put("serial", serial))
                .put("uniform_number", shirt);
        playerList.put(entry);
        JSONObject gamePlan = squadData.optJSONObject("squad_gameplan");
        JSONObject matchSettings = gamePlan == null ? null : gamePlan.optJSONObject("match_plan_settings");
        JSONArray order = matchSettings == null ? null : matchSettings.optJSONArray("order");
        if (order != null && order.length() == previousPlayerCount) order.put(255);
        // Simpan kembali JSON squad ke baris aslinya.
        int squadJsonCol = column(squadTable.optJSONArray("cols"), "json");
        if (squadJsonCol < 0) throw new JSONException("Kolom JSON skuad tidak ditemukan");
        JSONArray squadRow = squadRows.optJSONArray(findSquadRow(squadTable));
        if (squadRow == null) throw new JSONException("Baris skuad tidak valid");
        Object originalSquadJson = squadRow.opt(squadJsonCol);
        squadRow.put(squadJsonCol, originalSquadJson instanceof JSONObject
                ? squad : squad.toString());

        // Pindahkan kandidat dari waiting ke drawn sebagai status joined.
        waiting.remove(candidateId);
        JSONArray drawn = season.optJSONArray("drawn");
        if (drawn == null) { drawn = new JSONArray(); season.put("drawn", drawn); }
        JSONObject nation = new JSONObject();
        int nationId = candidate.optInt("_nation_id", -1);
        if (nationId >= 0) nation.put("id", nationId);
        JSONObject clubSummary = new JSONObject().put("id", clubId)
                .put("name", club.optString("name", ""));
        JSONObject youthRecord = new JSONObject()
                .put("card", card).put("serial", serial).put("person", worldId)
                .put("tier", wrapper.optInt("tier", 0)).put("pa", ca.optInt("pa"))
                .put("state", "joined").put("revealed", true).put("name", name)
                .put("position", GameData.POS[positionId]).put("club", clubSummary);
        if (nationId >= 0) youthRecord.put("nation", nation);
        drawn.put(youthRecord);

        // Semua metadata diserialisasi pada salinan sebelum commit.
        meta.put(YOUTH_META, youth.toString());
        meta.put(WORLD_META, world.toString());
        meta.put(FINANCE_META, finance.toString());
        meta.put(HEALTH_META, health.toString());
        next.put("meta", meta);
        next.put("tables", tables);
        SaveIntegrity.mark(next, SaveIntegrity.ACADEMY);

        // Commit akhir: semua validasi dan mutasi salinan telah selesai.
        current.put("meta", meta);
        current.put("tables", tables);
        current.put("keeyx_integrity", next.optJSONObject("keeyx_integrity"));
        document.markDirty();
        NativeCareerRepository.invalidate(document);

        return new JSONObject().put("committed", true).put("candidate_id", candidateId)
                .put("card", card).put("serial", serial).put("world_player_id", worldId)
                .put("shirt_number", shirt).put("club_id", clubId).put("season_key", seasonKey);
    }

    private static JSONObject makeWorldPlayer(JSONObject p, long card, long worldId,
                                               long clubId, int shirt) throws JSONException {
        JSONArray params = p.getJSONArray("parameters");
        JSONObject ca = p.getJSONObject("_iml_ca");
        JSONObject contract = p.getJSONObject("_iml_contract");
        int pos = params.optInt(0, 0);
        int nation = p.optInt("_nation_id", -1);
        JSONObject out = new JSONObject()
                .put("id", String.valueOf(worldId)).put("name", p.optString("name", ""))
                .put("born", JSONObject.NULL).put("grp", groupForPosition(pos))
                .put("pos", GameData.POS[pos]).put("card", card)
                .put("ovr", p.optInt("_overall", 0)).put("fo", JSONObject.NULL)
                .put("club", clubId).put("shirt", shirt)
                .put("nat", nation >= 0 ? nation : JSONObject.NULL)
                .put("until", contract.optInt("until", 0)).put("status", "active")
                .put("value", 0).put("wage", contract.optDouble("wage", 0))
                .put("est", 3).put("ca", ca.optInt("ca")).put("pa", ca.optInt("pa"))
                .put("src", "f").put("youth", 1).put("person", worldId);
        JSONObject youth = p.optJSONObject("_iml_youth");
        if (youth != null) out.put("generation", youth.optInt("season", 0));
        return out;
    }

    private static String groupForPosition(int pos) {
        if (pos == 0) return "G";
        if (pos >= 1 && pos <= 3) return "D";
        if (pos >= 4 && pos <= 10) return "M";
        return "F";
    }

    private static String position(JSONArray parameters) {
        if (parameters == null) return "?";
        int p = parameters.optInt(0, -1);
        return p >= 0 && p < GameData.POS.length ? GameData.POS[p] : "?";
    }

    private static JSONObject parseMeta(JSONObject meta, String key, boolean required)
            throws JSONException {
        if (meta == null) throw new JSONException("Metadata save tidak ditemukan");
        Object raw = meta.opt(key);
        if (raw == null || raw == JSONObject.NULL) {
            if (required) throw new JSONException("Metadata " + key + " tidak ditemukan");
            return null;
        }
        if (raw instanceof JSONObject) return new JSONObject(raw.toString());
        if (raw instanceof String) return new JSONObject((String) raw);
        throw new JSONException("Format metadata " + key + " tidak valid");
    }

    private static JSONObject financeRelationships(JSONObject meta, String key)
            throws JSONException {
        JSONObject finance = parseMeta(meta, key, true);
        JSONObject rel = finance.optJSONObject("relationships");
        if (rel == null) return new JSONObject();
        JSONObject players = rel.optJSONObject("players");
        return players == null ? new JSONObject() : new JSONObject(players.toString());
    }

    private static int column(JSONArray columns, String name) {
        if (columns == null) return -1;
        for (int i = 0; i < columns.length(); i++) if (name.equalsIgnoreCase(columns.optString(i))) return i;
        return -1;
    }

    private static int findCard(JSONArray rows, int idCol, String card) {
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = rows.optJSONArray(i);
            if (row != null && card.equals(String.valueOf(row.opt(idCol)))) return i;
        }
        return -1;
    }

    private static long nextSerial(JSONArray rows, int serialCol) throws JSONException {
        long max = 1500000000L;
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = rows.optJSONArray(i);
            if (row == null) continue;
            long value = row.optLong(serialCol, 0);
            if (value > max) max = value;
        }
        if (max == Long.MAX_VALUE) throw new JSONException("Serial pemain habis");
        return max + 1;
    }

    private static long nextWorldId(JSONObject players) throws JSONException {
        long max = 0;
        Iterator<String> keys = players.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            try { max = Math.max(max, Long.parseLong(key)); }
            catch (NumberFormatException ignored) { }
        }
        if (max == Long.MAX_VALUE) throw new JSONException("ID World pemain habis");
        return max + 1;
    }

    private static JSONObject findWorldCard(JSONObject players, String card) {
        Iterator<String> keys = players.keys();
        while (keys.hasNext()) {
            JSONObject p = players.optJSONObject(keys.next());
            if (p != null && card.equals(String.valueOf(p.opt("card")))) return p;
        }
        return null;
    }

    private static JSONObject findSquad(JSONObject squadTable) throws JSONException {
        if (squadTable == null) return null;
        JSONArray rows = squadTable.optJSONArray("rows");
        int jsonCol = column(squadTable.optJSONArray("cols"), "json");
        if (rows == null || jsonCol < 0) return null;
        int index = findSquadRow(squadTable);
        if (index < 0) return null;
        JSONArray row = rows.optJSONArray(index);
        JSONObject squad = parseSquadJson(row == null ? null : row.opt(jsonCol));
        return squad == null || squad.optJSONObject("squad_data") == null ? null : squad;
    }

    private static int findSquadRow(JSONObject squadTable) {
        if (squadTable == null) return -1;
        JSONArray rows = squadTable.optJSONArray("rows");
        int jsonCol = column(squadTable.optJSONArray("cols"), "json");
        if (rows == null || jsonCol < 0) return -1;
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = rows.optJSONArray(i);
            if (row == null || jsonCol >= row.length()) continue;
            try {
                JSONObject squad = parseSquadJson(row.opt(jsonCol));
                JSONObject data = squad == null ? null : squad.optJSONObject("squad_data");
                if (data != null && data.optJSONArray("player_list") != null) return i;
            } catch (JSONException ignored) { }
        }
        return -1;
    }

    private static JSONObject parseSquadJson(Object raw) throws JSONException {
        if (raw == null || raw == JSONObject.NULL) return null;
        if (raw instanceof JSONObject) return new JSONObject(raw.toString());
        if (raw instanceof String) {
            String value = ((String) raw).trim();
            if (value.isEmpty()) return null;
            return new JSONObject(value);
        }
        return null;
    }

    private static int nextShirtNumber(JSONObject tables, long ignoredCard) throws JSONException {
        JSONObject squadTable = tables.optJSONObject("squads");
        JSONArray rows = squadTable == null ? null : squadTable.optJSONArray("rows");
        JSONObject squad = findSquad(squadTable);
        JSONObject data = squad == null ? null : squad.optJSONObject("squad_data");
        JSONArray list = data == null ? null : data.optJSONArray("player_list");
        boolean[] used = new boolean[100];
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            int number = item == null ? 0 : item.optInt("uniform_number", 0);
            if (number > 0 && number < used.length) used[number] = true;
        }
        for (int n = 1; n < used.length; n++) if (!used[n]) return n;
        throw new JSONException("Tidak ada nomor punggung yang tersedia");
    }
}
