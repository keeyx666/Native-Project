package com.keey.x;

import org.json.JSONObject;

import java.util.Iterator;

/** Aggregate only validated actual team-stat snapshots for one club and season. */
final class ClubSeasonStats {
    final int season;
    final long teamId;
    int matches, wins, draws, losses, goalsFor, goalsAgainst;
    String recentForm = "";

    private ClubSeasonStats(int season, long teamId) {
        this.season = season;
        this.teamId = teamId;
    }

    static ClubSeasonStats from(JSONObject state, int season, long teamId) {
        if (state == null || season <= 0 || teamId <= 0) return null;
        if (state.has("season") && state.optInt("season", -1) != season) return null;
        if (state.has("team") && state.optLong("team", -1) != teamId) return null;
        JSONObject played = state.optJSONObject("played");
        if (played == null) return null;
        ClubSeasonStats result = new ClubSeasonStats(season, teamId);
        java.util.TreeMap<Integer, Character> orderedResults = new java.util.TreeMap<>();
        Iterator<String> rounds = played.keys();
        while (rounds.hasNext()) {
            String roundKey = rounds.next();
            int round;
            try { round = Integer.parseInt(roundKey); }
            catch (NumberFormatException invalidRound) { continue; }
            if (round <= 0) continue;
            JSONObject entry = played.optJSONObject(roundKey);
            JSONObject raw = entry == null ? null : entry.optJSONObject("match_stats_v1");
            if (raw == null) continue;
            JSONObject snapshot;
            try { snapshot = MatchStatsSnapshot.parse(raw); }
            catch (Exception invalid) { continue; }
            JSONObject provenance = snapshot.optJSONObject("provenance");
            if (provenance == null || !MatchStatsSnapshot.ACTUAL.equals(
                    provenance.optString("team_stats"))) continue;
            long home = snapshot.optLong("home_team_id"), away = snapshot.optLong("away_team_id");
            if (teamId != home && teamId != away) continue;
            JSONObject score = snapshot.optJSONObject("score");
            if (score == null) continue;
            int gf = score.optInt(teamId == home ? "home" : "away", -1);
            int ga = score.optInt(teamId == home ? "away" : "home", -1);
            if (gf < 0 || ga < 0) continue;
            result.matches++;
            result.goalsFor += gf;
            result.goalsAgainst += ga;
            if (gf > ga) { result.wins++; orderedResults.put(round, 'M'); }
            else if (gf == ga) { result.draws++; orderedResults.put(round, 'S'); }
            else { result.losses++; orderedResults.put(round, 'K'); }
        }
        StringBuilder form = new StringBuilder();
        int skip = Math.max(0, orderedResults.size() - 5), index = 0;
        for (Character outcome : orderedResults.values()) {
            if (index++ < skip) continue;
            if (form.length() > 0) form.append(' ');
            form.append(outcome.charValue());
        }
        result.recentForm = form.toString();
        return result.matches == 0 ? null : result;
    }

    int points() { return wins * 3 + draws; }
    int goalDifference() { return goalsFor - goalsAgainst; }
}
