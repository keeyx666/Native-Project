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

    @Test public void sameIdUpdatePreservesInternalGameplayerIdAndContract() throws Exception {
        PesdbParser.Result result = new PesdbParser.Result();
        result.name = "Updated Player";
        result.card = "123456";
        result.ovr = 88;
        PesdbPlan plan = PesdbPlan.build(result,
                java.util.Collections.<String>emptySet(),
                java.util.Collections.<Integer>emptySet(),
                java.util.Collections.<Integer>emptySet(),
                java.util.Collections.<Integer>emptySet());
        KxPesdbSync.Pick pick = new KxPesdbSync.Pick("https://pesdb.net/player/123456", plan);

        org.json.JSONArray parameters = new org.json.JSONArray();
        for (int i = 0; i < 64; i++) parameters.put(0);
        org.json.JSONObject contract = new org.json.JSONObject()
                .put("wage", 777).put("until", 2031).put("bonus", 45);
        org.json.JSONObject player = new org.json.JSONObject()
                .put("gameplayer_id", new org.json.JSONObject().put("id", 901).put("serial", 7))
                .put("parameters", parameters)
                .put("_iml_contract", new org.json.JSONObject(contract.toString()))
                .put("_iml_ca", new org.json.JSONObject().put("ca", 120).put("pa", 180))
                .put("_overall", 60);

        KxPesdbSync.apply(player, "901", pick, true);

        assertEquals(901, player.getJSONObject("gameplayer_id").getInt("id"));
        assertEquals(7, player.getJSONObject("gameplayer_id").getInt("serial"));
        assertEquals(contract.toString(), player.getJSONObject("_iml_contract").toString());
        assertEquals("Updated Player", player.getString("name"));
        assertEquals("123456", player.getString("_pesdb_card_id"));
        assertEquals(88, player.getInt("_overall"));
    }

}
