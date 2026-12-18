package com.keey.x;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class SquadDepthTest {
    private static SquadDepth.Entry e(String card, String n, int ovr, int slot, String main, String... playable) {
        int[] fit = new int[GameData.POS.length];
        fit[GameData.positionId(main)] = 2;
        for (String p : playable) fit[GameData.positionId(p)] = 1;
        return new SquadDepth.Entry(card, n, ovr, slot, fit);
    }

    @Test
    public void ordersNaturalBeforePlayableThenByOvr() {
        List<SquadDepth.Entry> l = new ArrayList<>();
        l.add(e("1", "A", 100, 0, "CF"));
        l.add(e("2", "B", 110, 30, "CF"));
        l.add(e("3", "C", 120, 40, "SS", "CF"));
        Map<String, SquadDepth.Line> m = SquadDepth.build(l);
        SquadDepth.Line cf = m.get("CF");
        assertEquals("B", cf.natural.get(0).name);
        assertEquals("A", cf.natural.get(1).name);
        assertEquals(1, cf.playable.size());
        assertEquals("C", cf.playable.get(0).name);
        assertEquals(3, cf.all().size());
        assertEquals("C", cf.all().get(2).name);
    }

    @Test
    public void thinPositionsAndStarterFlag() {
        List<SquadDepth.Entry> l = new ArrayList<>();
        l.add(e("1", "Kiper", 90, 0, "GK"));
        l.add(e("2", "Bek", 90, 5, "CB"));
        l.add(e("3", "Bek2", 80, 12, "CB"));
        Map<String, SquadDepth.Line> m = SquadDepth.build(l);
        assertTrue(m.get("GK").thin());
        assertFalse(m.get("CB").thin());
        assertTrue(m.get("CF").thin());
        assertTrue(l.get(0).starter());
        assertFalse(l.get(2).starter());
        assertFalse(SquadDepth.thinPositions(m).contains("CB"));
    }

    @Test
    public void allThirteenPositionsPresent() {
        assertEquals(13, SquadDepth.build(new ArrayList<>()).size());
    }
}
