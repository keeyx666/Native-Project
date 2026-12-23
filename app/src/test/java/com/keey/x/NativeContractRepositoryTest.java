package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

public class NativeContractRepositoryTest {
    private SaveFileCodec.SaveDocument fixture(double wageCap) throws Exception {
        JSONObject player = new JSONObject().put("id", "9").put("name", "Test Player")
                .put("club", 1).put("card", 99).put("wage", 10).put("until", 14);
        JSONObject club = new JSONObject().put("name", "Club")
                .put("budget", 100).put("payroll", 50).put("wage_cap", wageCap);
        JSONObject world = new JSONObject().put("season", 10)
                .put("players", new JSONObject().put("9", player))
                .put("clubs", new JSONObject().put("1", club));
        JSONObject cardData = new JSONObject().put("_iml_contract",
                new JSONObject().put("wage", 10).put("until", 14));
        JSONObject table = new JSONObject().put("cols", new JSONArray()
                .put("id").put("serial").put("json").put("source").put("acquired_at"))
                .put("rows", new JSONArray().put(new JSONArray()
                        .put(99).put(1).put(cardData.toString()).put("test").put("2030-01-01")));
        JSONObject finance = new JSONObject().put("budget", 1000)
                .put("relationships", new JSONObject());
        JSONObject meta = new JSONObject().put("iml_world_v1", world.toString())
                .put("iml_finance_v1", finance.toString());
        JSONObject root = new JSONObject().put("format", "73ml-save").put("schema", 1)
                .put("meta", meta).put("tables", new JSONObject().put("gameplayers", table));
        return SaveFileCodec.read(new ByteArrayInputStream(
                root.toString().getBytes(StandardCharsets.UTF_8)));
    }

    @Test public void commitsRenewalToWorldCardPayrollAndHistory() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture(100);
        NativeContractRepository repo = new NativeContractRepository(doc);
        JSONObject result = repo.commitRenewal("99", 15, 3);
        assertTrue(result.getBoolean("committed"));
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        assertEquals(15.0, world.getJSONObject("players").getJSONObject("9").getDouble("wage"), 0.001);
        assertEquals(13, world.getJSONObject("players").getJSONObject("9").getInt("until"));
        assertEquals(55.0, world.getJSONObject("clubs").getJSONObject("1").getDouble("payroll"), 0.001);
        JSONObject card = new JSONObject(doc.getData().getJSONObject("tables")
                .getJSONObject("gameplayers").getJSONArray("rows").getJSONArray(0).getString(2));
        assertEquals(15.0, card.getJSONObject("_iml_contract").getDouble("wage"), 0.001);
        JSONObject finance = new JSONObject(meta.getString("iml_finance_v1"));
        assertEquals(1, finance.getJSONObject("renewal_talks").getJSONArray("99").length());
        java.io.ByteArrayOutputStream saved = new java.io.ByteArrayOutputStream();
        SaveFileCodec.write(doc, saved, "Contract-Test-2026".toCharArray());
        byte[] encrypted = saved.toByteArray();
        assertTrue(SaveFileCodec.isEncrypted(encrypted));
        SaveFileCodec.SaveDocument reopened = SaveFileCodec.read(
                new ByteArrayInputStream(encrypted), "Contract-Test-2026".toCharArray());
        JSONObject reopenedContract = new NativeContractRepository(reopened)
                .getContractByCard("99").getJSONObject("contract");
        assertEquals(15.0, reopenedContract.optDouble("wage"), 0.001);
    }

    @Test public void rejectsRenewalWhenPlayerOwnershipChangesAfterPreview() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture(100);
        NativeContractRepository repo = new NativeContractRepository(doc);

        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.getJSONObject("players").getJSONObject("9").put("card", 100);
        meta.put("iml_world_v1", world.toString());
        String before = doc.getData().toString();

        try {
            repo.commitRenewal("99", 15, 3);
            fail("Expected stale ownership rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("Kepemilikan kartu berubah"));
            assertEquals(before, doc.getData().toString());
        }
    }

    @Test public void rejectsRenewalWhenPlayerMovesClubsAfterPreview() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture(100);
        NativeContractRepository repo = new NativeContractRepository(doc);

        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.getJSONObject("clubs").put("2", new JSONObject().put("name", "New Club")
                .put("budget", 100).put("payroll", 0).put("wage_cap", 100));
        world.getJSONObject("players").getJSONObject("9").put("club", 2);
        meta.put("iml_world_v1", world.toString());
        String before = doc.getData().toString();

        try {
            repo.commitRenewal("99", 15, 3);
            fail("Expected stale club ownership rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("Klub pemain berubah"));
            assertEquals(before, doc.getData().toString());
        }
    }

    @Test public void rejectsRenewalOverWageCapWithoutMutatingSave() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture(52);
        String before = doc.getData().toString();
        try {
            new NativeContractRepository(doc).commitRenewal("99", 15, 3);
            fail("Expected wage cap rejection");
        } catch (org.json.JSONException expected) {
            assertEquals(before, doc.getData().toString());
        }
    }

    @Test public void renewalRejectsDuplicateCardRowsWithoutMutatingSave() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture(100);
        JSONObject table = doc.getData().getJSONObject("tables").getJSONObject("gameplayers");
        table.getJSONArray("rows").put(new JSONArray(table.getJSONArray("rows").getJSONArray(0).toString()));
        String before = doc.getData().toString();
        try {
            new NativeContractRepository(doc).commitRenewal("99", 15, 3);
            fail("Expected duplicate card row rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("lebih dari satu kali"));
        }
        assertEquals(before, doc.getData().toString());
    }

    @Test public void renewalRejectsMalformedCardJsonWithoutMutatingSave() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture(100);
        doc.getData().getJSONObject("tables").getJSONObject("gameplayers")
                .getJSONArray("rows").getJSONArray(0).put(2, "{broken");
        String before = doc.getData().toString();
        try {
            new NativeContractRepository(doc).commitRenewal("99", 15, 3);
            fail("Expected malformed card JSON rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("Data kartu pemain rusak"));
        }
        assertEquals(before, doc.getData().toString());
    }
    @Test public void contractLookupRejectsDuplicateCardRows() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture(100);
        JSONObject table = doc.getData().getJSONObject("tables").getJSONObject("gameplayers");
        JSONArray rows = table.getJSONArray("rows");
        rows.put(new JSONArray(rows.getJSONArray(0).toString()));
        try {
            new NativeContractRepository(doc).getContractByCard("99");
            fail("Expected duplicate card row rejection during lookup");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("lebih dari satu kali"));
        }
    }

    @Test public void contractLookupRejectsDuplicateWorldPlayerCardReferences() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture(100);
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        JSONObject original = world.getJSONObject("players").getJSONObject("9");
        world.getJSONObject("players").put("10", new JSONObject(original.toString()).put("id", "10"));
        meta.put("iml_world_v1", world.toString());
        try {
            new NativeContractRepository(doc).getContractByCard("99");
            fail("Expected duplicate world card reference rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("lebih dari satu"));
        }
    }

}
