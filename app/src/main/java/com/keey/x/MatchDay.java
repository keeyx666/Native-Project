package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * "Lewati laga": menghitung satu pekan liga dengan MatchEngine lalu menulisnya ke save dengan format yang sama
 * seperti pekan yang dimainkan di game (my_league_state_v1.played[pekan]).
 *
 * Yang ditulis: semua laga pekan itu (skor), statistik gol/assist pemain CPU, laga klubmu (susunan, pencetak gol,
 * assist), penunjuk pekan, ringkasan klasemen, serta gol/assist/main pemainmu. Kompetisi Eropa dan liga lain
 * tidak disentuh. Save ditandai MATCH_SIMULATED (tidak layak mode kompetitif/online).
 */
public final class MatchDay {
    private MatchDay() { }

    public static final class Report {
        public int round, totalRounds;
        public long home, away;
        public int homeGoals, awayGoals;
        public String result; // WIN / DRAW / LOSE
        public final List<String> myScorers = new ArrayList<>();
        public int otherMatches;
        public boolean seasonFinished;
        /** Untuk laga langsung: hasil & susunan laga klubmu. */
        public MatchEngine.Result match;
        public List<MatchEngine.Player> homeXi, awayXi;
        public final Map<String, String> names = new HashMap<>();
        /** Kenaikan atribut dari latihan individu pekan ini. */
        public List<String> trainingGains = new ArrayList<>();
    }

    /** Pekan berikutnya yang bisa dilewati, atau -1 bila tidak ada (musim selesai / data tidak lengkap). */
    public static int nextRound(NativeCareerRepository repo) {
        SeasonData sd = SeasonData.of(repo);
        JSONObject st = sd.myState();
        if (st == null || st.optBoolean("completed", false)) return -1;
        JSONObject played = st.optJSONObject("played");
        int total = sd.totalRounds(st);
        for (int r = 1; r <= total; r++) {
            if (played == null || !played.has(String.valueOf(r))) return findRound(st, r) == null ? -1 : r;
        }
        return -1;
    }

    static JSONArray findRound(JSONObject st, int round) {
        JSONArray sch = st.optJSONArray("schedule_v2");
        if (sch == null) return null;
        for (int i = 0; i < sch.length(); i++) {
            JSONObject f = sch.optJSONObject(i);
            if (f != null && f.optInt("fixture") == round) return f.optJSONArray("match_list");
        }
        return null;
    }

    // ------------------------------------------------------------------ data tim

    static String groupOf(String pos, String grp) {
        if (grp != null && !grp.isEmpty()) {
            switch (Character.toUpperCase(grp.charAt(0))) {
                case 'G': return "GK";
                case 'D': return "DF";
                case 'F': return "FW";
                case 'M': return "MF";
                default: break;
            }
        }
        if (pos == null) return "MF";
        switch (pos) {
            case "GK": return "GK";
            case "CB": case "LB": case "RB": return "DF";
            case "LWF": case "RWF": case "SS": case "CF": return "FW";
            default: return "MF";
        }
    }

    /** Pemain dunia per klub: clubId -> daftar (key "n&lt;pid&gt;"). */
    static Map<Long, List<MatchEngine.Player>> worldSquads(NativeCareerRepository repo) throws JSONException {
        return worldSquads(repo, null);
    }

    static Map<Long, List<MatchEngine.Player>> worldSquads(NativeCareerRepository repo, Map<String, String> names) throws JSONException {
        Map<Long, List<MatchEngine.Player>> out = new HashMap<>();
        JSONObject meta = repo.metaKeysHolder();
        Iterator<String> keys = meta.keys();
        List<String> worldKeys = new ArrayList<>();
        while (keys.hasNext()) {
            String k = keys.next();
            if (k.startsWith("iml_world")) worldKeys.add(k);
        }
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (String k : worldKeys) {
            JSONObject w = repo.metaObject(k);
            JSONObject players = w == null ? null : w.optJSONObject("players");
            if (players == null) continue;
            Iterator<String> it = players.keys();
            while (it.hasNext()) {
                String pid = it.next();
                if (!seen.add(pid)) continue;
                JSONObject p = players.optJSONObject(pid);
                if (p == null || !"active".equals(p.optString("status", "active"))) continue;
                long club = p.optLong("club", -1);
                if (club <= 0) continue;
                List<MatchEngine.Player> l = out.get(club);
                if (l == null) { l = new ArrayList<>(); out.put(club, l); }
                l.add(new MatchEngine.Player("n" + pid, groupOf(p.optString("pos"), p.optString("grp")), p.optDouble("ca", 100)));
                if (names != null) names.put("n" + pid, p.optString("name", ""));
            }
        }
        return out;
    }

    /** 11 terbaik (berdasarkan CA) dari daftar pemain dunia sebuah klub. */
    static List<MatchEngine.Player> bestXi(List<MatchEngine.Player> squad) {
        if (squad == null) return new ArrayList<>();
        List<MatchEngine.Player> copy = new ArrayList<>(squad);
        java.util.Collections.sort(copy, (a, b) -> Double.compare(b.ca, a.ca));
        return new ArrayList<>(copy.subList(0, Math.min(11, copy.size())));
    }

    // ------------------------------------------------------------------ main

    /** Laga klubmu di pekan berikutnya, untuk dimainkan langsung (tidak menulis save). */
    public static final class Fixture {
        public int round;
        public long home, away;
        public boolean mineIsHome;
        public List<MatchEngine.Player> mine, opponent;
        /** Cadangan klubmu (untuk pergantian otomatis di mode Main sendiri). */
        public List<MatchEngine.Player> bench = new ArrayList<>();
        public final Map<String, String> names = new HashMap<>();
        public long seed;
    }

    public static Fixture nextFixture(NativeCareerRepository repo) throws JSONException {
        int round = nextRound(repo);
        if (round < 0) throw new IllegalStateException("Tidak ada pekan liga yang bisa dimainkan.");
        SeasonData sd = SeasonData.of(repo);
        JSONObject st = sd.myState();
        long me = sd.myTeam();
        JSONArray list = findRound(st, round);
        Fixture fx = new Fixture();
        fx.round = round;
        Map<Long, List<MatchEngine.Player>> world = worldSquads(repo, fx.names);
        fx.mine = new ArrayList<>();
        for (int i : xiIndexes(repo)) {
            fx.mine.add(enginePlayer(repo, i));
            fx.names.put("c" + repo.cardAt(i), repo.displayName(i));
        }
        for (int i : benchIndexes(repo)) {
            fx.bench.add(enginePlayer(repo, i));
            fx.names.put("c" + repo.cardAt(i), repo.displayName(i));
        }
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject m = list.optJSONObject(i);
            if (m == null) continue;
            long h = m.optLong("home_team_id"), a = m.optLong("away_team_id");
            if (h != me && a != me) continue;
            fx.home = h;
            fx.away = a;
            fx.mineIsHome = h == me;
            fx.opponent = bestXi(world.get(fx.mineIsHome ? a : h));
            fx.seed = MatchEngine.seed(sd.season(), round, h, a);
            return fx;
        }
        throw new IllegalStateException("Laga klubmu tidak ditemukan di jadwal pekan " + round + ".");
    }

    /** Mainkan pekan berikutnya dan tulis ke save. Melempar IllegalStateException bila tidak bisa. */
    public static Report playNextRound(NativeCareerRepository repo) throws JSONException {
        return playNextRound(repo, null);
    }

    /** Sama, tetapi laga klubmu memakai hasil yang dimainkan langsung (override) bila diberikan. */
    public static Report playNextRound(NativeCareerRepository repo, MatchEngine.Result override) throws JSONException {
        return playNextRound(repo, override, null);
    }

    /** Sama, dengan taktik klubmu (null = netral). Klub CPU selalu netral. */
    public static Report playNextRound(NativeCareerRepository repo, MatchEngine.Result override, Tactics myTactics) throws JSONException {
        int round = nextRound(repo);
        if (round < 0) throw new IllegalStateException("Tidak ada pekan liga yang bisa dilewati (musim selesai atau data jadwal tidak ada).");
        SeasonData sd = SeasonData.of(repo);
        JSONObject st = sd.myState();
        int total = sd.totalRounds(st);
        long me = sd.myTeam();
        int season = sd.season();
        JSONArray list = findRound(st, round);
        validateRoundFixture(list, me, round);
        JSONObject alreadyPlayed = st.optJSONObject("played");
        if (alreadyPlayed != null && alreadyPlayed.has(String.valueOf(round))) {
            throw new IllegalStateException("Pekan " + round + " sudah memiliki hasil tersimpan.");
        }

        // Susunan klubmu: 11 pemain di slot 0..10.
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) idx.put(repo.cardAt(i), i);
        List<Integer> myXiIdx = xiIndexes(repo);
        List<MatchEngine.Player> myXi = new ArrayList<>();
        for (int i : myXiIdx) myXi.add(enginePlayer(repo, i));

        Report rep = new Report();
        Map<Long, List<MatchEngine.Player>> world = worldSquads(repo, rep.names);
        JSONArray matches = new JSONArray();
        Map<String, int[]> cpuStats = new LinkedHashMap<>(); // "team:pid" -> {goal, assist}
        rep.round = round;
        rep.totalRounds = total;
        JSONObject userMatch = null;
        Map<String, int[]> myStats = new HashMap<>();

        for (int i = 0; i < list.length(); i++) {
            JSONObject m = list.optJSONObject(i);
            if (m == null) continue;
            long home = m.optLong("home_team_id"), away = m.optLong("away_team_id");
            List<MatchEngine.Player> hx = home == me ? myXi : bestXi(world.get(home));
            List<MatchEngine.Player> ax = away == me ? myXi : bestXi(world.get(away));
            long seed = MatchEngine.seed(season, round, home, away);
            boolean mineMatch = home == me || away == me;
            MatchEngine.Result r = mineMatch && override != null ? override
                    : MatchEngine.play(hx, ax, seed, home == me ? myTactics : null, away == me ? myTactics : null);
            JSONObject out = new JSONObject();
            out.put("home_team_id", home);
            out.put("away_team_id", away);
            out.put("home_goals", r.home);
            out.put("away_goals", r.away);
            matches.put(out);

            boolean mine = home == me || away == me;
            for (MatchEngine.Goal g : r.goals) {
                long team = g.side == 0 ? home : away;
                if (team == me) {
                    if (g.scorer != null) bump(myStats, g.scorer, 0);
                    if (g.assist != null) bump(myStats, g.assist, 1);
                } else {
                    if (g.scorer != null) bump(cpuStats, team + ":" + g.scorer.substring(1), 0);
                    if (g.assist != null) bump(cpuStats, team + ":" + g.assist.substring(1), 1);
                }
            }
            if (mine) {
                boolean atHome = home == me;
                int f = atHome ? r.home : r.away, a = atHome ? r.away : r.home;
                rep.home = home;
                rep.away = away;
                rep.homeGoals = r.home;
                rep.awayGoals = r.away;
                rep.result = f > a ? "WIN" : f == a ? "DRAW" : "LOSE";
                rep.match = r;
                rep.homeXi = hx;
                rep.awayXi = ax;
                for (int k = 0; k < myXiIdx.size(); k++) rep.names.put("c" + repo.cardAt(myXiIdx.get(k)), repo.displayName(myXiIdx.get(k)));
                if (myTactics != null) for (Stamina.Sub sb : myTactics.subs) {
                    Integer bi = idx.get(sb.in.key.substring(1));
                    if (bi != null) rep.names.put(sb.in.key, repo.displayName(bi));
                }
                userMatch = new JSONObject();
                userMatch.put("game_id", Math.abs(seed));
                userMatch.put("side", atHome ? "HOME" : "AWAY");
                JSONArray lineup = new JSONArray(), goals = new JSONArray(), assists = new JSONArray();
                for (int k = 0; k < myXiIdx.size(); k++) lineup.put(pair(repo, myXiIdx.get(k)));
                for (MatchEngine.Goal g : r.goals) {
                    if ((g.side == 0) != atHome) continue;
                    if (g.scorer != null) {
                        Integer si = idx.get(g.scorer.substring(1));
                        if (si != null) {
                            goals.put(pair(repo, si));
                            rep.myScorers.add(g.minute + "' " + repo.displayName(si));
                        }
                    }
                    if (g.assist != null) {
                        Integer ai = idx.get(g.assist.substring(1));
                        if (ai != null) assists.put(pair(repo, ai));
                    }
                }
                userMatch.put("lineup", lineup);
                userMatch.put("joined", new JSONArray(lineup.toString()));
                userMatch.put("goals", goals);
                userMatch.put("assists", assists);
                JSONObject sim = new JSONObject();
                sim.put("model", override != null ? "keeyx-live-v1" : MatchEngine.MODEL);
                sim.put("seed", String.valueOf(seed));
                sim.put("by", "keeyx");
                userMatch.put("keeyx_sim", sim);
            } else {
                rep.otherMatches++;
            }
        }
        if (userMatch == null) throw new IllegalStateException("Laga klubmu tidak ditemukan di jadwal pekan " + round + ".");

        JSONArray cpu = new JSONArray();
        for (Map.Entry<String, int[]> e : cpuStats.entrySet()) {
            String[] tp = e.getKey().split(":", 2);
            JSONObject o = new JSONObject();
            o.put("team_id", Long.parseLong(tp[0]));
            o.put("player_id", parseId(tp[1]));
            o.put("goal", e.getValue()[0]);
            o.put("assist", e.getValue()[1]);
            cpu.put(o);
        }

        JSONObject entry = new JSONObject();
        entry.put("result", rep.result);
        entry.put("matches", matches);
        entry.put("cpu_player_stats", cpu);
        entry.put("user_match", userMatch);
        JSONObject played = st.optJSONObject("played");
        if (played == null) { played = new JSONObject(); st.put("played", played); }
        played.put(String.valueOf(round), entry);
        rep.seasonFinished = round >= total;
        st.put("fixture", Math.min(round + 1, total));
        if (rep.seasonFinished) st.put("completed", true);
        repo.commitMeta("my_league_state_v1");

        // Statistik karier pemainmu.
        for (int k = 0; k < myXiIdx.size(); k++) {
            int i = myXiIdx.get(k);
            JSONObject p = repo.player(i);
            int[] s = myStats.get("c" + repo.cardAt(i));
            p.put("games", p.optInt("games", 0) + 1);
            if (s != null) {
                p.put("goal", p.optInt("goal", 0) + s[0]);
                p.put("assist", p.optInt("assist", 0) + s[1]);
            }
            repo.writePlayerStats(i, p);
        }

        // Ringkasan klasemen.
        SeasonData fresh = SeasonData.of(repo);
        JSONObject summary = repo.summary();
        for (SeasonData.Row row : fresh.standings(st, fresh.competition())) {
            if (row.id != me) continue;
            summary.put("points", row.pts);
            summary.put("won", row.w);
            summary.put("drawn", row.d);
            summary.put("lost", row.l);
        }
        int rank = fresh.displayRank();
        if (rank > 0) summary.put("rank", rank);
        summary.put("round", Math.min(round + 1, total));
        if (rep.seasonFinished) summary.put("finished", true);
        // Latihan individu Master League: poin pekan ini, atribut naik tiap 100 poin.
        try { rep.trainingGains = KxTraining.applyWeek(repo, summary.optInt("season", 0), round); } catch (Exception ignored) { }
        SaveIntegrity.mark(repo.document(), SaveIntegrity.MATCH);
        return rep;
    }

    /** Indeks pemain (di repo) untuk 11 slot utama susunan. */
    public static List<Integer> xiIndexes(NativeCareerRepository repo) throws JSONException {
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) idx.put(repo.cardAt(i), i);
        NativeCareerRepository.SquadView sv = repo.squad();
        List<Integer> out = new ArrayList<>();
        for (int s = 0; s < 11; s++) {
            int k = sv.listIndexOfSlot(s);
            String c = k < 0 ? null : sv.cardOf(k);
            Integer i = c == null ? null : idx.get(c);
            if (i != null) out.add(i);
        }
        return out;
    }

    /** Indeks pemain (di repo) untuk cadangan: slot 11..22 susunan. */
    public static List<Integer> benchIndexes(NativeCareerRepository repo) throws JSONException {
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) idx.put(repo.cardAt(i), i);
        NativeCareerRepository.SquadView sv = repo.squad();
        List<Integer> out = new ArrayList<>();
        for (int s = 11; s < 23; s++) {
            int k = sv.listIndexOfSlot(s);
            String c = k < 0 ? null : sv.cardOf(k);
            Integer i = c == null ? null : idx.get(c);
            if (i != null) out.add(i);
        }
        return out;
    }

    /**
     * online = true: nilai ASLI pemain ({@link PlayerBase}); editan karier tidak dipakai. Pemain tanpa nilai asli
     * hanya boleh bila editor pemain belum pernah dipakai di save; selain itu {@link IllegalStateException}.
     */
    public static MatchEngine.Player enginePlayer(NativeCareerRepository repo, int i, boolean online) throws JSONException {
        if (!online) return enginePlayer(repo, i);
        JSONObject p = repo.playerView(i);
        String card = repo.cardAt(i);
        String grp = groupOf(GameData.positionName(NativeCareerRepository.param(p, 0)), null);
        int base = PlayerBase.ca(p, card);
        if (base > 0) return new MatchEngine.Player("c" + card, grp, base);
        if (PlayerBase.has(p))
            throw new IllegalStateException("Nilai asli " + repo.displayName(i) + " tidak sah (diubah manual). Pemain ini tidak bisa dipakai di Match Online.");
        if (SaveIntegrity.hasReason(repo.document().getData(), SaveIntegrity.PLAYER))
            throw new IllegalStateException("Nilai asli " + repo.displayName(i) + " tidak tercatat dan save ini sudah diedit. "
                    + "Match Online hanya memakai nilai asli; ganti pemain ini atau mulai karier baru.");
        return enginePlayer(repo, i);
    }

    /** Pemain repo sebagai pemain mesin (key "c&lt;kartu&gt;"). */
    public static MatchEngine.Player enginePlayer(NativeCareerRepository repo, int i) throws JSONException {
        JSONObject p = repo.player(i);
        JSONObject caObj = p.optJSONObject("_iml_ca");
        double ca = caObj != null && caObj.optDouble("ca", 0) > 0 ? caObj.optDouble("ca") : p.optInt("_overall", 60) * 2.0;
        String grp = groupOf(GameData.positionName(NativeCareerRepository.param(p, 0)), null);
        return new MatchEngine.Player("c" + repo.cardAt(i), grp, ca);
    }

    /** Pemeriksaan sebelum simulasi: cegah jadwal kosong, ID klub invalid/duplikat, dan laga klub hilang/ganda. */
    static void validateRoundFixture(JSONArray list, long myTeam, int round) {
        if (list == null || list.length() == 0)
            throw new IllegalStateException("Jadwal pekan " + round + " kosong atau tidak tersedia.");
        java.util.Set<Long> teams = new java.util.HashSet<>();
        int myFixtures = 0;
        for (int i = 0; i < list.length(); i++) {
            JSONObject match = list.optJSONObject(i);
            if (match == null)
                throw new IllegalStateException("Data pertandingan pekan " + round + " tidak valid.");
            long home = match.optLong("home_team_id", -1);
            long away = match.optLong("away_team_id", -1);
            if (home <= 0 || away <= 0 || home == away)
                throw new IllegalStateException("ID klub pada jadwal pekan " + round + " tidak valid.");
            if (!teams.add(home) || !teams.add(away))
                throw new IllegalStateException("Klub muncul lebih dari sekali pada jadwal pekan " + round + ".");
            if (home == myTeam || away == myTeam) myFixtures++;
        }
        if (myFixtures != 1)
            throw new IllegalStateException("Jadwal pekan " + round + " harus memuat tepat satu pertandingan klubmu.");
    }

    private static void bump(Map<String, int[]> m, String key, int which) {
        int[] v = m.get(key);
        if (v == null) { v = new int[2]; m.put(key, v); }
        v[which]++;
    }

    private static Object parseId(String s) {
        try { return Long.parseLong(s); } catch (NumberFormatException e) { return s; }
    }

    private static JSONArray pair(NativeCareerRepository repo, int i) throws JSONException {
        JSONArray a = new JSONArray();
        a.put(parseId(repo.cardAt(i)));
        a.put(repo.serialAt(i));
        return a;
    }
}
