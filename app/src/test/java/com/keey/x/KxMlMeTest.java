package com.keey.x;

import static org.junit.Assert.*;

import org.junit.Test;

public class KxMlMeTest {
    @Test public void trophiesAreTranslatedFromSaveText() {
        assertEquals("Juara liga, Top skor liga", KxMlMe.trophies("\u8054\u8d5b\u51a0\u519b\u3001\u8054\u8d5b\u5c04\u624b\u738b"));
    }

    @Test public void emptyTrophyTextMeansNoTrophy() {
        assertEquals("Tanpa trofi", KxMlMe.trophies(""));
        assertEquals("Tanpa trofi", KxMlMe.trophies(null));
    }

    @Test public void unknownTrophyIsKeptAsIs() {
        assertEquals("Piala Khusus", KxMlMe.trophies("Piala Khusus"));
    }
}
