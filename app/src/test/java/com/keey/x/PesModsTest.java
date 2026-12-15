package com.keey.x;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import static org.junit.Assert.*;

public class PesModsTest {
    @Test public void miniPatchIsComplete() {
        List<String> n = Arrays.asList("PATCH/", "PATCH/DpFileList.bin", "PATCH/kit", "PATCH/face", "PATCH/nicho_fix", "PATCH/dt80_100U_x36", "readme.txt");
        List<PesMods.Plan> p = PesMods.scan("MINI PATCH PES18 V1.zip", n, null);
        assertEquals(1, p.size());
        assertTrue(p.get(0).complete);
        assertEquals(5, p.get(0).options.get(0).files.size());
        assertEquals("Mini Patch PES18 V1 · KeeyX", p.get(0).title);
    }

    @Test public void managersAreOneChoice() {
        String root = "COACH-MANAGER MASTERLEAGUE Modified by NeirGaming/";
        List<String> n = Arrays.asList(root + "XAVI/ONFIRE19.cpk", root + "Simeone/ONFIRE19.cpk", root + "Manager Pep Guardiola/ONFIRE19.cpk");
        HashMap<String, Long> sz = new HashMap<>();
        sz.put(root + "XAVI/ONFIRE19.cpk", 1_003_520L);
        List<PesMods.Plan> p = PesMods.scan("COACH-MANAGER MASTERLEAGUE Modified by NeirGaming.zip", n, sz);
        assertEquals(1, p.size());
        assertFalse(p.get(0).complete);
        assertEquals(3, p.get(0).options.size());
        assertEquals("Coach-Manager Master League · KeeyX", p.get(0).title);
        assertFalse(p.get(0).title.toLowerCase().contains("neir"));
        List<String> labels = new ArrayList<>();
        for (PesMods.Option o : p.get(0).options) labels.add(o.label);
        assertTrue(labels.toString(), labels.contains("XAVI"));
        assertTrue(p.get(0).folder.startsWith("5_"));
    }

    @Test public void scoreboardNestedLabels() {
        String root = "SCOREBOARD PES2018 PORT Modified by NeirGaming/";
        List<String> n = Arrays.asList(root + "LIGA SPANYOL (7)/La Liga 24/scoreboard.cpk", root + "LIGA INGGRIS (5)/Premier League/scoreboard.cpk");
        List<PesMods.Plan> p = PesMods.scan("SCOREBOARD PES2018 PORT Modified by NeirGaming.zip", n, null);
        assertEquals(2, p.get(0).options.size());
        assertEquals("LIGA INGGRIS (5) › Premier League", p.get(0).options.get(0).label);
    }
}
