package com.keey.x;

import org.junit.Test;
import org.json.JSONObject;
import java.util.Collections;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import static org.junit.Assert.*;

public class PlayMatchTest {
    static List<MatchEngine.Player> team(String p, double ca) {
        List<MatchEngine.Player> l = new ArrayList<>();
        String[] g = {"GK","DF","DF","DF","DF","MF","MF","MF","FW","FW","FW"};
        for (int i = 0; i < 11; i++) l.add(new MatchEngine.Player(p + i, g[i], ca));
        return l;
    }

    static PlayMatch run(double mine, double cpu, long seed) {
        PlayMatch m = new PlayMatch(team("c", mine), team("n", cpu), new HashMap<>(), seed);
        int guard = 0;
        while (!m.finished && guard++ < 40000) {
            m.step();
            assertFalse(Float.isNaN(m.bx) || Float.isNaN(m.by));
            assertTrue(m.bx > -3 && m.bx < PlayMatch.LEN + 3 && m.by > -3 && m.by < PlayMatch.WID + 3);
        }
        assertTrue(m.finished);
        assertEquals(m.score[0] + m.score[1], m.goals.size());
        return m;
    }

    @Test public void aiMatchesFinishWithSaneScores() {
        int total = 0, maxGoals = 0, s0 = 0, s1 = 0;
        for (int s = 0; s < 30; s++) {
            PlayMatch m = run(180, 150, s);
            total += m.score[0] + m.score[1];
            maxGoals = Math.max(maxGoals, m.score[0] + m.score[1]);
            s0 += m.score[0];
            s1 += m.score[1];
        }
        System.out.println("rata2 gol/laga=" + (total / 30.0) + " maks=" + maxGoals + " kuat=" + s0 + " lemah=" + s1);
        assertTrue("terlalu sedikit gol", total >= 15);
        assertTrue("terlalu banyak gol", maxGoals <= 14);
        assertTrue("tim kuat harus unggul", s0 > s1);
    }


    @Test public void finishNowReachesNinetyMinutesIncludingStoppage() {
        PlayMatch match = new PlayMatch(team("h", 160), team("a", 150), new HashMap<>(), 771L);
        match.finishNow();
        assertTrue(match.finished);
        assertEquals(90, match.minute());
        assertEquals(300f, match.clock, 0.02f);
        assertEquals(match.score[0] + match.score[1], match.goals.size());
    }
    @Test public void liveSnapshotKeepsStatsSeparateAcrossSubstitution() throws Exception {
        List<MatchEngine.Player> mine = team("c", 170);
        List<MatchEngine.Player> cpu = team("n", 150);
        Tactics tactics = Tactics.neutral().withPlan(1.0, Collections.singletonList(
                new Stamina.Sub(1, "c8", new MatchEngine.Player("c99", "FW", 180))));
        PlayMatch match = new PlayMatch(mine, cpu, new HashMap<>(), 91L, tactics, null);
        match.recordPlayerStat(8, "shots");
        match.stats.shot(8, true);
        match.step(); // minute 1: c8 exits and c99 enters the same field slot
        assertEquals("c99", match.keyOf(8));
        assertFalse("rating slot must not mix outgoing and incoming identities",
                match.stats.ratingReliable[8]);
        match.recordPlayerStat(8, "shots");
        match.stats.shot(8, true);
        JSONObject snapshot = match.statisticsSnapshot(10, 20, true);
        JSONObject players = snapshot.getJSONObject("player_stats");
        assertEquals(1, players.getJSONObject("10:c8").getInt("shots"));
        assertEquals(1, players.getJSONObject("10:c99").getInt("shots"));
        assertEquals(1, players.getJSONObject("10:c8").getInt("minutes_played"));
        assertEquals(0, players.getJSONObject("10:c99").getInt("minutes_played"));
        assertEquals(MatchStatsSnapshot.ACTUAL,
                snapshot.getJSONObject("provenance").getString("player_stats"));
    }

    @Test public void snapshotKeepsHistoricalNamesAfterRosterChanges() throws Exception {
        List<MatchEngine.Player> mine = team("c", 170);
        HashMap<String, String> names = new HashMap<>();
        names.put("c8", "Old First Team");
        names.put("c99", "Bench Player");
        Tactics tactics = Tactics.neutral().withPlan(1.0, Collections.singletonList(
                new Stamina.Sub(1, "c8", new MatchEngine.Player("c99", "FW", 180))));
        PlayMatch match = new PlayMatch(mine, team("n", 150), names, 93L, tactics, null);
        match.recordPlayerStat(8, "shots");
        match.step();
        match.recordPlayerStat(8, "shots");

        JSONObject players = match.statisticsSnapshot(10, 20, true).getJSONObject("player_stats");
        assertEquals("Old First Team", players.getJSONObject("10:c8").getString("display_name"));
        assertEquals("Bench Player", players.getJSONObject("10:c99").getString("display_name"));
    }

    @Test public void sameRawPlayerIdOnOpposingTeamsRemainsTeamScopedAndMinutesAreIdempotent()
            throws Exception {
        List<MatchEngine.Player> home = team("shared", 170);
        List<MatchEngine.Player> away = team("shared", 150);
        PlayMatch match = new PlayMatch(home, away, new HashMap<>(), 123L);
        match.recordPlayerStat(8, "shots");
        match.recordPlayerStat(19, "shots");
        JSONObject first = match.statisticsSnapshot(10, 20, true);
        JSONObject second = match.statisticsSnapshot(10, 20, true);
        JSONObject firstPlayers = first.getJSONObject("player_stats");
        JSONObject secondPlayers = second.getJSONObject("player_stats");

        assertTrue(firstPlayers.has("10:shared8"));
        assertTrue(firstPlayers.has("20:shared8"));
        assertEquals(1, firstPlayers.getJSONObject("10:shared8").getInt("shots"));
        assertEquals(1, firstPlayers.getJSONObject("20:shared8").getInt("shots"));
        assertEquals(firstPlayers.getJSONObject("10:shared8").getInt("minutes_played"),
                secondPlayers.getJSONObject("10:shared8").getInt("minutes_played"));
        assertEquals(firstPlayers.getJSONObject("20:shared8").getInt("minutes_played"),
                secondPlayers.getJSONObject("20:shared8").getInt("minutes_played"));
    }

    @Test public void repeatedSubstitutionsKeepEveryPlayerUnderTheirOwnIdentity() throws Exception {
        List<MatchEngine.Player> mine = team("c", 170);
        Tactics tactics = Tactics.neutral().withPlan(1.0, java.util.Arrays.asList(
                new Stamina.Sub(1, "c8", new MatchEngine.Player("c99", "FW", 180)),
                new Stamina.Sub(2, "c99", new MatchEngine.Player("c100", "FW", 175))));
        PlayMatch match = new PlayMatch(mine, team("n", 150), new HashMap<>(), 92L, tactics, null);
        match.recordPlayerStat(8, "shots");
        match.step();
        match.recordPlayerStat(8, "shots");
        int guard = 0;
        while (match.minute() < 2 && guard++ < 500) match.step();
        assertTrue("second substitution minute should be reached", match.minute() >= 2);
        assertEquals("c100", match.keyOf(8));
        match.recordPlayerStat(8, "shots");

        JSONObject players = match.statisticsSnapshot(10, 20, true).getJSONObject("player_stats");
        assertEquals(1, players.getJSONObject("10:c8").getInt("shots"));
        assertEquals(1, players.getJSONObject("10:c99").getInt("shots"));
        assertEquals(1, players.getJSONObject("10:c100").getInt("shots"));
        assertEquals(1, players.getJSONObject("10:c8").getInt("minutes_played"));
        assertEquals(1, players.getJSONObject("10:c99").getInt("minutes_played"));
    }


    @Test public void awayTeamZeroStatsAreMappedToAwayColumns() throws Exception {
        PlayMatch match = new PlayMatch(team("c", 170), team("n", 150), new HashMap<>(), 124L);
        match.stats.possession[0] = 7;
        match.stats.possession[1] = 3;
        match.stats.shots[0] = 4;
        match.stats.shots[1] = 2;
        match.recordPlayerStat(8, "shots");
        match.recordPlayerStat(19, "shots");

        JSONObject snapshot = match.statisticsSnapshot(20, 10, false);
        JSONObject teams = snapshot.getJSONObject("team_stats");
        JSONObject players = snapshot.getJSONObject("player_stats");
        assertEquals(3, teams.getInt("possession_home_ticks"));
        assertEquals(7, teams.getInt("possession_away_ticks"));
        assertEquals(2, teams.getInt("shots_home"));
        assertEquals(4, teams.getInt("shots_away"));
        assertTrue(players.has("20:c8"));
        assertTrue(players.has("10:n8"));
    }

    @Test public void goalCelebrationAdvancesDuringStoppageWithoutAdvancingMatchClock() {
        PlayMatch match = new PlayMatch(team("h", 160), team("a", 150),
                new HashMap<>(), 8871L);
        match.clock = 42f;
        match.stoppage = 1f;
        match.goalSeq = 2;
        match.celebrationSequence = 2;
        match.celebrationPlayer = 8;
        match.celebrationElapsed = 0f;

        match.step();

        assertEquals(PlayMatch.DT, match.celebrationElapsed, 0.000001f);
        assertEquals("presentation timer must not alter regulation time", 42f, match.clock, 0f);
        assertEquals(8, match.celebrationPlayer);
        assertEquals(2, match.celebrationSequence);
    }

    @Test public void userPassEmitsDeterministicPassAnimationEvent() {
        PlayMatch match = new PlayMatch(team("h", 160), team("a", 150),
                new HashMap<>(), 9901L);
        match.pressPass();
        match.step();

        assertEquals(PlayMatch.ACTION_PASS, match.actionType);
        assertEquals(9, match.actionPlayer);
        assertEquals(1, match.actionSequence);
        assertEquals(0f, match.actionElapsed, 0f);
    }

    @Test public void userShotEmitsDeterministicShotAnimationEvent() {
        PlayMatch match = new PlayMatch(team("h", 160), team("a", 150),
                new HashMap<>(), 9902L);
        match.pressShoot();
        match.step();

        assertEquals(PlayMatch.ACTION_SHOT, match.actionType);
        assertEquals(9, match.actionPlayer);
        assertEquals(1, match.actionSequence);
    }

    @Test public void defensiveSlideEmitsTackleAnimationEvent() {
        PlayMatch match = new PlayMatch(team("h", 160), team("a", 150),
                new HashMap<>(), 9903L);
        match.owner = 20;
        match.x[9] = match.x[20] + 1f;
        match.y[9] = match.y[20];
        match.bx = match.x[20];
        match.by = match.y[20];
        match.pressShoot();
        match.step();

        assertEquals(PlayMatch.ACTION_TACKLE, match.actionType);
        assertEquals(9, match.actionPlayer);
    }

    @Test public void actionTimerExpiresWithoutChangingMatchClock() {
        PlayMatch match = new PlayMatch(team("h", 160), team("a", 150),
                new HashMap<>(), 9904L);
        float clockBefore = match.clock;
        match.triggerAction(8, PlayMatch.ACTION_SHOT, 0.20f);
        for (int i = 0; i < 20; i++) match.advanceAction();

        assertEquals(PlayMatch.ACTION_NONE, match.actionType);
        assertEquals(-1, match.actionPlayer);
        assertEquals(clockBefore, match.clock, 0f);
    }

    @Test public void airborneCrossCanBeRedirectedByDeterministicHeader() {
        PlayMatch match = new PlayMatch(team("h", 160), team("a", 150),
                new HashMap<>(), 9910L);
        match.x[9] = 48f; match.y[9] = 34f;
        match.x[8] = 60f; match.y[8] = 32f;
        match.bx = 48f; match.by = 34f;
        match.ballHeight = 1.10f;
        match.ballVz = -1.0f;
        match.bvx = 8.0f; match.bvy = 0.2f;

        assertTrue(match.tryHeader(9, 8f));
        assertEquals(PlayMatch.ACTION_HEADER, match.actionType);
        assertEquals(9, match.actionPlayer);
        assertEquals(-1, match.owner);
        assertTrue(match.event.startsWith("Sundulan "));
        assertTrue(match.ballVz > 0f);
        assertTrue(Float.isFinite(match.bvx) && Float.isFinite(match.bvy));
    }

    @Test public void lowOrGoalboundShotCannotTriggerOutfieldHeader() {
        PlayMatch match = new PlayMatch(team("h", 160), team("a", 150),
                new HashMap<>(), 9911L);
        match.ballHeight = 0.30f;
        assertFalse(match.tryHeader(9, 8f));
        match.pressShoot();
        match.step();
        assertEquals(PlayMatch.ACTION_SHOT, match.actionType);
        match.ballHeight = 1.1f;
        assertFalse(match.tryHeader(9, 8f));
        assertEquals(PlayMatch.ACTION_SHOT, match.actionType);
    }

    @Test public void opposingPlayerClosingContactEmitsOneBoundedImpactEvent() {
        PlayMatch match = new PlayMatch(team("h", 160), team("a", 150),
                new HashMap<>(), 9912L);
        match.x[8] = 40f; match.y[8] = 34f;
        match.x[19] = 40.70f; match.y[19] = 34f;
        match.px[8] = 39.95f; match.py[8] = 34f;
        match.px[19] = 40.75f; match.py[19] = 34f;
        assertTrue(match.updateContactAction());
        assertEquals(PlayMatch.ACTION_CONTACT, match.actionType);
        assertEquals(1, match.actionSequence);
        assertTrue("contact must identify a receiving player", match.contactVictim >= 0);
        assertNotEquals("the actor and recipient must be different players",
                match.actionPlayer, match.contactVictim);
        assertEquals("the recipient must belong to the opposing team",
                1 - PlayMatch.team(match.actionPlayer), PlayMatch.team(match.contactVictim));
        assertEquals(-match.actionDirection, match.contactVictimDirection, 0f);
        match.advanceAction();
        assertTrue("contact recipient reaction should advance independently",
                match.contactVictimElapsed > 0f);
        assertFalse(match.updateContactAction());
    }

    @Test public void spectatorAiAssignsUniqueRoleAwareMarkersAgainstOpposingPossession() {
        PlayMatch match = new PlayMatch(team("h", 160), team("a", 150),
                new HashMap<>(), 9913L);
        for (int i = 1; i < 11; i++) {
            match.x[i] = 20f + i * 2f;
            match.y[i] = 20f + (i % 2) * 2f;
        }
        for (int i = 11; i < 22; i++) {
            match.x[i] = 75f;
            match.y[i] = 58f;
        }
        match.x[11] = 100f; match.y[11] = 34f;
        match.x[12] = 34f; match.y[12] = 30f;
        match.x[19] = 36f; match.y[19] = 30f;
        match.x[20] = 85f; match.y[20] = 50f;
        match.x[21] = 78f; match.y[21] = 55f;
        match.owner = 20;

        match.step();

        assertEquals("centre-back should pick the nearby forward rather than the same-distance defender",
                19, match.defensiveMarkFor(1));
        boolean[] seen = new boolean[PlayMatch.N];
        for (int i = 1; i < 11; i++) {
            int opponent = match.defensiveMarkFor(i);
            if (opponent < 0) continue;
            assertEquals(1, PlayMatch.team(opponent));
            assertFalse("one opponent cannot be assigned to multiple defenders", seen[opponent]);
            seen[opponent] = true;
        }
    }

    @Test public void resultMapsToHomeAway() {
        PlayMatch m = run(170, 140, 7);
        MatchEngine.Result asAway = m.toResult(false, 1);
        assertEquals(m.score[0], asAway.away);
        assertEquals(m.score[1], asAway.home);
    }

    @Test public void activeAiMatchProducesThreeDimensionalBallFlight() {
        PlayMatch match = new PlayMatch(team("h", 165), team("a", 150),
                new HashMap<>(), 8851L);
        float highestBallCentre = MatchBallPhysics.BALL_RADIUS;
        int guard = 0;
        while (!match.finished && guard++ < 40000) {
            match.step();
            highestBallCentre = Math.max(highestBallCentre, match.ballHeight);
            assertTrue(Float.isFinite(match.ballHeight));
            assertTrue(Float.isFinite(match.ballVz));
            assertTrue(match.ballHeight >= MatchBallPhysics.BALL_RADIUS);
        }
        assertTrue("AI passes and shots should produce visible ball flight",
                highestBallCentre > MatchBallPhysics.BALL_RADIUS + 0.05f);
    }

    @Test public void matchSubstitutionReplacesTheOutgoingPlayersSkillsAndPlayStyles() throws Exception {
        List<MatchEngine.Player> home = team("h", 160);
        List<MatchEngine.Player> away = team("a", 150);
        org.json.JSONArray starterParameters = new org.json.JSONArray();
        for (int i = 0; i <= 62; i++) starterParameters.put(0);
        starterParameters.put(14, 84).put(20, 93).put(34, 88).put(38, 90)
                .put(61, 1).put(62, 0);
        MatchPlayerProfile starterProfile = MatchPlayerProfile.fromPlayerData(
                new JSONObject().put("parameters", starterParameters)
                        .put("_skills", new org.json.JSONArray().put("firstTimeShot"))
                        .put("play_style", new org.json.JSONArray().put(1).put(0)));
        home.set(8, new MatchEngine.Player("h8", "FW", 170, starterProfile));

        org.json.JSONArray replacementParameters = new org.json.JSONArray();
        for (int i = 0; i <= 62; i++) replacementParameters.put(0);
        replacementParameters.put(14, 70).put(20, 72).put(24, 97)
                .put(34, 72).put(38, 74).put(61, 0).put(62, 31);
        MatchPlayerProfile replacementProfile = MatchPlayerProfile.fromPlayerData(
                new JSONObject().put("parameters", replacementParameters)
                        .put("_skills", new org.json.JSONArray().put("powerTackle").put("manMarking"))
                        .put("play_style", new org.json.JSONArray().put(0).put(31)));
        MatchEngine.Player incoming = new MatchEngine.Player("h99", "FW", 180, replacementProfile);
        Tactics tactics = Tactics.neutral().withPlan(1.0,
                Collections.singletonList(new Stamina.Sub(1, "h8", incoming)));
        PlayMatch match = new PlayMatch(home, away, new HashMap<>(), 99141L, tactics, null);

        assertTrue(match.profileFor(8).hasSkill("firstTimeShot"));
        int guard = 0;
        while ("h8".equals(match.keyOf(8)) && guard++ < 500) match.step();
        assertTrue(match.minute() >= 1);
        assertEquals("h99", match.keyOf(8));
        assertTrue(match.profileFor(8).hasSkill("powerTackle"));
        assertTrue(match.profileFor(8).hasSkill("manMarking"));
        assertEquals(31, match.profileFor(8).defenceStyle);
    }

    @Test public void keeyxSkillsAndIndividualAttributesChangeLiveDuelProfiles() throws Exception {
        org.json.JSONArray attributes = new org.json.JSONArray();
        for (int i = 0; i <= 62; i++) attributes.put(0);
        attributes.put(18, 98).put(19, 97).put(24, 98).put(25, 96)
                .put(26, 97).put(34, 92).put(35, 95).put(36, 98)
                .put(38, 94).put(39, 96).put(40, 99).put(61, 0).put(62, 9);
        MatchPlayerProfile specialist = MatchPlayerProfile.fromPlayerData(
                new JSONObject().put("parameters", attributes)
                        .put("_skills", new org.json.JSONArray().put("slidingTackle")
                                .put("longReachTackle").put("powerTackle").put("interception")
                                .put("shadowHunt").put("trackBack").put("magneticFeet")
                                .put("stepOnSkillControl"))
                        .put("play_style", new org.json.JSONArray().put(0).put(9)));

        List<MatchEngine.Player> home = team("h", 160);
        List<MatchEngine.Player> away = team("a", 160);
        home.set(1, new MatchEngine.Player("h1", "DF", 160, specialist));
        home.set(8, new MatchEngine.Player("h8", "FW", 160, specialist));
        PlayMatch match = new PlayMatch(home, away, new HashMap<>(), 99142L);

        assertTrue(match.tackleQuality(1) > match.tackleQuality(12));
        assertTrue(match.pressingMultiplier(1) > match.pressingMultiplier(12));
        assertTrue(match.ballRetention(8) > match.ballRetention(19));
    }


    @Test public void aiCarrierDribbleTargetAdvancesTowardEitherGoalAndRespectsEndLine() {
        PlayMatch match = new PlayMatch(team("h", 160), team("a", 160),
                new HashMap<>(), 99143L);
        match.x[9] = 50f;
        match.x[20] = 50f;
        assertTrue("Home carrier should advance toward the right goal",
                match.carrierTargetX(9) > match.x[9]);
        assertTrue("Away carrier should advance toward the left goal",
                match.carrierTargetX(20) < match.x[20]);

        match.x[9] = PlayMatch.LEN - 2f;
        match.x[20] = 2f;
        assertEquals(PlayMatch.LEN - 2f, match.carrierTargetX(9), 0f);
        assertEquals(2f, match.carrierTargetX(20), 0f);
    }

    @Test public void aiCarrierDribblesAwayFromPressureAndWingersKeepWidth() throws Exception {
        List<MatchEngine.Player> home = team("h", 160);
        List<MatchEngine.Player> away = team("a", 160);
        PlayMatch pressured = new PlayMatch(home, away, new HashMap<>(), 99144L);
        for (int i = 11; i < 22; i++) {
            pressured.x[i] = 95f;
            pressured.y[i] = PlayMatch.WID * 0.5f;
        }
        pressured.x[8] = 45f;
        pressured.y[8] = 20f;
        pressured.x[19] = 48f;
        pressured.y[19] = 21f;
        assertTrue("Carrier should move away from the defender on its inside shoulder",
                pressured.carrierTargetY(8) < pressured.y[8]);

        org.json.JSONArray parameters = new org.json.JSONArray();
        for (int i = 0; i <= 62; i++) parameters.put(0);
        MatchPlayerProfile wingerProfile = MatchPlayerProfile.fromPlayerData(
                new JSONObject().put("parameters", parameters)
                        .put("play_style", new org.json.JSONArray().put(4).put(0)));
        List<MatchEngine.Player> wideHome = team("w", 160);
        wideHome.set(8, new MatchEngine.Player("wide-forward", "FW", 160, wingerProfile));
        PlayMatch winger = new PlayMatch(wideHome, away, new HashMap<>(), 99145L);
        PlayMatch neutral = new PlayMatch(team("n", 160), away, new HashMap<>(), 99145L);
        for (int i = 11; i < 22; i++) {
            winger.x[i] = neutral.x[i] = 95f;
            winger.y[i] = neutral.y[i] = PlayMatch.WID * 0.5f;
        }
        winger.x[8] = neutral.x[8] = 50f;
        winger.y[8] = neutral.y[8] = PlayMatch.WID * 0.18f;
        assertTrue("Prolific Winger should retain a wider carry lane than a neutral forward",
                winger.carrierTargetY(8) < neutral.carrierTargetY(8));
    }


    @Test public void shotOpportunityRewardsCloseCentralAndUnpressuredFinishingWindows() {
        PlayMatch match = new PlayMatch(team("h", 160), team("a", 160),
                new HashMap<>(), 99146L);
        for (int i = 11; i < 22; i++) {
            match.x[i] = 100f;
            match.y[i] = 2f;
        }
        match.x[8] = 93f;
        match.y[8] = PlayMatch.WID * 0.5f;
        float closeCentral = match.shotOpportunityScore(8, 12f);

        match.y[8] = PlayMatch.WID * 0.5f + 20f;
        float wideAngle = match.shotOpportunityScore(8, 12f);

        match.x[8] = 62f;
        match.y[8] = PlayMatch.WID * 0.5f;
        float longRange = match.shotOpportunityScore(8, 12f);

        match.x[8] = 93f;
        match.y[8] = PlayMatch.WID * 0.5f;
        float underPressure = match.shotOpportunityScore(8, 1.5f);

        assertTrue("A close central chance should beat a wide-angle attempt",
                closeCentral > wideAngle);
        assertTrue("A close central chance should beat a speculative long shot",
                closeCentral > longRange);
        assertTrue("A defender closing the shooter should reduce shot quality",
                closeCentral > underPressure);
    }

    @Test public void passOpportunityRewardsOpenReceiverAndPenalizesBlockedPassingLane() {
        PlayMatch match = new PlayMatch(team("h", 160), team("a", 160),
                new HashMap<>(), 99147L);
        match.x[5] = 35f;
        match.y[5] = PlayMatch.WID * 0.5f;
        match.x[8] = 57f;
        match.y[8] = PlayMatch.WID * 0.5f;
        for (int i = 11; i < 22; i++) {
            match.x[i] = 100f;
            match.y[i] = 2f;
        }
        float openLane = match.passOpportunityScore(5, 8);

        match.x[13] = 46f;
        match.y[13] = PlayMatch.WID * 0.5f;
        float blockedLane = match.passOpportunityScore(5, 8);

        match.x[13] = 57f;
        match.y[13] = PlayMatch.WID * 0.5f;
        float markedReceiver = match.passOpportunityScore(5, 8);

        assertTrue("Open passing lane should score better than a blocked lane",
                openLane > blockedLane);
        assertTrue("An unmarked receiver should score better than a tightly marked one",
                openLane > markedReceiver);
        assertTrue(openLane > 0f);
        assertEquals(0f, match.passOpportunityScore(5, 5), 0f);
    }

}
