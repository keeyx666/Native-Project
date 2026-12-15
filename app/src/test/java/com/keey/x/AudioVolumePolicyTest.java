package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class AudioVolumePolicyTest {
    @Test public void zeroVolumeIsSilent() {
        assertEquals(0f, AudioVolumePolicy.left(0, false), 0.0001f);
        assertEquals(0f, AudioVolumePolicy.right(0, true), 0.0001f);
    }
    @Test public void normalVolumeIsSymmetricAndScaled() {
        assertEquals(0.65f, AudioVolumePolicy.left(65, false), 0.0001f);
        assertEquals(0.65f, AudioVolumePolicy.right(65, false), 0.0001f);
    }
    @Test public void duckingReducesBothChannelsToTwentyPercent() {
        assertEquals(0.13f, AudioVolumePolicy.left(65, true), 0.0001f);
        assertEquals(0.13f, AudioVolumePolicy.right(65, true), 0.0001f);
    }
    @Test public void outOfRangeVolumeIsClamped() {
        assertEquals(0f, AudioVolumePolicy.left(-20, false), 0.0001f);
        assertEquals(1f, AudioVolumePolicy.right(150, false), 0.0001f);
    }
}
