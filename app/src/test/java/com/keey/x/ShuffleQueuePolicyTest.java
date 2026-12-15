package com.keey.x;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import static org.junit.Assert.*;

public class ShuffleQueuePolicyTest {
    @Test public void bagContainsEveryOtherTrackExactlyOnce() {
        ArrayList<Integer> bag = ShuffleQueuePolicy.createBag(5, 2, new Random(7));
        assertEquals(4, bag.size());
        assertFalse(bag.contains(2));
        assertEquals(4, new HashSet<>(bag).size());
    }
    @Test public void takingNextRemovesSelectedTrack() {
        ArrayList<Integer> bag = new ArrayList<>(Arrays.asList(0, 1, 2));
        int selected = ShuffleQueuePolicy.takeNext(bag, 4, 3, new Random(1));
        assertTrue(selected >= 0 && selected < 3);
        assertEquals(2, bag.size());
        assertFalse(bag.contains(selected));
    }
    @Test public void staleAndDuplicateEntriesAreDiscarded() {
        ArrayList<Integer> bag = new ArrayList<>(Arrays.asList(1, 1, -1, 8, 0));
        int selected = ShuffleQueuePolicy.takeNext(bag, 3, 0, new Random(3));
        assertEquals(1, selected);
        assertTrue(bag.isEmpty());
    }
    @Test public void emptyBagRefillsWithoutRepeatingCurrentTrack() {
        ArrayList<Integer> bag = new ArrayList<>();
        int selected = ShuffleQueuePolicy.takeNext(bag, 3, 1, new Random(9));
        assertTrue(selected == 0 || selected == 2);
    }
    @Test public void nullBagAndInvalidSizesHaveSafeFallbacks() {
        assertEquals(2, ShuffleQueuePolicy.takeNext(null, 3, 1, new Random(1)));
        assertEquals(-1, ShuffleQueuePolicy.takeNext(new ArrayList<>(), 0, 0, new Random(1)));
        assertEquals(0, ShuffleQueuePolicy.takeNext(new ArrayList<>(), 1, 0, new Random(1)));
    }
    @Test public void bagCreationHandlesSingleAndEmptyQueues() {
        assertTrue(ShuffleQueuePolicy.createBag(0, 0, new Random()).isEmpty());
        assertTrue(ShuffleQueuePolicy.createBag(1, 0, new Random()).isEmpty());
    }
}
