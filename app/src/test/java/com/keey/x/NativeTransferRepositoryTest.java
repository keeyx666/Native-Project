package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

public class NativeTransferRepositoryTest {
    private SaveFileCodec.SaveDocument fixture() throws Exception {
        JSONObject player = new JSONObject()
                .put("id", "9").put("name", "Test Player").put("pos", "CM")
                .put("ovr", 80).put("value", 20).put("wage", 10)
                .put("club", 1).put("card", 99).put("until", 14)
                .put("status", "active");
        JSONObject clubs = new JSONObject()
                .put("1", new JSONObject().put("name", "Seller")
                        .put("budget", 100).put("payroll", 50).put("wage_cap", 100))
                .put("2", new JSONObject().put("name", "Buyer")
                        .put("budget", 200).put("payroll", 60).put("wage_cap", 100));
        JSONObject world = new JSONObject().put("season", 10)
                .put("players", new JSONObject().put("9", player))
                .put("clubs", clubs).put("cal", new JSONObject().put("date", "2030-07-01"))
                .put("w2", new JSONObject().put("to", "2030-08-31")
                        .put("win", "S10").put("buys", new JSONObject())
                        .put("sells", new JSONObject())).put("log", new JSONArray());
        JSONObject cardData = new JSONObject().put("_iml_contract",
                new JSONObject().put("wage", 10).put("until", 14))
                .put("games", 12).put("goal", 8).put("assist", 5);
        JSONObject table = new JSONObject().put("cols", new JSONArray()
                .put("id").put("serial").put("json").put("source").put("acquired_at"))
                .put("rows", new JSONArray().put(new JSONArray()
                        .put(99).put(1).put(cardData.toString()).put("test").put("2030-01-01")));
        JSONObject squadEntry = new JSONObject().put("gameplayer_id",
                new JSONObject().put("id", 99).put("serial", 1)).put("uniform_number", 9);
        JSONObject squad = new JSONObject().put("name", "First Team")
                .put("squad_data", new JSONObject()
                        .put("player_list", new JSONArray().put(squadEntry))
                        .put("squad_gameplan", new JSONObject().put("match_plan_settings",
                                new JSONObject().put("order", new JSONArray().put(0)).put("captain", 0))));
        JSONObject tables = new JSONObject().put("gameplayers", table)
                .put("squads", new JSONObject()
                        .put("cols", new JSONArray().put("id").put("json"))
                        .put("rows", new JSONArray()
                        .put(new JSONArray().put("club-1").put(squad.toString()))));
        JSONObject meta = new JSONObject().put("iml_world_v1", world.toString())
                .put("iml_finance_v1", new JSONObject().put("budget", 1000).toString());
        JSONObject root = new JSONObject().put("format", "73ml-save").put("schema", 1)
                .put("meta", meta).put("tables", tables);
        return SaveFileCodec.read(new ByteArrayInputStream(
                root.toString().getBytes(StandardCharsets.UTF_8)));
    }


    @Test public void playerSummaryUsesKnownNameAliasesAndStableCardFallback() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        JSONObject player = world.getJSONObject("players").getJSONObject("9");
        player.remove("name");
        player.put("name_en", "Alias Player");
        meta.put("iml_world_v1", world.toString());

        NativeTransferRepository repo = new NativeTransferRepository(doc);
        assertEquals("Alias Player", repo.getWorldPlayer("9").getString("name"));

        player.remove("name_en");
        meta.put("iml_world_v1", world.toString());
        NativeTransferRepository fallbackRepo = new NativeTransferRepository(doc);
        assertEquals("Pemain • Card 99", fallbackRepo.getWorldPlayer("9").getString("name"));
    }

    @Test public void transferRejectsMalformedCardJsonWithoutMutatingSave() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject table = doc.getData().getJSONObject("tables").getJSONObject("gameplayers");
        table.getJSONArray("rows").getJSONArray(0).put(2, "{broken");
        String before = doc.getData().toString();
        try {
            new NativeTransferRepository(doc).commitTransfer("9", 2, 25, 15, 3);
            fail("Expected malformed card JSON rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("Data kartu pemain rusak"));
        }
        assertEquals(before, doc.getData().toString());
    }

    @Test public void transferRejectsDuplicateCardRowsWithoutMutatingSave() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject table = doc.getData().getJSONObject("tables").getJSONObject("gameplayers");
        table.getJSONArray("rows").put(new JSONArray(table.getJSONArray("rows").getJSONArray(0).toString()));
        String before = doc.getData().toString();
        try {
            new NativeTransferRepository(doc).commitTransfer("9", 2, 25, 15, 3);
            fail("Expected duplicate card row rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("lebih dari satu kali"));
        }
        assertEquals(before, doc.getData().toString());
    }

    @Test public void saleRejectsZeroFeeWithoutMutatingSave() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        String before = doc.getData().toString();
        try {
            new NativeTransferRepository(doc).sellPlayer("9", 1, 2, 0, 12, 2);
            fail("Harga jual nol harus ditolak");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("lebih dari 0"));
        }
        assertEquals(before, doc.getData().toString());
    }

    @Test public void transferContractAndSquadChangesSurviveEncryptedXsaveRoundTrip() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        assertTrue(repo.commitTransfer("9", 2, 25, 15, 3).getBoolean("committed"));

        char[] password = "test-only-password".toCharArray();
        ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
        SaveFileCodec.write(doc, encrypted, password);
        assertTrue(SaveFileCodec.isEncrypted(encrypted.toByteArray()));

        SaveFileCodec.SaveDocument reopened = SaveFileCodec.read(
                new ByteArrayInputStream(encrypted.toByteArray()), password);
        JSONObject world = new JSONObject(reopened.getData().getJSONObject("meta")
                .getString("iml_world_v1"));
        assertEquals(2, world.getJSONObject("players").getJSONObject("9").getInt("club"));
        assertEquals(1, world.getJSONArray("log").length());
        assertEquals(1, world.getJSONObject("w2").getJSONObject("buys").getInt("9"));
        assertEquals(1, world.getJSONObject("w2").getJSONObject("sells").getInt("9"));

        JSONObject card = new JSONObject(reopened.getData().getJSONObject("tables")
                .getJSONObject("gameplayers").getJSONArray("rows").getJSONArray(0).getString(2));
        assertEquals(15.0, card.getJSONObject("_iml_contract").getDouble("wage"), 0.001);
        assertEquals(13, card.getJSONObject("_iml_contract").getInt("until"));

        JSONObject squad = new JSONObject(reopened.getData().getJSONObject("tables")
                .getJSONObject("squads").getJSONArray("rows").getJSONArray(0).getString(1));
        assertEquals(0, squad.getJSONObject("squad_data").getJSONArray("player_list").length());
        assertEquals(0, squad.getJSONObject("squad_data").getJSONObject("squad_gameplan")
                .getJSONObject("match_plan_settings").getJSONArray("order").length());
    }

    @Test public void transferPreservesCareerTotalsOnPersistentGameplayerCard() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        assertTrue(new NativeTransferRepository(doc)
                .commitTransfer("9", 2, 25, 15, 3).getBoolean("committed"));

        JSONObject card = new JSONObject(doc.getData().getJSONObject("tables")
                .getJSONObject("gameplayers").getJSONArray("rows").getJSONArray(0).getString(2));
        assertEquals(12, card.getInt("games"));
        assertEquals(8, card.getInt("goal"));
        assertEquals(5, card.getInt("assist"));
        assertEquals(15.0, card.getJSONObject("_iml_contract").getDouble("wage"), 0.001);

        // After the move, the same persistent card identity can accrue stats for its new club.
        NativeCareerRepository careerRepo = new NativeCareerRepository(doc);
        JSONObject actualStats = new JSONObject()
                .put("player_stats", new JSONObject().put("2:c99",
                        new JSONObject().put("minutes_played", 90)
                                .put("goals", 1).put("assists", 1)))
                .put("provenance", new JSONObject()
                        .put("player_stats", MatchStatsSnapshot.ACTUAL));
        assertEquals(1, MatchDay.applyActualPlayerCareerStats(careerRepo, 2, actualStats));
        JSONObject updatedCard = new JSONObject(doc.getData().getJSONObject("tables")
                .getJSONObject("gameplayers").getJSONArray("rows").getJSONArray(0).getString(2));
        assertEquals(13, updatedCard.getInt("games"));
        assertEquals(9, updatedCard.getInt("goal"));
        assertEquals(6, updatedCard.getInt("assist"));

        // A second move back to another club must retain the same career record.
        assertTrue(new NativeTransferRepository(doc)
                .commitTransfer("9", 1, 20, 14, 2).getBoolean("committed"));
        JSONObject returnClubStats = new JSONObject()
                .put("player_stats", new JSONObject().put("1:c99",
                        new JSONObject().put("minutes_played", 25)
                                .put("goals", 1).put("assists", 1)))
                .put("provenance", new JSONObject()
                        .put("player_stats", MatchStatsSnapshot.ACTUAL));
        assertEquals(1, MatchDay.applyActualPlayerCareerStats(
                new NativeCareerRepository(doc), 1, returnClubStats));
        JSONObject afterSecondMove = new JSONObject(doc.getData().getJSONObject("tables")
                .getJSONObject("gameplayers").getJSONArray("rows").getJSONArray(0).getString(2));
        assertEquals(14, afterSecondMove.getInt("games"));
        assertEquals(10, afterSecondMove.getInt("goal"));
        assertEquals(7, afterSecondMove.getInt("assist"));
    }

    @Test public void saleContractAndClubPayrollSurviveEncryptedXsaveRoundTrip() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        assertTrue(repo.sellPlayer("9", 1, 2, 30, 12, 2).getBoolean("committed"));

        char[] password = "sale-roundtrip-test".toCharArray();
        ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
        SaveFileCodec.write(doc, encrypted, password);
        SaveFileCodec.SaveDocument reopened = SaveFileCodec.read(
                new ByteArrayInputStream(encrypted.toByteArray()), password);

        JSONObject meta = reopened.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        JSONObject player = world.getJSONObject("players").getJSONObject("9");
        assertEquals(2, player.getInt("club"));
        assertEquals(12.0, player.getDouble("wage"), 0.001);
        assertEquals(12, player.getInt("until"));
        assertEquals(130.0, world.getJSONObject("clubs").getJSONObject("1")
                .getDouble("budget"), 0.001);
        assertEquals(40.0, world.getJSONObject("clubs").getJSONObject("1")
                .getDouble("payroll"), 0.001);
        assertEquals(170.0, world.getJSONObject("clubs").getJSONObject("2")
                .getDouble("budget"), 0.001);
        assertEquals(72.0, world.getJSONObject("clubs").getJSONObject("2")
                .getDouble("payroll"), 0.001);
        assertEquals("player_sale", world.getJSONArray("log").getJSONObject(0)
                .getString("kind"));
        assertEquals(1, world.getJSONObject("w2").getJSONObject("buys").getInt("9"));
        assertEquals(1, world.getJSONObject("w2").getJSONObject("sells").getInt("9"));

        JSONObject card = new JSONObject(reopened.getData().getJSONObject("tables")
                .getJSONObject("gameplayers").getJSONArray("rows").getJSONArray(0).getString(2));
        assertEquals(12.0, card.getJSONObject("_iml_contract").getDouble("wage"), 0.001);
        assertEquals(12, card.getJSONObject("_iml_contract").getInt("until"));

        JSONObject squad = new JSONObject(reopened.getData().getJSONObject("tables")
                .getJSONObject("squads").getJSONArray("rows").getJSONArray(0).getString(1));
        JSONObject squadData = squad.getJSONObject("squad_data");
        assertEquals(0, squadData.getJSONArray("player_list").length());
        JSONObject match = squadData.getJSONObject("squad_gameplan").getJSONObject("match_plan_settings");
        assertEquals(0, match.getJSONArray("order").length());
        assertEquals(-1, match.getInt("captain"));
    }


    @Test public void saleLeavesUnverifiedFinanceLedgerUntouched() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject metaBefore = doc.getData().getJSONObject("meta");
        String financeBefore = metaBefore.getString("iml_finance_v1");

        JSONObject result = new NativeTransferRepository(doc)
                .sellPlayer("9", 1, 2, 30, 12, 2);
        assertTrue(result.getBoolean("committed"));

        JSONObject metaAfter = doc.getData().getJSONObject("meta");
        assertEquals("Finance ledger schema is not verified for sale postings",
                financeBefore, metaAfter.getString("iml_finance_v1"));
        JSONObject world = new JSONObject(metaAfter.getString("iml_world_v1"));
        assertEquals(2, world.getJSONObject("players").getJSONObject("9").getInt("club"));
        assertEquals(130.0, world.getJSONObject("clubs").getJSONObject("1")
                .getDouble("budget"), 0.001);
    }

    @Test public void commitsOwnershipContractBudgetPayrollAndHistory() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        JSONObject result = repo.commitTransfer("9", 2, 25, 15, 3);
        assertTrue(result.getBoolean("committed"));
        assertTrue(result.getBoolean("card_contract_updated"));
        JSONObject savedWorld = new JSONObject(doc.getData().getJSONObject("meta")
                .getString("iml_world_v1"));
        assertEquals(2, savedWorld.getJSONObject("players").getJSONObject("9").getInt("club"));
        assertEquals(175.0, savedWorld.getJSONObject("clubs").getJSONObject("2").getDouble("budget"), 0.001);
        assertEquals(125.0, savedWorld.getJSONObject("clubs").getJSONObject("1").getDouble("budget"), 0.001);
        assertEquals(75.0, savedWorld.getJSONObject("clubs").getJSONObject("2").getDouble("payroll"), 0.001);
        assertEquals(40.0, savedWorld.getJSONObject("clubs").getJSONObject("1").getDouble("payroll"), 0.001);
        assertEquals(1, savedWorld.getJSONArray("log").length());
        // The observed w2 schema stores per-player counters in keyed objects.
        assertEquals(1, savedWorld.getJSONObject("w2").getJSONObject("buys").getInt("9"));
        assertEquals(1, savedWorld.getJSONObject("w2").getJSONObject("sells").getInt("9"));
        JSONObject windowStatus = new NativeTransferRepository(doc).getWindowStatus();
        assertEquals(1, windowStatus.getInt("buys_count"));
        assertEquals(1, windowStatus.getInt("sells_count"));
        JSONObject card = new JSONObject(doc.getData().getJSONObject("tables")
                .getJSONObject("gameplayers").getJSONArray("rows").getJSONArray(0).getString(2));
        assertEquals(15.0, card.getJSONObject("_iml_contract").getDouble("wage"), 0.001);
        assertTrue(doc.getTotalRows() > 0);
    }


    @Test public void repeatedTransfersAccumulatePerPlayerWindowCounters() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeTransferRepository first = new NativeTransferRepository(doc);
        assertTrue(first.commitTransfer("9", 2, 25, 15, 3).getBoolean("committed"));

        // Rebuild the repository from the updated save, as the UI does after
        // each completed transaction, then move the same player back.
        NativeTransferRepository second = new NativeTransferRepository(doc);
        assertTrue(second.sellPlayer("9", 2, 1, 30, 11, 2).getBoolean("committed"));

        JSONObject world = new JSONObject(doc.getData().getJSONObject("meta")
                .getString("iml_world_v1"));
        JSONObject window = world.getJSONObject("w2");
        assertEquals(2, window.getJSONObject("buys").getInt("9"));
        assertEquals(2, window.getJSONObject("sells").getInt("9"));
        assertEquals(2, world.getJSONArray("log").length());
        assertEquals(1, world.getJSONObject("players").getJSONObject("9").getInt("club"));
        // status counts distinct players in the keyed counter object (one player here)
        assertEquals(1, new NativeTransferRepository(doc).getWindowStatus().getInt("buys_count"));
        // status counts distinct players in the keyed counter object (one player here)
        assertEquals(1, new NativeTransferRepository(doc).getWindowStatus().getInt("sells_count"));
    }

    @Test public void rejectsClubZeroAsTransferDestinationWithoutChangingSave() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        String before = doc.getData().toString();
        try {
            repo.commitTransfer("9", 0, 25, 15, 3);
            fail("Expected club zero destination rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("ID 0 khusus untuk free agent"));
            assertEquals(before, doc.getData().toString());
        }
    }

    @Test public void rejectsTransferAfterWindowEndDateWithoutChangingSave() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.getJSONObject("cal").put("date", "2030-09-01");
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);
        String before = doc.getData().toString();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        try {
            repo.commitTransfer("9", 2, 25, 15, 3);
            fail("Expected expired transfer window rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("Jendela transfer sudah berakhir"));
            assertEquals(before, doc.getData().toString());
        }
    }


    @Test public void rejectsIfWindowExpiresAfterRepositoryWasCreated() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.getJSONObject("cal").put("date", "2030-09-01");
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);
        String before = doc.getData().toString();
        try {
            repo.commitTransfer("9", 2, 25, 15, 3);
            fail("Expected expired transfer window rejection against latest save");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("Jendela transfer sudah berakhir"));
            assertEquals(before, doc.getData().toString());
        }
    }

    @Test public void allowsTransferOnWindowEndDate() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.getJSONObject("cal").put("date", "2030-08-31");
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        assertTrue(repo.commitTransfer("9", 2, 25, 15, 3).getBoolean("committed"));
    }

    @Test public void rejectsUnaffordableTransferWithoutChangingSave() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        String before = doc.getData().toString();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        try {
            repo.commitTransfer("9", 2, 9999, 15, 3);
            fail("Expected insufficient budget rejection");
        } catch (org.json.JSONException expected) {
            assertEquals(before, doc.getData().toString());
        }
    }

    private SaveFileCodec.SaveDocument freeAgentFixture() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject root = doc.getData();
        JSONObject meta = root.getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        JSONObject player = world.getJSONObject("players").getJSONObject("9");
        player.put("club", 0).put("status", "free");
        meta.put("iml_world_v1", world.toString());
        root.put("meta", meta);
        return doc;
    }


    @Test public void genericTransferCannotBypassFreeAgentSigningPath() throws Exception {
        SaveFileCodec.SaveDocument doc = freeAgentFixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        String before = doc.getData().toString();
        try {
            repo.commitTransfer("9", 2, 25, 15, 3);
            fail("Expected dedicated free-agent path requirement");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("jalur khusus"));
            assertEquals(before, doc.getData().toString());
        }
    }

    @Test public void signsFreeAgentWithoutTransferFeeAndUpdatesPayrollAndHistory()
            throws Exception {
        SaveFileCodec.SaveDocument doc = freeAgentFixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        JSONObject result = repo.signFreeAgent("9", 2, 15, 2);
        assertTrue(result.getBoolean("committed"));
        assertEquals(0.0, result.getDouble("transfer_fee"), 0.001);
        JSONObject world = new JSONObject(doc.getData().getJSONObject("meta")
                .getString("iml_world_v1"));
        JSONObject player = world.getJSONObject("players").getJSONObject("9");
        assertEquals(2, player.getInt("club"));
        assertEquals("active", player.getString("status"));
        assertEquals(200.0, world.getJSONObject("clubs").getJSONObject("2")
                .getDouble("budget"), 0.001);
        assertEquals(75.0, world.getJSONObject("clubs").getJSONObject("2")
                .getDouble("payroll"), 0.001);
        assertEquals(1, world.getJSONArray("log").length());
        assertEquals("free_agent_signing", world.getJSONArray("log").getJSONObject(0)
                .getString("kind"));
        assertEquals("free_agent_signing", new NativeTransferRepository(doc).getTransferHistory(10).getJSONObject(0)
                .getString("kind"));
    }

    @Test public void sellsOwnedPlayerAndCreditsSellerBudget() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        JSONObject result = repo.sellPlayer("9", 1, 2, 30, 12, 2);
        assertTrue(result.getBoolean("committed"));
        assertEquals("player_sale", result.getString("kind"));
        JSONObject world = new JSONObject(doc.getData().getJSONObject("meta")
                .getString("iml_world_v1"));
        assertEquals(2, world.getJSONObject("players").getJSONObject("9").getInt("club"));
        assertEquals(130.0, world.getJSONObject("clubs").getJSONObject("1").getDouble("budget"), 0.001);
        assertEquals(170.0, world.getJSONObject("clubs").getJSONObject("2").getDouble("budget"), 0.001);
        assertEquals(40.0, world.getJSONObject("clubs").getJSONObject("1").getDouble("payroll"), 0.001);
        assertEquals(72.0, world.getJSONObject("clubs").getJSONObject("2").getDouble("payroll"), 0.001);
        assertEquals(1, world.getJSONArray("log").length());
        assertEquals("player_sale", world.getJSONArray("log").getJSONObject(0).getString("kind"));
        assertEquals(1, new NativeTransferRepository(doc).getTransferHistory(10).length());
        assertEquals("player_sale", new NativeTransferRepository(doc).getTransferHistory(10).getJSONObject(0).getString("kind"));
        assertEquals(1, result.getInt("squad_entries_removed"));
        JSONObject squadSaved = new JSONObject(doc.getData().getJSONObject("tables")
                .getJSONObject("squads").getJSONArray("rows").getJSONArray(0).getString(1));
        assertEquals(0, squadSaved.getJSONObject("squad_data").getJSONArray("player_list").length());
        assertEquals(0, squadSaved.getJSONObject("squad_data").getJSONObject("squad_gameplan")
                .getJSONObject("match_plan_settings").getJSONArray("order").length());
        assertEquals(-1, squadSaved.getJSONObject("squad_data").getJSONObject("squad_gameplan")
                .getJSONObject("match_plan_settings").getInt("captain"));
    }

    @Test public void transferRemovesCardFromEverySquadAndKeepsOtherIndexesAligned() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject tables = doc.getData().getJSONObject("tables");
        JSONArray squadRows = tables.getJSONObject("squads").getJSONArray("rows");
        JSONObject secondSquad = new JSONObject(squadRows.getJSONArray(0).getString(1));
        JSONObject secondData = secondSquad.getJSONObject("squad_data");
        JSONArray playerList = secondData.getJSONArray("player_list");
        playerList.put(new JSONObject().put("gameplayer_id",
                new JSONObject().put("id", 100).put("serial", 1)));
        JSONObject match = secondData.getJSONObject("squad_gameplan")
                .getJSONObject("match_plan_settings");
        match.put("order", new JSONArray().put(0).put(1));
        match.put("captain", 1);
        squadRows.put(new JSONArray().put("club-2").put(secondSquad.toString()));

        NativeTransferRepository repo = new NativeTransferRepository(doc);
        JSONObject result = repo.commitTransfer("9", 2, 25, 15, 3);
        assertTrue(result.getBoolean("committed"));
        assertEquals(2, result.getInt("squad_entries_removed"));

        // The commit works on a cloned document, so re-read the saved squad rows.
        JSONArray savedRows = doc.getData().getJSONObject("tables")
                .getJSONObject("squads").getJSONArray("rows");
        JSONObject savedSecond = new JSONObject(savedRows.getJSONArray(1).getString(1));
        JSONObject savedData = savedSecond.getJSONObject("squad_data");
        JSONArray remaining = savedData.getJSONArray("player_list");
        assertEquals(1, remaining.length());
        assertEquals(100, remaining.getJSONObject(0).getJSONObject("gameplayer_id").getInt("id"));
        JSONObject savedMatch = savedData.getJSONObject("squad_gameplan")
                .getJSONObject("match_plan_settings");
        assertEquals(1, savedMatch.getJSONArray("order").length());
        assertEquals(1, savedMatch.getJSONArray("order").getInt(0));
        assertEquals(0, savedMatch.getInt("captain"));
    }

    @Test public void saleRemovesSquadEntryAndCaptainWhenOrderArrayIsMissing() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject tables = doc.getData().getJSONObject("tables");
        JSONArray rows = tables.getJSONObject("squads").getJSONArray("rows");
        JSONObject squad = new JSONObject(rows.getJSONArray(0).getString(1));
        JSONObject match = squad.getJSONObject("squad_data")
                .getJSONObject("squad_gameplan").getJSONObject("match_plan_settings");
        match.remove("order");
        rows.getJSONArray(0).put(1, squad.toString());

        NativeTransferRepository repo = new NativeTransferRepository(doc);
        JSONObject result = repo.sellPlayer("9", 1, 2, 30, 12, 2);
        assertTrue(result.getBoolean("committed"));
        JSONObject saved = new JSONObject(doc.getData().getJSONObject("tables")
                .getJSONObject("squads").getJSONArray("rows").getJSONArray(0).getString(1));
        JSONObject savedData = saved.getJSONObject("squad_data");
        assertEquals(0, savedData.getJSONArray("player_list").length());
        assertEquals(-1, savedData.getJSONObject("squad_gameplan")
                .getJSONObject("match_plan_settings").getInt("captain"));
    }



    @Test public void clubPlayerListExcludesRetiredAndUnavailablePlayers() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        JSONObject players = world.getJSONObject("players");
        players.put("10", new JSONObject().put("name", "Retired")
                .put("club", 1).put("status", "retired"));
        players.put("11", new JSONObject().put("name", "Unavailable")
                .put("club", 1).put("status", "unavailable"));
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);

        JSONArray listed = new NativeTransferRepository(doc).listClubPlayers(1);
        assertEquals(1, listed.length());
        assertEquals("9", listed.getJSONObject(0).getString("world_player_id"));
    }


    @Test public void freeAgentListExcludesActivePlayerWithNoClub() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.getJSONObject("players").put("12", new JSONObject()
                .put("name", "UnattachedButActive").put("club", 0).put("status", "active"));
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);

        JSONArray freeAgents = new NativeTransferRepository(doc).listFreeAgents(100);
        for (int i = 0; i < freeAgents.length(); i++) {
            assertNotEquals("12", freeAgents.getJSONObject(i).getString("world_player_id"));
        }
    }


    @Test public void freeAgentListIncludesOnlyExplicitFreeStatus() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.getJSONObject("players").put("12", new JSONObject()
                .put("name", "ValidFreeAgent").put("pos", "ST").put("ovr", 75)
                .put("value", 10).put("wage", 0).put("club", 0).put("status", "free"));
        world.getJSONObject("players").put("13", new JSONObject()
                .put("name", "UnattachedActive").put("pos", "CM").put("ovr", 70)
                .put("value", 8).put("wage", 0).put("club", 0).put("status", "active"));
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);

        JSONArray listed = new NativeTransferRepository(doc).listFreeAgents(100);
        assertEquals(1, listed.length());
        assertEquals("12", listed.getJSONObject(0).getString("world_player_id"));
    }

    @Test public void freeAgentListSortsByOverallThenValue() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        JSONObject players = world.getJSONObject("players");
        players.put("20", new JSONObject().put("name", "Lower Overall")
                .put("pos", "ST").put("ovr", 70).put("value", 100)
                .put("club", 0).put("status", "free"));
        players.put("21", new JSONObject().put("name", "Higher Value Tie")
                .put("pos", "ST").put("ovr", 80).put("value", 30)
                .put("club", 0).put("status", "free"));
        players.put("22", new JSONObject().put("name", "Higher Overall")
                .put("pos", "ST").put("ovr", 90).put("value", 10)
                .put("club", 0).put("status", "free"));
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);

        JSONArray listed = new NativeTransferRepository(doc).listFreeAgents(100);
        assertEquals("22", listed.getJSONObject(0).getString("world_player_id"));
        assertEquals("21", listed.getJSONObject(1).getString("world_player_id"));
        assertEquals("20", listed.getJSONObject(2).getString("world_player_id"));
    }

    @Test public void marketSearchSortsByOverallRating() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        JSONObject players = world.getJSONObject("players");
        players.put("30", new JSONObject().put("name", "Test Lower")
                .put("pos", "CM").put("ovr", 70).put("value", 100)
                .put("club", 1).put("status", "active"));
        players.put("31", new JSONObject().put("name", "Test Higher")
                .put("pos", "CM").put("ovr", 90).put("value", 10)
                .put("club", 1).put("status", "active"));
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);

        JSONArray listed = new NativeTransferRepository(doc).searchPlayers("test", 100);
        assertEquals("31", listed.getJSONObject(0).getString("world_player_id"));
        assertEquals("9", listed.getJSONObject(1).getString("world_player_id"));
        assertEquals("30", listed.getJSONObject(2).getString("world_player_id"));
    }

    @Test public void marketSearchExcludesFreeAndRetiredPlayers() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        JSONObject players = world.getJSONObject("players");
        players.getJSONObject("9").put("status", "retired");
        players.put("10", new JSONObject(players.getJSONObject("9").toString())
                .put("status", "free").put("club", 0));
        players.put("11", new JSONObject(players.getJSONObject("9").toString())
                .put("status", "active").put("club", 1));
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);
        JSONArray found = new NativeTransferRepository(doc).searchPlayers("test", 20);
        assertEquals(1, found.length());
        assertEquals("11", found.getJSONObject(0).getString("world_player_id"));
    }

    @Test public void transferRejectsIfOwnershipChangesAfterRepositoryWasCreated() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.getJSONObject("players").getJSONObject("9").put("club", 2);
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);
        String beforeAttempt = doc.getData().toString();
        try {
            repo.commitTransfer("9", 3, 25, 15, 3);
            fail("Expected stale source ownership rejection");
        } catch (org.json.JSONException expected) {
            assertEquals(beforeAttempt, doc.getData().toString());
        }
    }


    @Test public void transferRejectsIfBuyerBudgetChangesAfterRepositoryWasCreated() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.getJSONObject("clubs").getJSONObject("2").put("budget", 5);
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);
        String beforeAttempt = doc.getData().toString();
        try {
            repo.commitTransfer("9", 2, 25, 15, 3);
            fail("Expected stale buyer budget rejection");
        } catch (org.json.JSONException expected) {
            assertEquals(beforeAttempt, doc.getData().toString());
        }
    }

    @Test public void transferRejectsIfBuyerClubIsRemovedAfterRepositoryWasCreated() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.getJSONObject("clubs").remove("2");
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);
        String beforeAttempt = doc.getData().toString();
        try {
            repo.commitTransfer("9", 2, 25, 15, 3);
            fail("Expected missing buyer club rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("Klub tujuan tidak valid"));
            assertEquals(beforeAttempt, doc.getData().toString());
        }
    }

    @Test public void transferRejectsIfSellerClubIsRemovedAfterRepositoryWasCreated() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.getJSONObject("clubs").remove("1");
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);
        String beforeAttempt = doc.getData().toString();
        try {
            repo.commitTransfer("9", 2, 25, 15, 3);
            fail("Expected missing seller club rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("Klub asal tidak ditemukan"));
            assertEquals(beforeAttempt, doc.getData().toString());
        }
    }

    @Test public void transferRejectsIfPlayerBecomesUnavailableAfterRepositoryWasCreated() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.getJSONObject("players").getJSONObject("9").put("status", "retired");
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);
        String beforeAttempt = doc.getData().toString();
        try {
            repo.commitTransfer("9", 2, 25, 15, 3);
            fail("Expected stale player availability rejection");
        } catch (org.json.JSONException expected) {
            assertEquals(beforeAttempt, doc.getData().toString());
        }
    }


    @Test public void transferRejectsIfBuyerPayrollCapChangesAfterRepositoryWasCreated()
            throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.getJSONObject("clubs").getJSONObject("2").put("payroll", 95);
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);
        String beforeAttempt = doc.getData().toString();
        try {
            repo.commitTransfer("9", 2, 25, 15, 3);
            fail("Expected stale buyer payroll-cap rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("Kondisi anggaran berubah"));
            assertEquals(beforeAttempt, doc.getData().toString());
        }
    }

    @Test public void sameRepositoryCannotCommitTheSamePlayerTwice()
            throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        assertTrue(repo.commitTransfer("9", 2, 25, 15, 3).getBoolean("committed"));
        String afterFirstCommit = doc.getData().toString();
        try {
            repo.commitTransfer("9", 3, 25, 15, 3);
            fail("Expected stale repository rejection on second commit");
        } catch (org.json.JSONException expected) {
            assertEquals(afterFirstCommit, doc.getData().toString());
        }
    }

    @Test public void saleRejectsIfOwnershipChangesBeforeCommit() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.getJSONObject("players").getJSONObject("9").put("club", 2);
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);
        String beforeAttempt = doc.getData().toString();
        try {
            repo.sellPlayer("9", 1, 2, 30, 12, 2);
            fail("Expected stale seller ownership rejection");
        } catch (org.json.JSONException expected) {
            assertEquals(beforeAttempt, doc.getData().toString());
        }
    }

    @Test public void refusesSellingPlayerNotOwnedBySeller() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        String before = doc.getData().toString();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        try {
            repo.sellPlayer("9", 2, 1, 30, 12, 2);
            fail("Expected ownership rejection");
        } catch (org.json.JSONException expected) {
            assertEquals(before, doc.getData().toString());
        }
    }

    @Test public void refusesSigningAPlayerWhoIsNotAFreeAgentWithoutMutation()
            throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        String before = doc.getData().toString();
        NativeTransferRepository repo = new NativeTransferRepository(doc);
        try {
            repo.signFreeAgent("9", 2, 15, 2);
            fail("Expected non-free-agent rejection");
        } catch (org.json.JSONException expected) {
            assertEquals(before, doc.getData().toString());
        }
    }
    @Test public void transferRejectsDuplicateWorldPlayerCardReferenceWithoutMutation() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        JSONObject player = world.getJSONObject("players").getJSONObject("9");
        world.getJSONObject("players").put("10", new JSONObject(player.toString()).put("id", "10"));
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);
        String before = doc.getData().toString();
        try {
            new NativeTransferRepository(doc).commitTransfer("9", 2, 25, 15, 3);
            fail("Expected duplicate world-player card rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("lebih dari satu pemain dunia"));
        }
        assertEquals(before, doc.getData().toString());
    }

    @Test public void transferRejectsCardWorldWageMismatchWithoutMutation() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject tables = doc.getData().getJSONObject("tables");
        JSONObject cardTable = tables.getJSONObject("gameplayers");
        JSONObject card = new JSONObject(cardTable.getJSONArray("rows").getJSONArray(0).getString(2));
        card.getJSONObject("_iml_contract").put("wage", 77);
        cardTable.getJSONArray("rows").getJSONArray(0).put(2, card.toString());
        String before = doc.getData().toString();
        try {
            new NativeTransferRepository(doc).commitTransfer("9", 2, 25, 15, 3);
            fail("Expected card/world wage mismatch rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("tidak sinkron"));
        }
        assertEquals(before, doc.getData().toString());
    }

}
