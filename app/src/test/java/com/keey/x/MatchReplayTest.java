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

    @Test public void kickoffBaselineIsNotRecordedAsAMatchEvent() {
        PlayMatch engine = match(123L).renderState();
        assertEquals("Sepak mula", engine.event);
        assertEquals(0, engine.goalSeq);

        MatchReplay.Recorder recorder = new MatchReplay.Recorder(
                "Home", "Away", 123L, engine);

        assertTrue("Kickoff is baseline context, not a replay event",
                recorder.snapshot().events.isEmpty());
    }

    @Test public void recorderCapturesGoalEventsAfterTheInitialBaselineOnlyOnce() {
        PlayMatch engine = match(124L).renderState();
        MatchReplay.Recorder recorder = new MatchReplay.Recorder(
                "Home", "Away", 124L, engine);

        engine.goalSeq++;
        engine.event = "Gol: Pemain Uji";
        recorder.capture(engine);
        recorder.capture(engine);

        MatchReplay.Recording recording = recorder.snapshot();
        assertEquals(1, recording.events.size());
        assertTrue(recording.events.get(0).text.contains("Gol: Pemain Uji"));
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

    @Test public void replayCapturesGoalAndHalfTimeStoppageWhileMatchClockIsPaused() {
        AIMatchSimulation simulation = match(301L);
        PlayMatch engine = simulation.renderState();
        engine.stoppage = 1.0f;
        MatchReplay.Recorder recorder = new MatchReplay.Recorder(
                "Home", "Away", 301L, engine);
        engine.setReplayRecorder(recorder);

        for (int i = 0; i < 3; i++) simulation.step();

        MatchReplay.Recording recording = recorder.snapshot();
        assertEquals("Football match clock remains paused during celebration/stoppage", 0,
                recording.frames.get(recording.frames.size() - 1).matchTick);
        assertEquals(3, recording.durationTicks());
        assertEquals(2, recording.frames.size());
        assertEquals(3, recording.frames.get(1).simulationTick);
    }

    @Test public void replayFrameCarriesTheSelectedPlayersCompleteAppearance() throws Exception {
        org.json.JSONArray params = new org.json.JSONArray();
        for (int i = 0; i <= 62; i++) params.put(0);
        org.json.JSONObject data = new org.json.JSONObject()
                .put("parameters", params)
                .put("_kx_appearance", new org.json.JSONObject()
                        .put("kit", "home_red").put("boots", "gold")
                        .put("hair", "curly").put("sleeve", "long")
                        .put("socks", "noguard").put("movement_style", "agile"));
        MatchPlayerProfile profile = MatchPlayerProfile.fromPlayerData(data);
        List<MatchEngine.Player> home = team("home", 160);
        home.set(1, new MatchEngine.Player("profiled-outfield", "DF", 160, profile));
        AIMatchSimulation simulation = new AIMatchSimulation(home, team("away", 155),
                new HashMap<String, String>(), 411L, Tactics.neutral(), null,
                true, 100L, 200L);

        MatchWorldFrame frame = new MatchWorldFrame().capture(simulation.renderState(), 1f);
        assertEquals(0xFFC9273B, frame.playerKitPrimaryColor[1]);
        assertEquals(0xFFF6F6F6, frame.playerKitSecondaryColor[1]);
        assertEquals(0xFFB58A2D, frame.playerBootColor[1]);
        assertEquals(2, frame.playerHairStyle[1]);
        assertEquals(1, frame.playerSleeveStyle[1]);
        assertEquals(3, frame.playerSocksStyle[1]);
        assertEquals(2, frame.playerMovementStyle[1]);
    }

}
