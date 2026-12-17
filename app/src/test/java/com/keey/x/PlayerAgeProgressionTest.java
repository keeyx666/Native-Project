package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlayerAgeProgressionTest {
    @Test public void advancesOnlyForNextSeason() {
        assertTrue(NativeCareerRepository.shouldAdvancePlayerAges(1, 2));
        assertTrue(NativeCareerRepository.shouldAdvancePlayerAges(4, 5));
        assertFalse(NativeCareerRepository.shouldAdvancePlayerAges(4, 4));
        assertFalse(NativeCareerRepository.shouldAdvancePlayerAges(4, 6));
        assertFalse(NativeCareerRepository.shouldAdvancePlayerAges(1, 1));
    }
    @Test public void checkedIncrementRejectsBoundaryValuesBeforeMutation() {
        assertEquals(2, NativeCareerRepository.nextCareerYears(1));
        assertThrows(IllegalStateException.class, () -> NativeCareerRepository.nextCareerYears(-1));
        assertThrows(IllegalStateException.class, () -> NativeCareerRepository.nextCareerYears(Integer.MAX_VALUE));
    }

    @Test public void worldAgeAdvanceCanRecoverAfterWorldCommit() {
        assertTrue(NativeCareerRepository.worldSeasonNeedsAgeAdvance(3, 3, 4));
        assertFalse(NativeCareerRepository.worldSeasonNeedsAgeAdvance(4, 3, 4));
    }

    @Test public void rejectsUnexpectedWorldSeasonDuringRollover() {
        assertThrows(IllegalStateException.class,
                () -> NativeCareerRepository.worldSeasonNeedsAgeAdvance(2, 3, 4));
        assertThrows(IllegalStateException.class,
                () -> NativeCareerRepository.worldSeasonNeedsAgeAdvance(5, 3, 4));
    }

}
