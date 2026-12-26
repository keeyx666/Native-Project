package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Klien laga simulasi online: antrean lawan, lapor hasil, dan rank pemain. Semua hasil diverifikasi server. */
public final class NativeOnlineApiClient {
    public static final class Match {
        public final String id;
        public final boolean iAmHome;
        public final JSONObject home, away;
        public boolean live;
        public long startedMs, serverMs;
        public double secPerMin = 1.5;

        Match(String id, boolean iAmHome, JSONObject home, JSONObject away) {
            this.id = id; this.iAmHome = iAmHome; this.home = home; this.away = away;
        }
    }

    /** Keadaan laga realtime dari server: jam, menit, dan aksi pelatih baru sejak id terakhir. */
    public static final class LiveState {
        public long serverMs, startedMs;
        public double secPerMin;
        public int minute;
        public boolean finished;
        public final List<JSONObject> events = new ArrayList<>();
    }

    public static final class Row {
        public final String key, name, club;
        public final int goals, assists, matches, appearances, cleanSheets, yellowCards, redCards, saves;
        public final double rating;

        Row(String key, String name, String club, int goals, int assists, int matches, int appearances,
            int cleanSheets, int yellowCards, int redCards, int saves, double rating) {
            this.key=key; this.name=name; this.club=club; this.goals=goals; this.assists=assists; this.matches=matches;
            this.appearances=appearances; this.cleanSheets=cleanSheets; this.yellowCards=yellowCards;
            this.redCards=redCards; this.saves=saves; this.rating=rating;
        }
    }

    private final String baseUrl;

    public NativeOnlineApiClient(String apiBaseUrl) {
        NativeBackendConfig c = new NativeBackendConfig(apiBaseUrl, null);
        if (!c.hasApiEndpoint()) throw new IllegalArgumentException("Backend HTTPS belum dikonfigurasi");
        baseUrl = c.apiBaseUrl;
    }

    /** Masuk antrean. Mengembalikan laga bila lawan sudah menunggu, null bila harus menunggu. */
    public Match join(String token, JSONObject team) throws Exception {
        return join(token, team, false);
    }

    public Match join(String token, JSONObject team, boolean live) throws Exception {
        return parseMatch(request("POST", "/v1/online/queue", token, new JSONObject().put("team", team).put("live", live)));
    }

    /** Load this account's server-owned All Rank profile and official 30-player roster. */
    public JSONObject allRankProfile(String token) throws Exception {
        return request("GET", "/v1/online/all-rank/profile", token, null).optJSONObject("profile");
    }

    public JSONObject saveAllRankProfile(String token, String officialClubId) throws Exception {
        if (officialClubId == null || !officialClubId.matches("[A-Za-z0-9._:-]{1,80}"))
            throw new IllegalArgumentException("Klub resmi All Rank tidak valid");
        return request("POST", "/v1/online/all-rank/profile", token,
                new JSONObject().put("club_id", officialClubId));
    }

    /** Masuk All Rank berbasis poin kompetitif; tidak mengirim atau memotong GM. */
    public Match joinAllRank(String token, JSONArray startingXiKeys, JSONArray substituteKeys,
                             JSONObject tactics, boolean live) throws Exception {
        if (startingXiKeys == null || startingXiKeys.length() != 11 ||
                substituteKeys == null || substituteKeys.length() != 13)
            throw new IllegalArgumentException("Susunan All Rank harus 11 pemain utama dan 13 cadangan");
        JSONArray xi = new JSONArray(), bench = new JSONArray();
        for (int i=0;i<startingXiKeys.length();i++) xi.put(new JSONObject().put("k",startingXiKeys.optString(i,"")));
        for (int i=0;i<substituteKeys.length();i++) bench.put(new JSONObject().put("k",substituteKeys.optString(i,"")));
        JSONObject selection = new JSONObject().put("xi",xi).put("bench",bench);
        if(tactics!=null) selection.put("t",new JSONObject()
                .put("f",tactics.optString("f","")).put("s",tactics.optString("s","")));
        JSONObject payload = new JSONObject().put("team",selection).put("live",live)
                .put("mode","all_rank");
        return parseMatch(request("POST","/v1/online/queue",token,payload));
    }

    /**
     * Join using identity selections from the account's official server roster.
     * Only player keys are submitted; names, ratings and attributes are never sent.
     */
    /**
     * Join using identity selections from the account's official server roster.
     * Only player keys are submitted; names, ratings and attributes are never sent.
     */
    public Match joinOfficial(String token, String seasonId, JSONArray startingXiKeys,
                              JSONArray substituteKeys, JSONObject tactics, boolean live) throws Exception {
        JSONObject roster = leagueRoster(token, seasonId);
        JSONArray officialPlayers = roster.optJSONArray("players");
        if (officialPlayers == null || officialPlayers.length() != 30 ||
                startingXiKeys == null || startingXiKeys.length() != 11 ||
                substituteKeys == null || substituteKeys.length() != 13) {
            throw new IllegalArgumentException("Roster resmi atau susunan 11+13 tidak valid");
        }
        java.util.HashSet<String> allowed = new java.util.HashSet<>();
        for (int i = 0; i < officialPlayers.length(); i++) {
            JSONObject row = officialPlayers.optJSONObject(i);
            if (row == null) throw new IllegalArgumentException("Snapshot roster resmi rusak");
            String card = row.optString("card_id", ""), serial = row.optString("serial_id", "");
            if (card.isEmpty() || serial.isEmpty()) throw new IllegalArgumentException("Identitas pemain resmi tidak valid");
            allowed.add(card + ":" + serial);
        }
        java.util.HashSet<String> selected = new java.util.HashSet<>();
        JSONArray xi = new JSONArray(), bench = new JSONArray();
        for (int i = 0; i < startingXiKeys.length(); i++) {
            String key = startingXiKeys.optString(i, "");
            if (!allowed.contains(key) || !selected.add(key)) throw new IllegalArgumentException("Starting XI bukan bagian roster resmi");
            xi.put(new JSONObject().put("k", key));
        }
        for (int i = 0; i < substituteKeys.length(); i++) {
            String key = substituteKeys.optString(i, "");
            if (!allowed.contains(key) || !selected.add(key)) throw new IllegalArgumentException("Cadangan bukan bagian roster resmi");
            bench.put(new JSONObject().put("k", key));
        }
        JSONObject selection = new JSONObject().put("xi", xi).put("bench", bench);
        if (tactics != null) selection.put("t", new JSONObject()
                .put("f", tactics.optString("f", ""))
                .put("s", tactics.optString("s", "")));
        return join(token, selection, live);
    }

    public LiveState liveState(String token, String matchId, long since) throws Exception {
        checkId(matchId);
        JSONObject j = request("GET", "/v1/online/live/" + matchId + "?since=" + Math.max(0, since), token, null);
        LiveState st = new LiveState();
        st.serverMs = j.optLong("server_ms"); st.startedMs = j.optLong("started_ms");
        st.secPerMin = j.optDouble("seconds_per_minute", 1.5);
        st.minute = j.optInt("minute"); st.finished = j.optBoolean("finished");
        JSONArray a = j.optJSONArray("events");
        for (int i = 0; a != null && i < a.length(); i++) { JSONObject e = a.optJSONObject(i); if (e != null) st.events.add(e); }
        return st;
    }

    /** Kirim aksi pelatih: {kind:"T",formation,style} atau {kind:"S",out,in}. Balasan memuat menit berlaku. */
    public JSONObject action(String token, String matchId, JSONObject action) throws Exception {
        checkId(matchId);
        return request("POST", "/v1/online/live/" + matchId + "/action", token, action);
    }

    private static void checkId(String id) {
        if (id == null || !id.matches("[0-9a-fA-F-]{36}")) throw new IllegalArgumentException("ID laga tidak valid");
    }

    public Match poll(String token) throws Exception {
        return parseMatch(request("GET", "/v1/online/queue", token, null));
    }

    public void leave(String token) throws Exception {
        request("DELETE", "/v1/online/queue", token, null);
    }

    /** Lapor gol laga. Balasan: waiting | done | void. */
    public String report(String token, String matchId, JSONArray goals) throws Exception {
        if (matchId == null || !matchId.matches("[0-9a-fA-F-]{36}")) throw new IllegalArgumentException("ID laga tidak valid");
        return request("POST", "/v1/online/matches/" + matchId + "/result", token, new JSONObject().put("goals", goals)).optString("status", "waiting");
    }

    /** Finalisasi server-authoritative untuk matchmaking non-Live maupun Live. */
    public JSONObject reportServerResult(String token, String matchId) throws Exception {
        checkId(matchId);
        return request("POST", "/v1/online/matches/" + matchId + "/result", token,
                new JSONObject().put("protocol_version", 1));
    }

    /** Alias yang mempertahankan nama API yang sudah dipakai layar Live Match. */
    public JSONObject reportLive(String token, String matchId) throws Exception {
        return reportServerResult(token, matchId);
    }


    /** Katalog klub resmi untuk onboarding Full Online. */
    public JSONArray onlineCatalogClubs(String token) throws Exception {
        return request("GET", "/v1/online/catalog/clubs", token, null).optJSONArray("clubs");
    }

    /** Katalog pemain resmi untuk klub yang dipilih; server hanya mengembalikan pemain klub itu. */
    public JSONObject officialPlayers(String token, String clubId, String query) throws Exception {
        if (clubId == null || !clubId.matches("[A-Za-z0-9._:-]{1,80}"))
            throw new IllegalArgumentException("Klub resmi belum dipilih");
        String path = "/v1/online/catalog/players?club_id=" + URLEncoder.encode(clubId, "UTF-8");
        if (query != null && !query.trim().isEmpty()) path += "&q=" + URLEncoder.encode(query.trim(), "UTF-8");
        return request("GET", path, token, null);
    }

    /** Registrasi kompatibilitas: server membentuk roster resmi otomatis dari klub. */
    public JSONObject registerLeague(String token, String clubId, String clubName) throws Exception {
        if (clubId == null || clubId.trim().isEmpty() || clubName == null || clubName.trim().isEmpty())
            throw new IllegalArgumentException("Klub resmi belum dipilih");
        return request("POST", "/v1/online/leagues/register", token,
                new JSONObject().put("club_id", clubId.trim()).put("club_name", clubName.trim()));
    }

    /** Registrasi Full Online: 30 pemain skuad, 11 starter + 13 cadangan dari katalog resmi. */
    public JSONObject registerLeague(String token, String clubId, String clubName,
                                      JSONArray squadPlayerKeys, JSONArray matchdayPlayerKeys) throws Exception {
        if (clubId == null || clubId.trim().isEmpty() || clubName == null || clubName.trim().isEmpty() ||
                squadPlayerKeys == null || squadPlayerKeys.length() != 30 ||
                matchdayPlayerKeys == null || matchdayPlayerKeys.length() != 24) {
            throw new IllegalArgumentException("Pilih klub, 30 pemain, serta 11 starter dan 13 cadangan.");
        }
        java.util.HashSet<String> squad = new java.util.HashSet<>();
        for (int i = 0; i < squadPlayerKeys.length(); i++) {
            String key = squadPlayerKeys.optString(i, "");
            if (!key.matches("[A-Za-z0-9._:-]{1,160}:[0-9]{1,20}") || !squad.add(key))
                throw new IllegalArgumentException("Skuad berisi identitas pemain tidak valid atau duplikat.");
        }
        java.util.HashSet<String> matchday = new java.util.HashSet<>();
        for (int i = 0; i < matchdayPlayerKeys.length(); i++) {
            String key = matchdayPlayerKeys.optString(i, "");
            if (!squad.contains(key) || !matchday.add(key))
                throw new IllegalArgumentException("Pemain pertandingan harus unik dan berasal dari skuad 30 pemain.");
        }
        return request("POST", "/v1/online/leagues/register", token,
                new JSONObject().put("club_id", clubId.trim()).put("club_name", clubName.trim())
                        .put("squad_player_keys", squadPlayerKeys)
                        .put("matchday_player_keys", matchdayPlayerKeys));
    }

    public JSONObject myLeagues(String token) throws Exception {
        return request("GET", "/v1/online/leagues/mine", token, null);
    }
    public JSONObject leagueFixtures(String token, String seasonId) throws Exception {
        checkId(seasonId);
        return request("GET", "/v1/online/leagues/fixtures?season_id=" + seasonId, token, null);
    }
    /** Roster Online milik akun dari snapshot server; tidak membaca save Offline. */
    public JSONObject leagueRoster(String token, String seasonId) throws Exception {
        checkId(seasonId);
        return request("GET", "/v1/online/leagues/roster?season_id=" + seasonId, token, null);
    }
    public JSONObject leagueStandings(String token, String seasonId) throws Exception {
        checkId(seasonId);
        return request("GET", "/v1/online/leagues/standings?season_id=" + seasonId, token, null);
    }
    public JSONObject leagueMovements(String token, String seasonId) throws Exception {
        checkId(seasonId);
        return request("GET", "/v1/online/leagues/movements?season_id=" + seasonId, token, null);
    }
    public JSONObject leagueStats(String token) throws Exception {
        return request("GET", "/v1/online/leagues/stats", token, null);
    }

    /** Laporan akhir musim hanya untuk anggota musim yang diminta. */
    public JSONObject leagueSeasonReport(String token, String seasonId) throws Exception {
        checkId(seasonId);
        return request("GET", "/v1/online/leagues/stats?season_id=" + seasonId, token, null);
    }
    /** Riwayat transfer resmi yang dicatat server untuk musim anggota. */
    public JSONArray leagueTransfers(String token, String seasonId) throws Exception {
        checkId(seasonId);
        return request("GET", "/v1/online/leagues/transfers?season_id=" + seasonId, token, null).optJSONArray("transfers");
    }
    public JSONArray leaguePlayerTransfers(String token, String seasonId, String playerKey) throws Exception {
        checkId(seasonId);
        if (playerKey == null || playerKey.trim().isEmpty() || playerKey.length() > 180) throw new IllegalArgumentException("ID pemain tidak valid");
        return request("GET", "/v1/online/leagues/transfers?season_id=" + seasonId + "&player_key=" + URLEncoder.encode(playerKey, "UTF-8"), token, null).optJSONArray("transfers");
    }
    /** Daftar penawaran transfer masuk untuk klub pada musim terpilih. */
    public JSONArray incomingLeagueTransferOffers(String token, String seasonId) throws Exception {
        checkId(seasonId);
        return request("GET", "/v1/online/leagues/transfers/offers?season_id=" + seasonId, token, null).optJSONArray("offers");
    }
    /** Mengajukan transfer; skuad tidak berubah sampai klub tujuan menyetujui. */
    public JSONObject proposeLeagueTransfer(String token, String seasonId, long targetAccount, String playerKey, long transferFee) throws Exception {
        checkId(seasonId);
        if (targetAccount <= 0 || playerKey == null || playerKey.trim().isEmpty() || playerKey.length() > 180 || transferFee < 0 || transferFee > 1000000000L) throw new IllegalArgumentException("Data transfer tidak valid");
        JSONObject payload = new JSONObject(); payload.put("season_id", seasonId); payload.put("to_account", targetAccount); payload.put("player_key", playerKey); payload.put("transfer_fee", transferFee);
        return request("POST", "/v1/online/leagues/transfers/propose", token, payload);
    }
    public JSONObject leagueTransferBudget(String token, String seasonId) throws Exception { checkId(seasonId); return request("GET", "/v1/online/leagues/transfers/budget?season_id=" + seasonId, token, null); }
    /** Ringkasan kontrak dan payroll mingguan klub online. */
    public JSONObject leagueContracts(String token, String seasonId) throws Exception {
        checkId(seasonId);
        return request("GET", "/v1/online/leagues/contracts?season_id=" + seasonId, token, null);
    }
    /** Daftar kontrak yang segera habis atau sudah habis pada musim online terpilih. */
    public JSONObject leagueContractAlerts(String token, String seasonId) throws Exception {
        checkId(seasonId);
        return request("GET", "/v1/online/leagues/contracts/alerts?season_id=" + seasonId, token, null);
    }
    /** Menandatangani atau memperbarui kontrak pemain milik klub; server menegakkan batas gaji. */
    public JSONObject signLeaguePlayerContract(String token, String seasonId, String playerKey, long weeklyWage, int weeksRemaining) throws Exception {
        checkId(seasonId);
        if (playerKey == null || playerKey.trim().isEmpty() || playerKey.length() > 180 || weeklyWage < 0 || weeklyWage > 1000000000L || weeksRemaining < 1 || weeksRemaining > 260) throw new IllegalArgumentException("Data kontrak tidak valid");
        JSONObject payload = new JSONObject(); payload.put("season_id", seasonId); payload.put("player_key", playerKey); payload.put("weekly_wage", weeklyWage); payload.put("weeks_remaining", weeksRemaining);
        return request("POST", "/v1/online/leagues/contracts/sign", token, payload);
    }
    /** Memperpanjang kontrak; validasi kepemilikan dan batas gaji tetap dilakukan server. */
    public JSONObject renewLeaguePlayerContract(String token, String seasonId, String playerKey, long weeklyWage, int weeksRemaining) throws Exception {
        checkId(seasonId);
        if (playerKey == null || playerKey.trim().isEmpty() || playerKey.length() > 180 || weeklyWage < 0 || weeklyWage > 1000000000L || weeksRemaining < 1 || weeksRemaining > 260) throw new IllegalArgumentException("Data perpanjangan kontrak tidak valid");
        JSONObject payload = new JSONObject(); payload.put("season_id", seasonId); payload.put("player_key", playerKey); payload.put("weekly_wage", weeklyWage); payload.put("weeks_remaining", weeksRemaining);
        return request("POST", "/v1/online/leagues/contracts/renew", token, payload);
    }
    /** Keputusan transfer oleh klub tujuan; server memperbarui kedua skuad secara atomik. */
    public JSONObject resolveLeagueTransfer(String token, String offerId, boolean accept) throws Exception {
        checkId(offerId);
        JSONObject payload = new JSONObject(); payload.put("offer_id", offerId); payload.put("decision", accept ? "accept" : "reject");
        return request("POST", "/v1/online/leagues/transfers/resolve", token, payload);
    }

    /** Global All Rank leaderboard; month format YYYY-MM, empty for current WIB month. */
    public JSONObject allRankLeaderboard(String token, String month) throws Exception {
        String path = "/v1/online/all-rank";
        if (month != null && !month.trim().isEmpty()) {
            if (!month.trim().matches("\\d{4}-(0[1-9]|1[0-2])"))
                throw new IllegalArgumentException("Bulan All Rank tidak valid");
            path += "?month=" + URLEncoder.encode(month.trim(), "UTF-8");
        }
        return request("GET", path, token, null);
    }

    public JSONArray rankSeasons(String token, int division) throws Exception {
        String path = "/v1/online/rank/seasons";
        if (division > 0) path += "?division=" + division;
        return request("GET", path, token, null).optJSONArray("seasons");
    }

    public JSONObject playerProfile(String token, String playerKey) throws Exception {
        if (playerKey == null || playerKey.isEmpty() || playerKey.length() > 180) throw new IllegalArgumentException("ID pemain tidak valid");
        return request("GET", "/v1/online/rank/player?key=" + URLEncoder.encode(playerKey, "UTF-8"), token, null).optJSONObject("player");
    }

    public JSONObject clubProfile(String token, String clubName, int division, String seasonId) throws Exception {
        if (clubName == null || clubName.trim().isEmpty() || clubName.length() > 80) throw new IllegalArgumentException("Nama klub tidak valid");
        String path = "/v1/online/rank/club?name=" + URLEncoder.encode(clubName.trim(), "UTF-8");
        if (division > 0) path += "&division=" + division;
        if (seasonId != null && !seasonId.trim().isEmpty()) path += "&season_id=" + URLEncoder.encode(seasonId.trim(), "UTF-8");
        return request("GET", path, token, null);
    }

    /** sort: goals | assists | rating | appearances | clean_sheets | saves | yellow_cards | red_cards. */
    public List<Row> rank(String token, String sort) throws Exception { return rank(token, sort, ""); }

    public List<Row> rank(String token, String sort, String query) throws Exception { return rank(token,sort,query,0,""); }

    public List<Row> rank(String token, String sort, String query, int division, String seasonId) throws Exception {
        String path = "/v1/online/rank?sort=" + URLEncoder.encode(sort, "UTF-8") + "&q=" + URLEncoder.encode(query == null ? "" : query.trim(), "UTF-8");
        if(division>0) path += "&division="+division;
        if(seasonId!=null&&!seasonId.trim().isEmpty()) path += "&season_id="+URLEncoder.encode(seasonId.trim(),"UTF-8");
        JSONObject j = request("GET", path, token, null);
        JSONArray a = j.optJSONArray("players");
        List<Row> out = new ArrayList<>();
        for (int i = 0; a != null && i < a.length() && i < 50; i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            out.add(new Row(x.optString("key", ""), x.optString("name", "?"), x.optString("club", ""),
                x.optInt("goals"), x.optInt("assists"), x.optInt("matches"), x.optInt("appearances"),
                x.optInt("clean_sheets"), x.optInt("yellow_cards"), x.optInt("red_cards"), x.optInt("saves"),
                x.optDouble("rating", 0)));
        }
        return out;
    }

    private static Match parseMatch(JSONObject j) {
        if (!"matched".equals(j.optString("status"))) return null;
        JSONObject m = j.optJSONObject("match");
        if (m == null || m.optJSONObject("home") == null || m.optJSONObject("away") == null) throw new IllegalStateException("Data laga online tidak valid");
        Match r = new Match(m.optString("id"), m.optBoolean("i_am_home"), m.optJSONObject("home"), m.optJSONObject("away"));
        r.live = m.optBoolean("live");
        r.startedMs = m.optLong("started_ms"); r.serverMs = m.optLong("server_ms"); r.secPerMin = m.optDouble("seconds_per_minute", 1.5);
        return r;
    }

    /** Register token FCM perangkat untuk push notification server. */
    public JSONObject registerPushToken(String sessionToken, String fcmToken) throws Exception {
        if (fcmToken == null || fcmToken.trim().length() < 40 || fcmToken.length() > 4096) throw new IllegalArgumentException("Token notifikasi tidak valid");
        return request("POST", "/v1/notifications/push/register", sessionToken,
                new JSONObject().put("token", fcmToken).put("platform", "android"));
    }

    /** Nonaktifkan token saat pengguna logout atau menonaktifkan push. */
    public JSONObject unregisterPushToken(String sessionToken, String fcmToken) throws Exception {
        if (fcmToken == null || fcmToken.trim().length() < 40 || fcmToken.length() > 4096) throw new IllegalArgumentException("Token notifikasi tidak valid");
        return request("DELETE", "/v1/notifications/push/register", sessionToken, new JSONObject().put("token", fcmToken));
    }

    String syncLanguage(String token, String language, boolean replace) throws Exception {
        JSONObject input = new JSONObject().put("language", language).put("replace", replace);
        return request("POST", "/v1/account/language", token, input).getString("language");
    }

    private JSONObject request(String method, String path, String token, JSONObject payload) throws Exception {
        if (token == null || token.trim().isEmpty() || token.length() > 8192) throw new IllegalArgumentException("Sesi akun tidak valid");
        HttpURLConnection c = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        try {
            c.setRequestMethod(method);
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("Authorization", "Bearer " + token);
            if (payload != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream o = c.getOutputStream()) { o.write(payload.toString().getBytes(StandardCharsets.UTF_8)); }
            }
            int code = c.getResponseCode();
            InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
            if (in == null) throw new IllegalStateException("Backend tidak memberikan respons");
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n, total = 0;
            try (InputStream s = in) {
                while ((n = s.read(buf)) != -1) {
                    total += n;
                    if (total > 262144) throw new IllegalStateException("Respons backend terlalu besar");
                    b.write(buf, 0, n);
                }
            }
            JSONObject j = new JSONObject(new String(b.toByteArray(), StandardCharsets.UTF_8));
            if (code < 200 || code >= 300) {
                String e = j.optString("error", "");
                if ("unauthorized".equals(e)) throw new IllegalStateException("Sesi akun berakhir. Login kembali.");
                if ("too_late".equals(e)) throw new IllegalStateException("Terlalu dekat dengan akhir laga.");
                if ("invalid_action".equals(e)) throw new IllegalStateException("Aksi tidak valid (pemain/taktik tidak sah atau jatah ganti habis).");
                if ("invalid_team".equals(e)) throw new IllegalStateException("Susunan utama belum layak untuk laga online.");
                if ("master_roster_and_club_required".equals(e)) throw new IllegalStateException("Data klub dan skuad Master League wajib diisi.");
                if ("canonical_catalog_unavailable".equals(e)) throw new IllegalStateException("Database pemain resmi KeeyX belum tersedia. Pendaftaran belum dibuka.");
                if ("canonical_player_baseline_missing".equals(e)) throw new IllegalStateException("Ada pemain skuad yang belum memiliki data resmi untuk kompetisi online.");
                if ("roster_or_baseline_invalid".equals(e)) throw new IllegalStateException("Jumlah atau format skuad Master League tidak valid.");
                if ("already_registered".equals(e)) throw new IllegalStateException("Akun sudah terdaftar di liga aktif.");
                throw new IllegalStateException("Permintaan laga online gagal (HTTP " + code + ").");
            }
            return j;
        } finally {
            c.disconnect();
        }
    }
}
