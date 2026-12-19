package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * Transactional native port of the legacy switchClub() operation.
 *
 * All affected JSON is prepared on detached copies. The live SaveDocument is
 * changed only after target, schedule, roster IDs and metadata have validated.
 */
public final class NativeClubSwitchService {
    private static final String STATE = "my_league_state_v1";
    private static final String MAIN_WORLD = "iml_world_v1";
    private static final String NEWS = "iml_news_leagues_v1";
    private static final String[] CLUB_NUMBERS = {"n", "squad_value", "payroll", "wage_cap", "budget", "level"};
    private static final String[] MOVE_TO_NEW = {"salt", "lg_scale", "dedup", "carded", "sbase"};
    private static final String[] MOVE_TO_OLD = {"xl", "ysalt"};

    private NativeClubSwitchService() { }

    public static final class Result {
        public final int movedPlayers;
        public final int receivedPlayers;
        public final boolean crossCompetition;
        public final String clubName;
        Result(int moved, int received, boolean cross, String name) {
            movedPlayers = moved; receivedPlayers = received;
            crossCompetition = cross; clubName = name;
        }
    }

    public static final class ClubOption {
        public final long id, competition;
        public final String name, league;
        ClubOption(long id, long competition, String name, String league) {
            this.id = id; this.competition = competition; this.name = name; this.league = league;
        }
        @Override public String toString() { return name + " · " + league; }
    }

    public static List<ClubOption> availableClubs(SaveFileCodec.SaveDocument document) throws JSONException {
        if (document == null) return Collections.emptyList();
        JSONObject meta = document.getData().optJSONObject("meta");
        if (meta == null) return Collections.emptyList();
        List<ClubOption> result = new ArrayList<>();
        Iterator<String> keys = meta.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!key.matches("iml_world(_v1|_lg_\\d+)")) continue;
            JSONObject world = metaObject(meta, key, false);
            JSONObject clubs = world == null ? null : world.optJSONObject("clubs");
            if (clubs == null) continue;
            Iterator<String> ids = clubs.keys();
            while (ids.hasNext()) {
                String rawId = ids.next();
                JSONObject club = clubs.optJSONObject(rawId);
                if (club == null) continue;
                try {
                    long competition = world.optLong("competition", -1);
                    if (competition < 0 && key.startsWith("iml_world_lg_")) {
                        try { competition = Long.parseLong(key.substring("iml_world_lg_".length())); }
                        catch (NumberFormatException ignored) { }
                    }
                    result.add(new ClubOption(Long.parseLong(rawId), competition,
                            club.optString("name", "Klub " + rawId),
                            club.optString("league", "Liga " + competition)));
                } catch (NumberFormatException ignored) { }
            }
        }
        Collections.sort(result, (a, b) -> {
            int league = a.league.compareToIgnoreCase(b.league);
            return league != 0 ? league : a.name.compareToIgnoreCase(b.name);
        });
        return result;
    }

    private static final class Target {
        final String key;
        final long id, competition;
        final JSONObject world, club;
        Target(String key, long id, long competition, JSONObject world, JSONObject club) {
            this.key = key; this.id = id; this.competition = competition;
            this.world = world; this.club = club;
        }
    }

    public static Result switchClub(SaveFileCodec.SaveDocument document, long targetId,
                                    boolean useTargetBudget) throws JSONException {
        if (document == null) throw new IllegalArgumentException("Save kosong");
        JSONObject live = document.getData();
        String readOnly = SaveGuard.problem(live);
        if (readOnly != null) throw new IllegalStateException("Save hanya-baca: " + readOnly);

        // Clone the complete root first: any validation or preparation error leaves live untouched.
        JSONObject root = new JSONObject(live.toString());
        JSONObject meta = requiredObject(root, "meta");
        JSONObject summary = requiredObject(root, "summary");
        long oldId = summary.optLong("team", -1);
        long oldCompetition = summary.optLong("comp", -1);
        if (oldId < 0 || oldCompetition < 0) throw new JSONException("Identitas klub aktif tidak valid");
        if (oldId == targetId) throw new IllegalArgumentException("Klub itu sedang digunakan");

        JSONObject state = metaObject(meta, STATE, true);
        JSONObject oldWorld = metaObject(meta, MAIN_WORLD, true);
        JSONObject played = objectOrEmpty(state.optJSONObject("played"));
        boolean finished = summary.optBoolean("finished", false);
        if (!finished && played.length() > 0)
            throw new IllegalStateException("Ganti klub hanya bisa di awal musim atau setelah musim selesai");

        Target target = findTarget(meta, targetId);
        if (target == null) throw new IllegalArgumentException("Klub tujuan tidak ditemukan di data save");
        if (target.competition < 0) throw new JSONException("ID kompetisi klub tujuan tidak valid");
        JSONObject oldClubs = requiredObject(oldWorld, "clubs");
        JSONObject oldPlayers = requiredObject(oldWorld, "players");
        JSONObject oldClub = oldClubs.optJSONObject(String.valueOf(oldId));
        if (oldClub == null) throw new JSONException("Data klub aktif tidak ditemukan");
        boolean same = MAIN_WORLD.equals(target.key);
        JSONObject targetClub = same
                ? oldClubs.optJSONObject(String.valueOf(targetId))
                : target.club;
        if (targetClub == null) throw new JSONException("Data klub tujuan tidak lengkap");
        JSONObject targetWorld = same ? oldWorld : target.world;
        JSONObject targetPlayers = requiredObject(targetWorld, "players");

        JSONObject news = meta.has(NEWS) ? metaObject(meta, NEWS, true) : null;
        JSONObject leagueArchive = !same && news != null ? news.optJSONObject("leagues") : null;
        JSONObject archivedTarget = leagueArchive == null ? null
                : leagueArchive.optJSONObject(String.valueOf(target.competition));

        JSONArray schedule;
        JSONObject nextPlayed;
        int nextFixture;
        boolean nextCompleted;
        if (same) {
            schedule = state.optJSONArray("schedule_v2");
            if (schedule == null) throw new JSONException("Jadwal liga aktif tidak ditemukan");
            schedule = new JSONArray(schedule.toString());
            nextPlayed = playedForUser(played, targetId);
            nextFixture = state.optInt("fixture", 1);
            nextCompleted = state.optBoolean("completed", false);
        } else if (finished) {
            if (archivedTarget == null || archivedTarget.optJSONArray("schedule_v2") == null
                    || archivedTarget.optJSONObject("played") == null
                    || archivedTarget.optJSONObject("played").length()
                    < archivedTarget.optJSONArray("schedule_v2").length())
                throw new IllegalStateException("Hasil musim liga tujuan tidak tersedia lengkap");
            schedule = new JSONArray(archivedTarget.getJSONArray("schedule_v2").toString());
            nextPlayed = playedForUser(archivedTarget.getJSONObject("played"), targetId);
            nextFixture = schedule.length();
            nextCompleted = true;
        } else {
            if (archivedTarget != null && objectOrEmpty(archivedTarget.optJSONObject("played")).length() > 0)
                throw new IllegalStateException("Liga tujuan sudah berjalan");
            if (archivedTarget != null && archivedTarget.optJSONArray("schedule_v2") != null
                    && archivedTarget.getJSONArray("schedule_v2").length() > 0) {
                schedule = new JSONArray(archivedTarget.getJSONArray("schedule_v2").toString());
            } else {
                JSONArray members = state.optJSONObject("members") == null ? null
                        : state.getJSONObject("members").optJSONArray(String.valueOf(target.competition));
                List<Long> ids = new ArrayList<>();
                if (members != null) {
                    for (int i = 0; i < members.length(); i++) ids.add(members.optLong(i, -1));
                } else {
                    Iterator<String> keys = requiredObject(targetWorld, "clubs").keys();
                    while (keys.hasNext()) {
                        try { ids.add(Long.parseLong(keys.next())); } catch (NumberFormatException ignored) { }
                    }
                }
                if (!ids.contains(targetId)) throw new JSONException("Klub tujuan tidak terdaftar di liganya");
                schedule = generateSchedule(ids);
            }
            nextPlayed = new JSONObject();
            nextFixture = 1;
            nextCompleted = false;
        }
        if (!scheduleContains(schedule, targetId))
            throw new JSONException("Jadwal liga tujuan tidak memuat klub tersebut");

        List<String> mine = playerIds(oldPlayers, oldId);
        List<String> theirs = same ? playerIds(oldPlayers, targetId) : playerIds(targetPlayers, targetId);
        if (!same) {
            for (String id : mine) if (targetPlayers.has(id))
                throw new JSONException("ID pemain bentrok di liga tujuan: " + id);
            for (String id : theirs) if (oldPlayers.has(id))
                throw new JSONException("ID pemain bentrok di liga lama: " + id);
        }

        JSONObject oldWorldCopy = oldWorld;
        JSONObject targetWorldCopy = targetWorld;
        JSONObject oldClubCopy = oldClub;
        JSONObject targetClubCopy = targetClub;
        double destinationBudget = targetClubCopy.optDouble("budget", Double.NaN);

        // Roster ownership is swapped, not merely reassigned one way.
        if (same) {
            for (String id : mine) oldPlayers.getJSONObject(id).put("club", targetId);
            for (String id : theirs) oldPlayers.getJSONObject(id).put("club", oldId);
        } else {
            for (String id : mine) {
                JSONObject player = oldPlayers.getJSONObject(id);
                oldPlayers.remove(id);
                player.put("club", targetId);
                targetPlayers.put(id, player);
            }
            for (String id : theirs) {
                JSONObject player = targetPlayers.getJSONObject(id);
                targetPlayers.remove(id);
                player.put("club", oldId);
                oldPlayers.put(id, player);
            }
        }
        for (String field : CLUB_NUMBERS) {
            Object a = oldClubCopy.opt(field), b = targetClubCopy.opt(field);
            if (a instanceof Number && b instanceof Number) {
                oldClubCopy.put(field, b);
                targetClubCopy.put(field, a);
            }
        }

        if (useTargetBudget && !Double.isNaN(destinationBudget)) {
            JSONObject finance = metaObject(meta, "iml_finance_v1", true);
            finance.put("budget", destinationBudget);
            meta.put("iml_finance_v1", finance.toString());
        }

        if (!same && news != null) {
            JSONObject leagues = news.optJSONObject("leagues");
            if (leagues == null) { leagues = new JSONObject(); news.put("leagues", leagues); }
            JSONObject dates = collectNewsDates(news);
            JSONObject oldEntry = new JSONObject()
                    .put("season", state.optInt("season"))
                    .put("competition_id", oldCompetition)
                    .put("team_id", oldId)
                    .put("fixture", finished ? state.optJSONArray("schedule_v2").length() + 1 : 1)
                    .put("played", finished ? playedForNews(played, dates) : new JSONObject())
                    .put("source", "simulated")
                    .put("schedule_v2", state.optJSONArray("schedule_v2") == null
                            ? new JSONArray() : new JSONArray(state.getJSONArray("schedule_v2").toString()))
                    .put("pn", new JSONObject())
                    .put("completed", finished);
            leagues.remove(String.valueOf(target.competition));
            leagues.put(String.valueOf(oldCompetition), oldEntry);
            meta.put(NEWS, news.toString());
        }

        // Cross-competition swap: destination world becomes primary, old world is archived.
        if (!same) {
            for (String field : MOVE_TO_NEW) if (targetWorldCopy.has(field)) {
                oldWorldCopy.put(field, targetWorldCopy.opt(field));
                targetWorldCopy.remove(field);
            }
            for (String field : MOVE_TO_OLD) if (oldWorldCopy.has(field)) {
                targetWorldCopy.put(field, oldWorldCopy.opt(field));
                oldWorldCopy.remove(field);
            }
            meta.put(MAIN_WORLD, targetWorldCopy.toString());
            meta.put("iml_world_lg_" + oldCompetition, oldWorldCopy.toString());
            meta.remove(target.key);
        } else {
            meta.put(MAIN_WORLD, oldWorldCopy.toString());
        }

        state.put("team_id", targetId);
        state.put("competition_id", target.competition);
        state.put("schedule_v2", schedule);
        state.put("played", nextPlayed);
        state.put("fixture", nextFixture);
        state.put("completed", nextCompleted);
        meta.put(STATE, state.toString());

        // Keep the Europe, summary, squad identity and coach references aligned.
        JSONObject europe = optionalMetaObject(meta, "iml_europe_v1");
        if (europe != null) {
            JSONObject current = europe.optJSONObject("cur");
            if (current != null) {
                current.put("team", targetId);
                JSONObject comps = current.optJSONObject("comps");
                String own = null;
                if (comps != null) {
                    Iterator<String> keys = comps.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        JSONObject comp = comps.optJSONObject(key);
                        if (contains(comp == null ? null : comp.optJSONArray("order"), targetId)
                                || contains(comp == null ? null : comp.optJSONArray("ranked"), targetId)) { own = key; break; }
                    }
                }
                current.put("own", own == null ? JSONObject.NULL : own);
                meta.put("iml_europe_v1", europe.toString());
            }
        }
        String rawClubName = targetClubCopy.optString("name", "Klub " + targetId);
        String youthName = clubYouthField(meta, targetId, "name");
        String clubName = youthName.isEmpty() ? cleanClub(rawClubName) : youthName;
        summary.put("team", targetId);
        summary.put("comp", target.competition);
        summary.put("team_name", cleanClub(clubName));
        String leagueName = targetClubCopy.optString("league", "");
        if (!leagueName.isEmpty()) summary.put("league_name", leagueName);
        summary.put("rounds", schedule.length());
        if (nextCompleted) {
            summary.put("round", schedule.length());
            summary.put("rank", 0).put("points", 0).put("won", 0).put("drawn", 0).put("lost", 0);
            summary.put("points", 0); summary.put("won", 0);
            summary.put("drawn", 0); summary.put("lost", 0);
        } else {
            summary.put("round", 1); summary.put("points", 0);
            summary.put("won", 0); summary.put("drawn", 0); summary.put("lost", 0);
        }

        updateSquadIdentity(root, targetId, clubName, clubYouthField(meta, targetId, "code"), rawClubName);
        String mark = root.optString("mark", "");
        String[] markParts = mark.split("\\|", -1);
        if (markParts.length >= 5) { markParts[0] = String.valueOf(targetId); root.put("mark", join(markParts, "|")); }
        JSONObject coach = optionalMetaObject(meta, "iml_coach_v1");
        if (coach != null && coach.optJSONObject("employment") != null) {
            coach.getJSONObject("employment").put("club", targetId);
            meta.put("iml_coach_v1", coach.toString());
        }

        // Commit prepared root only after every transformation has succeeded.
        SaveIntegrity.mark(root, SaveIntegrity.WORLD);
        Iterator<String> oldKeys = live.keys();
        List<String> remove = new ArrayList<>();
        while (oldKeys.hasNext()) remove.add(oldKeys.next());
        for (String key : remove) live.remove(key);
        Iterator<String> newKeys = root.keys();
        while (newKeys.hasNext()) {
            String key = newKeys.next();
            live.put(key, root.get(key));
        }
        document.markDirty();
        NativeCareerRepository.invalidate(document);
        return new Result(mine.size(), theirs.size(), !same, clubName);
    }

    private static Target findTarget(JSONObject meta, long id) throws JSONException {
        Iterator<String> keys = meta.keys();
        String wanted = String.valueOf(id);
        while (keys.hasNext()) {
            String key = keys.next();
            if (!key.matches("iml_world(_v1|_lg_\\d+)")) continue;
            JSONObject world = metaObject(meta, key, false);
            if (world == null) continue;
            JSONObject clubs = world.optJSONObject("clubs");
            JSONObject club = clubs == null ? null : clubs.optJSONObject(wanted);
            if (club != null) {
                long competition = world.optLong("competition", -1);
                if (competition < 0 && key.startsWith("iml_world_lg_")) {
                    try { competition = Long.parseLong(key.substring("iml_world_lg_".length())); }
                    catch (NumberFormatException ignored) { }
                }
                return new Target(key, id, competition, world, club);
            }
        }
        return null;
    }

    private static JSONObject metaObject(JSONObject meta, String key, boolean required) throws JSONException {
        Object raw = meta.opt(key);
        JSONObject value = null;
        if (raw instanceof JSONObject) value = (JSONObject) raw;
        else if (raw != null) {
            String text = String.valueOf(raw).trim();
            if (text.startsWith("{")) value = new JSONObject(text);
        }
        if (value == null && required) throw new JSONException("Metadata " + key + " tidak tersedia");
        return value == null ? null : new JSONObject(value.toString());
    }

    private static JSONObject optionalMetaObject(JSONObject meta, String key) throws JSONException {
        return metaObject(meta, key, false);
    }

    private static JSONObject requiredObject(JSONObject parent, String key) throws JSONException {
        JSONObject value = parent.optJSONObject(key);
        if (value == null) throw new JSONException("Objek " + key + " tidak tersedia");
        return value;
    }

    private static JSONObject objectOrEmpty(JSONObject value) { return value == null ? new JSONObject() : value; }

    private static List<String> playerIds(JSONObject players, long club) {
        List<String> result = new ArrayList<>();
        Iterator<String> keys = players.keys();
        while (keys.hasNext()) {
            String id = keys.next();
            JSONObject player = players.optJSONObject(id);
            if (player != null && player.optLong("club", Long.MIN_VALUE) == club) result.add(id);
        }
        return result;
    }

    private static JSONObject playedForUser(JSONObject source, long club) throws JSONException {
        JSONObject result = new JSONObject();
        Iterator<String> keys = source.keys();
        while (keys.hasNext()) {
            String round = keys.next();
            JSONObject original = source.getJSONObject(round);
            JSONObject entry = new JSONObject(original.toString());
            String outcome = roundResult(original.optJSONArray("matches"), club);
            if (outcome == null) entry.remove("result"); else entry.put("result", outcome);
            if (!(entry.opt("cpu_player_stats") instanceof JSONArray)) {
                JSONArray stats = new JSONArray();
                JSONArray legacy = original.optJSONArray("ps");
                if (legacy != null) for (int i = 0; i < legacy.length(); i++) {
                    JSONArray row = legacy.optJSONArray(i);
                    if (row == null) continue;
                    Object playerId = row.opt(1);
                    long numeric;
                    try { numeric = Long.parseLong(String.valueOf(playerId)); playerId = numeric; }
                    catch (Exception ignored) { }
                    stats.put(new JSONObject().put("team_id", row.optLong(0))
                            .put("player_id", playerId).put("goal", row.optInt(2))
                            .put("assist", row.optInt(3)));
                }
                entry.put("cpu_player_stats", stats);
            }
            result.put(round, entry);
        }
        return result;
    }

    private static JSONObject collectNewsDates(JSONObject news) throws JSONException {
        JSONObject dates = new JSONObject();
        if (news == null) return dates;
        JSONObject leagues = news.optJSONObject("leagues");
        if (leagues == null) return dates;
        Iterator<String> leagueKeys = leagues.keys();
        while (leagueKeys.hasNext()) {
            JSONObject league = leagues.optJSONObject(leagueKeys.next());
            JSONObject played = league == null ? null : league.optJSONObject("played");
            if (played == null) continue;
            Iterator<String> rounds = played.keys();
            while (rounds.hasNext()) {
                String round = rounds.next();
                JSONObject entry = played.optJSONObject(round);
                if (entry != null && !dates.has(round) && entry.has("date")
                        && !entry.isNull("date")) dates.put(round, entry.opt("date"));
            }
        }
        return dates;
    }

    private static JSONObject playedForNews(JSONObject source, JSONObject dates) throws JSONException {
        JSONObject result = new JSONObject();
        Iterator<String> keys = source.keys();
        while (keys.hasNext()) {
            String round = keys.next();
            JSONObject entry = new JSONObject(source.getJSONObject(round).toString());
            if (!entry.has("date") && dates != null && dates.has(round))
                entry.put("date", dates.get(round));
            if (!(entry.opt("ps") instanceof JSONArray)) {
                JSONArray stats = new JSONArray();
                JSONArray cpu = entry.optJSONArray("cpu_player_stats");
                if (cpu != null) for (int i = 0; i < cpu.length(); i++) {
                    JSONObject row = cpu.optJSONObject(i);
                    if (row != null) stats.put(new JSONArray().put(row.optLong("team_id"))
                            .put(String.valueOf(row.opt("player_id"))).put(row.optInt("goal")).put(row.optInt("assist")));
                }
                entry.put("ps", stats);
            }
            result.put(round, entry);
        }
        return result;
    }

    private static JSONObject standings(JSONObject played) throws JSONException {
        JSONObject table = new JSONObject();
        Iterator<String> rounds = played.keys();
        while (rounds.hasNext()) {
            JSONObject round = played.getJSONObject(rounds.next());
            JSONArray matches = round.optJSONArray("matches");
            if (matches == null) continue;
            for (int i = 0; i < matches.length(); i++) {
                JSONObject match = matches.optJSONObject(i);
                if (match == null) continue;
                long home = match.optLong("home_team_id", -1), away = match.optLong("away_team_id", -1);
                int hg = match.optInt("home_goals", -1), ag = match.optInt("away_goals", -1);
                if (home < 0 || away < 0 || hg < 0 || ag < 0) continue;
                JSONObject h = table.optJSONObject(String.valueOf(home));
                if (h == null) { h = new JSONObject().put("id", home).put("played", 0).put("won", 0)
                        .put("drawn", 0).put("lost", 0).put("gf", 0).put("ga", 0).put("gd", 0).put("points", 0); table.put(String.valueOf(home), h); }
                JSONObject a = table.optJSONObject(String.valueOf(away));
                if (a == null) { a = new JSONObject().put("id", away).put("played", 0).put("won", 0)
                        .put("drawn", 0).put("lost", 0).put("gf", 0).put("ga", 0).put("gd", 0).put("points", 0); table.put(String.valueOf(away), a); }
                h.put("played", h.optInt("played") + 1).put("gf", h.optInt("gf") + hg).put("ga", h.optInt("ga") + ag);
                a.put("played", a.optInt("played") + 1).put("gf", a.optInt("gf") + ag).put("ga", a.optInt("ga") + hg);
                if (hg > ag) { h.put("won", h.optInt("won") + 1).put("points", h.optInt("points") + 3); a.put("lost", a.optInt("lost") + 1); }
                else if (hg < ag) { a.put("won", a.optInt("won") + 1).put("points", a.optInt("points") + 3); h.put("lost", h.optInt("lost") + 1); }
                else { h.put("drawn", h.optInt("drawn") + 1).put("points", h.optInt("points") + 1); a.put("drawn", a.optInt("drawn") + 1).put("points", a.optInt("points") + 1); }
                h.put("gd", h.optInt("gf") - h.optInt("ga")); a.put("gd", a.optInt("gf") - a.optInt("ga"));
            }
        }
        return table;
    }

    private static String roundResult(JSONArray matches, long club) {
        if (matches == null) return null;
        for (int i = 0; i < matches.length(); i++) {
            JSONObject match = matches.optJSONObject(i);
            if (match == null) continue;
            boolean home = match.optLong("home_team_id", -1) == club;
            boolean away = match.optLong("away_team_id", -1) == club;
            if (!home && !away) continue;
            int gf = match.optInt(home ? "home_goals" : "away_goals");
            int ga = match.optInt(home ? "away_goals" : "home_goals");
            return gf > ga ? "WIN" : gf == ga ? "DRAW" : "LOSE";
        }
        return null;
    }

    private static JSONArray generateSchedule(List<Long> source) throws JSONException {
        List<Long> teams = new ArrayList<>(source);
        if (teams.size() < 2) throw new JSONException("Anggota liga tidak cukup untuk membuat jadwal");
        if (teams.size() % 2 != 0) teams.add(null);
        int n = teams.size();
        List<List<long[]>> halves = new ArrayList<>();
        for (int round = 0; round < n - 1; round++) {
            List<long[]> matches = new ArrayList<>();
            for (int k = 0; k < n / 2; k++) {
                int a, b;
                if (k == 0) { a = n - 1; b = round; }
                else {
                    a = (round + k) % (n - 1);
                    b = ((round - k) % (n - 1) + (n - 1)) % (n - 1);
                }
                Long home = round % 2 != 0 ? teams.get(b) : teams.get(a);
                Long away = round % 2 != 0 ? teams.get(a) : teams.get(b);
                if (home != null && away != null) matches.add(new long[]{home, away});
            }
            halves.add(matches);
        }
        List<List<long[]>> all = new ArrayList<>(halves);
        for (List<long[]> half : halves) {
            List<long[]> reverse = new ArrayList<>();
            for (long[] match : half) reverse.add(new long[]{match[1], match[0]});
            all.add(reverse);
        }
        JSONArray schedule = new JSONArray();
        for (int i = 0; i < all.size(); i++) {
            JSONArray matches = new JSONArray();
            for (long[] pair : all.get(i)) matches.put(new JSONObject()
                    .put("home_team_id", pair[0]).put("away_team_id", pair[1])
                    .put("home_goals", 0).put("away_goals", 0));
            schedule.put(new JSONObject().put("fixture", i + 1).put("match_list", matches)
                    .put("is_boss_match", "NO"));
        }
        return schedule;
    }

    private static boolean scheduleContains(JSONArray schedule, long club) {
        for (int i = 0; i < schedule.length(); i++) {
            JSONObject round = schedule.optJSONObject(i);
            JSONArray matches = round == null ? null : round.optJSONArray("match_list");
            if (matches == null) continue;
            for (int j = 0; j < matches.length(); j++) {
                JSONObject match = matches.optJSONObject(j);
                if (match != null && (match.optLong("home_team_id", -1) == club
                        || match.optLong("away_team_id", -1) == club)) return true;
            }
        }
        return false;
    }

    private static boolean contains(JSONArray values, long id) {
        if (values == null) return false;
        for (int i = 0; i < values.length(); i++) if (values.optLong(i, Long.MIN_VALUE) == id) return true;
        return false;
    }

    private static void updateSquadIdentity(JSONObject root, long id, String name, String youthCode, String rawName) throws JSONException {
        JSONObject tables = root.optJSONObject("tables");
        JSONObject squadTable = tables == null ? null : tables.optJSONObject("squads");
        JSONArray rows = squadTable == null ? null : squadTable.optJSONArray("rows");
        if (rows == null || rows.length() == 0) return;
        JSONArray row = rows.optJSONArray(0);
        if (row == null || row.length() <= 1) return;
        Object raw = row.opt(1);
        if (raw == null) return;
        JSONObject squad = new JSONObject(String.valueOf(raw));
        JSONArray base = squad.optJSONArray("base_team");
        JSONObject first = base == null ? null : base.optJSONObject(0);
        if (first != null) {
            first.put("base_team_id", id);
            first.put("team_name", name);
            first.put("base_team_license", name.matches(".*\\s(?!FC$)[A-Z]{1,3}$") ? "NOT_LICENSED" : "LICENSED");
            String code = youthCode;
            if (code == null || code.isEmpty()) {
                String baseName = cleanClub(rawName).replaceFirst("^(FC|AC|AS|SC|CF|RC|SD|UD|CD|US|SS|SV|VfB|VfL|RB|FK|SK|AFC|1\\.)\\s+", "");
                code = baseName.replaceAll("[^A-Za-z]", "");
                code = code.substring(0, Math.min(3, code.length())).toUpperCase(java.util.Locale.ROOT);
                if (code.isEmpty()) code = "CLB";
            }
            first.put("team_name_short", code);
        }
        row.put(1, squad.toString());
    }

    private static String clubYouthField(JSONObject meta, long id, String field) throws JSONException {
        JSONObject youth = metaObject(meta, "iml_youth_v1", false);
        Object found = findYouthField(youth, id, field);
        return found == null ? "" : String.valueOf(found);
    }

    private static Object findYouthField(Object value, long id, String field) {
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            for (int i = 0; i < array.length(); i++) {
                Object found = findYouthField(array.opt(i), id, field);
                if (found != null) return found;
            }
        } else if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            JSONObject club = object.optJSONObject("club");
            if (club != null && club.optLong("id", Long.MIN_VALUE) == id && club.has(field)) return club.opt(field);
            Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                Object found = findYouthField(object.opt(keys.next()), id, field);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static String cleanClub(String name) {
        return name == null ? "" : name.replaceFirst("\\s+(?!FC$)[A-Z]{1,3}$", "");
    }

    private static String join(String[] values, String separator) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < values.length; i++) { if (i > 0) out.append(separator); out.append(values[i]); }
        return out.toString();
    }
}
