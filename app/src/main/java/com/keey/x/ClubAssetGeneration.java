package com.keey.x;

import java.util.HashMap;
import java.util.Map;

/** Tracks per-club request generations so invalidated async work cannot publish stale results. */
final class ClubAssetGeneration {
    private final Map<Long, Long> values = new HashMap<>();

    synchronized long current(long clubId) {
        Long value = values.get(clubId);
        return value == null ? 0L : value;
    }

    synchronized long invalidate(long clubId) {
        long next = current(clubId) + 1L;
        values.put(clubId, next);
        return next;
    }

    synchronized boolean isCurrent(long clubId, long expected) {
        return current(clubId) == expected;
    }
}
