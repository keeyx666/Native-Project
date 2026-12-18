package com.keey.x;

import static org.junit.Assert.*;

import org.junit.Test;

public class TrainingPresetsTest {
    @Test
    public void presetsHaveFiveDays() {
        for (String id : TrainingPresets.IDS) assertEquals(5, TrainingPresets.days(id).length);
    }

    @Test
    public void suggestFollowsSquadCondition() {
        assertEquals(TrainingPresets.RECOVERY, TrainingPresets.suggest(30, 4, 4));
        assertEquals(TrainingPresets.GROWTH, TrainingPresets.suggest(30, 0, 0));
        assertEquals(TrainingPresets.BALANCED, TrainingPresets.suggest(30, 1, 1));
        assertEquals(TrainingPresets.BALANCED, TrainingPresets.suggest(0, 0, 0));
    }

    @Test
    public void highEqualsIntenseWhenComparing() {
        assertTrue(TrainingPresets.sameDays(new String[]{"high", "normal"}, new String[]{"intense", "normal"}));
        assertFalse(TrainingPresets.sameDays(TrainingPresets.days(TrainingPresets.GROWTH), TrainingPresets.days(TrainingPresets.RECOVERY)));
    }
}
