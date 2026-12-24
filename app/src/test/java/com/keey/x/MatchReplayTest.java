package com.keey.x;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.junit.Assert.*;

public class MatchReplayTest {
    private static List<MatchEngine.Player> team(String prefix, int ca) {
        String[] positions = {"GK", "DF", "DF", "DF", "DF", "MF", "MF", "MF", "FW", "FW", "FW"};
        List<MatchEngine.Player> players = new ArrayList<>();
        for (int i = 0; i < positions.length; i++)
            players.add(new MatchEngine.Player(prefix + i, positions[i], ca));
        return players;
    }

    private static AIMatchSimulation match(long seed) {
        return new AIMatchSimulation(team("home", 160), team("away", 155),
                new HashMap<String, String>(), seed, Tactics.neutral(), null,
                true, 100L, 200L);
    }

    @Test public void recorderCapturesTheSameAiEngineAtTwentySamplesPerSecond() {
        AIMatchSimulation simulation = match(1234L);
        PlayMatch engine = simulation.renderState();
        MatchReplay.Recorder recorder = new MatchReplay.Recorder(
                "KeeyX Home", "KeeyX Away", 1234L, engine);
        engine.setReplayRecorder(recorder);

        assertEquals(1, recorder.frameCount()); // kickoff frame
        for (int i = 0; i < 6; i++) simulation.step();

        MatchReplay.Recording recording = recorder.snapshot();
        assertEquals(3, recording.frames.size()); // ticks 0, 3 and 6
        assertEquals("KeeyX Home", recording.homeName);
        assertEquals("KeeyX Away", recording.awayName);
        assertEquals(6, recording.durationTicks());
    }

    @Test public void replaySnapshotsKeepSimulationScoreAndMovementState() {
        AIMatchSimulation simulation = match(88L);
        PlayMatch engine = simulation.renderState();
        MatchReplay.Recorder recorder = new MatchReplay.Recorder(
                "Home", "Away", 88L, engine);
        engine.setReplayRecorder(recorder);
        for (int i = 0; i < 9; i++) simulation.step();

        MatchReplay.Recording recording = recorder.snapshot();
        MatchWorldFrame first = recording.frames.get(0);
        MatchWorldFrame last = recording.frames.get(recording.frames.size() - 1);
        assertEquals(0, first.matchTick);
        assertEquals(9, last.matchTick);
        assertEquals(engine.score[0], last.homeGoals);
        assertEquals(engine.score[1], last.awayGoals);
        assertTrue(Float.isFinite(last.ballX));
        assertTrue(Float.isFinite(last.ballZ));
        for (int style : last.playerMovementStyle) assertTrue(style >= 0 && style <= 3);
    }
    @Test public void awayFixtureReplayKeepsHomeAwayScoreDisplayOrder() {
        AIMatchSimulation simulation = match(94L);
        PlayMatch engine = simulation.renderState();
        engine.score[0] = 2; // user's club is away in this fixture
        engine.score[1] = 1; // opponent is at home
        MatchReplay.Recorder recorder = new MatchReplay.Recorder(
                "Home Club", "Away Club", 94L, false, engine);

        MatchReplay.Recording recording = recorder.snapshot();
        assertEquals(1, recording.homeGoals());
        assertEquals(2, recording.awayGoals());
    }

}
