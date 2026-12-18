package com.keey.x;

import static org.junit.Assert.*;

import org.junit.Test;

public class KoBracketTest {
    @Test
    public void finalAliasesShareOneColumn() {
        assertEquals("f", KoBracket.stageKey("final"));
        assertEquals("f", KoBracket.stageKey("f"));
        assertEquals("sf", KoBracket.stageKey("sf"));
    }

    @Test
    public void sideStateFollowsSavedWinnerOnly() {
        assertEquals(KoBracket.PENDING, KoBracket.sideState(-1, 5));
        assertEquals(KoBracket.WON, KoBracket.sideState(5, 5));
        assertEquals(KoBracket.LOST, KoBracket.sideState(5, 6));
    }
}
