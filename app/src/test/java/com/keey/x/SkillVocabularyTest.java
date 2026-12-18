package com.keey.x;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Kosakata skill harus sama dengan kunci yang dipakai save game (audit 1.703 kartu, 74 kunci). */
public class SkillVocabularyTest {
    private static final String[] GAME_ONLY = {
            "hellTrick", "earlyCross", "attackingSurge", "chipShotControl", "crossOverTurn", "noLookPass",
            "willPower", "scotchMove", "gkDirectDefending", "gameChangingPass", "snapStrike", "tapTrick",
            "improviser", "powerTackle", "maestroSignal"};

    @Test public void everyGameSkillKeyHasAName() {
        for (String k : GAME_ONLY) assertTrue(k, GameData.SKILL_NAMES.containsKey(k));
    }

    @Test public void aliasesResolveToGameKeys() {
        assertEquals("stepOnSkillControl", GameData.canonicalSkill("soleControl"));
        assertEquals("longRangeDrive", GameData.canonicalSkill("longRangeCurler"));
        assertEquals("earlyCross", GameData.canonicalSkill("earlyCrosser"));
        assertEquals("oneTouchPass", GameData.canonicalSkill("oneTouchPass"));
    }

    @Test public void aliasAndCanonicalShowSameName() {
        assertEquals(GameData.skillName("stepOnSkillControl"), GameData.skillName("soleControl"));
        assertEquals(GameData.skillName("longRangeDrive"), GameData.skillName("longRangeCurler"));
    }

    @Test public void pesdbPlanKeepsGameOnlySkillsAndDropsDuplicates() {
        PesdbParser.Result r = new PesdbParser.Result();
        r.skills.add("hellTrick");
        r.skills.add("soleControl");
        r.skills.add("stepOnSkillControl");
        PesdbPlan p = PesdbPlan.build(r, GameData.SKILL_NAMES.keySet(),
                new java.util.HashSet<Integer>(), new java.util.HashSet<Integer>(), new java.util.HashSet<Integer>());
        assertTrue(p.skills.contains("hellTrick"));
        assertEquals(1, java.util.Collections.frequency(p.skills, "stepOnSkillControl"));
        assertFalse(p.skills.contains("soleControl"));
        assertTrue(p.skippedSkills.isEmpty());
    }
}
