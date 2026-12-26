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
    static final int STARTER_SLOTS = 11;
    static final int BENCH_SLOTS = 13;
    static final int SQUAD_SLOTS = STARTER_SLOTS + BENCH_SLOTS;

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
        if (st == null) return -1;
        if (st.optBoolean("completed", false)) {
            try {
                rolloverCompletedSeason(repo);
                sd = SeasonData.of(repo);
                st = sd.myState();
            } catch (Exception ignored) {
                return -1;
            }
            if (st == null || st.optBoolean("completed", false)) return -1;
        }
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
        Map<String, Integer> careerIndexByCard = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) careerIndexByCard.put(repo.cardAt(i), i);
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
                Integer careerIndex = careerIndexByCard.get(String.valueOf(p.opt("card")));
                MatchPlayerProfile profile = careerIndex != null
                        ? MatchPlayerProfile.fromPlayerData(repo.playerView(careerIndex))
                        : MatchPlayerProfile.fromPlayerData(p);
                l.add(new MatchEngine.Player("n" + pid, groupOf(p.optString("pos"), p.optString("grp")),
                        p.optDouble("ca", 100), profile));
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
        return playNextRound(repo, override, myTactics, null);
    }

    /** Overload untuk membawa statistik aktual dari sesi PlayMatch yang selesai. */
    public static Report playNextRound(NativeCareerRepository repo, MatchEngine.Result override,
            Tactics myTactics, JSONObject liveStats) throws JSONException {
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
        validateSimulatedResults(matches, me, list.length(), round);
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
        // Simpan hanya data yang tersedia; xG mesin adalah estimasi model, bukan xG berbasis lokasi tembakan.
        entry.put("match_stats_v1", snapshotForResult(season, sd.competition(), round,
                rep.home, rep.away, rep.match, override != null, liveStats, rep.names,
                System.currentTimeMillis()));
        JSONObject played = st.optJSONObject("played");
        if (played == null) { played = new JSONObject(); st.put("played", played); }
        played.put(String.valueOf(round), entry);
        rep.seasonFinished = isSeasonComplete(st, total);
        st.put("fixture", rep.seasonFinished ? total + 1 : round + 1);
        st.put("completed", rep.seasonFinished);
        repo.commitMeta("my_league_state_v1");

        // Statistik karier: laga langsung memakai peserta aktual (termasuk pemain pengganti).
        // Jalur simulasi mesin tetap memakai susunan awal seperti perilaku legacy.
        if (hasActualPlayerStats(liveStats)) {
            applyActualPlayerCareerStats(repo, me, liveStats);
        } else {
            for (int k = 0; k < myXiIdx.size(); k++) {
                int i = myXiIdx.get(k);
                JSONObject p = repo.player(i);
                int[] playerResult = myStats.get("c" + repo.cardAt(i));
                p.put("games", p.optInt("games", 0) + 1);
                if (playerResult != null) {
                    p.put("goal", p.optInt("goal", 0) + playerResult[0]);
                    p.put("assist", p.optInt("assist", 0) + playerResult[1]);
                }
                repo.writePlayerStats(i, p);
            }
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
        summary.put("finished", rep.seasonFinished);
        // Latihan individu Master League: poin pekan ini, atribut naik tiap 100 poin.
        try { rep.trainingGains = KxTraining.applyWeek(repo, summary.optInt("season", 0), round); } catch (Exception ignored) { }
        SaveIntegrity.mark(repo.document(), SaveIntegrity.MATCH);
        // Musim baru dimulai setelah seluruh hasil dan statistik pekan terakhir tersimpan.
        // Jika rollover gagal, musim tetap berstatus selesai sehingga bisa dicoba ulang
        // tanpa mensimulasikan pertandingan terakhir untuk kedua kalinya.
        if (rep.seasonFinished) {
            try {
                rolloverCompletedSeason(repo);
            } catch (Exception rolloverError) {
                // Jangan membatalkan laporan laga yang sudah berhasil disimpan.
                // State completed tetap menjadi sinyal untuk retry pada alur berikutnya.
            }
        }
        return rep;
    }


    /** Snapshot ringkas hasil laga: hanya skor, event gol, dan xG model bila tersedia. */
    static JSONObject snapshotForResult(int season, long competition, int round,
            long homeTeamId, long awayTeamId, MatchEngine.Result result,
            boolean userPlayedLive, long capturedAtEpochMs) throws JSONException {
        return snapshotForResult(season, competition, round, homeTeamId, awayTeamId,
                result, userPlayedLive, null, capturedAtEpochMs);
    }

    static JSONObject snapshotForResult(int season, long competition, int round,
            long homeTeamId, long awayTeamId, MatchEngine.Result result,
            boolean userPlayedLive, JSONObject liveStats, long capturedAtEpochMs) throws JSONException {
        return snapshotForResult(season, competition, round, homeTeamId, awayTeamId,
                result, userPlayedLive, liveStats, null, capturedAtEpochMs);
    }

    static JSONObject snapshotForResult(int season, long competition, int round,
            long homeTeamId, long awayTeamId, MatchEngine.Result result,
            boolean userPlayedLive, JSONObject liveStats, Map<String, String> playerNames,
            long capturedAtEpochMs) throws JSONException {
        if (result == null) throw new IllegalArgumentException("Hasil pertandingan kosong");
        JSONObject teamStats = new JSONObject();
        JSONObject provenance = new JSONObject();
        JSONObject playerStats = new JSONObject();
        String matchId = "season-" + season + ":comp-" + competition + ":round-" + round
                + ":" + homeTeamId + "-" + awayTeamId;
        if (userPlayedLive) {
            teamStats.put("xg_home", JSONObject.NULL);
            teamStats.put("xg_away", JSONObject.NULL);
            provenance.put("goal_events", MatchStatsSnapshot.ACTUAL);
            provenance.put("player_stats", MatchStatsSnapshot.UNAVAILABLE);
            provenance.put("xg", MatchStatsSnapshot.UNAVAILABLE);
        } else {
            teamStats.put("xg_home", result.homeXg);
            teamStats.put("xg_away", result.awayXg);
            provenance.put("goal_events", MatchStatsSnapshot.MODEL_ESTIMATE);
            provenance.put("player_stats", MatchStatsSnapshot.MODEL_ESTIMATE);
            provenance.put("xg", MatchStatsSnapshot.MODEL_ESTIMATE);
        }
        for (MatchEngine.Goal goal : result.goals) {
            long teamId = goal.side == 0 ? homeTeamId : awayTeamId;
            if (goal.scorer != null) {
                String key = MatchEventIdentity.key(teamId, goal.scorer);
                if (!key.isEmpty()) bumpSnapshotPlayer(playerStats, key, "goals");
            }
            if (goal.assist != null) {
                String key = MatchEventIdentity.key(teamId, goal.assist);
                if (!key.isEmpty()) bumpSnapshotPlayer(playerStats, key, "assists");
            }
        }
        if (userPlayedLive && liveStats != null) {
            JSONObject liveTeams = liveStats.optJSONObject("team_stats");
            JSONObject livePlayers = liveStats.optJSONObject("player_stats");
            JSONObject liveSources = liveStats.optJSONObject("provenance");
            if (liveTeams != null) teamStats = new JSONObject(liveTeams.toString());
            if (livePlayers != null) playerStats = new JSONObject(livePlayers.toString());
            if (liveSources != null) provenance = new JSONObject(liveSources.toString());
            else provenance.put("player_stats", MatchStatsSnapshot.UNAVAILABLE);
        }
        if (playerNames != null) {
            java.util.Iterator<String> keys = playerStats.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                JSONObject stats = playerStats.optJSONObject(key);
                if (stats == null || stats.has("display_name")) continue;
                int split = key.indexOf(':');
                if (split < 0) continue;
                String name = playerNames.get(key.substring(split + 1));
                if (name != null && !name.trim().isEmpty())
                    stats.put("display_name", name.trim());
            }
        }
        provenance.put("score", userPlayedLive ? MatchStatsSnapshot.ACTUAL : MatchStatsSnapshot.MODEL_ESTIMATE);
        return MatchStatsSnapshot.create(matchId,
                userPlayedLive ? MatchStatsSnapshot.MODE_PLAYED : MatchStatsSnapshot.MODE_ENGINE_SIM,
                userPlayedLive ? "keeyx-play-v1" : MatchEngine.MODEL,
                homeTeamId, awayTeamId, capturedAtEpochMs, result.home, result.away,
                teamStats, playerStats, provenance);
    }

    static boolean hasActualPlayerStats(JSONObject liveStats) {
        JSONObject provenance = liveStats == null ? null : liveStats.optJSONObject("provenance");
        return provenance != null && MatchStatsSnapshot.ACTUAL.equals(
                provenance.optString("player_stats"));
    }

    /** Perbarui statistik karier dari partisipasi aktual, termasuk pemain pengganti. */
    static int applyActualPlayerCareerStats(NativeCareerRepository repo, long teamId,
                                             JSONObject liveStats) throws JSONException {
        if (repo == null || teamId <= 0 || liveStats == null) return 0;
        JSONObject provenance = liveStats.optJSONObject("provenance");
        JSONObject players = liveStats.optJSONObject("player_stats");
        if (provenance == null || players == null
                || !MatchStatsSnapshot.ACTUAL.equals(provenance.optString("player_stats")))
            return 0;
        int updated = 0;
        java.util.Set<String> seenCards = new java.util.HashSet<>();
        java.util.Iterator<String> keys = players.keys();
        while (keys.hasNext()) {
            String scopedKey = keys.next();
            int split = scopedKey.indexOf(':');
            if (split <= 0) continue;
            long scopedTeam;
            try { scopedTeam = Long.parseLong(scopedKey.substring(0, split)); }
            catch (NumberFormatException invalidTeam) { continue; }
            if (scopedTeam != teamId) continue;
            String playerId = scopedKey.substring(split + 1);
            if (!playerId.startsWith("c") || playerId.length() <= 1) continue;
            String cardId = playerId.substring(1);
            if (!seenCards.add(cardId)) continue;
            JSONObject stats = players.optJSONObject(scopedKey);
            if (stats == null || stats.optInt("minutes_played", 0) <= 0) continue;
            int index = repo.indexOfCard(cardId);
            if (index < 0) continue;
            JSONObject career = repo.player(index);
            career.put("games", career.optInt("games", 0) + 1);
            career.put("goal", career.optInt("goal", 0) + Math.max(0, stats.optInt("goals", 0)));
            career.put("assist", career.optInt("assist", 0) + Math.max(0, stats.optInt("assists", 0)));
            repo.writePlayerStats(index, career);
            updated++;
        }
        return updated;
    }

    private static void bumpSnapshotPlayer(JSONObject players, String key, String stat) throws JSONException {
        JSONObject stats = players.optJSONObject(key);
        if (stats == null) { stats = new JSONObject(); players.put(key, stats); }
        stats.put(stat, stats.optInt(stat, 0) + 1);
    }

    /** Indeks pemain (di repo) untuk 11 slot utama susunan. */
    public static List<Integer> xiIndexes(NativeCareerRepository repo) throws JSONException {
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) idx.put(repo.cardAt(i), i);
        NativeCareerRepository.SquadView sv = repo.squad();
        List<Integer> out = new ArrayList<>();
        for (int s = 0; s < STARTER_SLOTS; s++) {
            int k = sv.listIndexOfSlot(s);
            String c = k < 0 ? null : sv.cardOf(k);
            Integer i = c == null ? null : idx.get(c);
            if (i != null) out.add(i);
        }
        return out;
    }

    /** Indeks pemain (di repo) untuk 13 cadangan matchday: slot 11..23 susunan. */
    public static List<Integer> benchIndexes(NativeCareerRepository repo) throws JSONException {
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) idx.put(repo.cardAt(i), i);
        NativeCareerRepository.SquadView sv = repo.squad();
        List<Integer> out = new ArrayList<>();
        for (int s = STARTER_SLOTS; s < SQUAD_SLOTS; s++) {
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
        if (base > 0) return new MatchEngine.Player("c" + card, grp, base, MatchPlayerProfile.fromPlayerData(p));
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
        return new MatchEngine.Player("c" + repo.cardAt(i), grp, ca, MatchPlayerProfile.fromPlayerData(p));
    }

    /** Pemeriksaan sebelum simulasi: cegah jadwal kosong, ID klub invalid/duplikat, dan laga klub hilang/ganda. */
    /**
     * Arsipkan snapshot musim yang sudah lengkap. Idempotent: arsip yang sudah ada
     * tidak ditimpa, dan state musim aktif tidak dihapus atau diubah.
     */
    /**
     * Siapkan perpindahan dari musim aktif yang sudah selesai ke musim berikutnya.
     * Mengarsipkan musim lama lalu menaikkan umur satu kali untuk musim target.
     * Tidak membuat jadwal/season state baru; pemanggil rollover tetap harus melakukannya.
     * Aman diulang setelah proses terputus: arsip dan penanda umur bersifat idempotent.
     */
    /**
     * Jalankan rollover liga domestik ke musim berikutnya dengan komposisi klub tetap.
     * Mengarsipkan musim lama, menaikkan umur pemain, membuat jadwal round-robin baru,
     * dan memperbarui nomor musim/tanggal. Data skuad, transfer, kontrak, keuangan,
     * statistik karier, dan world club/player IDs tidak di-reset.
     */
    public static int rolloverCompletedSeason(NativeCareerRepository repo) throws JSONException {
        if (repo == null) throw new IllegalArgumentException("Repository kosong.");
        SeasonData sd = SeasonData.of(repo);
        JSONObject oldState = sd.myState();
        int oldSeason = sd.season();
        int nextSeason = oldSeason + 1;
        long team = sd.myTeam();
        long competition = sd.competition();
        if (oldSeason <= 0 || team <= 0 || competition <= 0)
            throw new IllegalStateException("Identitas musim/klub tidak valid.");

        JSONObject summaryBefore = sd.summary();
        int summarySeason = summaryBefore.optInt("season", -1);
        int stateSeason = oldState.optInt("season", -1);
        if (summarySeason == nextSeason && stateSeason == nextSeason)
            return 0; // Kedua sumber identitas memastikan rollover sudah diterapkan.
        if (summarySeason != oldSeason || stateSeason != oldSeason)
            throw new IllegalStateException("Nomor musim pada ringkasan dan state tidak cocok.");
        if (!seasonTransitionReady(oldState, sd.totalRounds(oldState), team)) {
            // Pemanggilan ulang setelah transisi yang sama adalah no-op. Penanda ini
            // hanya dibuat bersama state musim baru, bukan pada musim aktif biasa.
            if (oldState.optInt("last_rollover_to_season", -1) == oldSeason) return 0;
            throw new IllegalStateException("Musim belum lengkap; rollover dibatalkan.");
        }
        JSONObject world = repo.metaObject("iml_world_v1");
        JSONObject finance = repo.metaObject("iml_finance_v1");
        if (world == null || finance == null || world.optLong("competition", -1) != competition)
            throw new IllegalStateException("Data dunia/keuangan tidak lengkap; rollover dibatalkan.");
        if (!finance.has("budget") || !finance.has("start")
                || !(finance.opt("ledger") instanceof JSONArray))
            throw new IllegalStateException("Struktur keuangan belum lengkap; rollover dibatalkan.");
        JSONObject worldCalendar = world.optJSONObject("cal");
        String currentWorldDate = worldCalendar == null ? null : worldCalendar.optString("date", null);
        if (currentWorldDate == null || !currentWorldDate.matches("\\d{4}-\\d{2}-\\d{2}.*"))
            throw new IllegalStateException("Tanggal kalender dunia tidak valid; rollover dibatalkan.");
        JSONObject worldPlayersPreflight = world.optJSONObject("players");
        if (worldPlayersPreflight == null)
            throw new IllegalStateException("Database pemain dunia tidak tersedia; rollover dibatalkan.");
        Iterator<String> preflightPlayerKeys = worldPlayersPreflight.keys();
        while (preflightPlayerKeys.hasNext()) {
            Object rawPlayer = worldPlayersPreflight.opt(preflightPlayerKeys.next());
            if (rawPlayer != null && rawPlayer != JSONObject.NULL && !(rawPlayer instanceof JSONObject))
                throw new IllegalStateException("Record pemain dunia tidak valid; rollover dibatalkan.");
            JSONObject player = rawPlayer instanceof JSONObject ? (JSONObject) rawPlayer : null;
            if (player != null && player.has("age")) {
                Object ageValue = player.opt("age");
                if (!(ageValue instanceof Number))
                    throw new IllegalStateException("Umur pemain dunia tidak valid; rollover dibatalkan.");
                double numericAge = ((Number) ageValue).doubleValue();
                if (Double.isNaN(numericAge) || Double.isInfinite(numericAge)
                        || numericAge < 0 || numericAge >= Integer.MAX_VALUE
                        || numericAge != Math.rint(numericAge))
                    throw new IllegalStateException("Nilai umur pemain dunia di luar batas; rollover dibatalkan.");
            }
        }
        JSONObject clubs = world.optJSONObject("clubs");
        if (clubs == null || !clubs.has(String.valueOf(team)))
            throw new IllegalStateException("Klub aktif tidak ditemukan di data dunia.");
        JSONObject memberMap = oldState.optJSONObject("members");
        JSONArray memberArray = memberMap == null ? null : memberMap.optJSONArray(String.valueOf(competition));
        List<Long> members = new ArrayList<>();
        if (memberArray != null) for (int i = 0; i < memberArray.length(); i++) {
            long id = memberArray.optLong(i, -1);
            if (id > 0 && !members.contains(id)) members.add(id);
        }
        if (members.size() < 2 || !members.contains(team))
            throw new IllegalStateException("Daftar klub liga tidak valid.");
        for (Long id : members) if (!clubs.has(String.valueOf(id)))
            throw new IllegalStateException("Data klub " + id + " tidak ditemukan.");

        // Bangun semua data musim baru sebelum menyentuh state aktif.
        long seed = 0x4B58524F4C4CL ^ (competition * 31L) ^ (team * 17L) ^ nextSeason;
        JSONArray schedule = NewCareer.schedule(members, new java.util.Random(seed));
        if (schedule == null || schedule.length() == 0)
            throw new IllegalStateException("Jadwal musim baru gagal dibuat.");
        validateNextSeasonSchedule(schedule, members);
        String nextDate = nextSeasonDate(sd.date());
        JSONObject newState = new JSONObject()
                .put("season", nextSeason).put("competition", competition)
                .put("fixture", 1).put("completed", false)
                .put("last_rollover_to_season", nextSeason)
                .put("schedule_v2", schedule)
                .put("members", new JSONObject(memberMap.toString()))
                .put("played", new JSONObject());

        // Semua data umur dan marker progres diperiksa sebelum arsip atau data musim disentuh.
        // Marker world boleh tertinggal satu musim bila proses sebelumnya terhenti setelah
        // umur pemain karier tersimpan, tetapi tidak boleh melampaui marker karier.
        JSONObject ageProgressBefore = repo.metaObject("my_league_age_progression_v1");
        NativeCareerRepository.validateAgeProgressionMarkers(oldSeason, nextSeason, ageProgressBefore);
        repo.validatePlayerAgeProgression();

        // Arsip harus sukses sebelum umur dan state musim berubah.
        archiveCompletedSeason(repo);
        int aged = repo.advancePlayerAgesForSeason(nextSeason);

        // Pemain di database dunia (termasuk free agents) ikut bertambah umur satu tahun.
        JSONObject progress = repo.metaObject("my_league_age_progression_v1");
        int worldLast = progress == null ? oldSeason : progress.optInt("world_last_season", oldSeason);
        if (worldLast < nextSeason) {
            int currentWorldSeason = world.optInt("season", oldSeason);
            boolean ageWorldPlayers = NativeCareerRepository.worldSeasonNeedsAgeAdvance(
                    currentWorldSeason, oldSeason, nextSeason);
            if (ageWorldPlayers) {
                JSONObject worldPlayers = worldPlayersPreflight;
                Iterator<String> keys = worldPlayers.keys();
                while (keys.hasNext()) {
                    JSONObject player = worldPlayers.optJSONObject(keys.next());
                    if (player != null && player.has("age")) player.put("age", player.optInt("age", 0) + 1);
                }
                world.put("season", nextSeason);
                JSONObject cal = world.optJSONObject("cal");
                if (cal == null) { cal = new JSONObject(); world.put("cal", cal); }
                cal.put("date", nextDate);
                repo.commitMeta("iml_world_v1");
            } else {
                JSONObject cal = world.optJSONObject("cal");
                String savedWorldDate = cal == null ? null : cal.optString("date", null);
                if (!nextDate.equals(savedWorldDate))
                    throw new IllegalStateException("Tanggal dunia tidak cocok untuk pemulihan rollover.");
            }
            if (progress == null) progress = new JSONObject();
            progress.put("world_last_season", nextSeason);
            repo.putMeta("my_league_age_progression_v1", progress);
        }

        repo.putMeta("my_league_state_v1", newState);
        JSONObject summary = repo.summary();
        summary.put("season", nextSeason).put("rounds", schedule.length())
                .put("round", 1).put("date", nextDate)
                .put("points", 0).put("won", 0).put("drawn", 0)
                .put("lost", 0).put("rank", 0);
        SaveIntegrity.mark(repo.document(), SaveIntegrity.OTHER);
        return aged;
    }

    /** Validasi round-robin dua leg sebelum rollover menyentuh save aktif. */
    static void validateNextSeasonSchedule(JSONArray schedule, List<Long> members) throws JSONException {
        if (schedule == null || members == null || members.size() < 2)
            throw new IllegalStateException("Data jadwal/klub musim baru tidak valid.");
        java.util.HashSet<Long> memberSet = new java.util.HashSet<>(members);
        if (memberSet.size() != members.size() || memberSet.contains(-1L) || memberSet.contains(0L))
            throw new IllegalStateException("Daftar klub musim baru mengandung ID duplikat/tidak valid.");
        int n = members.size();
        int expectedRounds = (n % 2 == 0 ? 2 * (n - 1) : 2 * n);
        if (schedule.length() != expectedRounds)
            throw new IllegalStateException("Jumlah pekan jadwal musim baru tidak sesuai.");
        java.util.HashMap<String, Integer> pairCounts = new java.util.HashMap<>();
        for (int r = 0; r < schedule.length(); r++) {
            JSONObject round = schedule.optJSONObject(r);
            JSONArray matches = round == null ? null : round.optJSONArray("match_list");
            if (matches == null || matches.length() != n / 2)
                throw new IllegalStateException("Jumlah pertandingan pekan " + (r + 1) + " tidak sesuai.");
            java.util.HashSet<Long> used = new java.util.HashSet<>();
            for (int i = 0; i < matches.length(); i++) {
                JSONObject match = matches.optJSONObject(i);
                long home = match == null ? -1 : match.optLong("home_team_id", -1);
                long away = match == null ? -1 : match.optLong("away_team_id", -1);
                if (!memberSet.contains(home) || !memberSet.contains(away) || home == away
                        || !used.add(home) || !used.add(away))
                    throw new IllegalStateException("Pertandingan pekan " + (r + 1) + " tidak valid.");
                long low = Math.min(home, away), high = Math.max(home, away);
                String pair = low + ":" + high;
                pairCounts.put(pair, pairCounts.containsKey(pair) ? pairCounts.get(pair) + 1 : 1);
            }
        }
        int expectedPairs = n * (n - 1) / 2;
        if (pairCounts.size() != expectedPairs)
            throw new IllegalStateException("Jadwal tidak mencakup semua pasangan klub.");
        for (Integer count : pairCounts.values()) if (count == null || count != 2)
            throw new IllegalStateException("Setiap pasangan klub harus bertemu dua kali.");
    }

    static String nextSeasonDate(String date) {
        if (date == null || !date.matches("\\d{4}-\\d{2}-\\d{2}.*"))
            throw new IllegalStateException("Tanggal musim tidak valid: " + date);
        int year = Integer.parseInt(date.substring(0, 4)) + 1;
        String monthDay = date.substring(5, 10);
        if ("02-29".equals(monthDay)) monthDay = "02-28";
        return year + "-" + monthDay + (date.length() > 10 ? date.substring(10) : "");
    }

    public static int prepareNextSeasonPlayerAges(NativeCareerRepository repo) throws JSONException {
        if (repo == null) throw new IllegalArgumentException("Repository kosong.");
        SeasonData sd = SeasonData.of(repo);
        JSONObject state = sd.myState();
        int season = sd.season();
        long team = sd.myTeam();
        if (!seasonTransitionReady(state, sd.totalRounds(state), team))
            throw new IllegalStateException("Musim aktif belum lengkap untuk memulai musim berikutnya.");
        archiveCompletedSeason(repo);
        return repo.advancePlayerAgesForSeason(season + 1);
    }

    public static JSONObject archiveCompletedSeason(NativeCareerRepository repo) throws JSONException {
        if (repo == null) throw new IllegalArgumentException("Repository kosong.");
        SeasonData sd = SeasonData.of(repo);
        JSONObject state = sd.myState();
        int season = sd.season();
        long team = sd.myTeam();
        int total = sd.totalRounds(state);
        if (!seasonTransitionReady(state, total, team))
            throw new IllegalStateException("Musim belum lengkap dan belum siap diarsipkan.");
        String key = "my_league_history_" + season;
        JSONObject existing = repo.metaObject(key);
        if (existing != null) {
            if (existing.optInt("season", -1) == season
                    && existing.optLong("team", -1) == team
                    && existing.optBoolean("archived", false)) {
                if (existing.optBoolean("player_ratings_archived", false)) {
                    if (existing.optJSONArray("player_ratings") == null)
                        throw new IllegalStateException("Penanda arsip rating ada tetapi datanya tidak tersedia.");
                    return existing;
                }
                // Arsip lama yang belum membawa rating dilengkapi satu kali tanpa
                // menimpa hasil pertandingan atau ringkasan musim yang sudah tersimpan.
                JSONObject enriched = new JSONObject(existing.toString());
                attachSeasonRatings(enriched, repo.ratingRows(), season, sd.competition(), team);
                repo.putMeta(key, enriched);
                return enriched;
            }
            throw new IllegalStateException("Arsip musim " + season + " sudah ada tetapi tidak cocok.");
        }
        JSONObject snapshot = buildSeasonArchiveSnapshot(state, repo.summary(), season, sd.competition(), team);
        attachSeasonRatings(snapshot, repo.ratingRows(), season, sd.competition(), team);
        repo.putMeta(key, snapshot);
        return snapshot;
    }

    /** Salin rating hanya untuk scope karier, musim, dan kompetisi yang sedang diarsipkan. */
    static JSONArray seasonRatingRows(JSONArray source, int season, long competition, long team) throws JSONException {
        JSONArray archived = new JSONArray();
        if (source == null || season <= 0 || competition <= 0 || team <= 0) return archived;
        String scope = competition + ":" + team;
        for (int i = 0; i < source.length(); i++) {
            JSONArray row = source.optJSONArray(i);
            if (row == null || row.length() < 8) continue;
            if (row.optInt(1, -1) != season || !scope.equals(row.optString(0, ""))) continue;
            archived.put(new JSONArray(row.toString()));
        }
        return archived;
    }

    private static void attachSeasonRatings(JSONObject snapshot, JSONArray source,
                                             int season, long competition, long team) throws JSONException {
        snapshot.put("player_ratings", seasonRatingRows(source, season, competition, team));
        snapshot.put("player_ratings_archived", true);
    }

    static JSONObject buildSeasonArchiveSnapshot(JSONObject state, JSONObject summary,
                                                   int season, long competition, long team) throws JSONException {
        if (season <= 0 || competition <= 0 || team <= 0)
            throw new IllegalArgumentException("Identitas musim tidak valid.");
        if (summary != null
                && ((summary.has("season") && summary.optInt("season", -1) != season)
                || (summary.has("team") && summary.optLong("team", -1) != team)))
            throw new IllegalArgumentException("Identitas ringkasan karier tidak cocok dengan arsip musim.");
        if (!seasonTransitionReady(state, totalRoundsFromState(state), team))
            throw new IllegalStateException("Data musim belum lengkap untuk diarsipkan.");
        JSONObject snapshot = new JSONObject(state.toString());
        snapshot.put("season", season);
        snapshot.put("competition", competition);
        snapshot.put("team", team);
        snapshot.put("archived", true);
        snapshot.put("career_summary", summary == null ? new JSONObject() : new JSONObject(summary.toString()));
        return snapshot;
    }

    private static int totalRoundsFromState(JSONObject state) {
        JSONArray schedule = state == null ? null : state.optJSONArray("schedule_v2");
        return schedule == null ? 0 : schedule.length();
    }

    /**
     * Read-only preflight: data inti harus tersedia sebelum rollover.
     * Tidak membuat musim baru karena kontrak jadwal/tanggal/transfer rollover
     * belum lengkap dan mutasi parsial berisiko merusak save.
     */
    static boolean rolloverCoreDataReady(JSONObject state, JSONObject world,
                                          JSONObject finance, JSONObject archive,
                                          long team, int season) {
        if (state == null || world == null || finance == null || archive == null
                || team <= 0 || season <= 0) return false;
        if (!seasonTransitionReady(state, totalRoundsFromState(state), team)) return false;
        if (archive.optInt("season", -1) != season
                || archive.optLong("team", -1) != team
                || !archive.optBoolean("archived", false)) return false;
        if (world.optLong("competition", -1) != state.optLong("competition", -2)) return false;
        JSONObject clubs = world.optJSONObject("clubs");
        JSONObject players = world.optJSONObject("players");
        if (clubs == null || players == null || !clubs.has(String.valueOf(team))) return false;
        return finance.has("budget") && finance.has("start")
                && finance.opt("ledger") instanceof JSONArray;
    }

    /**
     * Prasyarat aman sebelum sistem lain boleh memulai musim berikutnya.
     * Tidak melakukan rollover dan tidak mengubah save.
     */
    static boolean seasonTransitionReady(JSONObject state, int totalRounds, long myTeam) {
        if (myTeam <= 0 || !isSeasonComplete(state, totalRounds)) return false;
        JSONObject played = state.optJSONObject("played");
        for (int round = 1; round <= totalRounds; round++) {
            JSONObject entry = played.optJSONObject(String.valueOf(round));
            JSONArray matches = entry == null ? null : entry.optJSONArray("matches");
            int mine = 0;
            for (int i = 0; matches != null && i < matches.length(); i++) {
                JSONObject match = matches.optJSONObject(i);
                if (match != null && (match.optLong("home_team_id") == myTeam
                        || match.optLong("away_team_id") == myTeam)) mine++;
            }
            if (mine != 1) return false;
        }
        return true;
    }

    /** Musim hanya selesai bila seluruh putaran 1..total memiliki hasil tersimpan. */
    static boolean isSeasonComplete(JSONObject state, int totalRounds) {
        if (state == null || totalRounds <= 0) return false;
        JSONObject played = state.optJSONObject("played");
        if (played == null) return false;
        for (int round = 1; round <= totalRounds; round++) {
            JSONObject entry = played.optJSONObject(String.valueOf(round));
            JSONArray matches = entry == null ? null : entry.optJSONArray("matches");
            JSONArray schedule = findRound(state, round);
            if (matches == null || schedule == null || matches.length() != schedule.length() || matches.length() == 0)
                return false;
            java.util.Set<Long> teams = new java.util.HashSet<>();
            java.util.Set<String> scheduledPairs = new java.util.HashSet<>();
            for (int i = 0; i < schedule.length(); i++) {
                JSONObject scheduled = schedule.optJSONObject(i);
                if (scheduled == null) return false;
                long sh = scheduled.optLong("home_team_id", -1);
                long sa = scheduled.optLong("away_team_id", -1);
                if (sh <= 0 || sa <= 0 || sh == sa) return false;
                scheduledPairs.add(sh + ":" + sa);
            }
            java.util.Set<String> playedPairs = new java.util.HashSet<>();
            for (int i = 0; i < matches.length(); i++) {
                JSONObject m = matches.optJSONObject(i);
                if (m == null) return false;
                long home = m.optLong("home_team_id", -1);
                long away = m.optLong("away_team_id", -1);
                int hg = m.optInt("home_goals", -1), ag = m.optInt("away_goals", -1);
                if (home <= 0 || away <= 0 || home == away || hg < 0 || ag < 0 || hg > 30 || ag > 30)
                    return false;
                if (!teams.add(home) || !teams.add(away)) return false;
                playedPairs.add(home + ":" + away);
            }
            if (!scheduledPairs.equals(playedPairs)) return false;
        }
        return true;
    }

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

    static void validateSimulatedResults(JSONArray matches, long myTeam, int expectedCount, int round) {
        if (matches == null || expectedCount <= 0 || matches.length() != expectedCount)
            throw new IllegalStateException("Hasil pekan " + round + " tidak lengkap; save tidak diperbarui.");
        java.util.Set<Long> teams = new java.util.HashSet<>();
        int myFixtures = 0;
        for (int i = 0; i < matches.length(); i++) {
            JSONObject match = matches.optJSONObject(i);
            if (match == null) throw new IllegalStateException("Hasil pertandingan pekan " + round + " rusak.");
            long home = match.optLong("home_team_id", -1);
            long away = match.optLong("away_team_id", -1);
            int hg = match.optInt("home_goals", -1);
            int ag = match.optInt("away_goals", -1);
            if (home <= 0 || away <= 0 || home == away || hg < 0 || ag < 0 || hg > 30 || ag > 30)
                throw new IllegalStateException("Skor hasil pekan " + round + " tidak valid.");
            if (!teams.add(home) || !teams.add(away))
                throw new IllegalStateException("Ada klub ganda pada hasil pekan " + round + ".");
            if (home == myTeam || away == myTeam) myFixtures++;
        }
        if (myFixtures != 1)
            throw new IllegalStateException("Hasil pekan " + round + " tidak memiliki tepat satu laga klubmu.");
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
