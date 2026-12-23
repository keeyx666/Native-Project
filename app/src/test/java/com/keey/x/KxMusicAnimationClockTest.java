package com.keey.x;
import org.junit.Test;
import static org.junit.Assert.*;
public class KxMusicAnimationClockTest {
    @Test public void pauseCoastsDownBeforeAnimationStops() {
        KxMusicAnimationClock.State state = new KxMusicAnimationClock.State();
        state.setPlaying(true, 0L);
        float beforePause = state.angleDegrees(600L);
        state.setPlaying(false, 600L);
        float duringCoast = state.angleDegrees(800L);
        assertTrue(duringCoast > beforePause);
        assertTrue(state.isAnimating(800L));
        float stoppedAngle = state.angleDegrees(10_000L);
        assertFalse(state.isAnimating(10_000L));
        assertEquals(stoppedAngle, state.angleDegrees(11_000L), 0.001f);
    }
    @Test public void playbackCanResumeAfterTheReelsHaveStopped() {
        KxMusicAnimationClock.State state = new KxMusicAnimationClock.State();
        state.setPlaying(true, 0L);
        state.angleDegrees(700L);
        state.setPlaying(false, 700L);
        assertFalse(state.isAnimating(12_000L));
        float stoppedAngle = state.angleDegrees(12_000L);
        state.setPlaying(true, 12_000L);
        assertTrue(state.isAnimating(12_001L));
        assertTrue(state.angleDegrees(12_200L) > stoppedAngle);
    }
    @Test public void phaseNeverMovesBackwardsDuringDeceleration() {
        KxMusicAnimationClock.State state = new KxMusicAnimationClock.State();
        state.setPlaying(true, 0L);
        state.angleDegrees(900L);
        state.setPlaying(false, 900L);
        float a = state.angleDegrees(1_000L);
        float b = state.angleDegrees(1_200L);
        assertTrue(b > a);
    }
    @Test public void externalAudioPausesCassetteAndResumesLocalPlayback() {
        KxMusicAnimationClock.State state = new KxMusicAnimationClock.State();
        state.setPlaying(true, 0L);
        float beforeExternal = state.angleDegrees(700L);
        state.setExternalAudioActive(true, 700L);
        assertTrue(state.isAnimating(900L)); // coast-down is smooth
        float duringCoast = state.angleDegrees(900L);
        assertTrue(duringCoast > beforeExternal);
        assertFalse(state.isAnimating(20_000L));
        float stopped = state.angleDegrees(20_000L);
        state.setExternalAudioActive(false, 20_000L);
        assertTrue(state.isAnimating(20_001L));
        assertTrue(state.angleDegrees(20_200L) > stopped);
    }
    @Test public void externalAudioDoesNotStartCassetteWhenKeeyxIsPaused() {
        KxMusicAnimationClock.State state = new KxMusicAnimationClock.State();
        state.setExternalAudioActive(true, 0L);
        state.setPlaying(false, 100L);
        state.setExternalAudioActive(false, 200L);
        assertFalse(state.isAnimating(10_000L));
    }
}
