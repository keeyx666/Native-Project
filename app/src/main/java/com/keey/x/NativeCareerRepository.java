package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Lapisan data karier native: dashboard, aksi cepat, editor pemain penuh, pelatih,
 * riwayat/trofi, kesehatan, umur, CA/PA, kontrak, dan susunan XI.
 *
 * Semua aturan disalin dari editor KeeyX lama (index.html): struktur meta
 * (iml_finance_v1, iml_coach_v1, iml_health_v1, iml_honors_v1, iml_europe_v1,
 * iml_world_*), pemetaan umur #46, batas CA/PA 180–1000, dan atribut #14–40.
 *
 * Meta disimpan di save sebagai string JSON. Kelas ini mem-parse saat dibutuhkan,
 * lalu menulis balik string-nya saat ada perubahan. Cache meta divalidasi terhadap
 * string mentah di save, jadi perubahan dari repository lain tidak tertimpa.
 */
public final class NativeCareerRepository {
    public static final int CAPA_MIN = 180;
    public static final int CAPA_MAX = 1000;
    public static final int ATTR_MIN = 0;
    public static final int ATTR_MAX = 120;
    public static final int PARAM_AGE = 46;
    private static final int JSON_COLUMN = 2;
    private static final Pattern WORLD_KEY = Pattern.compile("^iml_world(_v1|_lg_\\d+)$");
    private static final Pattern HISTORY_N = Pattern.compile("^my_league_history_\\d+$");
    private static final Pattern HISTORY_GENERIC = Pattern.compile("^my_league_history(_v\\d+)?$", Pattern.CASE_INSENSITIVE);
    public static final String TROPHY_LEAGUE_CN = "联赛冠军";
    public static final String TROPHY_SCORER_CN = "联赛射手王";
    public static final String[][] TROPHY_TYPES = {
            {"league", "Juara Liga"}, {"scorer", "Top Skor Liga"}, {"top4", "Empat Besar"},
            {"ucl", "UCL Champion"}, {"uel", "UEL Champion"}};

    private final SaveFileCodec.SaveDocument document;
    private final JSONObject root;
    private final JSONObject meta;
    private final JSONArray rows;
    private final Map<String, Object> metaCache = new HashMap<>();
    private final Map<String, Object> metaRaw = new HashMap<>();
    private Map<String, String[]> worldIndex;
    private String worldSignature;

    private static final java.util.WeakHashMap<SaveFileCodec.SaveDocument, NativeCareerRepository> SHARED =
            new java.util.WeakHashMap<>();

    /** Satu instance per dokumen save, supaya indeks nama/meta tidak di-parse ulang di setiap layar. */
    public static synchronized NativeCareerRepository of(SaveFileCodec.SaveDocument document) throws JSONException {
        NativeCareerRepository r = SHARED.get(document);
        if (r == null) { r = new NativeCareerRepository(document); SHARED.put(document, r); }
        return r;
    }

    /** Buang cache repository setelah transaksi mengganti struktur meta/tabel secara atomik. */
    public static synchronized void invalidate(SaveFileCodec.SaveDocument document) {
        if (document != null) SHARED.remove(document);
    }

    public NativeCareerRepository(SaveFileCodec.SaveDocument document) throws JSONException {
        if (document == null) throw new IllegalArgumentException("SaveDocument kosong");
        this.document = document;
        this.root = document.getData();
        JSONObject m = root.optJSONObject("meta");
        this.meta = m == null ? new JSONObject() : m;
        JSONObject tables = root.optJSONObject("tables");
        JSONObject gp = tables == null ? null : tables.optJSONObject("gameplayers");
        this.rows = gp == null ? null : gp.optJSONArray("rows");
        if (rows == null) throw new JSONException("Tabel gameplayers tidak ditemukan");
        this.readOnlyReason = SaveGuard.problem(root);
    }

    private final String readOnlyReason;

    /** null bila save boleh diedit; selain itu alasan mode lihat saja. */
    public String readOnlyReason() { return readOnlyReason; }


    private void guardWrite() {
        if (readOnlyReason != null) throw new IllegalStateException("Mode lihat saja: " + readOnlyReason);
    }

    // ------------------------------------------------------------------ meta

    public boolean hasMeta(String key) { return meta.has(key); }

    /** Objek meta mentah; hanya untuk membaca daftar kunci. */
    public JSONObject metaKeysHolder() {
        if (readOnlyReason == null) return meta;
        try { return new JSONObject(meta.toString()); }
        catch (JSONException e) { return new JSONObject(); }
    }

    /** Objek meta yang sudah di-parse (hidup). Ubah lalu panggil {@link #commitMeta}. */
    /** Baris tabel iml_player_ratings (kolom: scope, season, fixture, team_id, player, opponent, rating, minutes, ...); null bila tidak ada. */
    public JSONArray ratingRows() {
        JSONObject tables = root.optJSONObject("tables");
        JSONObject rt = tables == null ? null : tables.optJSONObject("iml_player_ratings");
        JSONArray rows = rt == null ? null : rt.optJSONArray("rows");
        if (rows == null || readOnlyReason == null) return rows;
        try { return new JSONArray(rows.toString()); }
        catch (JSONException e) { return new JSONArray(); }
    }

    /** Rating aktif dan snapshot rating musim lama yang sudah diarsipkan, tanpa baris ganda. */
    public JSONArray ratingRowsIncludingArchives() throws JSONException {
        JSONArray merged = new JSONArray();
        java.util.Set<String> identities = new java.util.HashSet<>();
        appendRatingRows(merged, identities, ratingRows());

        List<String> keys = new ArrayList<>();
        Iterator<String> it = meta.keys();
        while (it.hasNext()) {
            String key = it.next();
            if (HISTORY_N.matcher(key).matches()) keys.add(key);
        }
        Collections.sort(keys);
        for (String key : keys) {
            JSONObject archive = metaObject(key);
            if (archive == null || !archive.optBoolean("archived", false)
                    || !archive.optBoolean("player_ratings_archived", false)) continue;
            appendRatingRows(merged, identities, archive.optJSONArray("player_ratings"));
        }
        return merged;
    }

    private static void appendRatingRows(JSONArray target, java.util.Set<String> identities,
                                         JSONArray source) throws JSONException {
        if (source == null) return;
        for (int i = 0; i < source.length(); i++) {
            JSONArray row = source.optJSONArray(i);
            if (row == null || row.length() < 8) continue;
            String identity = ratingIdentity(row);
            if (identities.add(identity)) target.put(new JSONArray(row.toString()));
        }
    }

    /** Satu pemain hanya boleh memiliki satu rating per fixture dalam satu scope. */
    private static String ratingIdentity(JSONArray row) {
        StringBuilder key = new StringBuilder();
        for (int i = 0; i < 6; i++) key.append(String.valueOf(row.opt(i))).append('|');
        return key.toString();
    }

    public JSONObject metaObject(String key) throws JSONException {
        Object v = metaValue(key);
        if (!(v instanceof JSONObject)) return null;
        return readOnlyReason == null ? (JSONObject) v : new JSONObject(v.toString());
    }

    public JSONArray metaArray(String key) throws JSONException {
        Object v = metaValue(key);
        if (!(v instanceof JSONArray)) return null;
        return readOnlyReason == null ? (JSONArray) v : new JSONArray(v.toString());
    }

    private Object metaValue(String key) throws JSONException {
        Object raw = meta.opt(key);
        if (raw == null) { metaCache.remove(key); metaRaw.remove(key); return null; }
        if (raw instanceof JSONObject || raw instanceof JSONArray) return raw;
        if (metaRaw.get(key) == raw && metaCache.containsKey(key)) return metaCache.get(key);
        String s = String.valueOf(raw).trim();
        Object parsed;
        if (s.startsWith("{")) parsed = new JSONObject(s);
        else if (s.startsWith("[")) parsed = new JSONArray(s);
        else parsed = null;
        metaCache.put(key, parsed);
        metaRaw.put(key, raw);
        return parsed;
    }

    /** Tulis balik meta yang sudah diubah ke save (sebagai string, sama seperti aslinya). */
    public void commitMeta(String key) throws JSONException {
        guardWrite();
        Object raw = meta.opt(key);
        if (raw instanceof JSONObject || raw instanceof JSONArray) { SaveIntegrity.mark(document, SaveIntegrity.reasonForMeta(key)); return; }
        Object v = metaCache.get(key);
        if (v == null) return;
        String s = v.toString();
        meta.put(key, s);
        metaRaw.put(key, meta.opt(key));
        SaveIntegrity.mark(document, SaveIntegrity.reasonForMeta(key));
    }

    /** Buat/ganti kunci meta dengan objek JSON (disimpan sebagai string, sama seperti kunci lain di save). */
    public void putMeta(String key, JSONObject value) throws JSONException {
        guardWrite();
        meta.put(key, value.toString());
        metaCache.remove(key);
        metaRaw.remove(key);
        SaveIntegrity.mark(document, SaveIntegrity.reasonForMeta(key));
    }

    /** Simpan metadata UI non-gameplay (mis. inbox) tanpa mengubah kelayakan kompetitif save. */
    public void putSystemMeta(String key, JSONObject value) throws JSONException {
        guardWrite();
        if (!"iml_inbox_v1".equals(key)) throw new IllegalArgumentException("Kunci metadata sistem tidak diizinkan");
        meta.put(key, value.toString());
        metaCache.remove(key);
        metaRaw.remove(key);
        document.markDirty();
    }

    private void dropMeta(String key) {
        meta.remove(key);
        metaCache.remove(key);
        metaRaw.remove(key);
        SaveIntegrity.mark(document, SaveIntegrity.HISTORY);
    }

    /**
     * Dokumen asli hanya diekspos untuk save yang boleh diedit. Pada mode read-only,
     * kembalikan dokumen hasil parse ulang agar getData()/getTables() tidak membuka root asli.
     */
    public SaveFileCodec.SaveDocument document() {
        if (readOnlyReason == null) return document;
        try {
            byte[] snapshot = document.autosaveJsonSnapshot().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            return SaveFileCodec.read(new java.io.ByteArrayInputStream(snapshot));
        } catch (Exception e) {
            throw new IllegalStateException("Snapshot save read-only gagal dibuat", e);
        }
    }

    public JSONObject summary() {
        JSONObject s = root.optJSONObject("summary");
        if (s == null) return new JSONObject();
        if (readOnlyReason == null) return s;
        try { return new JSONObject(s.toString()); }
        catch (JSONException e) { return new JSONObject(); }
    }

    // ------------------------------------------------------------------ pemain

    public int playerCount() { return rows.length(); }

    /** ID internal gameplayer; jangan diganti dengan ID provider PESDB karena dipakai referensi squad/save. */
    public String cardAt(int i) throws JSONException { return String.valueOf(rows.getJSONArray(i).opt(0)); }

    /** ID kartu PESDB yang dipetakan ke pemain internal, kosong bila belum tersinkron. */
    public String pesdbCardId(int i) throws JSONException {
        String id = playerView(i).optString("_pesdb_card_id", "").trim();
        return id.matches("\\d{4,18}") ? id : "";
    }

    public long serialAt(int i) throws JSONException { return rows.getJSONArray(i).optLong(1, 0L); }

    public int indexOfCard(String card) throws JSONException {
        if (card == null) return -1;
        for (int i = 0; i < rows.length(); i++) if (card.equals(cardAt(i))) return i;
        return -1;
    }

    /** Salinan JSON pemain yang bisa diubah; simpan dengan {@link #writePlayer}. */
    public JSONObject player(int i) throws JSONException {
        JSONArray row = rows.getJSONArray(i);
        if (row.length() <= JSON_COLUMN) throw new JSONException("Baris pemain tidak lengkap");
        Object raw = row.get(JSON_COLUMN);
        return new JSONObject(raw instanceof JSONObject ? raw.toString() : String.valueOf(raw));
    }

    private Object[] viewRaw = new Object[0];
    private JSONObject[] viewObj = new JSONObject[0];

    /**
     * Versi cepat untuk TAMPILAN saja (hasil parse di-cache sampai baris itu ditulis ulang). JANGAN diubah;
     * untuk edit pakai {@link #player(int)} lalu {@link #writePlayer(int, JSONObject)}.
     */
    public JSONObject playerView(int i) throws JSONException {
        JSONArray row = rows.getJSONArray(i);
        if (row.length() <= JSON_COLUMN) throw new JSONException("Baris pemain tidak lengkap");
        Object raw = row.get(JSON_COLUMN);
        if (i >= viewRaw.length) {
            int n = Math.max(i + 1, rows.length());
            viewRaw = java.util.Arrays.copyOf(viewRaw, n);
            viewObj = java.util.Arrays.copyOf(viewObj, n);
        }
        if (viewRaw[i] != raw || viewObj[i] == null) {
            viewObj[i] = new JSONObject(raw instanceof JSONObject ? raw.toString() : String.valueOf(raw));
            viewRaw[i] = raw;
        }
        return readOnlyReason == null ? viewObj[i] : new JSONObject(viewObj[i].toString());
    }

    public void writePlayer(int i, JSONObject p) throws JSONException {
        guardWrite();
        rows.getJSONArray(i).put(JSON_COLUMN, p.toString());
        SaveIntegrity.mark(document, SaveIntegrity.PLAYER);
    }

    /** true bila karier masih segar: belum ada laga dan editor pemain belum dipakai (boleh sinkron pesdb). */
    public boolean freshCareer() {
        JSONObject d = document.getData();
        return !SaveIntegrity.hasReason(d, SaveIntegrity.MATCH) && !SaveIntegrity.hasReason(d, SaveIntegrity.PLAYER);
    }

    /**
     * Terapkan banyak update PESDB dalam satu transaksi: semua pemain dan rekam dunia
     * diproses pada dokumen staging. Dokumen aktif baru disentuh setelah seluruh update valid.
     */
    public void writePlayersSyncedAtomically(Map<Integer, JSONObject> updates) throws JSONException {
        writePlayersSyncedAtomically(updates, null);
    }

    public void writePlayersSyncedAtomically(Map<Integer, JSONObject> updates,
                                             Map<Integer, String> expectedPesdbIds) throws JSONException {
        guardWrite();
        if (updates == null || updates.isEmpty()) throw new IllegalArgumentException("Update pemain kosong");
        SaveFileCodec.SaveDocument stagedDocument;
        try {
            byte[] bytes = document.getData().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            stagedDocument = SaveFileCodec.read(new java.io.ByteArrayInputStream(bytes));
        } catch (Exception e) {
            throw new JSONException("Tidak bisa menyiapkan transaksi update pemain: " + e.getMessage());
        }
        NativeCareerRepository staged = new NativeCareerRepository(stagedDocument);
        for (Map.Entry<Integer, JSONObject> entry : updates.entrySet()) {
            Integer index = entry.getKey();
            JSONObject player = entry.getValue();
            if (index == null || index < 0 || index >= staged.playerCount() || player == null)
                throw new JSONException("Target update pemain tidak valid");
            String originalCard = staged.cardAt(index);
            JSONObject candidateId = player.optJSONObject("gameplayer_id");
            if (candidateId == null || !candidateId.has("id")
                    || !originalCard.equals(String.valueOf(candidateId.opt("id"))))
                throw new JSONException("ID internal pemain berubah atau tidak lengkap; update dibatalkan");
            long rowSerial = staged.serialAt(index);
            if (candidateId.has("serial") && candidateId.optLong("serial", Long.MIN_VALUE) != rowSerial)
                throw new JSONException("Serial internal pemain berubah; update dibatalkan");
            if (expectedPesdbIds != null) {
                String expected = expectedPesdbIds.get(index);
                if (expected == null || !expected.equals(staged.pesdbCardId(index)))
                    throw new JSONException("ID PESDB pemain berubah sejak preview; muat ulang daftar pemain");
            }
            staged.writePlayerSynced(index, new JSONObject(player.toString()));
            staged.syncWorld(index);
        }

        // Commit sekali saja setelah seluruh baris dan rekam dunia lolos validasi.
        JSONObject live = document.getData();
        JSONObject ready = stagedDocument.getData();
        Iterator<String> oldKeys = live.keys();
        List<String> remove = new ArrayList<>();
        while (oldKeys.hasNext()) remove.add(oldKeys.next());
        for (String key : remove) live.remove(key);
        Iterator<String> newKeys = ready.keys();
        while (newKeys.hasNext()) {
            String key = newKeys.next();
            live.put(key, ready.get(key));
        }
        document.markDirty();
        NativeCareerRepository.invalidate(document);
    }

    /** Tulis pemain hasil sinkron pesdb (nilai asli sudah dicap ulang): bukan "editor pemain", jadi tidak menandai PLAYER. */
    public void writePlayerSynced(int i, JSONObject p) throws JSONException {
        guardWrite();
        rows.getJSONArray(i).put(JSON_COLUMN, p.toString());
        SaveIntegrity.mark(document, SaveIntegrity.OTHER);
    }

    /**
     * Tulis statistik laga (main/gol/assist) tanpa menandai "editor pemain dipakai": nilai kemampuan tidak berubah,
     * jadi pemain tetap boleh dipakai di Match Online.
     */
    public void writePlayerStats(int i, JSONObject p) throws JSONException {
        guardWrite();
        rows.getJSONArray(i).put(JSON_COLUMN, p.toString());
        SaveIntegrity.mark(document, SaveIntegrity.MATCH);
    }

    /**
     * Cap nilai asli (Match Online) untuk pemain yang belum punya, HANYA bila editor pemain belum pernah dipakai
     * di save ini. Tidak menandai save sebagai diedit. Mengembalikan jumlah pemain yang dicap.
     */
    public int stampOnlineBases() throws JSONException {
        if (readOnlyReason != null || SaveIntegrity.hasReason(root, SaveIntegrity.PLAYER)) return 0;
        int n = 0;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject p = player(i);
            if (PlayerBase.has(p)) continue;
            int ovr = p.optInt("_overall", 0);
            JSONObject c = p.optJSONObject("_iml_ca");
            int ca = c != null && c.optInt("ca", 0) > 0 ? c.optInt("ca") : ovr * 2;
            if (ovr <= 0 && ca <= 0) continue;
            if (PlayerBase.stamp(p, cardAt(i), ovr, ca)) {
                rows.getJSONArray(i).put(JSON_COLUMN, p.toString());
                n++;
            }
        }
        return n;
    }

    public static int param(JSONObject p, int idx) {
        JSONArray a = p.optJSONArray("parameters");
        return a == null ? 0 : a.optInt(idx, 0);
    }

    /** Set parameter dan baseline karier (setFit di editor lama). */
    public static void setParam(JSONObject p, int idx, int value) throws JSONException {
        JSONArray a = p.optJSONArray("parameters");
        if (a == null || idx < 0 || idx >= a.length()) throw new JSONException("Parameter #" + idx + " tidak tersedia");
        a.put(idx, value);
        JSONArray base = p.optJSONArray("_careerplan_base_parameters");
        if (base != null && idx < base.length()) base.put(idx, value);
    }

    /**
     * Hapus kartu pemain beserta semua relasi save yang diketahui.
     * Perubahan disiapkan pada salinan tables/meta lalu dipasang sekaligus agar kegagalan
     * validasi tidak meninggalkan save dalam keadaan setengah terhapus.
     */
    public int removePlayersByCard(List<String> requestedCards) throws JSONException {
        guardWrite();
        if (requestedCards == null || requestedCards.isEmpty()) return 0;
        java.util.LinkedHashSet<String> cards = new java.util.LinkedHashSet<>();
        for (String raw : requestedCards) {
            String card = raw == null ? "" : raw.trim();
            if (card.isEmpty() || indexOfCard(card) < 0)
                throw new IllegalArgumentException("Kartu pemain tidak ditemukan: " + card);
            cards.add(card);
        }
        if (cards.isEmpty()) return 0;

        JSONObject tablesCopy = new JSONObject(root.getJSONObject("tables").toString());
        JSONObject metaCopy = new JSONObject(meta.toString());
        JSONArray playerRows = tablesCopy.getJSONObject("gameplayers").getJSONArray("rows");
        JSONObject squadsTable = tablesCopy.optJSONObject("squads");
        JSONArray squadRows = squadsTable == null ? null : squadsTable.optJSONArray("rows");
        JSONObject squadDoc = squadRows == null || squadRows.length() == 0
                ? null : new JSONObject(String.valueOf(squadRows.getJSONArray(0).get(1)));
        JSONObject squadData = squadDoc == null ? null : squadDoc.optJSONObject("squad_data");

        java.util.Map<String, Integer> removedIndexes = new java.util.HashMap<>();
        for (int i = 0; i < playerRows.length(); i++) {
            JSONArray row = playerRows.optJSONArray(i);
            if (row != null && cards.contains(String.valueOf(row.opt(0)))) removedIndexes.put(String.valueOf(row.opt(0)), i);
        }
        if (removedIndexes.size() != cards.size())
            throw new IllegalStateException("Daftar kartu berubah saat transaksi penghapusan.");

        // Bersihkan record World dan daftar klub yang menunjuk ke pid terkait.
        java.util.Set<String> worldKeys = new java.util.HashSet<>();
        java.util.Iterator<String> mk = metaCopy.keys();
        while (mk.hasNext()) {
            String key = mk.next();
            if (WORLD_KEY.matcher(key).matches()) worldKeys.add(key);
        }
        for (String key : worldKeys) {
            JSONObject world = metaObjectCopy(metaCopy, key);
            if (world == null) continue;
            JSONObject players = world.optJSONObject("players");
            if (players == null) continue;
            java.util.List<String> pids = new ArrayList<>();
            java.util.Iterator<String> pit = players.keys();
            while (pit.hasNext()) {
                String pid = pit.next();
                JSONObject rec = players.optJSONObject(pid);
                if (rec != null && cards.contains(String.valueOf(rec.opt("card")))) pids.add(pid);
            }
            if (pids.isEmpty()) continue;
            JSONObject clubs = world.optJSONObject("clubs");
            for (String pid : pids) {
                // The legacy world index can omit a player's club field while club rosters
                // still reference the player ID. Purge matching IDs recursively from every
                // roster-shaped array before removing the player record; never rely only on
                // rec.club being present or accurate.
                if (clubs != null) removePidFromRosterArrays(clubs, players, pid);
                players.remove(pid);
            }
            metaCopy.put(key, world.toString());
        }

        // Finance relationships and health cards are keyed independently from gameplayer rows.
        JSONObject finance = metaObjectCopy(metaCopy, "iml_finance_v1");
        if (finance != null) {
            JSONObject relationships = finance.optJSONObject("relationships");
            JSONObject relPlayers = relationships == null ? null : relationships.optJSONObject("players");
            if (relPlayers != null) {
                java.util.List<String> pids = new ArrayList<>();
                java.util.Iterator<String> it = relPlayers.keys();
                while (it.hasNext()) {
                    String pid = it.next();
                    JSONObject rec = relPlayers.optJSONObject(pid);
                    if (rec != null && cards.contains(String.valueOf(rec.opt("card")))) pids.add(pid);
                }
                for (String pid : pids) relPlayers.remove(pid);
                if (!pids.isEmpty()) metaCopy.put("iml_finance_v1", finance.toString());
            }
        }
        JSONObject health = metaObjectCopy(metaCopy, "iml_health_v1");
        if (health != null) {
            JSONObject healthCards = health.optJSONObject("cards");
            if (healthCards != null) {
                for (String card : cards) healthCards.remove(card);
                metaCopy.put("iml_health_v1", health.toString());
            }
        }

        // Squad player_list/order are parallel arrays; remove matching indexes in descending order.
        if (squadData != null) {
            JSONArray list = squadData.optJSONArray("player_list");
            JSONObject gameplan = squadData.optJSONObject("squad_gameplan");
            JSONObject matchPlan = gameplan == null ? null : gameplan.optJSONObject("match_plan_settings");
            JSONArray order = matchPlan == null ? null : matchPlan.optJSONArray("order");
            java.util.List<Integer> indexes = new ArrayList<>();
            if (list != null) {
                for (int i = 0; i < list.length(); i++) {
                    JSONObject entry = list.optJSONObject(i);
                    JSONObject gid = entry == null ? null : entry.optJSONObject("gameplayer_id");
                    if (gid != null && cards.contains(String.valueOf(gid.opt("id")))) indexes.add(i);
                }
            }
            Collections.sort(indexes, Collections.reverseOrder());
            for (int index : indexes) {
                if (list != null && index < list.length()) list.remove(index);
                if (order != null && index < order.length()) {
                    order.remove(index);
                    order.put(255);
                }
                if (matchPlan != null && matchPlan.has("captain")) {
                    int captain = matchPlan.optInt("captain", -1);
                    if (captain == index) matchPlan.put("captain", -1);
                    else if (captain > index) matchPlan.put("captain", captain - 1);
                }
            }
            purgeSquadReferences(squadData, cards);
            squadRows.getJSONArray(0).put(1, squadDoc.toString());
        }

        // Remove gameplayer rows only after every dependent structure has been prepared.
        java.util.List<Integer> rowIndexes = new ArrayList<>(removedIndexes.values());
        Collections.sort(rowIndexes, Collections.reverseOrder());
        for (int index : rowIndexes) playerRows.remove(index);

        root.put("tables", tablesCopy);
        root.put("meta", metaCopy);
        SaveIntegrity.mark(document, SaveIntegrity.PLAYER);
        SaveIntegrity.mark(document, SaveIntegrity.SQUAD);
        SaveIntegrity.mark(document, SaveIntegrity.WORLD);
        SaveIntegrity.mark(document, SaveIntegrity.FINANCE);
        SaveIntegrity.mark(document, SaveIntegrity.HEALTH);
        NativeCareerRepository.invalidate(document);
        return cards.size();
    }

    /** Hapus kartu bernama sama; kartu dengan overall tertinggi dipertahankan, seri memilih urutan awal. */
    public int deduplicatePlayersByName() throws JSONException {
        guardWrite();
        java.util.Map<String, Integer> best = new LinkedHashMap<>();
        java.util.Map<String, List<Integer>> groups = new LinkedHashMap<>();
        for (int i = 0; i < playerCount(); i++) {
            String name = normalizePlayerName(resolvedName(i));
            if (name.isEmpty()) continue;
            List<Integer> group = groups.get(name);
            if (group == null) { group = new ArrayList<>(); groups.put(name, group); }
            group.add(i);
            Integer current = best.get(name);
            if (current == null || playerView(i).optInt("_overall") > playerView(current).optInt("_overall"))
                best.put(name, i);
        }
        java.util.List<String> remove = new ArrayList<>();
        for (Map.Entry<String, List<Integer>> entry : groups.entrySet()) {
            List<Integer> group = entry.getValue();
            if (group.size() < 2) continue;
            int keep = best.get(entry.getKey());
            for (int index : group) if (index != keep) remove.add(cardAt(index));
        }
        return removePlayersByCard(remove);
    }

    public static String normalizePlayerName(String value) {
        if (value == null) return "";
        String n = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
        return n;
    }

    private static JSONObject metaObjectCopy(JSONObject meta, String key) throws JSONException {
        Object raw = meta.opt(key);
        if (raw instanceof JSONObject) return new JSONObject(raw.toString());
        if (raw instanceof String) {
            String value = ((String) raw).trim();
            if (value.startsWith("{")) return new JSONObject(value);
        }
        return null;
    }

    private static void removePidFromRosterArrays(Object value, JSONObject players, String pid) {
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            boolean roster = array.length() > 0;
            for (int i = 0; i < array.length(); i++) {
                Object item = array.opt(i);
                if (!(item instanceof String || item instanceof Number)
                        || !players.has(String.valueOf(item))) { roster = false; break; }
            }
            if (roster) {
                for (int i = array.length() - 1; i >= 0; i--)
                    if (pid.equals(String.valueOf(array.opt(i)))) array.remove(i);
                return;
            }
            for (int i = 0; i < array.length(); i++) removePidFromRosterArrays(array.opt(i), players, pid);
        } else if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            java.util.Iterator<String> it = object.keys();
            while (it.hasNext()) removePidFromRosterArrays(object.opt(it.next()), players, pid);
        }
    }

    private static void purgeSquadReferences(Object value, java.util.Set<String> cards) {
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            for (int i = array.length() - 1; i >= 0; i--) {
                Object item = array.opt(i);
                if (isSquadPlayerReference(item, cards)) array.remove(i);
                else purgeSquadReferences(item, cards);
            }
        } else if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            java.util.Iterator<String> it = object.keys();
            while (it.hasNext()) purgeSquadReferences(object.opt(it.next()), cards);
        }
    }

    private static boolean isSquadPlayerReference(Object item, java.util.Set<String> cards) {
        if (item instanceof String || item instanceof Number)
            return String.valueOf(item).length() >= 5 && cards.contains(String.valueOf(item));
        if (!(item instanceof JSONObject)) return false;
        JSONObject object = (JSONObject) item;
        JSONObject gid = object.optJSONObject("gameplayer_id");
        if (gid != null && cards.contains(String.valueOf(gid.opt("id")))) return true;
        return object.has("id") && object.has("serial")
                && cards.contains(String.valueOf(object.opt("id")));
    }

    // ------------------------------------------------------------------ indeks dunia (nama)

    /** card -> {metaKey, pid}; persis buildWorldIndex() di editor lama. */
    public Map<String, String[]> worldIndex() throws JSONException {
        StringBuilder sig = new StringBuilder();
        List<String> worldKeys = new ArrayList<>();
        Iterator<String> it = meta.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (WORLD_KEY.matcher(k).matches()) { worldKeys.add(k); sig.append(k).append(System.identityHashCode(meta.opt(k))).append(';'); }
        }
        sig.append(rows.length());
        if (worldIndex != null && sig.toString().equals(worldSignature)) return worldIndex;
        Map<String, String[]> idx = new HashMap<>();
        java.util.HashSet<String> cards = new java.util.HashSet<>();
        for (int i = 0; i < rows.length(); i++) cards.add(cardAt(i));
        Map<String, String> pidToCard = new HashMap<>();
        try {
            JSONObject fin = metaObject("iml_finance_v1");
            JSONObject rel = fin == null ? null : fin.optJSONObject("relationships");
            JSONObject rp = rel == null ? null : rel.optJSONObject("players");
            if (rp != null) {
                Iterator<String> pk = rp.keys();
                while (pk.hasNext()) {
                    String pid = pk.next();
                    JSONObject o = rp.optJSONObject(pid);
                    if (o != null && cards.contains(String.valueOf(o.opt("card")))) pidToCard.put(pid, String.valueOf(o.opt("card")));
                }
            }
        } catch (JSONException ignored) { }
        java.util.HashSet<String> direct = new java.util.HashSet<>();
        for (String k : worldKeys) {
            JSONObject w;
            try { w = metaObject(k); } catch (JSONException e) { continue; }
            JSONObject players = w == null ? null : w.optJSONObject("players");
            if (players == null) continue;
            Iterator<String> pk = players.keys();
            while (pk.hasNext()) {
                String pid = pk.next();
                JSONObject rec = players.optJSONObject(pid);
                String card = rec == null ? null : String.valueOf(rec.opt("card"));
                if (rec != null && cards.contains(card)) {
                    if (direct.contains(card) && pid.matches("^c\\d+$")) continue;
                    idx.put(card, new String[]{k, pid});
                    direct.add(card);
                } else if (pidToCard.containsKey(pid) && !direct.contains(pidToCard.get(pid))) {
                    idx.put(pidToCard.get(pid), new String[]{k, pid});
                }
            }
        }
        worldIndex = idx;
        worldSignature = sig.toString();
        return idx;
    }

    /** Rekam dunia pemain (hidup) atau null. Kunci meta ada di {@link #worldKeyOf}. */
    public JSONObject worldRecord(String card) throws JSONException {
        String[] ref = worldIndex().get(card);
        if (ref == null) return null;
        JSONObject w = metaObject(ref[0]);
        JSONObject players = w == null ? null : w.optJSONObject("players");
        return players == null ? null : players.optJSONObject(ref[1]);
    }

    public String worldKeyOf(String card) throws JSONException {
        String[] ref = worldIndex().get(card);
        return ref == null ? null : ref[0];
    }

    public String displayName(int i) throws JSONException {
        String n = resolvedName(i);
        return n.isEmpty() ? "KeeyX #" + cardAt(i) : PlayerNames.formatDisplayName(n);
    }

    /** Nama terverifikasi dari save (JSON pemain, data dunia, atau meta lain); "" bila tidak ada. */
    public String resolvedName(int i) throws JSONException {
        JSONObject p = player(i);
        String own = clean(p.optString("name", ""));
        if (!own.isEmpty()) return own;
        JSONObject rec = worldRecord(cardAt(i));
        String n = rec == null ? "" : clean(rec.optString("name", ""));
        if (n.isEmpty()) {
            String scanned = scannedNames().get(cardAt(i));
            if (scanned != null) n = clean(scanned);
        }
        if (n.isEmpty()) n = clean(PlayerNames.get(cardAt(i))); // cadangan terakhir: daftar nama bawaan app
        return n;
    }

    private Map<String, String> scanned;

    /** scanNames() di editor lama: cari nama pemain di seluruh meta (kecuali riwayat/berita). */
    public Map<String, String> scannedNames() throws JSONException {
        if (scanned != null) return scanned;
        Map<String, String[]> want = new HashMap<>(); // key -> {card, isPid}
        for (int i = 0; i < rows.length(); i++) want.put(cardAt(i), new String[]{cardAt(i), "0"});
        try {
            JSONObject fin = metaObject("iml_finance_v1");
            JSONObject rel = fin == null ? null : fin.optJSONObject("relationships");
            JSONObject rp = rel == null ? null : rel.optJSONObject("players");
            if (rp != null) {
                Iterator<String> pk = rp.keys();
                while (pk.hasNext()) {
                    String pid = pk.next();
                    JSONObject o = rp.optJSONObject(pid);
                    String c = o == null ? null : String.valueOf(o.opt("card"));
                    if (c != null && want.containsKey(c) && "0".equals(want.get(c)[1])) want.put(pid, new String[]{c, "1"});
                }
            }
        } catch (JSONException ignored) { }
        Map<String, String> out = new HashMap<>();
        List<String> keys = new ArrayList<>();
        Iterator<String> it = meta.keys();
        while (it.hasNext()) keys.add(it.next());
        for (String k : keys) {
            if (k.startsWith("my_league_history") || k.startsWith("iml_news_leagues")) continue;
            Object v;
            try {
                // Meta yang belum di-cache di-parse sementara saja agar memori tetap hemat.
                if (metaCache.containsKey(k) && metaRaw.get(k) == meta.opt(k)) v = metaCache.get(k);
                else {
                    Object raw = meta.opt(k);
                    String str = raw == null ? "" : String.valueOf(raw).trim();
                    v = str.startsWith("{") ? new JSONObject(str) : str.startsWith("[") ? new JSONArray(str) : null;
                }
            } catch (JSONException e) { continue; }
            if (v != null) scanWalk(v, want, out, 0);
        }
        scanned = out;
        return out;
    }

    private static void scanWalk(Object o, Map<String, String[]> want, Map<String, String> out, int depth) {
        if (depth > 12) return;
        if (o instanceof JSONArray) {
            JSONArray a = (JSONArray) o;
            for (int i = 0; i < a.length(); i++) scanWalk(a.opt(i), want, out, depth + 1);
            return;
        }
        if (!(o instanceof JSONObject)) return;
        JSONObject j = (JSONObject) o;
        if (j.opt("name") instanceof String) {
            for (String k : new String[]{"id", "pid", "card", "who", "player"}) {
                Object v = j.opt(k);
                if (v == null || v == JSONObject.NULL) continue;
                String[] w = want.get(String.valueOf(v));
                if (w == null || out.containsKey(w[0])) continue;
                if ("1".equals(w[1]) && "id".equals(k) && !(j.has("pos") || j.has("born"))) continue;
                out.put(w[0], j.optString("name"));
            }
        }
        Iterator<String> it = j.keys();
        while (it.hasNext()) scanWalk(j.opt(it.next()), want, out, depth + 1);
    }

    /** Nama untuk setiap card (dipakai layar lama: skuad, transfer, kontrak). */
    public Map<String, String> namesByCard() throws JSONException {
        Map<String, String> out = new HashMap<>();
        for (int i = 0; i < rows.length(); i++) out.put(cardAt(i), displayName(i));
        return out;
    }

    private static String clean(String s) {
        if (s == null) return "";
        s = s.trim();
        return "null".equalsIgnoreCase(s) ? "" : s;
    }

    /** Sinkronkan rekam dunia dengan data pemain (syncRec di editor lama). */
    public void syncWorld(int i) throws JSONException {
        guardWrite();
        String card = cardAt(i);
        String key = worldKeyOf(card);
        JSONObject rec = worldRecord(card);
        if (rec == null || key == null) return;
        JSONObject p = player(i);
        String own = clean(p.optString("name", ""));
        if (!own.isEmpty() && rec.has("name")) rec.put("name", own);
        if (rec.opt("pos") instanceof String) rec.put("pos", GameData.positionName(param(p, 0)));
        int nat = p.optInt("_nation_id", -1);
        if (nat >= 0) {
            if (rec.opt("nat") instanceof Number) rec.put("nat", nat);
            else if (rec.opt("nat") instanceof String) {
                for (Map.Entry<String, Integer> e : GameData.NATION_CODE.entrySet())
                    if (e.getValue() == nat) { rec.put("nat", e.getKey()); break; }
            }
        }
        JSONObject ca = p.optJSONObject("_iml_ca");
        if (ca != null) {
            if (rec.opt("ca") instanceof Number && ca.has("ca")) rec.put("ca", ca.optInt("ca"));
            if (rec.opt("pa") instanceof Number && ca.has("pa")) rec.put("pa", ca.optInt("pa"));
        }
        JSONObject ct = p.optJSONObject("_iml_contract");
        if (ct != null) {
            if (rec.opt("wage") instanceof Number && ct.has("wage")) rec.put("wage", ct.opt("wage"));
            if (rec.opt("until") instanceof Number && ct.has("until")) rec.put("until", ct.opt("until"));
        }
        commitMeta(key);
    }

    // ------------------------------------------------------------------ umur

    public static int age(JSONObject p) {
        return GameData.baseAgeFrom46(param(p, PARAM_AGE)) + Math.max(0, p.optInt("_iml_years", 0));
    }

    /** setAge() di editor lama: umur game = #46 + _iml_years. Tanggal lahir tidak disentuh. */
    public static void applyAge(JSONObject p, int age) throws JSONException {
        age = Math.max(GameData.AGE_MIN, age);
        int v = GameData.param46ForAge(age);
        setParam(p, PARAM_AGE, v);
        p.put("_iml_years", Math.max(0, age - GameData.baseAgeFrom46(v)));
    }

    public void setAge(int i, int age) throws JSONException {
        JSONObject p = player(i);
        applyAge(p, age);
        writePlayer(i, p);
    }

    /** Validasi seluruh data umur karier tanpa mengubah save. */
    public void validatePlayerAgeProgression() throws JSONException {
        for (int i = 0; i < rows.length(); i++) {
            JSONObject current = player(i);
            int years = current.optInt("_iml_years", 0);
            try { nextCareerYears(years); }
            catch (IllegalStateException invalidAge) {
                throw new IllegalStateException("Data umur pemain tidak valid pada baris " + i + ".", invalidAge);
            }
        }
    }

    /**
     * Tambah umur semua pemain tepat satu tahun untuk musim target.
     * Idempotent: musim yang sama tidak pernah diproses dua kali.
     * Panggil hanya saat transisi ke musim baru (season >= 2).
     */
    public int advancePlayerAgesForSeason(int season) throws JSONException {
        guardWrite();
        if (season < 2) throw new IllegalArgumentException("Kenaikan umur dimulai pada musim 2.");
        JSONObject progress = metaObject("my_league_age_progression_v1");
        int lastSeason = progress == null ? season - 1 : progress.optInt("last_season", season - 1);
        if (!shouldAdvancePlayerAges(lastSeason, season)) return 0;
        if (season != lastSeason + 1)
            throw new IllegalStateException("Urutan musim tidak berurutan untuk kenaikan umur.");

        // Validasi seluruh umur lebih dahulu sebelum ada baris yang ditulis.
        validatePlayerAgeProgression();
        // Parse seluruh baris lebih dahulu agar kegagalan parsing tidak meninggalkan
        // sebagian pemain sudah bertambah umurnya.
        JSONObject[] updated = new JSONObject[rows.length()];
        for (int i = 0; i < rows.length(); i++) {
            updated[i] = player(i);
            int years = updated[i].optInt("_iml_years", 0);
            try { updated[i].put("_iml_years", nextCareerYears(years)); }
            catch (IllegalStateException invalidAge) {
                throw new IllegalStateException("Data umur pemain tidak valid pada baris " + i + ".", invalidAge);
            }
        }
        for (int i = 0; i < updated.length; i++) {
            rows.getJSONArray(i).put(JSON_COLUMN, updated[i].toString());
        }
        SaveIntegrity.mark(document, SaveIntegrity.OTHER);
        JSONObject next = progress == null ? new JSONObject() : new JSONObject(progress.toString());
        next.put("last_season", season);
        next.put("players_updated", updated.length);
        putMeta("my_league_age_progression_v1", next);
        viewRaw = new Object[0];
        viewObj = new JSONObject[0];
        return updated.length;
    }

    /** Validate age-progression markers before a season rollover starts mutating data. */
    static void validateAgeProgressionMarkers(int oldSeason, int targetSeason, JSONObject progress) {
        if (oldSeason < 1 || targetSeason != oldSeason + 1)
            throw new IllegalStateException("Urutan musim untuk validasi umur tidak valid.");
        int careerLast = progress == null ? oldSeason : progress.optInt("last_season", oldSeason);
        int worldLast = progress == null ? oldSeason : progress.optInt("world_last_season", oldSeason);
        if (careerLast < oldSeason || careerLast > targetSeason
                || worldLast < oldSeason || worldLast > targetSeason
                || worldLast > careerLast) {
            throw new IllegalStateException("Penanda progres umur pemain tidak konsisten.");
        }
    }

    static boolean worldSeasonNeedsAgeAdvance(int currentWorldSeason, int oldSeason, int targetSeason) {
        if (oldSeason < 1 || targetSeason != oldSeason + 1)
            throw new IllegalStateException("Urutan musim dunia tidak valid.");
        if (currentWorldSeason == oldSeason) return true;
        if (currentWorldSeason == targetSeason) return false;
        throw new IllegalStateException("Musim database dunia tidak cocok dengan transisi karier.");
    }

    static int nextCareerYears(int years) {
        if (years < 0 || years == Integer.MAX_VALUE)
            throw new IllegalStateException("Data umur pemain tidak valid.");
        return years + 1;
    }

    static boolean shouldAdvancePlayerAges(int lastSeason, int targetSeason) {
        return targetSeason >= 2 && targetSeason == lastSeason + 1;
    }

    // ------------------------------------------------------------------ kesehatan

    public JSONObject healthOf(String card) throws JSONException {
        JSONObject h = metaObject("iml_health_v1");
        JSONObject cards = h == null ? null : h.optJSONObject("cards");
        return cards == null ? null : cards.optJSONObject(card);
    }

    public boolean isInjured(String card) throws JSONException {
        JSONObject h = healthOf(card);
        return h != null && !h.isNull("injury") && h.opt("injury") != null;
    }

    public int fatigue(String card) throws JSONException {
        JSONObject h = healthOf(card);
        return h == null ? 0 : h.optInt("fatigue", 0);
    }

    public int healAll() throws JSONException {
        guardWrite();
        JSONObject h = metaObject("iml_health_v1");
        JSONObject cards = h == null ? null : h.optJSONObject("cards");
        if (cards == null) return 0;
        int n = 0;
        Iterator<String> it = cards.keys();
        while (it.hasNext()) {
            JSONObject c = cards.optJSONObject(it.next());
            if (c == null) continue;
            boolean injured = !c.isNull("injury") && c.opt("injury") != null;
            if (c.optInt("fatigue", 0) != 0 || injured) {
                c.put("fatigue", 0);
                c.put("injury", JSONObject.NULL);
                n++;
            }
        }
        commitMeta("iml_health_v1");
        return n;
    }

    public void healOne(String card) throws JSONException {
        guardWrite();
        JSONObject c = healthOf(card);
        if (c == null) return;
        c.put("fatigue", 0);
        c.put("injury", JSONObject.NULL);
        commitMeta("iml_health_v1");
    }

    // ------------------------------------------------------------------ keuangan & pelatih

    public double budget() throws JSONException {
        JSONObject f = metaObject("iml_finance_v1");
        return f == null ? 0 : f.optDouble("budget", 0);
    }

    public void setBudget(double value) throws JSONException {
        guardWrite();
        JSONObject f = metaObject("iml_finance_v1");
        if (f == null) throw new JSONException("Data keuangan tidak ditemukan");
        f.put("budget", Math.max(0, Math.round(value * 100.0) / 100.0));
        commitMeta("iml_finance_v1");
    }

    public void addBudget(double delta) throws JSONException { setBudget(budget() + delta); }

    public JSONObject coach() throws JSONException {
        JSONObject c = metaObject("iml_coach_v1");
        if (c == null) throw new JSONException("Data pelatih tidak ditemukan");
        return c;
    }

    public double walletBalance() throws JSONException {
        JSONObject w = coach().optJSONObject("wallet");
        return w == null ? 0 : w.optDouble("balance_eur", 0);
    }

    public void setWalletBalance(double value) throws JSONException {
        guardWrite();
        JSONObject c = coach();
        JSONObject w = c.optJSONObject("wallet");
        if (w == null) { w = new JSONObject(); c.put("wallet", w); }
        w.put("balance_eur", Math.max(0, Math.round(value)));
        commitMeta("iml_coach_v1");
    }

    public void setCoachName(String name) throws JSONException {
        guardWrite();
        if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("Nama pelatih wajib diisi");
        coach().put("name", name.trim());
        commitMeta("iml_coach_v1");
    }

    public void setCoachAttribute(String key, int value) throws JSONException {
        guardWrite();
        JSONObject a = coach().optJSONObject("attributes");
        if (a == null || !a.has(key)) throw new JSONException("Atribut pelatih tidak ditemukan: " + key);
        a.put(key, Math.max(0, Math.min(90, value)));
        commitMeta("iml_coach_v1");
    }

    public void maxCoach() throws JSONException {
        guardWrite();
        JSONObject a = coach().optJSONObject("attributes");
        if (a == null) return;
        Iterator<String> it = a.keys();
        while (it.hasNext()) a.put(it.next(), 90);
        commitMeta("iml_coach_v1");
    }

    // ------------------------------------------------------------------ aksi cepat semua pemain

    /** boostall: #14–40 kecuali #33; nilai 40 persis dilewati (includeBaseline=false). */
    public int boostAll(int target) throws JSONException {
        guardWrite();
        target = clamp(target, ATTR_MIN, ATTR_MAX);
        int n = 0;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject p = player(i);
            JSONArray a = p.optJSONArray("parameters");
            if (a == null) continue;
            int changed = 0;
            for (int k = 14; k <= 40 && k < a.length(); k++) {
                if (k == 33) continue;
                int cur = a.optInt(k, 0);
                if (cur == 40) continue;
                if (cur < target) { setParam(p, k, target); changed++; }
            }
            if (changed > 0) { writePlayer(i, p); n += changed; }
        }
        return n;
    }

    /** @return {diubah, dilewati}. Pemain tanpa _iml_ca dilewati, sama seperti editor lama. */
    public int[] caPaAll(int ca, int pa) throws JSONException {
        guardWrite();
        ca = clamp(ca, CAPA_MIN, CAPA_MAX);
        pa = Math.max(ca, clamp(pa, CAPA_MIN, CAPA_MAX));
        int n = 0, skip = 0;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject p = player(i);
            JSONObject c = p.optJSONObject("_iml_ca");
            if (c == null) { skip++; continue; }
            c.put("ca", ca);
            c.put("pa", pa);
            writePlayer(i, p);
            syncWorld(i);
            n++;
        }
        return new int[]{n, skip};
    }

    public int contractAll(int until) throws JSONException {
        guardWrite();
        int n = 0;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject p = player(i);
            JSONObject c = p.optJSONObject("_iml_contract");
            if (c != null && c.optInt("until", 0) < until) {
                c.put("until", until);
                writePlayer(i, p);
                syncWorld(i);
                n++;
            }
        }
        return n;
    }

    public int ageAll(int age) throws JSONException {
        guardWrite();
        for (int i = 0; i < rows.length(); i++) setAge(i, age);
        return rows.length();
    }

    // ------------------------------------------------------------------ editor pemain penuh

    public static int[] caPa(JSONObject p) {
        JSONObject c = p.optJSONObject("_iml_ca");
        return c == null ? null : new int[]{c.optInt("ca", 0), c.optInt("pa", 0)};
    }

    public static void applyCaPa(JSONObject p, int ca, int pa) throws JSONException {
        JSONObject c = p.optJSONObject("_iml_ca");
        if (c == null) throw new JSONException("Pemain ini tidak punya data CA/PA");
        ca = clamp(ca, CAPA_MIN, CAPA_MAX);
        pa = Math.max(ca, clamp(pa, CAPA_MIN, CAPA_MAX));
        c.put("ca", ca);
        c.put("pa", pa);
    }

    public static void applyContract(JSONObject p, int wage, int until) throws JSONException {
        JSONObject c = p.optJSONObject("_iml_contract");
        if (c == null) { c = new JSONObject(); p.put("_iml_contract", c); }
        c.put("wage", Math.max(0, wage));
        c.put("until", Math.max(0, until));
    }

    /** Posisi utama + posisi baru otomatis "Alami" (2), seperti editor lama. */
    public static void applyMainPosition(JSONObject p, int posId) throws JSONException {
        if (posId < 0 || posId >= GameData.POS.length) throw new IllegalArgumentException("Posisi tidak valid");
        setParam(p, 0, posId);
        Integer fit = GameData.POS_FIT_INDEX.get(GameData.POS[posId]);
        if (fit != null) setParam(p, fit, 2);
    }

    public static int positionFit(JSONObject p, String pos) {
        if (GameData.positionName(param(p, 0)).equals(pos)) return 2;
        Integer idx = GameData.POS_FIT_INDEX.get(pos);
        return idx == null ? 0 : Math.max(0, Math.min(2, param(p, idx)));
    }

    public static void applyPositionFit(JSONObject p, String pos, int level) throws JSONException {
        Integer idx = GameData.POS_FIT_INDEX.get(pos);
        if (idx == null) throw new IllegalArgumentException("Posisi tidak dikenal: " + pos);
        setParam(p, idx, clamp(level, 0, 2));
    }

    /** posAllOne: semua posisi lapangan (selain GK) sepenuhnya mahir. */
    public static void applyAllOutfieldFull(JSONObject p) throws JSONException {
        for (String pos : GameData.POS) if (!"GK".equals(pos)) applyPositionFit(p, pos, 2);
    }

    public static void applyPlayStyles(JSONObject p, int attack, int defence) throws JSONException {
        JSONArray ps = p.optJSONArray("play_style");
        if (ps == null) { ps = new JSONArray(); p.put("play_style", ps); }
        while (ps.length() < 2) ps.put(0);
        ps.put(0, attack);
        ps.put(1, defence);
        JSONArray a = p.optJSONArray("parameters");
        if (a != null && a.length() > 62) {
            setParam(p, 61, attack);
            setParam(p, 62, defence);
        }
    }

    public static List<String> skills(JSONObject p) {
        List<String> out = new ArrayList<>();
        JSONArray s = p.optJSONArray("_skills");
        if (s != null) for (int i = 0; i < s.length(); i++) {
            String k = s.optString(i, "");
            if (!k.isEmpty()) out.add(k);
        }
        return out;
    }

    public static void applySkills(JSONObject p, List<String> keys) throws JSONException {
        JSONArray s = new JSONArray();
        java.util.LinkedHashSet<String> u = new java.util.LinkedHashSet<>(keys);
        java.util.LinkedHashSet<String> canon = new java.util.LinkedHashSet<>();
        for (String k : u) if (k != null && !k.trim().isEmpty()) canon.add(GameData.canonicalSkill(k.trim()));
        for (String k : canon) s.put(k);
        p.put("_skills", s);
    }

    public static void applyAttribute(JSONObject p, int idx, int value) throws JSONException {
        if (idx < 14 || idx > 40 || idx == 33) throw new IllegalArgumentException("Bukan atribut kemampuan: #" + idx);
        setParam(p, idx, clamp(value, ATTR_MIN, ATTR_MAX));
    }

    /** Ganti nomor punggung di data pemain dan di daftar skuad (tukar bila bentrok). */
    public String setUniformNumber(int i, int number) throws JSONException {
        guardWrite();
        if (number < 1 || number > 99) throw new IllegalArgumentException("Nomor punggung harus 1–99");
        JSONObject p = player(i);
        p.put("uniform_number", number);
        writePlayer(i, p);
        String card = cardAt(i);
        JSONObject tables = root.optJSONObject("tables");
        JSONObject sqTable = tables == null ? null : tables.optJSONObject("squads");
        JSONArray sqRows = sqTable == null ? null : sqTable.optJSONArray("rows");
        if (sqRows == null || sqRows.length() == 0) return null;
        JSONArray row = sqRows.getJSONArray(0);
        JSONObject sq = new JSONObject(String.valueOf(row.get(1)));
        JSONObject data = sq.optJSONObject("squad_data");
        JSONArray list = data == null ? null : data.optJSONArray("player_list");
        if (list == null) return null;
        JSONObject mine = null;
        for (int k = 0; k < list.length(); k++) {
            JSONObject e = list.optJSONObject(k);
            JSONObject gid = e == null ? null : e.optJSONObject("gameplayer_id");
            if (gid != null && card.equals(String.valueOf(gid.opt("id")))) { mine = e; break; }
        }
        if (mine == null) return null;
        int old = mine.optInt("uniform_number", 0);
        String swapped = null;
        for (int k = 0; k < list.length(); k++) {
            JSONObject e = list.optJSONObject(k);
            if (e != null && e != mine && e.optInt("uniform_number", -1) == number) {
                e.put("uniform_number", old);
                JSONObject gid = e.optJSONObject("gameplayer_id");
                int other = gid == null ? -1 : indexOfCard(String.valueOf(gid.opt("id")));
                swapped = other >= 0 ? displayName(other) : "pemain lain";
                break;
            }
        }
        mine.put("uniform_number", number);
        row.put(1, sq.toString());
        SaveIntegrity.mark(document, SaveIntegrity.SQUAD);
        return swapped;
    }

    // ------------------------------------------------------------------ riwayat & trofi

    public JSONArray honors() throws JSONException {
        JSONArray h = metaArray("iml_honors_v1");
        return h == null ? new JSONArray() : h;
    }

    public static List<String> trophyList(JSONObject x) {
        List<String> out = new ArrayList<>();
        JSONArray a = x.optJSONArray("trophies");
        if (a != null) { for (int i = 0; i < a.length(); i++) out.add(a.optString(i)); return out; }
        for (String s : x.optString("trophy", "").split("、")) if (!s.isEmpty()) out.add(s);
        return out;
    }

    private JSONObject europeRow(int season) throws JSONException {
        JSONObject e = metaObject("iml_europe_v1");
        JSONArray h = e == null ? null : e.optJSONArray("history");
        if (h == null) return null;
        for (int i = 0; i < h.length(); i++) {
            JSONObject r = h.optJSONObject(i);
            if (r != null && r.optInt("season", Integer.MIN_VALUE) == season) return r;
        }
        return null;
    }

    public boolean hasTrophy(JSONObject x, String kind) throws JSONException {
        if ("league".equals(kind)) return trophyList(x).contains(TROPHY_LEAGUE_CN);
        if ("scorer".equals(kind)) return trophyList(x).contains(TROPHY_SCORER_CN);
        if ("top4".equals(kind)) return x.optBoolean("top4", false);
        JSONObject r = europeRow(x.optInt("season"));
        JSONObject c = r == null ? null : r.optJSONObject(kind);
        return c != null && c.has("champion") && c.optLong("champion", -1) == x.optLong("team", -2);
    }

    /** trToggleKey() di editor lama. @return pesan galat atau null. */
    public String toggleTrophy(int honorIndex, String kind) throws JSONException {
        guardWrite();
        JSONArray h = honors();
        JSONObject x = h.optJSONObject(honorIndex);
        if (x == null) return "Musim tidak ditemukan";
        boolean on = hasTrophy(x, kind);
        long team = x.optLong("team");
        if ("league".equals(kind) || "scorer".equals(kind)) {
            String n = "league".equals(kind) ? TROPHY_LEAGUE_CN : TROPHY_SCORER_CN;
            List<String> l = trophyList(x);
            if (l.contains(n)) l.remove(n); else l.add(n);
            if ("league".equals(kind)) x.put("is_champion", !on);
            x.put("trophies", new JSONArray(l));
            StringBuilder sb = new StringBuilder();
            for (String s : l) { if (sb.length() > 0) sb.append('、'); sb.append(s); }
            x.put("trophy", sb.toString());
            commitMeta("iml_honors_v1");
            return null;
        }
        if ("top4".equals(kind)) { x.put("top4", !on); commitMeta("iml_honors_v1"); return null; }
        JSONObject r = europeRow(x.optInt("season"));
        if (r == null) return "Data Eropa musim ini tidak ada";
        JSONObject c = r.optJSONObject(kind);
        if (c == null) { c = new JSONObject(); r.put(kind, c); }
        if (!on) {
            if (c.has("runner_up") && c.optLong("runner_up") == team && c.has("champion")) c.put("runner_up", c.opt("champion"));
            c.put("champion", team);
            if (!r.has("own") || kind.equals(r.optString("own"))) { r.put("own", kind); r.put("reached", "champion"); }
        } else {
            if (c.has("runner_up") && c.optLong("runner_up") != team) {
                Object ru = c.opt("runner_up");
                c.put("runner_up", team);
                c.put("champion", ru);
            } else {
                return "Tidak ada runner-up yang bisa dijadikan juara. Trofi tidak diubah.";
            }
            if (kind.equals(r.optString("own"))) r.put("reached", "final");
        }
        commitMeta("iml_europe_v1");
        return null;
    }

    public static final class ArchiveTarget {
        public final String key, path, kind, label;
        public final int count;
        ArchiveTarget(String key, String path, String kind, String label, int count) {
            this.key = key; this.path = path; this.kind = kind; this.label = label; this.count = count;
        }
    }

    /** archiveReport() di editor lama: daftar riwayat yang aman dibersihkan. */
    public List<ArchiveTarget> archiveReport() throws JSONException {
        List<ArchiveTarget> out = new ArrayList<>();
        try {
            JSONObject news = metaObject("iml_news_leagues_v1");
            JSONArray h = news == null ? null : news.optJSONArray("history");
            if (h != null && h.length() > 0) out.add(new ArchiveTarget("iml_news_leagues_v1", "history", "list", "Riwayat berita liga", h.length()));
        } catch (JSONException ignored) { }
        List<String> keys = new ArrayList<>();
        Iterator<String> it = meta.keys();
        while (it.hasNext()) keys.add(it.next());
        for (String key : keys) {
            if (!HISTORY_GENERIC.matcher(key).matches()) continue;
            Object v;
            try { v = metaValue(key); } catch (JSONException e) { continue; }
            if (v instanceof JSONArray && ((JSONArray) v).length() > 0)
                out.add(new ArchiveTarget(key, "", "list", "Riwayat liga/karier", ((JSONArray) v).length()));
            else if (v instanceof JSONObject) {
                for (String prop : new String[]{"history", "logs", "entries"}) {
                    JSONArray a = ((JSONObject) v).optJSONArray(prop);
                    if (a != null && a.length() > 0) out.add(new ArchiveTarget(key, prop, "list", "Riwayat liga/karier", a.length()));
                }
            }
        }
        for (String key : keys) {
            if (!HISTORY_N.matcher(key).matches()) continue;
            JSONObject v;
            try { v = metaObject(key); } catch (JSONException e) { continue; }
            JSONObject played = v == null ? null : v.optJSONObject("played");
            if (played == null) continue;
            int c = 0;
            Iterator<String> pk = played.keys();
            while (pk.hasNext()) {
                JSONObject e = played.optJSONObject(pk.next());
                JSONObject um = e == null ? null : e.optJSONObject("user_match");
                JSONObject sim = um == null ? null : um.optJSONObject("sim");
                if (sim != null && sim.has("process")) c++;
            }
            if (c > 0) out.add(new ArchiveTarget(key, "", "process",
                    "Detail simulasi laga musim " + v.optString("season", "lama"), c));
        }
        JSONObject tables = root.optJSONObject("tables");
        JSONObject ratings = tables == null ? null : tables.optJSONObject("iml_player_ratings");
        JSONArray rr = ratings == null ? null : ratings.optJSONArray("rows");
        int cur = summary().optInt("season", 0);
        if (rr != null && cur > 3) {
            int old = 0;
            for (int i = 0; i < rr.length(); i++) {
                JSONArray r = rr.optJSONArray(i);
                if (r != null && r.optInt(1, 0) < cur - 2) old++;
            }
            if (old > 0) out.add(new ArchiveTarget("iml_player_ratings", "", "ratings",
                    "Rating per laga musim 1–" + (cur - 3), old));
        }
        return out;
    }

    /** Hanya mengizinkan cleanup bila snapshot memuat seluruh rating untuk scope tersebut. */
    private boolean hasCompleteRatingArchive(int season, JSONArray sourceRows) throws JSONException {
        JSONObject archive = metaObject("my_league_history_" + season);
        if (archive == null || archive.optInt("season", -1) != season
                || !archive.optBoolean("archived", false)
                || !archive.optBoolean("player_ratings_archived", false)) return false;
        JSONArray archivedRows = archive.optJSONArray("player_ratings");
        long competition = archive.optLong("competition", -1);
        long team = archive.optLong("team", -1);
        if (archivedRows == null || competition <= 0 || team <= 0) return false;
        JSONArray expected = MatchDay.seasonRatingRows(sourceRows, season, competition, team);
        if (expected.length() != archivedRows.length()) return false;
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        for (int i = 0; i < archivedRows.length(); i++) {
            JSONArray row = archivedRows.optJSONArray(i);
            if (row == null) return false;
            String key = row.toString();
            counts.put(key, counts.containsKey(key) ? counts.get(key) + 1 : 1);
        }
        for (int i = 0; i < expected.length(); i++) {
            JSONArray row = expected.optJSONArray(i);
            String key = row == null ? "" : row.toString();
            Integer count = counts.get(key);
            if (count == null || count <= 0) return false;
            if (count == 1) counts.remove(key); else counts.put(key, count - 1);
        }
        return counts.isEmpty();
    }

    private static boolean containsArchivedRating(JSONArray archivedRows, JSONArray sourceRow) {
        if (archivedRows == null || sourceRow == null) return false;
        String key = sourceRow.toString();
        for (int i = 0; i < archivedRows.length(); i++) {
            JSONArray archived = archivedRows.optJSONArray(i);
            if (archived != null && key.equals(archived.toString())) return true;
        }
        return false;
    }

    /** cleanArchive(): trofi, hasil musim, skuad, pemain, kontrak, keuangan tidak disentuh. */

    public int cleanArchive() throws JSONException {
        guardWrite();
        int n = 0;
        for (ArchiveTarget x : archiveReport()) {
            if ("ratings".equals(x.kind)) {
                JSONObject t = root.getJSONObject("tables").getJSONObject("iml_player_ratings");
                JSONArray rr = t.getJSONArray("rows");
                int cur = summary().optInt("season", 0);
                java.util.Set<Integer> cleanable = new java.util.HashSet<>();
                for (int i = 0; i < rr.length(); i++) {
                    JSONArray row = rr.optJSONArray(i);
                    int season = row == null ? 0 : row.optInt(1, 0);
                    if (season > 0 && season < cur - 2 && !cleanable.contains(season)
                            && hasCompleteRatingArchive(season, rr)) cleanable.add(season);
                }
                JSONArray keep = new JSONArray();
                for (int i = 0; i < rr.length(); i++) {
                    JSONArray row = rr.optJSONArray(i);
                    if (row == null) { keep.put(rr.opt(i)); continue; }
                    int season = row.optInt(1, 0);
                    if (cleanable.contains(season)) {
                        JSONObject archive = metaObject("my_league_history_" + season);
                        String scope = archive == null ? "" :
                                archive.optLong("competition", -1) + ":" + archive.optLong("team", -1);
                        JSONArray archivedRows = archive == null ? null : archive.optJSONArray("player_ratings");
                        if (scope.equals(row.optString(0, "")) && containsArchivedRating(archivedRows, row))
                            continue;
                    }
                    keep.put(row);
                }
                t.put("rows", keep);
                SaveIntegrity.mark(document, SaveIntegrity.HISTORY);
                n += x.count;
                continue;
            }
            if ("process".equals(x.kind)) {
                JSONObject v = metaObject(x.key);
                JSONObject played = v.optJSONObject("played");
                Iterator<String> pk = played.keys();
                while (pk.hasNext()) {
                    JSONObject e = played.optJSONObject(pk.next());
                    JSONObject um = e == null ? null : e.optJSONObject("user_match");
                    JSONObject sim = um == null ? null : um.optJSONObject("sim");
                    if (sim != null) sim.remove("process");
                }
                commitMeta(x.key);
                n += x.count;
                continue;
            }
            if (x.path.isEmpty()) {
                meta.put(x.key, "[]");
                metaCache.remove(x.key);
                metaRaw.remove(x.key);
                SaveIntegrity.mark(document, SaveIntegrity.HISTORY);
            } else {
                JSONObject v = metaObject(x.key);
                v.put(x.path, new JSONArray());
                commitMeta(x.key);
            }
            n += x.count;
        }
        return n;
    }

    // ------------------------------------------------------------------ susunan XI

    public static final class SquadView {
        public final JSONObject squad;
        public final JSONArray list;
        public final JSONArray order;
        public final JSONArray formation; // formation_offensive
        public final int captain;
        SquadView(JSONObject squad, JSONArray list, JSONArray order, JSONArray formation, int captain) {
            this.squad = squad; this.list = list; this.order = order; this.formation = formation; this.captain = captain;
        }
        public int slotOf(int listIndex) {
            Object v = order == null ? null : order.opt(listIndex);
            return v instanceof Number ? ((Number) v).intValue() : 255;
        }
        public String cardOf(int listIndex) {
            JSONObject e = list.optJSONObject(listIndex);
            JSONObject gid = e == null ? null : e.optJSONObject("gameplayer_id");
            return gid == null ? null : String.valueOf(gid.opt("id"));
        }
        public int listIndexOfSlot(int slot) {
            for (int k = 0; k < list.length(); k++) if (slotOf(k) == slot) return k;
            return -1;
        }
    }

    public SquadView squad() throws JSONException {
        JSONObject tables = root.optJSONObject("tables");
        JSONObject t = tables == null ? null : tables.optJSONObject("squads");
        JSONArray r = t == null ? null : t.optJSONArray("rows");
        if (r == null || r.length() == 0) throw new JSONException("Data skuad tidak ditemukan");
        JSONObject sq = new JSONObject(String.valueOf(r.getJSONArray(0).get(1)));
        JSONObject data = sq.optJSONObject("squad_data");
        if (data == null) throw new JSONException("squad_data tidak ditemukan");
        JSONArray list = data.optJSONArray("player_list");
        if (list == null) { list = new JSONArray(); data.put("player_list", list); }
        JSONObject gp = data.optJSONObject("squad_gameplan");
        JSONObject mp = gp == null ? null : gp.optJSONObject("match_plan_settings");
        JSONArray order = mp == null ? null : mp.optJSONArray("order");
        JSONArray forms = gp == null ? null : gp.optJSONArray("formation");
        JSONObject f0 = forms == null ? null : forms.optJSONObject(0);
        JSONArray fo = f0 == null ? null : f0.optJSONArray("formation_offensive");
        int cap = mp == null ? -1 : mp.optInt("captain", -1);
        return new SquadView(sq, list, order, fo == null ? new JSONArray() : fo, cap);
    }

    private void saveSquad(SquadView v) throws JSONException {
        guardWrite();
        JSONArray r = root.getJSONObject("tables").getJSONObject("squads").getJSONArray("rows");
        r.getJSONArray(0).put(1, v.squad.toString());
        SaveIntegrity.mark(document, SaveIntegrity.SQUAD);
    }

    private int ensureInSquad(SquadView v, String card) throws JSONException {
        for (int k = 0; k < v.list.length(); k++) if (card.equals(v.cardOf(k))) return k;
        int i = indexOfCard(card);
        if (i < 0) return -1;
        JSONObject p = player(i);
        JSONObject gid = new JSONObject();
        gid.put("id", Long.parseLong(card));
        gid.put("serial", serialAt(i));
        JSONObject e = new JSONObject();
        e.put("gameplayer_id", gid);
        int num = p.optInt("uniform_number", 0);
        if (num < 1 || num > 99) {
            java.util.HashSet<Integer> used = new java.util.HashSet<>();
            for (int k = 0; k < v.list.length(); k++) {
                JSONObject x = v.list.optJSONObject(k);
                if (x != null) used.add(x.optInt("uniform_number", 0));
            }
            num = 1;
            while (used.contains(num) && num < 99) num++;
        }
        e.put("uniform_number", num);
        v.list.put(e);
        while (v.order.length() < v.list.length()) v.order.put(255);
        return v.list.length() - 1;
    }

    /** gSwap(): tukar slot dua pemain (pemain di luar daftar skuad otomatis didaftarkan). */
    public String swapPlayers(String cardA, String cardB) throws JSONException {
        guardWrite();
        SquadView v = squad();
        if (v.order == null) return "Data urutan skuad tidak ditemukan di save";
        int ka = ensureInSquad(v, cardA), kb = ensureInSquad(v, cardB);
        if (ka < 0 || kb < 0) return "Gagal menambahkan pemain ke daftar skuad save.";
        while (v.order.length() < v.list.length()) v.order.put(255);
        int a = v.slotOf(ka), b = v.slotOf(kb);
        if (a == b) return "Sama-sama cadangan: tidak ada slot yang bisa ditukar";
        v.order.put(ka, b);
        v.order.put(kb, a);
        saveSquad(v);
        return null;
    }

    /** gPlace(): taruh pemain di slot; pemilik slot lama menerima slot pemain ini. */
    public String placePlayer(String card, int slot) throws JSONException {
        guardWrite();
        SquadView v = squad();
        if (v.order == null) return "Data urutan skuad tidak ditemukan di save";
        int k = ensureInSquad(v, card);
        if (k < 0) return "Gagal menambahkan pemain ke daftar skuad save.";
        while (v.order.length() < v.list.length()) v.order.put(255);
        for (int j = 0; j < v.list.length(); j++) {
            if (j != k && v.slotOf(j) == slot) { v.order.put(j, v.slotOf(k)); break; }
        }
        v.order.put(k, slot);
        saveSquad(v);
        return null;
    }

    // ------------------------------------------------------------------ editor formasi (preset & titik)

    private static JSONArray formations(SquadView v) {
        JSONObject d = v.squad.optJSONObject("squad_data");
        JSONObject gp = d == null ? null : d.optJSONObject("squad_gameplan");
        return gp == null ? null : gp.optJSONArray("formation");
    }

    public int formationPresetCount() throws JSONException {
        JSONArray f = formations(squad());
        return f == null ? 0 : f.length();
    }

    /** Salinan titik formasi preset (indeks = slot). x = kedalaman, y = lebar. */
    public JSONArray formationPoints(int preset, boolean defensive) throws JSONException {
        JSONArray f = formations(squad());
        JSONObject sel = f == null ? null : f.optJSONObject(preset);
        JSONArray pts = sel == null ? null : sel.optJSONArray(defensive ? "formation_defensive" : "formation_offensive");
        return pts == null ? new JSONArray() : new JSONArray(pts.toString());
    }

    public String formationStyle(int preset) throws JSONException {
        JSONArray f = formations(squad());
        JSONObject sel = f == null ? null : f.optJSONObject(preset);
        return sel == null ? "" : sel.optString("team_style", "");
    }

    /** Ubah satu titik formasi dan tulis kembali ke save (dengan tanda is_position_edited). */
    public void setFormationPoint(int preset, boolean defensive, int index, int x, int y) throws JSONException {
        guardWrite();
        if (x < 0 || x > 100 || y < 0 || y > 100) throw new IllegalArgumentException("Koordinat formasi harus 0–100");
        SquadView v = squad();
        JSONArray f = formations(v);
        JSONObject sel = f == null ? null : f.optJSONObject(preset);
        if (sel == null) throw new JSONException("Formasi tidak ditemukan");
        JSONArray pts = sel.optJSONArray(defensive ? "formation_defensive" : "formation_offensive");
        JSONObject pt = pts == null ? null : pts.optJSONObject(index);
        if (pt == null) throw new JSONException("Titik formasi tidak ditemukan");
        pt.put("position_x", x);
        pt.put("position_y", y);
        JSONArray edited = sel.optJSONArray("is_position_edited");
        int flag = defensive ? 1 : 0;
        if (edited != null && flag < edited.length()) edited.put(flag, "YES");
        saveSquad(v);
    }

    /** Keluarkan pemain dari susunan (slot 255). Pemain di luar daftar skuad dianggap sudah keluar. */
    public String reservePlayer(String card) throws JSONException {
        guardWrite();
        SquadView v = squad();
        if (v.order == null) return "Data urutan skuad tidak ditemukan di save";
        for (int k = 0; k < v.list.length(); k++) {
            if (card.equals(v.cardOf(k))) {
                while (v.order.length() < v.list.length()) v.order.put(255);
                v.order.put(k, 255);
                saveSquad(v);
                return null;
            }
        }
        return null;
    }

    public void setCaptainCard(String card) throws JSONException {
        guardWrite();
        SquadView v = squad();
        int k = ensureInSquad(v, card);
        if (k < 0) throw new JSONException("Pemain tidak ditemukan");
        JSONObject mp = v.squad.getJSONObject("squad_data").getJSONObject("squad_gameplan").getJSONObject("match_plan_settings");
        mp.put("captain", k);
        saveSquad(v);
    }

    // ------------------------------------------------------------------ util

    public static int clamp(int v, int min, int max) { return Math.max(min, Math.min(max, v)); }

    /** Ringkasan untuk dashboard. */
    public Map<String, String> dashboard() throws JSONException {
        Map<String, String> m = new LinkedHashMap<>();
        JSONObject s = summary();
        m.put("Musim", s.optString("season", "-"));
        m.put("Putaran", s.optInt("round", 0) + " / " + s.optInt("rounds", 0));
        m.put("Peringkat", s.optString("rank", "-"));
        m.put("Poin", s.optString("points", "-"));
        m.put("M / S / K", s.optInt("won", 0) + " / " + s.optInt("drawn", 0) + " / " + s.optInt("lost", 0));
        m.put("Tanggal game", s.optString("date", "-"));
        m.put("Jumlah pemain", String.valueOf(rows.length()));
        return Collections.unmodifiableMap(m);
    }
}
