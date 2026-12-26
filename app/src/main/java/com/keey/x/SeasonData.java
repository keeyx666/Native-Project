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
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Data musim dari save (hanya baca): klasemen, jadwal & hasil, laga berikutnya, performa,
 * pencetak gol/assist, liga lain, dan fase liga Eropa.
 *
 * Sumber: my_league_state_v1 (liga sendiri), iml_news_leagues_v1 (liga lain),
 * iml_europe_v1 (Eropa) dan iml_world_* (nama klub & pemain). Aturan klasemen sama dengan
 * tableFrom() di editor lama: poin, selisih gol, gol memasukkan.
 */
public final class SeasonData {
    public static final String[][] LEAGUES = {
            {"113", "Premier League", "Inggris"}, {"900308", "EFL Championship", "Inggris"},
            {"119", "La Liga", "Spanyol"}, {"900309", "La Liga 2", "Spanyol"},
            {"116", "Serie A", "Italia"}, {"900310", "Serie B", "Italia"},
            {"900307", "Bundesliga", "Jerman · Belanda · Portugal · Turki"},
            {"122", "Ligue 1", "Prancis"}, {"343", "Ligue 2", "Prancis"}};
    private static final Map<String, String> LEAGUE_ZH = new HashMap<>();
    static {
        LEAGUE_ZH.put("英超", "Premier League"); LEAGUE_ZH.put("英冠", "EFL Championship");
        LEAGUE_ZH.put("西甲", "La Liga"); LEAGUE_ZH.put("西乙", "La Liga 2");
        LEAGUE_ZH.put("意甲", "Serie A"); LEAGUE_ZH.put("意乙", "Serie B");
        LEAGUE_ZH.put("德甲", "Bundesliga"); LEAGUE_ZH.put("法甲", "Ligue 1"); LEAGUE_ZH.put("法乙", "Ligue 2");
    }
    /** Kode warna kit di ujung nama klub world (mis. "Bilbao BR", "Sunderland RWB"). */
    private static final Pattern KIT_SUFFIX = Pattern.compile("\\s+[RBWYGNAVO]{1,3}(?=(\\s+II)?$)");

    public static final class Row {
        public long id;
        public int p, w, d, l, gf, ga, pts;
        public String form = "";
        public int gd() { return gf - ga; }
    }

    public static final class Match {
        public int round;
        public long home, away;
        public int hg = -1, ag = -1;
        public String date = "";
        public String label = "";
        /** Gol klub sendiri dari save ({nama, assist atau ""}); kosong untuk laga lain: save tidak mencatat pencetak gol lawan/CPU. */
        public final List<String[]> goals = new ArrayList<>();
        public boolean played() { return hg >= 0 && ag >= 0; }
        /** Hasil dari sudut pandang tim: 'M', 'S', 'K' atau 0 bila belum dimainkan. */
        public char resultFor(long team) {
            if (!played()) return 0;
            int f = team == home ? hg : ag, a = team == home ? ag : hg;
            return f > a ? 'M' : f == a ? 'S' : 'K';
        }
    }

    public static final class Scorer {
        public String key, name;
        public long team;
        public int goals, assists;
        public boolean mine;
    }

    private final NativeCareerRepository repo;
    private Map<Long, String> clubNames;
    private Map<Long, Long> clubLeague;
    private Map<String, String[]> worldPlayers;

    public SeasonData(NativeCareerRepository repo) { this.repo = repo; }

    private static final java.util.WeakHashMap<NativeCareerRepository, Object[]> CACHE = new java.util.WeakHashMap<>();

    /**
     * Instans bersama per save: peta klub/pemain dunia tidak dibangun ulang di setiap layar
     * (penting untuk HP kentang). Dibuat ulang otomatis setiap kali save berubah.
     */
    public static synchronized SeasonData of(NativeCareerRepository repo) {
        int version = repo.document() == null ? 0 : repo.document().changeCount();
        Object[] hit = CACHE.get(repo);
        if (hit != null && (Integer) hit[0] == version) return (SeasonData) hit[1];
        SeasonData fresh = new SeasonData(repo);
        CACHE.put(repo, new Object[]{version, fresh});
        return fresh;
    }

    // ------------------------------------------------------------------ ringkasan

    public JSONObject summary() { return repo.summary(); }
    public long myTeam() { return summary().optLong("team", -1); }
    public long competition() { return summary().optLong("comp", -1); }
    public int season() { return summary().optInt("season", 0); }
    public int rounds() { return summary().optInt("rounds", 38); }
    public String date() { return summary().optString("date", ""); }

    /** Tahun berakhirnya musim ke-n (kontrak "until"): musim 1 berakhir Juni 2027 pada save standar. */
    public int seasonEndYear(int seasonNumber) {
        String d = date();
        int year, month;
        try { year = Integer.parseInt(d.substring(0, 4)); month = Integer.parseInt(d.substring(5, 7)); }
        catch (Exception e) { return 2026 + seasonNumber; }
        int startYear = month >= 7 ? year : year - 1;
        int y0 = startYear - season();
        return y0 + seasonNumber + 1;
    }

    // ------------------------------------------------------------------ nama

    public static String cleanClubName(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        String stripped = KIT_SUFFIX.matcher(s).replaceAll("");
        return stripped.isEmpty() ? s : stripped.trim();
    }

    private void loadWorld() {
        if (clubNames != null) return;
        clubNames = new HashMap<>();
        clubLeague = new HashMap<>();
        worldPlayers = new HashMap<>();
        List<String> keys = new ArrayList<>();
        JSONObject meta = repo.metaKeysHolder();
        Iterator<String> it = meta.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (k.equals("iml_world_v1") || k.startsWith("iml_world_lg_")) keys.add(k);
        }
        // Dunia utama terakhir supaya namanya yang dipakai bila ada duplikat.
        Collections.sort(keys, (x, y) -> x.equals("iml_world_v1") ? 1 : y.equals("iml_world_v1") ? -1 : x.compareTo(y));
        for (String k : keys) {
            JSONObject w;
            try { w = repo.metaObject(k); } catch (JSONException e) { continue; }
            if (w == null) continue;
            long comp = w.optLong("competition", -1);
            if (comp < 0 && k.startsWith("iml_world_lg_")) {
                try { comp = Long.parseLong(k.substring("iml_world_lg_".length())); } catch (NumberFormatException ignored) { }
            }
            JSONObject clubs = w.optJSONObject("clubs");
            if (clubs != null) {
                Iterator<String> ci = clubs.keys();
                while (ci.hasNext()) {
                    String id = ci.next();
                    JSONObject c = clubs.optJSONObject(id);
                    if (c == null) continue;
                    try {
                        long cid = Long.parseLong(id);
                        clubNames.put(cid, cleanClubName(c.optString("name", "")));
                        if (comp > 0) clubLeague.put(cid, comp);
                    } catch (NumberFormatException ignored) { }
                }
            }
            JSONObject players = w.optJSONObject("players");
            if (players != null) {
                Iterator<String> pi = players.keys();
                while (pi.hasNext()) {
                    String pid = pi.next();
                    JSONObject p = players.optJSONObject(pid);
                    if (p == null) continue;
                    worldPlayers.put(pid, new String[]{p.optString("name", ""), p.optString("club", ""),
                            p.optString("pos", ""), p.optString("card", "")});
                }
            }
        }
    }

    public String clubName(long id) {
        String real = ClubNames.real(id);
        if (real != null) return real;
        loadWorld();
        String n = clubNames.get(id);
        if (n == null || n.isEmpty()) {
            if (id == myTeam()) {
                String own = cleanClubName(summary().optString("team_name", ""));
                if (!own.isEmpty()) return own;
            }
            return "Klub #" + id;
        }
        return n;
    }

    public long leagueOfClub(long id) {
        loadWorld();
        Long l = clubLeague.get(id);
        return l == null ? -1 : l;
    }

    public static String leagueName(long comp) {
        for (String[] l : LEAGUES) if (l[0].equals(String.valueOf(comp))) return l[1];
        return comp > 0 ? "Liga " + comp : "Liga";
    }

    public static String leagueCountry(long comp) {
        for (String[] l : LEAGUES) if (l[0].equals(String.valueOf(comp))) return l[2];
        return "";
    }

    public String myLeagueName() {
        String raw = summary().optString("league_name", "");
        String zh = LEAGUE_ZH.get(raw);
        long comp = competition();
        for (String[] l : LEAGUES) if (l[0].equals(String.valueOf(comp))) return l[1];
        return zh != null ? zh : raw;
    }

    public String playerName(String pid) {
        loadWorld();
        String[] p = worldPlayers.get(pid);
        return p == null || p[0].isEmpty() ? null : p[0];
    }

    // ------------------------------------------------------------------ liga

    /** Status liga sendiri musim ini (my_league_state_v1). */
    public JSONObject myState() {
        try {
            JSONObject st = repo.metaObject("my_league_state_v1");
            return st != null && st.optJSONArray("schedule_v2") != null ? st : null;
        } catch (JSONException e) { return null; }
    }

    /** Status liga lain musim ini (iml_news_leagues_v1.leagues[comp]). */
    public JSONObject otherState(long comp) {
        if (comp == competition()) return myState();
        try {
            JSONObject n = repo.metaObject("iml_news_leagues_v1");
            JSONObject leagues = n == null ? null : n.optJSONObject("leagues");
            return leagues == null ? null : leagues.optJSONObject(String.valueOf(comp));
        } catch (JSONException e) { return null; }
    }

    /** Liga yang datanya ada: katalog bawaan lebih dulu, lalu ID kompetisi kustom dari save. */
    public List<Long> availableLeagues() {
        List<Long> out = new ArrayList<>();
        for (String[] l : LEAGUES) {
            long id = Long.parseLong(l[0]);
            if (otherState(id) != null) out.add(id);
        }
        try {
            JSONObject news = repo.metaObject("iml_news_leagues_v1");
            JSONObject savedLeagues = news == null ? null : news.optJSONObject("leagues");
            appendDynamicLeagueIds(out, savedLeagues);
        } catch (JSONException ignored) { }
        return out;
    }

    /**
     * Adds real, numeric custom competition IDs stored in iml_news_leagues_v1.leagues.
     * Keep the built-in catalogue's order, reject malformed/non-object entries, deduplicate,
     * and sort only the additional IDs so the database UI remains stable across JSON key order.
     */
    static void appendDynamicLeagueIds(List<Long> target, JSONObject savedLeagues) {
        if (target == null || savedLeagues == null) return;
        List<Long> custom = new ArrayList<>();
        Iterator<String> keys = savedLeagues.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            long id;
            try {
                id = Long.parseLong(key);
            } catch (NumberFormatException invalidId) {
                continue;
            }
            if (id <= 0L || !String.valueOf(id).equals(key) || target.contains(id)
                    || savedLeagues.optJSONObject(key) == null) continue;
            if (!custom.contains(id)) custom.add(id);
        }
        Collections.sort(custom);
        target.addAll(custom);
    }

    public List<Long> members(JSONObject state, long comp) {
        List<Long> out = new ArrayList<>();
        JSONObject m = state == null ? null : state.optJSONObject("members");
        JSONArray arr = m == null ? null : m.optJSONArray(String.valueOf(comp));
        if (arr == null) {
            try {
                JSONObject lm = repo.metaObject("iml_league_members_v1");
                JSONObject mm = lm == null ? null : lm.optJSONObject("members");
                arr = mm == null ? null : mm.optJSONArray(String.valueOf(comp));
            } catch (JSONException ignored) { }
        }
        if (arr != null) for (int i = 0; i < arr.length(); i++) out.add(arr.optLong(i));
        if (out.isEmpty() && state != null) {
            JSONArray sch = state.optJSONArray("schedule_v2");
            JSONObject f = sch == null ? null : sch.optJSONObject(0);
            JSONArray ml = f == null ? null : f.optJSONArray("match_list");
            if (ml != null) for (int i = 0; i < ml.length(); i++) {
                JSONObject x = ml.optJSONObject(i);
                if (x == null) continue;
                out.add(x.optLong("home_team_id"));
                out.add(x.optLong("away_team_id"));
            }
        }
        return out;
    }

    /** Hasil laga yang sudah dimainkan per putaran (urutan putaran naik). */
    public static Map<Integer, JSONArray> playedRounds(JSONObject state) {
        Map<Integer, JSONArray> out = new java.util.TreeMap<>();
        JSONObject played = state == null ? null : state.optJSONObject("played");
        if (played == null) return out;
        Iterator<String> it = played.keys();
        while (it.hasNext()) {
            String r = it.next();
            JSONObject o = played.optJSONObject(r);
            JSONArray ms = o == null ? null : o.optJSONArray("matches");
            if (ms == null) continue;
            try { out.put(Integer.parseInt(r), ms); } catch (NumberFormatException ignored) { }
        }
        return out;
    }

    /**
     * Peringkat tim sendiri untuk semua layar: klasemen langsung bila sudah bertanding,
     * sebelum itu peringkat dari save (klasemen 0 poin hanya urut abjad). 0 = tidak diketahui.
     */
    public int displayRank() {
        JSONObject st = myState();
        if (st != null) {
            List<Row> rows = standings(st, competition());
            for (int i = 0; i < rows.size(); i++) {
                Row r = rows.get(i);
                if (r.id == myTeam() && r.p > 0) return i + 1;
            }
        }
        return summary().optInt("rank", 0);
    }

    public List<Row> standings(JSONObject state, long comp) {
        Map<Long, Row> t = new LinkedHashMap<>();
        for (long id : members(state, comp)) if (!t.containsKey(id)) { Row r = new Row(); r.id = id; t.put(id, r); }
        for (Map.Entry<Integer, JSONArray> e : playedRounds(state).entrySet()) {
            JSONArray ms = e.getValue();
            java.util.Set<String> seenFixtures = new java.util.HashSet<>();
            for (int i = 0; i < ms.length(); i++) {
                JSONObject m = ms.optJSONObject(i);
                if (m == null) continue;
                long h = m.optLong("home_team_id", -1), a = m.optLong("away_team_id", -1);
                int hg = m.optInt("home_goals", -1), ag = m.optInt("away_goals", -1);
                if (!validStandingResult(m, t.keySet())) continue;
                // Nilai sudah tervalidasi dan kedua klub terdaftar pada kompetisi ini.
                h = m.optLong("home_team_id");
                a = m.optLong("away_team_id");
                hg = m.optInt("home_goals");
                ag = m.optInt("away_goals");
                long low = Math.min(h, a), high = Math.max(h, a);
                String fixtureKey = low + ":" + high;
                if (!seenFixtures.add(fixtureKey)) continue;
                add(t, h, hg, ag);
                add(t, a, ag, hg);
            }
        }
        List<Row> rows = new ArrayList<>(t.values());
        Collections.sort(rows, (x, y) -> {
            if (y.pts != x.pts) return y.pts - x.pts;
            if (y.gd() != x.gd()) return y.gd() - x.gd();
            if (y.gf != x.gf) return y.gf - x.gf;
            return clubName(x.id).compareToIgnoreCase(clubName(y.id));
        });
        return rows;
    }

    static boolean validStandingResult(JSONObject match, java.util.Set<Long> competitionTeams) {
        if (match == null || competitionTeams == null) return false;
        long home = match.optLong("home_team_id", -1);
        long away = match.optLong("away_team_id", -1);
        int homeGoals = match.optInt("home_goals", -1);
        int awayGoals = match.optInt("away_goals", -1);
        return home > 0 && away > 0 && home != away
                && homeGoals >= 0 && awayGoals >= 0
                && homeGoals <= 30 && awayGoals <= 30
                && competitionTeams.contains(home) && competitionTeams.contains(away);
    }

    private static void add(Map<Long, Row> t, long id, int gf, int ga) {
        Row r = t.get(id);
        if (r == null) { r = new Row(); r.id = id; t.put(id, r); }
        r.p++; r.gf += gf; r.ga += ga;
        char res;
        if (gf > ga) { r.w++; r.pts += 3; res = 'M'; }
        else if (gf == ga) { r.d++; r.pts++; res = 'S'; }
        else { r.l++; res = 'K'; }
        r.form = (r.form + res);
        if (r.form.length() > 5) r.form = r.form.substring(r.form.length() - 5);
    }

    /** Semua laga liga (jadwal + hasil) untuk satu putaran. */
    public List<Match> round(JSONObject state, int round) {
        List<Match> out = new ArrayList<>();
        if (state == null) return out;
        JSONArray played = playedRounds(state).get(round);
        JSONArray sch = state.optJSONArray("schedule_v2");
        JSONArray base = null;
        if (sch != null) for (int i = 0; i < sch.length(); i++) {
            JSONObject f = sch.optJSONObject(i);
            if (f != null && f.optInt("fixture") == round) { base = f.optJSONArray("match_list"); break; }
        }
        JSONArray src = played != null ? played : base;
        if (src == null) return out;
        for (int i = 0; i < src.length(); i++) {
            JSONObject m = src.optJSONObject(i);
            if (m == null) continue;
            Match x = new Match();
            x.round = round;
            x.home = m.optLong("home_team_id");
            x.away = m.optLong("away_team_id");
            if (played != null) { x.hg = m.optInt("home_goals"); x.ag = m.optInt("away_goals"); }
            out.add(x);
        }
        return out;
    }

    public int totalRounds(JSONObject state) {
        JSONArray sch = state == null ? null : state.optJSONArray("schedule_v2");
        return sch == null ? 0 : sch.length();
    }

    /** Putaran berikut yang belum dimainkan (1-based). */
    public int currentRound(JSONObject state) {
        if (state == null) return 1;
        int fx = state.optInt("fixture", 1);
        Map<Integer, JSONArray> p = playedRounds(state);
        while (p.containsKey(fx)) fx++;
        return Math.max(1, fx);
    }

    public List<Match> teamMatches(JSONObject state, long team) {
        List<Match> out = new ArrayList<>();
        int n = totalRounds(state);
        for (int r = 1; r <= n; r++) {
            for (Match m : round(state, r)) if (m.home == team || m.away == team) { out.add(m); break; }
        }
        return out;
    }

    public Match nextMatch() {
        JSONObject st = myState();
        long me = myTeam();
        for (Match m : teamMatches(st, me)) if (!m.played()) return m;
        return null;
    }

    /** Performa terakhir (lama → baru), maks n laga. */
    public String form(long team, int n) {
        StringBuilder b = new StringBuilder();
        for (Match m : teamMatches(myState(), team)) {
            char r = m.resultFor(team);
            if (r != 0) b.append(r);
        }
        String s = b.toString();
        return s.length() > n ? s.substring(s.length() - n) : s;
    }

    /** Gol dan assist satu pemain dihitung dalam satu lintasan ledger musim. */
    public int[] playerContribution(String card) throws JSONException {
        int[] result = new int[2];
        JSONObject state = myState();
        JSONObject played = state == null ? null : state.optJSONObject("played");
        if (played == null || card == null) return result;
        Iterator<String> it = played.keys();
        long me = myTeam();
        while (it.hasNext()) {
            String roundKey = it.next();
            JSONObject row = played.optJSONObject(roundKey);
            // Samakan sumber kontribusi pemain dengan leaderboard: hanya ronde
            // yang fixture-nya cocok persis dengan jadwal musim aktif.
            if (row == null || !validPlayedRound(row, roundKey, state, me)) continue;
            JSONObject userMatch = row.optJSONObject("user_match");
            if (userMatch == null) continue;
            result[0] += countCard(userMatch.optJSONArray("goals"), card);
            result[1] += countCard(userMatch.optJSONArray("assists"), card);
        }
        return result;
    }

    private static int countCard(JSONArray events, String card) {
        if (events == null) return 0;
        int count = 0;
        for (int i = 0; i < events.length(); i++) {
            JSONArray pair = events.optJSONArray(i);
            Object value = pair != null && pair.length() > 0 ? pair.opt(0) : events.opt(i);
            if (value != null && card.equals(String.valueOf(value))) count++;
        }
        return count;
    }

    /** Pencetak gol / assist musim ini di liga sendiri. */
    public List<Scorer> scorers(boolean assists, int limit) throws JSONException {
        Map<String, Scorer> map = new LinkedHashMap<>();
        JSONObject st = myState();
        JSONObject played = st == null ? null : st.optJSONObject("played");
        long me = myTeam();
        Map<String, String> ownNames = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) ownNames.put(repo.cardAt(i), repo.displayName(i));
        if (played != null) {
            Iterator<String> it = played.keys();
            while (it.hasNext()) {
                String roundKey = it.next();
                JSONObject entry = played.optJSONObject(roundKey);
                if (entry == null || !validPlayedRound(entry, roundKey, st, me)) continue;
                JSONObject um = entry.optJSONObject("user_match");
                if (um != null) {
                    countOwn(map, um.optJSONArray("goals"), true, me, ownNames);
                    countOwn(map, um.optJSONArray("assists"), false, me, ownNames);
                }
                // Abaikan statistik CPU dari klub yang tidak tercatat bermain pada pekan ini.
                java.util.Set<Long> roundTeams = playedRoundTeams(entry);
                JSONArray cpu = entry.optJSONArray("cpu_player_stats");
                java.util.Set<String> seenCpuPlayers = new java.util.HashSet<>();
                if (cpu != null) for (int i = 0; i < cpu.length(); i++) {
                    JSONObject s = cpu.optJSONObject(i);
                    if (s == null) continue;
                    long team = s.optLong("team_id", -1);
                    if (team <= 0 || !roundTeams.contains(team)) continue;
                    String pid = String.valueOf(s.opt("player_id"));
                    String normalized = MatchEventIdentity.normalize(pid);
                    if (normalized.isEmpty()) continue;
                    int goals = s.optInt("goal", -1), assistsCount = s.optInt("assist", -1);
                    if (goals < 0 || assistsCount < 0 || goals > 30 || assistsCount > 30) continue;
                    String key = team + ":p" + normalized;
                    // Satu baris per pemain/klub/pekan; duplikat ledger tidak boleh menggandakan total.
                    if (!seenCpuPlayers.add(key)) continue;
                    Scorer sc = map.get(key);
                    if (sc == null) {
                        sc = new Scorer();
                        sc.key = key;
                        String rawId = normalized.substring(1);
                        String nm = playerName(rawId);
                        sc.name = nm == null ? "#" + rawId : nm;
                        sc.team = team;
                        map.put(key, sc);
                    }
                    sc.goals += goals;
                    sc.assists += assistsCount;
                }
            }
        }
        List<Scorer> list = new ArrayList<>();
        for (Scorer s : map.values()) if ((assists ? s.assists : s.goals) > 0) list.add(s);
        Collections.sort(list, (x, y) -> {
            int a = assists ? y.assists - x.assists : y.goals - x.goals;
            if (a != 0) return a;
            int b = assists ? y.goals - x.goals : y.assists - x.assists;
            return b != 0 ? b : x.name.compareToIgnoreCase(y.name);
        });
        return list.size() > limit ? new ArrayList<>(list.subList(0, limit)) : list;
    }

    /** Klub yang benar-benar tercatat bertanding pada satu entry hasil pekan. */
    private static java.util.Set<Long> playedRoundTeams(JSONObject entry) {
        java.util.Set<Long> teams = new java.util.HashSet<>();
        JSONArray matches = entry == null ? null : entry.optJSONArray("matches");
        if (matches == null) return teams;
        for (int i = 0; i < matches.length(); i++) {
            JSONObject match = matches.optJSONObject(i);
            if (match == null) continue;
            long home = match.optLong("home_team_id", -1);
            long away = match.optLong("away_team_id", -1);
            if (home > 0) teams.add(home);
            if (away > 0) teams.add(away);
        }
        return teams;
    }

    /** Hanya hitung event dari entry yang punya fixture pekan valid pada jadwal save. */
    private boolean validPlayedRound(JSONObject entry, String roundKey, JSONObject state, long me) {
        int round;
        try { round = Integer.parseInt(roundKey); } catch (NumberFormatException e) { return false; }
        JSONArray schedule = state == null ? null : state.optJSONArray("schedule_v2");
        if (schedule == null) return false;
        JSONArray scheduledMatches = null;
        for (int i = 0; i < schedule.length(); i++) {
            JSONObject fixture = schedule.optJSONObject(i);
            if (fixture != null && fixture.optInt("fixture", -1) == round) {
                scheduledMatches = fixture.optJSONArray("match_list");
                break;
            }
        }
        return validPlayedRoundMatches(scheduledMatches, entry.optJSONArray("matches"), me);
    }

    /** Pure fixture check, shared with tests so malformed ledgers cannot inflate season totals. */
    static boolean validPlayedRoundMatches(JSONArray scheduledMatches, JSONArray playedMatches, long me) {
        if (scheduledMatches == null || scheduledMatches.length() == 0 || playedMatches == null
                || playedMatches.length() != scheduledMatches.length()) return false;
        java.util.Set<String> expected = new java.util.HashSet<>();
        for (int i = 0; i < scheduledMatches.length(); i++) {
            JSONObject scheduled = scheduledMatches.optJSONObject(i);
            if (scheduled == null) return false;
            long home = scheduled.optLong("home_team_id", -1);
            long away = scheduled.optLong("away_team_id", -1);
            if (home <= 0 || away <= 0 || home == away
                    || !expected.add(home + ":" + away)) return false;
        }
        java.util.Set<String> seen = new java.util.HashSet<>();
        boolean ownFixture = false;
        for (int i = 0; i < playedMatches.length(); i++) {
            JSONObject played = playedMatches.optJSONObject(i);
            if (played == null) return false;
            long home = played.optLong("home_team_id", -1), away = played.optLong("away_team_id", -1);
            int hg = played.optInt("home_goals", -1), ag = played.optInt("away_goals", -1);
            if (home <= 0 || away <= 0 || home == away || hg < 0 || ag < 0
                    || hg > 30 || ag > 30) return false;
            String pair = home + ":" + away;
            if (!expected.contains(pair) || !seen.add(pair)) return false;
            if (home == me || away == me) ownFixture = true;
        }
        return ownFixture && seen.size() == expected.size();
    }

    private static void countOwn(Map<String, Scorer> map, JSONArray arr, boolean goal, long me, Map<String, String> names) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            JSONArray pair = arr.optJSONArray(i);
            Object rawCard = pair != null ? (pair.length() > 0 ? pair.opt(0) : null) : arr.opt(i);
            if (rawCard == null || rawCard == JSONObject.NULL) continue;
            String card = String.valueOf(rawCard);
            // Hanya kartu pemain yang benar-benar ada di roster save yang boleh dihitung.
            if (card.isEmpty() || !names.containsKey(card)) continue;
            String key = "c" + card;
            Scorer s = map.get(key);
            if (s == null) {
                s = new Scorer();
                s.key = key;
                String n = names.get(card);
                s.name = n == null ? "#" + card : n;
                s.team = me;
                s.mine = true;
                map.put(key, s);
            }
            if (goal) s.goals++; else s.assists++;
        }
    }

    // ------------------------------------------------------------------ rating pemain liga

    /** Rata-rata rating satu pemain di liga sendiri musim ini (dari iml_player_ratings). */
    public static final class Rated {
        public String key, name;
        public long team;
        public int apps;
        public double avg;
        public boolean mine;
    }

    /**
     * Rata-rata rating per pemain: baris musim {@code season} dengan scope berawalan {@code scopePrefix}
     * (mis. "119:"), menit &gt; 0, minimal {@code minApps} laga. Urut rata-rata turun; nama belum diisi.
     */
    static List<Rated> aggregateRatings(JSONArray rows, int season, String scopePrefix, int minApps) {
        Map<String, Rated> map = new LinkedHashMap<>();
        if (rows != null) for (int i = 0; i < rows.length(); i++) {
            JSONArray r = rows.optJSONArray(i);
            if (r == null || r.optInt(1) != season || r.optDouble(7, 0) <= 0 || r.optDouble(6, 0) <= 0) continue;
            if (!String.valueOf(r.opt(0)).startsWith(scopePrefix)) continue;
            String key = String.valueOf(r.opt(4));
            Rated x = map.get(key);
            if (x == null) { x = new Rated(); x.key = key; map.put(key, x); }
            x.apps++;
            x.avg += r.optDouble(6);
            x.team = r.optLong(3);
        }
        List<Rated> out = new ArrayList<>();
        for (Rated x : map.values()) {
            if (x.apps < minApps) continue;
            x.avg /= x.apps;
            out.add(x);
        }
        Collections.sort(out, (a, b) -> {
            int c = Double.compare(b.avg, a.avg);
            if (c != 0) return c;
            return b.apps - a.apps;
        });
        return out;
    }

    /** Statistik satu pemain di satu musim/scope dari tabel rating. */
    public static final class PlayerSeason {
        public int apps, goals, assists;
        public double avg;
    }

    /**
     * Jumlah laga (menit &gt; 0), gol, assist, rata-rata rating untuk kunci {@code key} (mis. "n123")
     * pada musim {@code season} dan scope berawalan {@code scopePrefix}. Kolom: 9 = gol, 10 = assist.
     */
    static PlayerSeason aggregatePlayer(JSONArray rows, int season, String scopePrefix, String key) {
        PlayerSeason x = new PlayerSeason();
        double sum = 0;
        if (rows != null) for (int i = 0; i < rows.length(); i++) {
            JSONArray r = rows.optJSONArray(i);
            if (r == null || r.optInt(1) != season || r.optDouble(7, 0) <= 0) continue;
            if (!String.valueOf(r.opt(0)).startsWith(scopePrefix) || !key.equals(String.valueOf(r.opt(4)))) continue;
            x.apps++;
            x.goals += r.optInt(9);
            x.assists += r.optInt(10);
            sum += r.optDouble(6);
        }
        x.avg = x.apps == 0 ? 0 : sum / x.apps;
        return x;
    }

    /** Statistik liga sendiri musim ini untuk pemain dunia dengan id {@code worldId}. */
    public PlayerSeason playerSeason(String worldId) {
        return aggregatePlayer(repo.ratingRows(), season(), competition() + ":", "n" + worldId);
    }

    /** Pemain dengan rata-rata rating tertinggi di liga sendiri musim ini. Kunci 'c'+kartu = pemain sendiri, 'n'+id = dunia. */
    public List<Rated> ratingLeaders(int limit, int minApps) {
        List<Rated> all = aggregateRatings(repo.ratingRows(), season(), competition() + ":", minApps);
        Map<String, String> ownNames = new HashMap<>();
        try {
            for (int i = 0; i < repo.playerCount(); i++) ownNames.put(repo.cardAt(i), repo.displayName(i));
        } catch (JSONException ignored) { }
        List<Rated> out = new ArrayList<>();
        for (Rated x : all) {
            String id = x.key.length() > 1 ? x.key.substring(1) : x.key;
            if (x.key.startsWith("c")) {
                String n = ownNames.get(id);
                x.name = n == null ? "#" + id : n;
                x.mine = true;
            } else if (x.key.startsWith("n")) {
                String n = playerName(id);
                x.name = n == null ? "#" + id : n;
            } else {
                continue; // jenis kunci lain tidak dikenal: tidak ditebak
            }
            out.add(x);
            if (out.size() >= limit) break;
        }
        return out;
    }

    // ------------------------------------------------------------------ Eropa

    public JSONObject europeComp(String key) {
        try {
            JSONObject e = repo.metaObject("iml_europe_v1");
            JSONObject cur = e == null ? null : e.optJSONObject("cur");
            JSONObject comps = cur == null ? null : cur.optJSONObject("comps");
            return comps == null ? null : comps.optJSONObject(key);
        } catch (JSONException ex) { return null; }
    }

    public static String europeName(String key) {
        switch (key) {
            case "ucl": return "Liga Champions";
            case "uel": return "Liga Europa";
            case "uecl": return "Liga Konferensi";
            default: return key.toUpperCase(Locale.ROOT);
        }
    }

    public List<String> europeKeys() {
        List<String> out = new ArrayList<>();
        try {
            JSONObject e = repo.metaObject("iml_europe_v1");
            JSONObject cur = e == null ? null : e.optJSONObject("cur");
            JSONObject comps = cur == null ? null : cur.optJSONObject("comps");
            if (comps != null) {
                Iterator<String> it = comps.keys();
                while (it.hasNext()) out.add(it.next());
            }
        } catch (JSONException ignored) { }
        Collections.sort(out, (a, b) -> rankEurope(a) - rankEurope(b));
        return out;
    }

    private static int rankEurope(String k) { return "ucl".equals(k) ? 0 : "uel".equals(k) ? 1 : 2; }

    public List<Match> europeMatches(String key) {
        List<Match> out = new ArrayList<>();
        JSONObject c = europeComp(key);
        JSONArray ms = c == null ? null : c.optJSONArray("matches");
        if (ms == null) return out;
        for (int i = 0; i < ms.length(); i++) {
            JSONObject m = ms.optJSONObject(i);
            if (m == null) continue;
            Match x = new Match();
            x.round = m.optInt("md", 0);
            x.home = m.optLong("home");
            x.away = m.optLong("away");
            if (!m.isNull("hg") && m.has("hg")) x.hg = m.optInt("hg", -1);
            if (!m.isNull("ag") && m.has("ag")) x.ag = m.optInt("ag", -1);
            x.date = m.optString("date", "");
            x.label = m.optString("id", "");
            parseGoals(m.optJSONArray("scorers"), x.goals);
            out.add(x);
        }
        return out;
    }

    public List<Row> europeTable(String key) {
        Map<Long, Row> t = new LinkedHashMap<>();
        JSONObject c = europeComp(key);
        JSONArray order = c == null ? null : c.optJSONArray("order");
        if (order != null) for (int i = 0; i < order.length(); i++) {
            Row r = new Row(); r.id = order.optLong(i); t.put(r.id, r);
        }
        for (Match m : europeMatches(key)) {
            if (!m.played() || !m.label.contains("-L")) continue;
            add(t, m.home, m.hg, m.ag);
            add(t, m.away, m.ag, m.hg);
        }
        List<Row> rows = new ArrayList<>(t.values());
        Collections.sort(rows, (x, y) -> {
            if (y.pts != x.pts) return y.pts - x.pts;
            if (y.gd() != x.gd()) return y.gd() - x.gd();
            return y.gf - x.gf;
        });
        return rows;
    }

    public String europeOrigin(String key, long team) {
        JSONObject c = europeComp(key);
        JSONObject o = c == null ? null : c.optJSONObject("origin");
        String raw = o == null ? "" : o.optString(String.valueOf(team), "");
        if (raw.isEmpty()) return "";
        for (Map.Entry<String, String> e : LEAGUE_ZH.entrySet()) {
            if (raw.startsWith(e.getKey())) return e.getValue() + " " + raw.substring(e.getKey().length()).replace("第", "#");
        }
        return raw;
    }

    // ------------------------------------------------------------------ Eropa: babak gugur

    /** Satu pertemuan babak gugur (dua leg). Hanya membaca save; tidak mengarang skor. */
    public static final class Tie {
        public String stage = "";
        public long a, b;
        public long winner = -1;
        public final List<Match> legs = new ArrayList<>();
        /** Skor babak tambahan / adu penalti apa adanya dari save ("" bila tidak ada). */
        public String extraTime = "", penalties = "";
        public boolean legPlayed(int i) { return i < legs.size() && legs.get(i).played(); }
        public boolean anyPlayed() { for (Match m : legs) if (m.played()) return true; return false; }
        /** Agregat gol tim t dari leg yang sudah dimainkan. */
        public int aggregate(long t) {
            int g = 0;
            for (Match m : legs) {
                if (!m.played()) continue;
                if (m.home == t) g += m.hg; else if (m.away == t) g += m.ag;
            }
            return g;
        }
        public boolean involves(long t) { return a == t || b == t; }
    }

    private static final String[] KO_ORDER = {"po", "r16", "qf", "sf", "f", "final"};

    public static String koStageName(String stage) {
        switch (stage) {
            case "po": return "Play-off";
            case "r16": return "16 besar";
            case "qf": return "Perempat final";
            case "sf": return "Semifinal";
            case "f": case "final": return "Final";
            default: return stage.toUpperCase(Locale.ROOT);
        }
    }

    /** Babak gugur kompetisi Eropa, berurutan po -> final; babak kosong dilewati. */
    public List<Tie> europeKnockout(String key) {
        List<Tie> out = new ArrayList<>();
        JSONObject c = europeComp(key);
        JSONObject ko = c == null ? null : c.optJSONObject("ko");
        if (ko == null) return out;
        for (String st : KO_ORDER) {
            JSONArray arr = ko.optJSONArray(st);
            if (arr == null) continue;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject t = arr.optJSONObject(i);
                if (t == null) continue;
                out.add(parseTie(st, t));
            }
        }
        return out;
    }

    static Tie parseTie(String stage, JSONObject t) {
        Tie x = new Tie();
        x.stage = stage;
        x.a = t.optLong("a");
        x.b = t.optLong("b");
        if (!t.isNull("winner") && t.has("winner")) x.winner = t.optLong("winner", -1);
        x.extraTime = pair(t.optJSONArray("et"));
        x.penalties = pair(t.optJSONArray("pens"));
        JSONArray legs = t.optJSONArray("legs");
        if (legs != null) for (int i = 0; i < legs.length(); i++) {
            JSONObject m = legs.optJSONObject(i);
            if (m == null) continue;
            Match g = new Match();
            g.round = i + 1;
            g.home = m.optLong("home");
            g.away = m.optLong("away");
            if (!m.isNull("hg") && m.has("hg")) g.hg = m.optInt("hg", -1);
            if (!m.isNull("ag") && m.has("ag")) g.ag = m.optInt("ag", -1);
            g.date = m.optString("date", "");
            g.label = m.optString("id", "");
            parseGoals(m.optJSONArray("scorers"), g.goals);
            x.legs.add(g);
        }
        return x;
    }

    /** Isi {nama, assist} dari array "scorers" save; entri tanpa nama dilewati. */
    static void parseGoals(JSONArray arr, List<String[]> into) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String name = o.isNull("name") ? "" : o.optString("name", "");
            if (name.isEmpty()) continue;
            String as = o.isNull("assist") ? "" : o.optString("assist", "");
            into.add(new String[]{name, as});
        }
    }

    private static String pair(JSONArray a) {
        if (a == null || a.length() < 2) return "";
        return a.optInt(0) + "-" + a.optInt(1);
    }

    /** Juara/finalis bila sudah ada di save; -1 bila belum. */
    public long europeChampion(String key) {
        JSONObject c = europeComp(key);
        return c == null || c.isNull("champion") ? -1 : c.optLong("champion", -1);
    }

    public long europeRunnerUp(String key) {
        JSONObject c = europeComp(key);
        return c == null || c.isNull("runner_up") ? -1 : c.optLong("runner_up", -1);
    }
}
