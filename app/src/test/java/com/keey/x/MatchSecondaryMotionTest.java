package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class MatchSecondaryMotionTest {
    @Test public void hairAndClothFollowTheGaitThenSettleAfterAnAbruptStop() {
        MatchSecondaryMotion motion = new MatchSecondaryMotion();
        for (int i = 0; i < 40; i++)
            motion.step(0.10f, 0.075f, 0.025f, 0.014f, PlayMatch.DT);
        float hairMoving = motion.hairSwing();
        float jerseyMoving = motion.jerseyFlutter();
        assertTrue(hairMoving > 0.04f);
        assertTrue(jerseyMoving > 0.03f);
        assertTrue("socks should follow the calf fabric target", motion.sockFlutter() > 0.004f);

        motion.step(0f, 0f, 0f, 0f, PlayMatch.DT);
        assertTrue("hair should keep its momentum briefly after the player stops",
                motion.hairSwing() > 0f);
        assertTrue("jersey should not snap to rest", motion.jerseyFlutter() > 0f);
        assertTrue("socks should retain a small amount of inertia", motion.sockFlutter() > 0f);

        for (int i = 0; i < 120; i++)
            motion.step(0f, 0f, 0f, 0f, PlayMatch.DT);
        assertEquals(0f, motion.hairSwing(), 0.003f);
        assertEquals(0f, motion.jerseyFlutter(), 0.003f);
        assertEquals(0f, motion.shortsFlutter(), 0.003f);
        assertEquals(0f, motion.sockFlutter(), 0.003f);
    }

    @Test public void motionRemainsBoundedForExtremeInputs() {
        MatchSecondaryMotion motion = new MatchSecondaryMotion();
        for (int i = 0; i < 300; i++)
            motion.step(Float.POSITIVE_INFINITY, Float.NaN, 2f, Float.POSITIVE_INFINITY, PlayMatch.DT);
        assertTrue(Float.isFinite(motion.hairSwing()));
        assertTrue(Math.abs(motion.hairSwing()) <= 0.19f);
        assertTrue(Math.abs(motion.jerseyFlutter()) <= 0.15f);
        assertTrue(Math.abs(motion.shortsFlutter()) <= 0.10f);
        assertTrue(Math.abs(motion.sockFlutter()) <= 0.07f);
    }
}
