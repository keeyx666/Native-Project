package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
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
        public final String name, club;
        public final int goals, assists, matches;
        public final double rating;

        Row(String name, String club, int goals, int assists, int matches, double rating) {
            this.name = name; this.club = club; this.goals = goals; this.assists = assists; this.matches = matches; this.rating = rating;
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

    /** sort: goals | assists | rating. */
    public List<Row> rank(String token, String sort) throws Exception {
        JSONObject j = request("GET", "/v1/online/rank?sort=" + sort, token, null);
        JSONArray a = j.optJSONArray("players");
        List<Row> out = new ArrayList<>();
        for (int i = 0; a != null && i < a.length() && i < 50; i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            out.add(new Row(x.optString("name", "?"), x.optString("club", ""), x.optInt("goals"), x.optInt("assists"), x.optInt("matches"), x.optDouble("rating", 0)));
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
                throw new IllegalStateException("Permintaan laga online gagal (HTTP " + code + ").");
            }
            return j;
        } finally {
            c.disconnect();
        }
    }
}
