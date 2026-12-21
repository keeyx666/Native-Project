package com.keey.x;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AutosaveRecoveryPolicyTest {
    @Test public void validTargetWinsWhenBothCandidatesAreValid() {
        assertEquals(AutosaveRecoveryPolicy.Choice.TARGET,
                AutosaveRecoveryPolicy.choose(true, true));
    }

    @Test public void validPreviousRecoversWhenTargetIsCorruptOrMissing() {
        assertEquals(AutosaveRecoveryPolicy.Choice.PREVIOUS,
                AutosaveRecoveryPolicy.choose(false, true));
    }

    @Test public void corruptOrMissingCandidatesAreNeverPromoted() {
        assertEquals(AutosaveRecoveryPolicy.Choice.NONE,
                AutosaveRecoveryPolicy.choose(false, false));
    }

    @Test public void validTargetNeedsNoFallbackWhenPreviousIsInvalid() {
        assertEquals(AutosaveRecoveryPolicy.Choice.TARGET,
                AutosaveRecoveryPolicy.choose(true, false));
    }
}
