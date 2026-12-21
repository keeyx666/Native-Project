package com.keey.x;

import org.junit.Test;
import java.util.List;
import java.util.Arrays;
import java.util.Collections;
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

    private static KxPesdbSync.Pick pick(String name, String card, int pos, int ovr) {
        PesdbParser.Result result = new PesdbParser.Result();
        result.name = name;
        result.card = card;
        result.pos = pos;
        result.ovr = ovr;
        PesdbPlan plan = PesdbPlan.build(result, Collections.emptySet(),
                Collections.emptySet(), Collections.emptySet(), Collections.emptySet());
        return new KxPesdbSync.Pick("https://pesdb.net/efootball/players/" + name + "-" + card, plan);
    }

    @Test public void goalkeeperIsNeverUsedAsOutfieldFallback() {
        List<KxPesdbSync.Pick> picks = Arrays.asList(
                pick("Goalkeeper", "123456", 0, 95),
                pick("Centre Back", "654321", 1, 80));
        // Slot GK lalu CF. Tidak ada CF yang cocok, jadi CB boleh menjadi fallback,
        // tetapi kiper harus tetap di GK dan tidak boleh mengambil slot CF.
        assertArrayEquals(new int[]{0, 1}, KxPesdbSync.match(new int[]{0, 12}, picks));
    }
}
