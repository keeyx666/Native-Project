package com.keey.x;

import static org.junit.Assert.*;

import org.junit.Test;

public class EuropePhaseTest {
    @Test
    public void zonesFor36Teams() {
        assertEquals(EuropePhase.DIRECT, EuropePhase.zone(1, 36));
        assertEquals(EuropePhase.DIRECT, EuropePhase.zone(8, 36));
        assertEquals(EuropePhase.PLAYOFF, EuropePhase.zone(9, 36));
        assertEquals(EuropePhase.PLAYOFF, EuropePhase.zone(24, 36));
        assertEquals(EuropePhase.OUT, EuropePhase.zone(25, 36));
        assertEquals(EuropePhase.NONE, EuropePhase.zone(37, 36));
    }

    @Test
    public void unknownFormatHasNoZones() {
        assertEquals(EuropePhase.NONE, EuropePhase.zone(1, 32));
    }

    @Test
    public void defaultMatchday() {
        assertEquals(6, EuropePhase.defaultMatchday(new int[]{1, 6, 7}, new boolean[]{true, true, false}));
        assertEquals(1, EuropePhase.defaultMatchday(new int[]{3, 1, 2}, new boolean[]{false, false, false}));
        assertEquals(-1, EuropePhase.defaultMatchday(new int[]{}, new boolean[]{}));
    }
}
