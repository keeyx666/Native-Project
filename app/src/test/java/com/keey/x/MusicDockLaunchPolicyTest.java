package com.keey.x;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

public class MusicDockLaunchPolicyTest {
    @Test
    public void floatingDockMusicActionTargetsStandalonePlayerNotAppLauncher() {
        assertEquals("com.keey.x.KxMusicPanelActivity",
                MusicDockLaunchPolicy.targetActivityClassName());
        assertNotEquals("com.keey.x.MainActivity",
                MusicDockLaunchPolicy.targetActivityClassName());
    }
}
