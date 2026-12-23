package com.keey.x;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.junit.Assert.*;

public class MatchOfficialsTest {
    private static List<MatchEngine.Player> team(String prefix) {
        List<MatchEngine.Player> players = new ArrayList<>();
        String[] groups = {"GK","DF","DF","DF","DF","MF","MF","MF","FW","FW","FW"};
        for (int i = 0; i < 11; i++)
            players.add(new MatchEngine.Player(prefix + i, groups[i], 150));
        return players;
    }

    private static PlayMatch match() {
        return new PlayMatch(team("h"), team("a"), new HashMap<>(), 220624L);
    }

    @Test public void refereeAndAssistantsStayOnTheirAssignedAreas() {
        PlayMatch match = match();
        for (int tick = 0; tick < 600; tick++) {
            match.step();
            MatchOfficials officials = match.officials;
            assertTrue(officials.renderX(MatchOfficials.REFEREE, 1f) >= 1f);
            assertTrue(officials.renderX(MatchOfficials.REFEREE, 1f) <= PlayMatch.LEN - 1f);
            assertTrue(officials.renderY(MatchOfficials.REFEREE, 1f) >= 2f);
            assertTrue(officials.renderY(MatchOfficials.REFEREE, 1f) <= PlayMatch.WID - 2f);
            assertEquals(-1.65f, officials.renderY(MatchOfficials.ASSISTANT_TOP, 1f), 0.001f);
            assertEquals(PlayMatch.WID + 1.65f,
                    officials.renderY(MatchOfficials.ASSISTANT_BOTTOM, 1f), 0.001f);
        }
    }

    @Test public void assistantTracksSecondLastDefenderWithoutTeleporting() {
        PlayMatch match = match();
        match.owner = 9;
        for (int i = 11; i < PlayMatch.N; i++) match.x[i] = 70f + (i - 11) * 2f;
        match.bx = 88f;
        float before = match.officials.renderX(MatchOfficials.ASSISTANT_TOP, 1f);
        match.officials.update(match);
        float after = match.officials.renderX(MatchOfficials.ASSISTANT_TOP, 1f);
        assertTrue(after > before);
        assertTrue("Assistant must move at a bounded speed", after - before <= 7.4f * PlayMatch.DT + 0.001f);
    }

    @Test public void offsideCallRaisesOnlyTheAssistantOnReceiversTouchline() {
        PlayMatch match = match();
        match.officials.signalOffside(10f, 12f);
        assertEquals(MatchOfficials.ASSISTANT_TOP, match.officials.raisedAssistant(12.5f));
        assertEquals(-1, match.officials.raisedAssistant(14f));

        match.officials.signalOffside(52f, 20f);
        assertEquals(MatchOfficials.ASSISTANT_BOTTOM, match.officials.raisedAssistant(20.5f));
    }

    @Test public void worldFrameCarriesAllThreeOfficialTransformsAndFlagState() {
        PlayMatch match = match();
        match.officials.signalOffside(10f, match.clock);
        MatchWorldFrame frame = new MatchWorldFrame().capture(match, 1f);
        assertEquals(MatchOfficials.COUNT, frame.officialX.length);
        assertEquals(MatchOfficials.COUNT, frame.officialZ.length);
        assertEquals(MatchOfficials.COUNT, frame.officialYawRadians.length);
        assertEquals(MatchOfficials.COUNT, frame.officialSpeedMetersPerSecond.length);
        assertEquals(MatchOfficials.ASSISTANT_TOP, frame.raisedAssistant);
        for (int i = 0; i < MatchOfficials.COUNT; i++) {
            assertTrue(Float.isFinite(frame.officialX[i]));
            assertTrue(Float.isFinite(frame.officialZ[i]));
            assertTrue(Float.isFinite(frame.officialYawRadians[i]));
            assertTrue(Float.isFinite(frame.officialSpeedMetersPerSecond[i]));
            assertTrue(frame.officialSpeedMetersPerSecond[i] >= 0f);
            assertTrue(Float.isFinite(frame.officialSpeedMetersPerSecond[i]));
            assertTrue(frame.officialSpeedMetersPerSecond[i] >= 0f);
            assertTrue(frame.officialSpeedMetersPerSecond[i] <= 7.5f);
        }
    }
}
