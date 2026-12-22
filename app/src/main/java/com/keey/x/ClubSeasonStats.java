package com.keey.x;

import org.json.JSONObject;

import java.util.Iterator;

/** Aggregate only validated actual team-stat snapshots for one club and season. */
final class ClubSeasonStats {
    final int season;
    final long teamId;
    int matches, wins, draws, losses, goalsFor, goalsAgainst;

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
        Iterator<String> rounds = played.keys();
        while (rounds.hasNext()) {
            JSONObject entry = played.optJSONObject(rounds.next());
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
            if (gf > ga) result.wins++;
            else if (gf == ga) result.draws++;
            else result.losses++;
        }
        return result.matches == 0 ? null : result;
    }

    int points() { return wins * 3 + draws; }
    int goalDifference() { return goalsFor - goalsAgainst; }
}
