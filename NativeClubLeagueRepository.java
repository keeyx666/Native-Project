package com.x.keeyx2;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Native read model for current career club, world clubs, league membership,
 * fixtures and standings. Standings are calculated only from recorded results.
 */
public final class NativeClubLeagueRepository {
    private final SaveFileCodec.SaveDocument document;
    private final JSONObject meta;
    private final JSONObject state;
    private final JSONObject world;
    private final JSONObject clubs;
    private final JSONObject players;
    private final JSONObject members;
    private final JSONObject played;
    private final JSONArray schedule;

    public NativeClubLeagueRepository(SaveFileCodec.SaveDocument document)
            throws JSONException {
        if (document == null) throw new IllegalArgumentException("SaveDocument kosong");
        this.document = document;
        this.meta = document.getData().optJSONObject("meta");
        if (meta == null) throw new JSONException("Metadata save tidak ditemukan");
        this.state = parseMetaObject("my_league_state_v1");
        this.world = parseMetaObject("iml_world_v1");
        this.clubs = world.optJSONObject("clubs");
        this.players = world.optJSONObject("players");
        this.members = state.optJSONObject("members");
        this.played = state.optJSONObject("played");
        this.schedule = state.optJSONArray("schedule_v2");
        if (clubs == null || players == null || members == null || played == null
                || schedule == null) throw new JSONException("Struktur liga/dunia tidak lengkap");
    }

    public long getCurrentClubId() { return state.optLong("team_id", -1); }
    public long getCompetitionId() { return state.optLong("competition_id", -1); }
    public int getSeason() { return state.optInt("season", -1); }
    public int getCurrentFixture() { return state.optInt("fixture", -1); }

    public JSONObject getClub(long clubId) throws JSONException {
        JSONObject club = clubs.optJSONObject(String.valueOf(clubId));
        return club == null ? null : new JSONObject(club.toString());
    }

    public JSONObject getCurrentClub() throws JSONException {
        return getClub(getCurrentClubId());
    }

    public List<JSONObject> getLeagueClubs(long competitionId) throws JSONException {
        JSONArray ids = members.optJSONArray(String.valueOf(competitionId));
        if (ids == null) return Collections.emptyList();
        List<JSONObject> result = new ArrayList<>();
        for (int i=0; i<ids.length(); i++) {
            long id = ids.optLong(i, -1);
            JSONObject club = getClub(id);
            if (club != null) {
                club.put("club_id", id);
                result.add(club);
            }
        }
        return result;
    }

    public List<JSONObject> getLeaguePlayers(long competitionId) throws JSONException {
        List<JSONObject> result = new ArrayList<>();
        if (players == null) return result;
        java.util.Iterator<String> keys = players.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject player = players.optJSONObject(key);
            if (player == null) continue;
            JSONObject club = clubs.optJSONObject(String.valueOf(player.optLong("club", -1)));
            if (club == null) continue;
            // Only return players belonging to clubs in the requested competition.
            JSONArray ids = members.optJSONArray(String.valueOf(competitionId));
            if (ids == null || !containsLong(ids, player.optLong("club", -1))) continue;
            JSONObject copy = new JSONObject(player.toString());
            copy.put("world_player_id", key);
            result.add(copy);
        }
        return result;
    }

    public List<JSONObject> searchPlayers(String query, int limit) throws JSONException {
        String q = query == null ? "" : query.trim().toLowerCase(java.util.Locale.ROOT);
        List<JSONObject> result = new ArrayList<>();
        if (q.length() == 0 || limit <= 0) return result;
        java.util.Iterator<String> keys = players.keys();
        while (keys.hasNext() && result.size() < limit) {
            String key = keys.next();
            JSONObject player = players.optJSONObject(key);
            if (player == null) continue;
            String name = player.optString("name", "");
            if (name.toLowerCase(java.util.Locale.ROOT).contains(q)) {
                JSONObject copy = new JSONObject(player.toString());
                copy.put("world_player_id", key);
                result.add(copy);
            }
        }
        return result;
    }

    public List<JSONObject> getRecordedStandings(long competitionId) throws JSONException {
        JSONArray ids = members.optJSONArray(String.valueOf(competitionId));
        if (ids == null) return Collections.emptyList();
        List<JSONObject> table = new ArrayList<>();
        for (int i=0; i<ids.length(); i++) {
            long id = ids.optLong(i, -1);
            JSONObject club = clubs.optJSONObject(String.valueOf(id));
            if (club == null) continue;
            JSONObject row = new JSONObject();
            row.put("club_id", id);
            row.put("name", club.optString("name", "Club " + id));
            row.put("played", 0).put("won", 0).put("drawn", 0).put("lost", 0);
            row.put("gf", 0).put("ga", 0).put("gd", 0).put("points", 0);
            table.add(row);
        }
        for (int i=0; i<schedule.length(); i++) {
            JSONObject fixture = schedule.optJSONObject(i);
            if (fixture == null) continue;
            int number = fixture.optInt("fixture", i+1);
            JSONObject result = played.optJSONObject(String.valueOf(number));
            if (result == null) continue;
            JSONArray matches = result.optJSONArray("matches");
            if (matches == null) continue;
            for (int j=0; j<matches.length(); j++) {
                JSONObject match = matches.optJSONObject(j);
                if (match == null) continue;
                long home = match.optLong("home_team_id", -1);
                long away = match.optLong("away_team_id", -1);
                JSONObject h = findRow(table, home);
                JSONObject a = findRow(table, away);
                if (h == null || a == null) continue;
                int hg = match.optInt("home_goals", -1);
                int ag = match.optInt("away_goals", -1);
                if (hg < 0 || ag < 0) continue;
                h.put("played", h.optInt("played")+1);
                a.put("played", a.optInt("played")+1);
                h.put("gf", h.optInt("gf")+hg).put("ga", h.optInt("ga")+ag);
                a.put("gf", a.optInt("gf")+ag).put("ga", a.optInt("ga")+hg);
                if (hg > ag) {
                    h.put("won", h.optInt("won")+1).put("points", h.optInt("points")+3);
                    a.put("lost", a.optInt("lost")+1);
                } else if (hg < ag) {
                    a.put("won", a.optInt("won")+1).put("points", a.optInt("points")+3);
                    h.put("lost", h.optInt("lost")+1);
                } else {
                    h.put("drawn", h.optInt("drawn")+1).put("points", h.optInt("points")+1);
                    a.put("drawn", a.optInt("drawn")+1).put("points", a.optInt("points")+1);
                }
            }
        }
        for (JSONObject row : table) row.put("gd", row.optInt("gf")-row.optInt("ga"));
        Collections.sort(table, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) {
                int c = Integer.compare(b.optInt("points"), a.optInt("points"));
                if (c != 0) return c;
                c = Integer.compare(b.optInt("gd"), a.optInt("gd"));
                if (c != 0) return c;
                c = Integer.compare(b.optInt("gf"), a.optInt("gf"));
                if (c != 0) return c;
                return a.optString("name").compareToIgnoreCase(b.optString("name"));
            }
        });
        for (int i=0; i<table.size(); i++) table.get(i).put("rank", i+1);
        return table;
    }

    public JSONObject getNextScheduledFixture() throws JSONException {
        for (int i=0; i<schedule.length(); i++) {
            JSONObject fixture = schedule.optJSONObject(i);
            if (fixture == null) continue;
            int number = fixture.optInt("fixture", i+1);
            if (played.optJSONObject(String.valueOf(number)) == null)
                return new JSONObject(fixture.toString());
        }
        return null;
    }

    private JSONObject parseMetaObject(String key) throws JSONException {
        String raw = meta.optString(key, null);
        if (raw == null || raw.length() == 0) throw new JSONException("Metadata " + key + " kosong");
        return new JSONObject(raw);
    }

    private static JSONObject findRow(List<JSONObject> rows, long id) {
        for (JSONObject row : rows) if (row.optLong("club_id", -2) == id) return row;
        return null;
    }

    private static boolean containsLong(JSONArray values, long target) {
        for (int i=0; i<values.length(); i++) if (values.optLong(i, Long.MIN_VALUE) == target) return true;
        return false;
    }
}
