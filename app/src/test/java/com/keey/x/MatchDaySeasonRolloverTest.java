package com.keey.x;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;
import org.json.JSONObject;

public class MatchDaySeasonRolloverTest {
    @Test public void advancesCalendarYearAndPreservesMonthDay() {
        assertEquals("2027-08-01", MatchDay.nextSeasonDate("2026-08-01"));
    }

    @Test public void leapDayClampsToFebruary28() {
        assertEquals("2025-02-28", MatchDay.nextSeasonDate("2024-02-29"));
    }

    @Test public void rejectsInvalidDate() {
        assertThrows(IllegalStateException.class, () -> MatchDay.nextSeasonDate("not-a-date"));
    }
    @Test public void acceptsNormalAndRecoverableAgeMarkers() throws Exception {
        NativeCareerRepository.validateAgeProgressionMarkers(4, 5, new JSONObject()
                .put("last_season", 5).put("world_last_season", 4));
        NativeCareerRepository.validateAgeProgressionMarkers(4, 5, new JSONObject()
                .put("last_season", 4).put("world_last_season", 4));
    }

    @Test public void rejectsFutureOrReversedAgeMarkers() throws Exception {
        assertThrows(IllegalStateException.class, () -> NativeCareerRepository
                .validateAgeProgressionMarkers(4, 5, new JSONObject()
                        .put("last_season", 4).put("world_last_season", 5)));
        assertThrows(IllegalStateException.class, () -> NativeCareerRepository
                .validateAgeProgressionMarkers(4, 5, new JSONObject()
                        .put("last_season", 6).put("world_last_season", 4)));
    }

}
