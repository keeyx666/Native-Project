package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.junit.Assert.*;

/** Behavioural checks that player-specific PES/KeeyX playing styles reach live AI decisions. */
public class MatchPlayingStyleTest {
    private static final String[] ROLES = {
            "GK","DF","DF","DF","DF","MF","MF","MF","FW","FW","FW"
    };

    private static MatchEngine.Player player(String key, String group,
            int attackStyle, int defenceStyle) throws Exception {
        JSONArray parameters = new JSONArray();
        for (int i = 0; i <= 62; i++) parameters.put(0);
        parameters.put(61, attackStyle);
        parameters.put(62, defenceStyle);
        JSONObject data = new JSONObject()
                .put("parameters", parameters)
                .put("play_style", new JSONArray().put(attackStyle).put(defenceStyle));
        return new MatchEngine.Player(key, group, 160,
                MatchPlayerProfile.fromPlayerData(data));
    }

    private static List<MatchEngine.Player> team(String prefix) {
        List<MatchEngine.Player> out = new ArrayList<>();
        for (int i = 0; i < ROLES.length; i++)
            out.add(new MatchEngine.Player(prefix + i, ROLES[i], 160));
        return out;
    }

    @Test public void attackStylesChangeLiveForwardRunsAndLaneOccupation() throws Exception {
        List<MatchEngine.Player> home = team("h");
        List<MatchEngine.Player> away = team("a");
        home.set(8, player("h8", "FW", 1, 0));   // Goal Poacher
        home.set(9, player("h9", "FW", 8, 0));   // Anchor Man applied to a forward only as a stress test
        home.set(10, player("h10", "FW", 19, 0)); // Cross Specialist / wide lane

        PlayMatch match = new PlayMatch(home, away, new HashMap<String, String>(), 41001L);
        assertEquals("Goal Poacher pushes a striker toward the goal",
                3.0f, match.attackStylePush(8), 0.0001f);
        assertEquals("Anchor Man holds a deeper starting lane",
                -3.4f, match.attackStylePush(9), 0.0001f);
        assertEquals("Cross Specialist shifts toward the wing",
                2.6f, match.attackStyleLaneShift(10), 0.0001f);
        assertTrue(match.attackStylePush(8) > match.attackStylePush(9));
    }

    @Test public void creativeMidfieldAndDeepForwardStylesCreateDifferentSupportLanes() throws Exception {
        List<MatchEngine.Player> home = team("h");
        home.set(5, player("h5", "MF", 14, 0)); // Creative Playmaker
        home.set(6, player("h6", "MF", 20, 0)); // Orchestrator
        home.set(8, player("h8", "FW", 13, 0)); // Deep-lying Forward

        PlayMatch match = new PlayMatch(home, team("a"),
                new HashMap<String, String>(), 41002L);
        assertEquals(-1.2f, match.attackStylePush(5), 0.0001f);
        assertEquals(-1.2f, match.attackStylePush(6), 0.0001f);
        assertEquals(-2.8f, match.attackStylePush(8), 0.0001f);
        assertTrue("Creative Playmaker vacates the highest striker lane",
                match.attackStyleLaneShift(5) > 0f);
        assertTrue("Deep-lying Forward drops into a link-up lane",
                match.attackStylePush(8) < match.attackStylePush(5));
    }

    @Test public void defensiveStylesChangeLineHeightMarkingAndPressing() throws Exception {
        List<MatchEngine.Player> home = team("h");
        home.set(1, player("h1", "DF", 0, 30)); // High-line Master, top-side defender
        home.set(4, player("h4", "DF", 0, 32)); // Deep Defender, bottom-side defender
        home.set(6, player("h6", "MF", 0, 24)); // Front Line Pressure
        home.set(7, player("h7", "MF", 0, 0));  // neutral
        home.set(3, player("h3", "DF", 0, 31)); // Tough Marker

        PlayMatch match = new PlayMatch(home, team("a"),
                new HashMap<String, String>(), 41003L);
        assertEquals("High-line Master steps the defensive line forward",
                3.2f, match.defenceStylePush(1), 0.0001f);
        assertEquals("Deep Defender holds a deeper line",
                -2.8f, match.defenceStylePush(4), 0.0001f);
        assertTrue("High-line Master shifts the defensive lane toward the centre",
                match.defenceStyleLaneShift(1) > 0f);
        assertTrue("Deep Defender keeps a deeper outer lane",
                match.defenceStyleLaneShift(4) < 0f);
        assertTrue("Front Line Pressure increases live pressing speed",
                match.pressingMultiplier(6) > match.pressingMultiplier(7));
        assertTrue("Tough Marker improves live tackling quality",
                match.tackleQuality(3) > match.tackleQuality(2));
    }

    @Test public void frontLinePoacherAndAttackOutletKeepDistinctDefensiveRoles() throws Exception {
        List<MatchEngine.Player> home = team("h");
        home.set(8, player("h8", "FW", 0, 25)); // Screens central passing lanes
        home.set(9, player("h9", "FW", 0, 26)); // Stays high for counter-attacks

        PlayMatch match = new PlayMatch(home, team("a"),
                new HashMap<String, String>(), 41005L);
        assertEquals(0.8f, match.defenceStylePush(8), 0.0001f);
        assertEquals(3.4f, match.defenceStylePush(9), 0.0001f);
        assertTrue("Front Line Poacher narrows toward central passing lanes",
                match.defenceStyleLaneShift(8) > 0f);
        assertEquals("Attack Outlet does not drift toward a defensive wing lane",
                0f, match.defenceStyleLaneShift(9), 0f);
        assertTrue("Attack Outlet conserves effort when selected as the fallback presser",
                match.pressingMultiplier(9) < match.pressingMultiplier(7));

        // Even when the styled forwards are nearest to the ball, another teammate
        // takes the direct press so these roles can keep their intended positioning.
        match.owner = 20;
        match.x[20] = 100f;
        match.y[20] = PlayMatch.WID * 0.5f;
        match.x[8] = 98f;
        match.x[9] = 99f;
        assertNotEquals(8, match.chaser(0));
        assertNotEquals(9, match.chaser(0));
    }

    @Test public void allFrontLineRolePlayersStillProvideALooseBallChaserFallback() throws Exception {
        List<MatchEngine.Player> home = team("h");
        for (int i = 1; i < 11; i++) {
            String role = ROLES[i];
            home.set(i, player("h" + i, role, 0, i % 2 == 0 ? 25 : 26));
        }
        PlayMatch match = new PlayMatch(home, team("a"),
                new HashMap<String, String>(), 41006L);
        match.owner = 20;
        match.x[20] = 80f;
        match.y[20] = PlayMatch.WID * 0.5f;
        assertTrue("Fallback should still choose an outfield player",
                match.chaser(0) > 0);
    }

    @Test public void neutralStyleIdsDoNotAddAnArtificialMovementOrPressingBonus() throws Exception {
        List<MatchEngine.Player> home = team("h");
        PlayMatch match = new PlayMatch(home, team("a"),
                new HashMap<String, String>(), 41004L);
        assertEquals(0f, match.attackStylePush(8), 0f);
        assertEquals(0f, match.attackStyleLaneShift(8), 0f);
        assertEquals(0f, match.defenceStylePush(1), 0f);
        assertEquals(0f, match.defenceStyleLaneShift(1), 0f);
        assertEquals(1f, match.pressingMultiplier(1), 0f);
    }
}
