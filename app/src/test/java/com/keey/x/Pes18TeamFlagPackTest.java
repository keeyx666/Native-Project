package com.keey.x;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

public class Pes18TeamFlagPackTest {
    @Test public void onlySafePngPathsInsideTeamFoldersAreAccepted() {
        assertTrue(Pes18TeamFlagPack.isSafeEntryPath("flags/100/F.png"));
        assertTrue(Pes18TeamFlagPack.isSafeEntryPath("flags/101/R.png"));
        assertTrue(Pes18TeamFlagPack.isSafeEntryPath("flags/101/R_low.png"));
        assertFalse(Pes18TeamFlagPack.isSafeEntryPath("../flags/100/F.png"));
        assertFalse(Pes18TeamFlagPack.isSafeEntryPath("flags/0/F.png"));
        assertFalse(Pes18TeamFlagPack.isSafeEntryPath("flags/100/F.webp"));
        assertFalse(Pes18TeamFlagPack.isSafeEntryPath("flags/100/../../F.png"));
    }

    @Test public void prefersLicensedVariantWhenBothArePresentWithoutInventingOne() throws Exception {
        JSONObject both = new JSONObject();
        both.put("F_full", "flags/100/F.png");
        both.put("R_full", "flags/100/R.png");
        assertEquals("flags/100/R.png", Pes18TeamFlagPack.selectVariant(both));

        JSONObject unlicensedOnly = new JSONObject();
        unlicensedOnly.put("F_full", "flags/100/F.png");
        assertEquals("flags/100/F.png", Pes18TeamFlagPack.selectVariant(unlicensedOnly));

        JSONObject lowOnly = new JSONObject();
        lowOnly.put("R_low", "flags/101/R_low.png");
        assertEquals("flags/101/R_low.png", Pes18TeamFlagPack.selectVariant(lowOnly));
    }

    @Test public void missingTeamVariantReturnsNull() throws Exception {
        assertNull(Pes18TeamFlagPack.selectVariant(new JSONObject()));
    }
}
