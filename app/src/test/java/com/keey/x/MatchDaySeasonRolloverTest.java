package com.keey.x;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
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
    @Test public void acceptsNormalAndRecoverableAgeMarkers() throws org.json.JSONException {
        NativeCareerRepository.validateAgeProgressionMarkers(4, 5, new JSONObject()
                .put("last_season", 5).put("world_last_season", 4));
        NativeCareerRepository.validateAgeProgressionMarkers(4, 5, new JSONObject()
                .put("last_season", 4).put("world_last_season", 4));
    }

    @Test public void rejectsFutureOrReversedAgeMarkers() {
        assertThrows(IllegalStateException.class, () -> NativeCareerRepository
                .validateAgeProgressionMarkers(4, 5, new JSONObject()
                        .put("last_season", 4).put("world_last_season", 5)));
        assertThrows(IllegalStateException.class, () -> NativeCareerRepository
                .validateAgeProgressionMarkers(4, 5, new JSONObject()
                        .put("last_season", 6).put("world_last_season", 4)));
    }


    @Test public void recoversWhenCareerAgeMarkerAdvancedBeforeWorldMarker() throws org.json.JSONException {
        JSONObject interrupted = new JSONObject()
                .put("last_season", 5)
                .put("world_last_season", 4);
        NativeCareerRepository.validateAgeProgressionMarkers(4, 5, interrupted);
        assertFalse(NativeCareerRepository.shouldAdvancePlayerAges(5, 5));
        assertTrue(NativeCareerRepository.worldSeasonNeedsAgeAdvance(4, 4, 5));

        interrupted.put("world_last_season", 5);
        NativeCareerRepository.validateAgeProgressionMarkers(4, 5, interrupted);
        assertFalse(NativeCareerRepository.worldSeasonNeedsAgeAdvance(5, 4, 5));
    }

    @Test public void rejectsWorldSeasonOutsideRecoverableRolloverWindow() {
        assertThrows(IllegalStateException.class,
                () -> NativeCareerRepository.worldSeasonNeedsAgeAdvance(3, 4, 5));
        assertThrows(IllegalStateException.class,
                () -> NativeCareerRepository.worldSeasonNeedsAgeAdvance(6, 4, 5));
    }

}
