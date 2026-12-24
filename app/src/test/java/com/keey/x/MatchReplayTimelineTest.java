package com.keey.x;

import org.junit.Test;

import static org.junit.Assert.*;

public class MatchReplayTimelineTest {
    @Test public void reachingEndStopsAndPlayRestartsFromTheBeginning() {
        MatchReplayTimeline timeline = new MatchReplayTimeline(4);
        assertTrue(timeline.isPlaying());
        assertFalse(timeline.advance(0.10f));
        assertEquals(2f, timeline.position(), 0.0001f);
        assertTrue(timeline.advance(0.10f));
        assertEquals(3f, timeline.position(), 0f);
        assertFalse(timeline.isPlaying());

        assertTrue(timeline.toggle());
        assertEquals(0f, timeline.position(), 0f);
        assertFalse(timeline.advance(0.025f));
        assertEquals(0.5f, timeline.position(), 0.0001f);
    }

    @Test public void resumingAfterSeekingToTheFinalFrameRestartsAtZero() {
        MatchReplayTimeline timeline = new MatchReplayTimeline(12);
        timeline.pause();
        timeline.seek(99);
        assertEquals(11f, timeline.position(), 0f);

        assertTrue(timeline.toggle());
        assertEquals(0f, timeline.position(), 0f);
    }

    @Test public void pauseAndResumePreserveAnIntermediatePosition() {
        MatchReplayTimeline timeline = new MatchReplayTimeline(100);
        timeline.advance(0.05f);
        assertEquals(1f, timeline.position(), 0f);
        timeline.pause();
        assertFalse(timeline.isPlaying());
        assertFalse(timeline.advance(0.10f));
        assertEquals(1f, timeline.position(), 0f);

        assertTrue(timeline.toggle());
        assertEquals(1f, timeline.position(), 0f);
    }

    @Test public void speedAndElapsedTimeAreBoundedAndRejectNonFiniteValues() {
        MatchReplayTimeline timeline = new MatchReplayTimeline(100);
        timeline.setSpeed(100f);
        assertEquals(4f, timeline.speed(), 0f);
        assertFalse(timeline.advance(1f)); // elapsed is capped to 100 ms
        assertEquals(8f, timeline.position(), 0f);

        timeline.setSpeed(Float.NaN);
        assertEquals(4f, timeline.speed(), 0f);
        timeline.setSpeed(0f);
        assertEquals(0.25f, timeline.speed(), 0f);
        assertFalse(timeline.advance(Float.NaN));
        assertEquals(8f, timeline.position(), 0f);
        assertFalse(timeline.advance(-1f));
        assertEquals(8f, timeline.position(), 0f);
    }

    @Test(expected = IllegalArgumentException.class)
    public void timelineRejectsRecordingsWithTooFewFrames() {
        new MatchReplayTimeline(1);
    }
}
