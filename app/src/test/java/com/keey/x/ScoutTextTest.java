package com.keey.x;

import static org.junit.Assert.*;

import org.junit.Test;

public class ScoutTextTest {
    @Test public void growthAndPotential() {
        assertEquals(0, ScoutText.growth(0, 200));
        assertEquals(0, ScoutText.growth(200, 190));
        assertEquals(5, ScoutText.growth(190, 200));
        assertEquals(99, ScoutText.potentialOvr(95, 150, 250));
        assertEquals(99, ScoutText.potentialOvr(99, 1, 3));
        assertEquals(95, ScoutText.potentialOvr(90, 190, 200));
    }

    @Test public void starsAndLabels() {
        assertEquals(5, ScoutText.stars(90));
        assertEquals(1, ScoutText.stars(74));
        assertEquals("Kelas dunia", ScoutText.currentLabel(92));
        assertEquals("Pemain rotasi", ScoutText.currentLabel(76));
    }

    @Test public void potentialLabelThresholds() {
        assertEquals("Potensi sangat tinggi", ScoutText.potentialLabel(25));
        assertEquals("Masih punya ruang berkembang yang jelas", ScoutText.potentialLabel(12));
        assertEquals("Hampir di puncak", ScoutText.potentialLabel(1));
        assertEquals("Sudah di puncak", ScoutText.potentialLabel(0));
    }

    @Test public void ageNoteFrom31() {
        assertEquals("", ScoutText.ageNote(30));
        assertFalse(ScoutText.ageNote(31).isEmpty());
    }
}
