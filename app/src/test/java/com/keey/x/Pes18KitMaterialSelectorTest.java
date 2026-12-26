package com.keey.x;

import org.junit.Test;

import static org.junit.Assert.*;

public class Pes18KitMaterialSelectorTest {
    @Test public void teamZeroHomeSelectsHomeP1AndAwayP2PerClub() {
        assertEquals(100L, Pes18KitMaterialSelector.clubIdForPlayer(0, 100, 101, true));
        assertEquals(101L, Pes18KitMaterialSelector.clubIdForPlayer(11, 100, 101, true));
        assertEquals("KX_PES18_TEAM_100_P1",
                Pes18KitMaterialSelector.materialNameForPlayer(0, 100, 101, true, false));
        assertEquals("KX_PES18_TEAM_101_P2",
                Pes18KitMaterialSelector.materialNameForPlayer(11, 100, 101, true, false));
    }

    @Test public void teamZeroAwayReversesClubAssignmentsWithoutGuessing() {
        assertEquals(101L, Pes18KitMaterialSelector.clubIdForPlayer(0, 100, 101, false));
        assertEquals(100L, Pes18KitMaterialSelector.clubIdForPlayer(11, 100, 101, false));
        assertEquals("KX_PES18_TEAM_101_P2",
                Pes18KitMaterialSelector.materialNameForPlayer(0, 100, 101, false, false));
        assertEquals("KX_PES18_TEAM_100_P1",
                Pes18KitMaterialSelector.materialNameForPlayer(11, 100, 101, false, false));
    }

    @Test public void goalkeeperUsesG1ForHomeAndAway() {
        assertEquals("KX_PES18_TEAM_100_G1",
                Pes18KitMaterialSelector.materialNameForPlayer(0, 100, 101, true, true));
        assertEquals("KX_PES18_TEAM_101_G1",
                Pes18KitMaterialSelector.materialNameForPlayer(11, 100, 101, true, true));
        assertEquals("KX_PES18_TEAM_101_G1",
                Pes18KitMaterialSelector.materialNameForPlayer(0, 100, 101, false, true));
    }

    @Test public void unvalidatedClubIdsKeepTheExistingFallbackMaterial() {
        assertNull(Pes18KitMaterialSelector.materialNameForPlayer(0, 200, 201, true, false));
        assertNull(Pes18KitMaterialSelector.materialNameForPlayer(11, 100, 202, true, true));
        assertFalse(Pes18KitMaterialSelector.isSupportedClub(0));
        assertFalse(Pes18KitMaterialSelector.isSupportedClub(102));
    }

    @Test public void invalidPlayerSlotsCannotResolveAClubOrMaterial() {
        assertEquals(-1L, Pes18KitMaterialSelector.clubIdForPlayer(-1, 100, 101, true));
        assertEquals(-1L, Pes18KitMaterialSelector.clubIdForPlayer(22, 100, 101, true));
        assertNull(Pes18KitMaterialSelector.materialNameForPlayer(22, 100, 101, true, false));
    }

    @Test public void editorChoiceSelectsTheCorrectClubAtlas() {
        assertEquals("KX_PES18_TEAM_100_P1",
                Pes18KitMaterialSelector.materialNameForEditor(100, "home_red"));
        assertEquals("KX_PES18_TEAM_100_P2",
                Pes18KitMaterialSelector.materialNameForEditor(100, "away_white"));
        assertEquals("KX_PES18_TEAM_101_G1",
                Pes18KitMaterialSelector.materialNameForEditor(101, "goalkeeper"));
        assertEquals("KX_PES18_TEAM_101_P1",
                Pes18KitMaterialSelector.materialNameForEditor(101, "HOME_RED"));
    }

    @Test public void editorKeepsFallbackForUnsupportedClubOrUnknownKit() {
        assertNull(Pes18KitMaterialSelector.materialNameForEditor(102, "home_red"));
        assertNull(Pes18KitMaterialSelector.materialNameForEditor(100, "home_blue"));
        assertNull(Pes18KitMaterialSelector.materialNameForEditor(100, null));
        assertNull(Pes18KitMaterialSelector.materialNameForEditor(-1, "goalkeeper"));
    }
}
