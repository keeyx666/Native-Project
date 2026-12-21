package com.keey.x;

import org.junit.Test;

import static org.junit.Assert.*;

public class ClubAssetGenerationTest {
    @Test public void invalidatingClubRejectsOlderRequestButKeepsOtherClubValid() {
        ClubAssetGeneration generations = new ClubAssetGeneration();
        long oldRequest = generations.current(42L);
        long otherClubRequest = generations.current(99L);

        generations.invalidate(42L);

        assertFalse(generations.isCurrent(42L, oldRequest));
        assertTrue(generations.isCurrent(99L, otherClubRequest));
    }

    @Test public void successiveInvalidationsAdvanceGeneration() {
        ClubAssetGeneration generations = new ClubAssetGeneration();
        long first = generations.current(7L);
        long second = generations.invalidate(7L);
        long third = generations.invalidate(7L);

        assertTrue(second > first);
        assertTrue(third > second);
        assertFalse(generations.isCurrent(7L, first));
        assertFalse(generations.isCurrent(7L, second));
        assertTrue(generations.isCurrent(7L, third));
    }
}
