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
}
