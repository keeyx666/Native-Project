package com.keey.x;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class MlInboxTest {
    @Test
    public void emptyWhenNothingToDo() {
        assertTrue(MlInbox.build(new MlInbox.Input()).isEmpty());
    }

    @Test
    public void injuredStarterIsCriticalAndFirst() {
        MlInbox.Input in = new MlInbox.Input();
        in.starters.add(new MlInbox.Player("Robertson", true, 0));
        in.starters.add(new MlInbox.Player("Pedri", false, 60));
        in.expiring.add("Gavi");
        List<MlInbox.Item> l = MlInbox.build(in);
        assertEquals(3, l.size());
        assertEquals(MlInbox.CRITICAL, l.get(0).severity);
        assertEquals("1 starter cedera", l.get(0).title);
        assertEquals("Skuad", l.get(0).tab);
        assertEquals("1 starter kelelahan tinggi", l.get(1).title);
        assertEquals("Kontrak", l.get(2).tab);
    }

    @Test
    public void injuredStarterNotAlsoCountedAsTired() {
        MlInbox.Input in = new MlInbox.Input();
        in.starters.add(new MlInbox.Player("A", true, 90));
        List<MlInbox.Item> l = MlInbox.build(in);
        assertEquals(1, l.size());
    }

    @Test
    public void namesAreTruncatedAfterThree() {
        assertEquals("A, B dan C", MlInbox.names(java.util.Arrays.asList("A", "B", "C")));
        assertEquals("A, B, C dan 2 lainnya", MlInbox.names(java.util.Arrays.asList("A", "B", "C", "D", "E")));
        assertEquals("A", MlInbox.names(java.util.Arrays.asList("A")));
    }

    @Test
    public void emptySlotsBidsAndBench() {
        MlInbox.Input in = new MlInbox.Input();
        in.emptyStarterSlots = 2;
        in.waitingBids = 1;
        in.injuredOthers = 3;
        List<MlInbox.Item> l = MlInbox.build(in);
        assertEquals("2 slot starter kosong", l.get(0).title);
        assertEquals("Transfer", l.get(1).tab);
        assertEquals("Pemain", l.get(2).tab);
    }
}
