package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class LrcTest {
    @Test public void parsesSyncedAndSorts() {
        Lrc l = Lrc.parse("[ar:Ann]\n[00:10.50] dua\n[00:02.5]satu\n[01:00.00][01:30.00]ulang\n", null);
        assertTrue(l.synced);
        assertEquals(4, l.lines.length);
        assertEquals("satu", l.line(0));
        assertEquals(2500, l.times[0]);
        assertEquals(10500, l.times[1]);
        assertEquals(60000, l.times[2]);
        assertEquals("ulang", l.line(3));
    }

    @Test public void indexAt() {
        Lrc l = Lrc.parse("[00:02.00]a\n[00:05.00]b\n[00:09.00]c", null);
        assertEquals(-1, l.indexAt(1999));
        assertEquals(0, l.indexAt(2000));
        assertEquals(1, l.indexAt(8999));
        assertEquals(2, l.indexAt(999999));
        assertEquals("", l.line(-1));
    }

    @Test public void fallsBackToPlain() {
        Lrc l = Lrc.parse("tanpa waktu", "baris 1\nbaris 2");
        assertFalse(l.synced);
        assertEquals(2, l.lines.length);
        assertEquals(-1, l.indexAt(5000));
    }

    @Test public void emptyIsNull() {
        assertNull(Lrc.parse(null, "  "));
        assertNull(Lrc.parse("", null));
    }
}
