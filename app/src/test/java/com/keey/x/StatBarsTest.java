package com.keey.x;

import static org.junit.Assert.*;

import org.junit.Test;

public class StatBarsTest {
    @Test
    public void countScalesToLeader() {
        assertEquals(1.0, StatBars.count(30, 30), 1e-9);
        assertEquals(0.5, StatBars.count(15, 30), 1e-9);
        assertEquals(0.0, StatBars.count(0, 30), 1e-9);
        assertEquals(0.0, StatBars.count(5, 0), 1e-9);
    }

    @Test
    public void smallPositiveCountStaysVisible() {
        assertEquals(StatBars.MIN_VISIBLE, StatBars.count(1, 100), 1e-9);
    }

    @Test
    public void ratingScalesFromBase() {
        assertEquals(1.0, StatBars.rating(8.1, 8.1), 1e-9);
        assertEquals((7.2 - 5.0) / (8.1 - 5.0), StatBars.rating(7.2, 8.1), 1e-9);
        assertEquals(StatBars.MIN_VISIBLE, StatBars.rating(5.0, 8.1), 1e-9);
        assertEquals(0.0, StatBars.rating(0, 8.1), 1e-9);
    }

    @Test
    public void ratingWithLowLeaderFillsBars() {
        assertEquals(1.0, StatBars.rating(4.9, 4.9), 1e-9);
    }
}
