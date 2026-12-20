package com.keey.x;

import org.json.JSONArray;
import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import static org.junit.Assert.*;

public class ShuffleHistoryPolicyTest {
    @Test public void previousReturnsMostRecentlyPlayedTrack() {
        ArrayList<String> history = new ArrayList<>(Arrays.asList("a", "b"));
        assertEquals(1, ShuffleHistoryPolicy.takePrevious(history, Arrays.asList("a", "b", "c"), "c"));
        assertEquals(Arrays.asList("a"), history);
    }

    @Test public void previousSkipsRemovedAndCurrentUris() {
        ArrayList<String> history = new ArrayList<>(Arrays.asList("removed", "b", "c"));
        assertEquals(1, ShuffleHistoryPolicy.takePrevious(history, Arrays.asList("a", "b", "c"), "c"));
        assertEquals(Arrays.asList("removed"), history);
        assertEquals(-1, ShuffleHistoryPolicy.takePrevious(history, Arrays.asList("a", "b", "c"), "b"));
        assertTrue(history.isEmpty());
    }

    @Test public void historyPersistsAndRestoresOnlyUrisStillInQueue() {
        ArrayList<String> history = new ArrayList<>(Arrays.asList("a", "b"));
        JSONArray saved = ShuffleHistoryPolicy.toJson(history);
        assertEquals(Arrays.asList("a"), ShuffleHistoryPolicy.restore(saved, Arrays.asList("a", "c"), "c"));
    }

    @Test public void recordingAvoidsAdjacentDuplicatesAndRemovalClearsAllMatches() {
        ArrayList<String> history = new ArrayList<>();
        ShuffleHistoryPolicy.record(history, "a");
        ShuffleHistoryPolicy.record(history, "a");
        ShuffleHistoryPolicy.record(history, "b");
        ShuffleHistoryPolicy.remove(history, "a");
        assertEquals(Arrays.asList("b"), history);
    }

    @Test public void emptyHistoryHasNoPrevious() {
        assertEquals(-1, ShuffleHistoryPolicy.takePrevious(new ArrayList<>(), Arrays.asList("a"), "a"));
    }
}
