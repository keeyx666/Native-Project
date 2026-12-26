package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tanding lokal (persahabatan) antar dua HP di Wi-Fi / hotspot yang sama.
 *
 * Protokol "keeyx-local-1", satu baris JSON per pesan lewat TCP port {@link #PORT}:
 *   1. kedua pihak mengirim "hello": {v, model, club, clubId, coach, nonce, xi:[{k,g,ca,n}]}
 *   2. seed = mix(nonceTuanRumah ^ mix(nonceTamu)) → tidak ada satu pihak yang bisa menentukan hasil sendiri
 *   3. kedua pihak menghitung MatchEngine.play(xiTuanRumah, xiTamu, seed) lalu saling kirim "score" untuk dicocokkan
 * Tuan rumah mengumumkan diri lewat UDP broadcast port {@link #DISCOVERY_PORT}: "KEEYX1|nama|port".
 * Save tidak diubah.
 */
public final class LocalMatch {
    public static final int PORT = 47123, DISCOVERY_PORT = 47124, VERSION = 3;
    static final String TAG = "KEEYX1";

    public interface Listener {
        void status(String message);
        void done(Outcome outcome);
        void failed(String message);
    }

    public static final class Outcome {
        public JSONObject home, away;
        public boolean iAmHome, verified;
        public MatchEngine.Result result;
        public List<MatchEngine.Player> homeXi, awayXi;
        public Tactics homeT, awayT;
        public final Map<String, String> names = new HashMap<>();

        public String name(String key) {
            String n = key == null ? null : names.get(key);
            return n == null ? "-" : n;
        }
    }

    public static final class Host {
        public final String address, name;
        public final int port;

        Host(String address, String name, int port) {
            this.address = address;
            this.name = name;
            this.port = port;
        }
    }

    private volatile boolean cancelled;
    private volatile ServerSocket server;
    private volatile Socket socket;
    private volatile DatagramSocket udp;

    // ------------------------------------------------------------------ data tim

    /** Paket tim dari save: 11 pemain utama + nama klub. */
    public static JSONObject teamPayload(NativeCareerRepository repo, String clubName, long clubId, String coach) throws JSONException {
        return teamPayload(repo, clubName, clubId, coach, null);
    }

    /** Sama, plus taktik (formasi, gaya, kebugaran, rencana pergantian) agar laga di kedua HP identik. */
    public static JSONObject teamPayload(NativeCareerRepository repo, String clubName, long clubId, String coach, Tactics tactics) throws JSONException {
        return teamPayload(repo, clubName, clubId, coach, tactics, false);
    }

    /** online = true: kekuatan pemain dari nilai ASLI (Match Online / tanding lokal), bukan hasil editor. */
    public static JSONObject teamPayload(NativeCareerRepository repo, String clubName, long clubId, String coach, Tactics tactics, boolean online) throws JSONException {
        JSONArray xi = new JSONArray();
        for (int i : MatchDay.xiIndexes(repo)) {
            MatchEngine.Player p = MatchDay.enginePlayer(repo, i, online);
            xi.put(new JSONObject().put("k", p.key).put("g", p.group).put("ca", Math.round(p.ca))
                    .put("n", repo.displayName(i)).put("profile", p.profile.toWire()));
        }
        if (xi.length() < 7) throw new IllegalStateException("Susunan utama belum lengkap (minimal 7 pemain).");
        JSONArray bench = new JSONArray();
        for (int i : MatchDay.benchIndexes(repo)) {
            if (bench.length() >= 12) break;
            MatchEngine.Player p = MatchDay.enginePlayer(repo, i, online);
            bench.put(new JSONObject().put("k", p.key).put("g", p.group).put("ca", Math.round(p.ca))
                    .put("n", repo.displayName(i)).put("profile", p.profile.toWire()));
        }
        JSONObject o = new JSONObject();
        o.put("bench", bench);
        o.put("v", VERSION);
        o.put("model", MatchEngine.MODEL);
        o.put("club", clubName == null ? "Klub" : clubName);
        o.put("clubId", clubId);
        o.put("coach", coach == null ? "" : coach);
        o.put("xi", xi);
        o.put("base", online);
        if (tactics != null) o.put("t", tacticsJson(tactics, repo));
        return o;
    }

    static JSONObject tacticsJson(Tactics t, NativeCareerRepository repo) throws JSONException {
        JSONArray subs = new JSONArray();
        for (Stamina.Sub sb : t.subs) {
            String name = "?";
            if (repo != null) {
                try {
                    for (int i = 0; i < repo.playerCount(); i++)
                        if (sb.in.key.equals("c" + repo.cardAt(i))) { name = repo.displayName(i); break; }
                } catch (Exception ignored) { }
            }
            subs.put(new JSONObject().put("m", sb.minute).put("out", sb.outKey)
                    .put("in", new JSONObject().put("k", sb.in.key).put("g", sb.in.group).put("ca", Math.round(sb.in.ca)).put("n", name).put("profile", sb.in.profile.toWire())));
        }
        return new JSONObject().put("f", t.formation).put("s", t.style).put("c", Math.round(t.coach))
                .put("fit", t.fitness).put("subs", subs);
    }

    /**
     * Pemeriksaan struktur paket P2P. Ini menolak data rusak/duplikat, tetapi bukan autentikasi
     * roster: tanpa tanda tangan server, lawan tetap dapat mengirim skuad buatan sendiri.
     */
    static void validateTeamPayload(JSONObject team) {
        if (team == null) throw new IllegalArgumentException("Paket tim kosong.");
        JSONArray xi = team.optJSONArray("xi"), bench = team.optJSONArray("bench");
        if (xi == null || xi.length() < 7 || xi.length() > 11)
            throw new IllegalArgumentException("Paket harus berisi 7–11 pemain utama.");
        if (bench == null || bench.length() > 13)
            throw new IllegalArgumentException("Daftar cadangan harus berisi maksimal 13 pemain.");
        java.util.Set<String> keys = new java.util.HashSet<>();
        validatePlayers(xi, keys, "utama");
        validatePlayers(bench, keys, "cadangan");
        String club = team.optString("club", "");
        if (club.length() > 40) throw new IllegalArgumentException("Nama klub terlalu panjang.");
    }

    private static void validatePlayers(JSONArray players, java.util.Set<String> keys, String label) {
        for (int i = 0; i < players.length(); i++) {
            JSONObject p = players.optJSONObject(i);
            if (p == null) throw new IllegalArgumentException("Data pemain " + label + " tidak valid.");
            String key = p.optString("k", "").trim(), group = p.optString("g", "");
            double ca = p.optDouble("ca", Double.NaN);
            if (key.isEmpty() || key.length() > 80 || !keys.add(key))
                throw new IllegalArgumentException("ID pemain " + label + " kosong atau duplikat.");
            if (!"GK".equals(group) && !"DF".equals(group) && !"MF".equals(group) && !"FW".equals(group))
                throw new IllegalArgumentException("Posisi pemain " + label + " tidak valid.");
            if (Double.isNaN(ca) || Double.isInfinite(ca) || ca < 0 || ca > 400)
                throw new IllegalArgumentException("Nilai pemain " + label + " di luar batas.");
            if (p.optString("n", "").length() > 80)
                throw new IllegalArgumentException("Nama pemain terlalu panjang.");
            JSONObject profile = p.optJSONObject("profile");
            if (profile != null && !MatchPlayerProfile.EMPTY.isValidWire(profile))
                throw new IllegalArgumentException("Profil atribut, skill, atau gaya bermain tidak valid.");
        }
    }

    /** Bangun Tactics dari paket lawan. Bonus manajer tidak berlaku di Match Online/Tanding Lokal. */
    static Tactics tacticsOf(JSONObject team, String prefix, List<MatchEngine.Player> xi,
                             List<MatchEngine.Player> bench, Map<String, String> names) {
        JSONObject j = team.optJSONObject("t");
        if (j == null) return null;
        Tactics t = new Tactics(j.optString("f"), j.optString("s"), 0);
        java.util.Map<String, MatchEngine.Player> benchByKey = new java.util.HashMap<>();
        java.util.Set<String> xiKeys = new java.util.HashSet<>(), usedOut = new java.util.HashSet<>(), usedIn = new java.util.HashSet<>();
        for (MatchEngine.Player p : xi) xiKeys.add(p.key);
        for (MatchEngine.Player p : bench) {
            if (p != null && !xiKeys.contains(p.key) && !benchByKey.containsKey(p.key)) benchByKey.put(p.key, p);
        }
        List<Stamina.Sub> plan = new ArrayList<>();
        JSONArray subs = j.optJSONArray("subs");
        for (int i = 0; subs != null && i < subs.length() && plan.size() < Stamina.MAX_SUBS; i++) {
            JSONObject s = subs.optJSONObject(i);
            if (s == null) continue;
            JSONObject incoming = s.optJSONObject("in");
            if (incoming == null) continue;
            String out = prefix + s.optString("out"), inKey = prefix + incoming.optString("k");
            MatchEngine.Player in = benchByKey.get(inKey);
            int minute = s.optInt("m", 60);
            if (!xiKeys.contains(out) || in == null || minute < 1 || minute > 89
                    || usedOut.contains(out) || usedIn.contains(inKey)) continue;
            usedOut.add(out);
            usedIn.add(inKey);
            plan.add(new Stamina.Sub(minute, out, in));
        }
        // Hitung ulang dari pemain cadangan tepercaya; jangan menerima fitness/CA/posisi kiriman lawan.
        return t.withPlan(Stamina.fitness(xi, bench, plan, t.drain()), plan);
    }

    static List<MatchEngine.Player> players(JSONObject team, String prefix, Map<String, String> names) {
        List<MatchEngine.Player> out = new ArrayList<>();
        JSONArray xi = team.optJSONArray("xi");
        if (xi == null) return out;
        for (int i = 0; i < xi.length() && out.size() < 11; i++) {
            JSONObject p = xi.optJSONObject(i);
            if (p == null) continue;
            String key = prefix + p.optString("k", "p" + i);
            String g = p.optString("g", "MF");
            if (!"GK".equals(g) && !"DF".equals(g) && !"MF".equals(g) && !"FW".equals(g)) g = "MF";
            out.add(new MatchEngine.Player(key, g, p.optDouble("ca", 100),
                    MatchPlayerProfile.fromWire(p.optJSONObject("profile"))));
            names.put(key, p.optString("n", "?"));
        }
        return out;
    }

    static List<MatchEngine.Player> benchPlayers(JSONObject team, String prefix, Map<String, String> names) {
        List<MatchEngine.Player> out = new ArrayList<>();
        JSONArray bench = team.optJSONArray("bench");
        for (int i = 0; bench != null && i < bench.length() && out.size() < 13; i++) {
            JSONObject p = bench.optJSONObject(i);
            if (p == null) continue;
            String key = prefix + p.optString("k", "b" + i);
            String group = p.optString("g", "MF");
            if (!"GK".equals(group) && !"DF".equals(group) && !"MF".equals(group) && !"FW".equals(group)) group = "MF";
            out.add(new MatchEngine.Player(key, group, p.optDouble("ca", 100),
                    MatchPlayerProfile.fromWire(p.optJSONObject("profile"))));
            names.put(key, p.optString("n", "?"));
        }
        return out;
    }

    static long seedOf(long hostNonce, long guestNonce) {
        return MatchEngine.mix(hostNonce ^ MatchEngine.mix(guestNonce));
    }

    /** Hitung laga dari dua paket (sama persis di kedua HP). */
    public static Outcome resolve(JSONObject home, JSONObject away, boolean iAmHome) {
        validateTeamPayload(home);
        validateTeamPayload(away);
        Outcome o = new Outcome();
        o.home = home;
        o.away = away;
        o.iAmHome = iAmHome;
        List<MatchEngine.Player> h = players(home, "h:", o.names), a = players(away, "a:", o.names);
        o.homeXi = h;
        o.awayXi = a;
        List<MatchEngine.Player> hb = benchPlayers(home, "h:", o.names);
        List<MatchEngine.Player> ab = benchPlayers(away, "a:", o.names);
        o.homeT = tacticsOf(home, "h:", h, hb, o.names);
        o.awayT = tacticsOf(away, "a:", a, ab, o.names);
        o.result = MatchEngine.play(h, a, seedOf(home.optLong("nonce"), away.optLong("nonce")), o.homeT, o.awayT);
        return o;
    }

    /** Digest untuk membandingkan hasil kedua perangkat; bukan tanda tangan/otorisasi roster. */
    static String scoreLine(MatchEngine.Result r) {
        StringBuilder b = new StringBuilder().append(r.home).append('|').append(r.away);
        for (MatchEngine.Goal g : r.goals) {
            b.append('|').append(g.side).append(':').append(g.minute).append(':')
                    .append(g.scorer == null ? "" : g.scorer).append(':')
                    .append(g.assist == null ? "" : g.assist);
        }
        return sha256(b.toString());
    }

    static String tacticsLine(Outcome o) {
        StringBuilder b = new StringBuilder();
        appendTactics(b, o.homeT);
        b.append('/');
        appendTactics(b, o.awayT);
        return sha256(b.toString());
    }

    private static void appendTactics(StringBuilder b, Tactics t) {
        if (t == null) { b.append('-'); return; }
        b.append(t.formation).append('|').append(t.style).append('|').append(t.coach)
                .append('|').append(t.fitness);
        for (Stamina.Sub sub : t.subs) {
            b.append('|').append(sub.minute).append(':').append(sub.outKey).append(':')
                    .append(sub.in.key).append(':').append(sub.in.group).append(':').append(sub.in.ca);
        }
    }

    private static String sha256(String value) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte v : digest) hex.append(String.format(java.util.Locale.ROOT, "%02x", v & 0xff));
            return hex.toString();
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 tidak tersedia.", e);
        }
    }

    // ------------------------------------------------------------------ jaringan

    public void cancel() {
        cancelled = true;
        close(server);
        close(socket);
        if (udp != null) udp.close();
    }

    /** Jadi tuan rumah: tunggu satu lawan, lalu tanding. Berjalan di thread sendiri. */
    public void host(final JSONObject team, final Listener l) {
        new Thread(() -> {
            try {
                server = new ServerSocket();
                server.setReuseAddress(true);
                server.bind(new InetSocketAddress(PORT));
                server.setSoTimeout(1000);
                startBeacon(team.optString("club"));
                l.status("Menunggu lawan… IP kamu " + localIp() + ":" + PORT);
                Socket s = null;
                while (!cancelled && s == null) {
                    try { s = server.accept(); } catch (SocketTimeoutException ignored) { }
                }
                if (cancelled) return;
                socket = s;
                if (udp != null) udp.close();
                l.done(play(s, team, true, l));
            } catch (Exception e) {
                if (!cancelled) l.failed(message(e));
            } finally {
                close(server);
                close(socket);
                if (udp != null) udp.close();
            }
        }, "keeyx-host").start();
    }

    /** Gabung ke tuan rumah di alamat tertentu. */
    public void join(final String address, final JSONObject team, final Listener l) {
        new Thread(() -> {
            try {
                l.status("Menghubungkan ke " + address + "…");
                Socket s = new Socket();
                socket = s;
                s.connect(new InetSocketAddress(address, PORT), 8000);
                l.done(play(s, team, false, l));
            } catch (Exception e) {
                if (!cancelled) l.failed(message(e));
            } finally {
                close(socket);
            }
        }, "keeyx-join").start();
    }

    Outcome play(Socket s, JSONObject team, boolean isHost, Listener l) throws Exception {
        s.setSoTimeout(20000);
        s.setTcpNoDelay(true);
        BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
        OutputStream out = s.getOutputStream();
        JSONObject mine = new JSONObject(team.toString());
        mine.put("type", "hello");
        mine.put("nonce", new SecureRandom().nextLong());
        send(out, mine);
        JSONObject other = read(in);
        if (!"hello".equals(other.optString("type"))) throw new IllegalStateException("Lawan mengirim data yang tidak dikenal.");
        if (other.optInt("v") != VERSION || !MatchEngine.MODEL.equals(other.optString("model")))
            throw new IllegalStateException("Versi KeeyX lawan berbeda. Samakan versi aplikasi dulu.");
        l.status("Lawan: " + other.optString("club") + ". Menghitung laga…");
        Outcome o = isHost ? resolve(mine, other, true) : resolve(other, mine, false);
        String line = scoreLine(o.result) + ":" + Long.toHexString(MatchEngine.mix(tacticsLine(o).hashCode()));
        send(out, new JSONObject().put("type", "score").put("hash", line));
        JSONObject check = read(in);
        if (!"score".equals(check.optString("type")))
            throw new IllegalStateException("Lawan tidak mengirim konfirmasi hasil.");
        o.verified = line.equals(check.optString("hash"));
        return o;
    }

    static void send(OutputStream out, JSONObject o) throws Exception {
        out.write((o.toString() + "\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    static JSONObject read(BufferedReader in) throws Exception {
        String line = in.readLine();
        if (line == null) throw new IllegalStateException("Lawan memutus sambungan.");
        if (line.length() > 64_000) throw new IllegalStateException("Data lawan terlalu besar.");
        return new JSONObject(line);
    }

    private void startBeacon(final String name) {
        Thread t = new Thread(() -> {
            try {
                udp = new DatagramSocket();
                udp.setBroadcast(true);
                byte[] msg = (TAG + "|" + clean(name) + "|" + PORT).getBytes(StandardCharsets.UTF_8);
                while (!cancelled && socket == null && !udp.isClosed()) {
                    for (InetAddress b : broadcastAddresses()) {
                        try { udp.send(new DatagramPacket(msg, msg.length, b, DISCOVERY_PORT)); } catch (Exception ignored) { }
                    }
                    Thread.sleep(1000);
                }
            } catch (Exception ignored) { }
        }, "keeyx-beacon");
        t.setDaemon(true);
        t.start();
    }

    /** Cari tuan rumah di jaringan selama beberapa detik (blocking; panggil dari thread latar). */
    public List<Host> discover(int millis) {
        Map<String, Host> found = new LinkedHashMap<>();
        long end = System.currentTimeMillis() + millis;
        try {
            udp = new DatagramSocket(null);
            udp.setReuseAddress(true);
            udp.bind(new InetSocketAddress(DISCOVERY_PORT));
            udp.setSoTimeout(500);
            byte[] buf = new byte[256];
            while (!cancelled && System.currentTimeMillis() < end) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                try { udp.receive(p); } catch (SocketTimeoutException e) { continue; }
                String[] parts = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8).split("\\|");
                if (parts.length < 3 || !TAG.equals(parts[0])) continue;
                String ip = p.getAddress().getHostAddress();
                int port;
                try { port = Integer.parseInt(parts[2]); } catch (NumberFormatException e) { continue; }
                found.put(ip, new Host(ip, parts[1], port));
            }
        } catch (Exception ignored) {
        } finally {
            if (udp != null) udp.close();
        }
        return new ArrayList<>(found.values());
    }

    static List<InetAddress> broadcastAddresses() {
        List<InetAddress> out = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> e = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface n : e == null ? Collections.<NetworkInterface>emptyList() : Collections.list(e)) {
                if (!n.isUp() || n.isLoopback()) continue;
                for (java.net.InterfaceAddress ia : n.getInterfaceAddresses()) if (ia.getBroadcast() != null) out.add(ia.getBroadcast());
            }
        } catch (Exception ignored) { }
        try { out.add(InetAddress.getByName("255.255.255.255")); } catch (Exception ignored) { }
        return out;
    }

    /** IPv4 lokal (Wi-Fi/hotspot), atau "?" bila tidak ada. */
    public static String localIp() {
        try {
            Enumeration<NetworkInterface> e = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface n : e == null ? Collections.<NetworkInterface>emptyList() : Collections.list(e)) {
                if (!n.isUp() || n.isLoopback()) continue;
                for (InetAddress a : Collections.list(n.getInetAddresses()))
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
            }
        } catch (Exception ignored) { }
        return "?";
    }

    static String clean(String s) {
        return s == null ? "" : s.replace("|", " ").trim();
    }

    static String message(Exception e) {
        if (e instanceof java.net.ConnectException || e instanceof java.net.NoRouteToHostException)
            return "Tidak bisa terhubung. Pastikan kedua HP di Wi-Fi/hotspot yang sama dan tuan rumah sedang menunggu.";
        if (e instanceof SocketTimeoutException) return "Waktu habis, lawan tidak merespons.";
        if (e instanceof java.net.BindException) return "Port sedang dipakai. Tutup lalu coba lagi.";
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }

    private static void close(java.io.Closeable c) {
        try { if (c != null) c.close(); } catch (Exception ignored) { }
    }
}
