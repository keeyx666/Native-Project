package com.keey.x;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class KxPesdbSyncTest {
    @Test public void playerLinksDeduplicateByPesdbCardIdNotName() {
        String html = "<a href=\"/efootball/players/john-doe-123456\">John Doe</a>"
                + "<a href=\"/efootball/players/john-doe-123456\">John Doe duplicate link</a>"
                + "<a href=\"/efootball/players/john-doe-654321\">John Doe alternate card</a>";
        List<String> links = KxPesdbSync.playerLinks(html);
        assertEquals(2, links.size());
        assertTrue(links.get(0).endsWith("john-doe-123456"));
        assertTrue(links.get(1).endsWith("john-doe-654321"));
    }
    @Test public void updateMatchesOnlyTheSamePesdbCardId() {
        int[] match = KxPesdbSync.matchExistingIds(
                java.util.Arrays.asList("123456", "654321", ""),
                java.util.Arrays.asList("654321", "999999", "123456"));
        assertArrayEquals(new int[]{2, 0, -1}, match);
    }

    @Test public void updateRejectsDuplicatePesdbIdsInSave() {
        try {
            KxPesdbSync.matchExistingIds(
                    java.util.Arrays.asList("123456", "123456"),
                    java.util.Arrays.asList("123456"));
            fail("duplicate existing ID must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("terduplikat"));
        }
    }

    @Test public void updateRejectsDuplicatePesdbIdsInIncomingData() {
        try {
            KxPesdbSync.matchExistingIds(
                    java.util.Arrays.asList("123456"),
                    java.util.Arrays.asList("123456", "123456"));
            fail("duplicate incoming ID must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("duplikat"));
        }
    }

}
