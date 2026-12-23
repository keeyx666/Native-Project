package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class MatchOffsideTest {
    private static float[] positions() {
        float[] x = new float[PlayMatch.N];
        for (int i = 0; i < 11; i++) x[i] = 25f + i;
        for (int i = 11; i < PlayMatch.N; i++) x[i] = 75f + (i - 11);
        return x;
    }

    @Test public void flagsAttackerBeyondBallAndSecondLastDefender() {
        float[] x = positions();
        x[9] = 96f;
        x[11] = 103f; // goalkeeper
        x[12] = 90f;  // second-last defender
        assertTrue(MatchOffside.isInOffsidePosition(x, 9, 0, 80f));
    }

    @Test public void levelWithSecondLastDefenderIsOnside() {
        float[] x = positions();
        x[9] = 90f;
        x[11] = 103f;
        x[12] = 90f;
        assertFalse(MatchOffside.isInOffsidePosition(x, 9, 0, 80f));
    }

    @Test public void attackerBehindBallOrInOwnHalfIsOnside() {
        float[] x = positions();
        x[9] = 82f;
        assertFalse(MatchOffside.isInOffsidePosition(x, 9, 0, 84f));
        x[9] = 50f;
        assertFalse(MatchOffside.isInOffsidePosition(x, 9, 0, 40f));
    }

    @Test public void mirroredAwayAttackUsesTheSecondLowestDefender() {
        float[] x = positions();
        x[20] = 8f;
        x[0] = 2f;  // goalkeeper
        x[1] = 15f; // second-last defender
        assertTrue(MatchOffside.isInOffsidePosition(x, 20, 1, 25f));
        x[20] = 15f;
        assertFalse(MatchOffside.isInOffsidePosition(x, 20, 1, 25f));
    }

    @Test public void opponentGoalkeeperCountsAsOneOfTheLastTwoDefenders() {
        float[] x = positions();
        x[9] = 92f;
        x[11] = 100f;
        x[12] = 95f;
        assertFalse(MatchOffside.isInOffsidePosition(x, 9, 0, 80f));
    }

    @Test public void validatesRosterShapeAndReceiverTeam() {
        try {
            MatchOffside.isInOffsidePosition(new float[11], 9, 0, 80f);
            fail("Expected an incomplete pitch to be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("22"));
        }
        assertFalse(MatchOffside.isInOffsidePosition(positions(), 20, 0, 80f));
    }
}
