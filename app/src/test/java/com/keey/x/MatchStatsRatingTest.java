package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class MatchStatsRatingTest {
    @Test public void noPlayerEventsMeansNoManOfTheMatch() {
        MatchStats stats = new MatchStats();
        assertEquals(-1, stats.manOfTheMatch());
        assertFalse(stats.hasPlayerEvidence(0));
    }

    @Test public void playerWithRecordedContributionCanBeRated() {
        MatchStats stats = new MatchStats();
        stats.shot(4, true);
        assertTrue(stats.hasPlayerEvidence(4));
        assertEquals(4, stats.manOfTheMatch());
    }

    @Test public void tiedTopRatingsDoNotInventManOfTheMatch() {
        MatchStats stats = new MatchStats();
        stats.goals[0] = 1;
        stats.goals[1] = 1;
        stats.shot(4, true);
        stats.shot(15, true);
        assertEquals(-1, stats.manOfTheMatch());
    }

    @Test public void substitutedSlotCannotReceiveCombinedPlayerRating() {
        MatchStats stats = new MatchStats();
        stats.shot(8, true);
        stats.ratingReliable[8] = false;
        assertFalse(stats.hasPlayerEvidence(8));
        assertEquals(-1, stats.manOfTheMatch());
    }
}
