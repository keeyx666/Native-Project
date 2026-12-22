package com.keey.x;

import static org.junit.Assert.*;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;

public class SaveFileCodecTest {
    private static JSONObject legacySave() throws Exception {
        JSONObject table = new JSONObject();
        table.put("cols", new JSONArray().put("id").put("name"));
        table.put("rows", new JSONArray().put(new JSONArray().put(7).put("Test Player")));
        JSONObject tables = new JSONObject().put("players", table);
        return new JSONObject()
                .put("format", "73ml-save")
                .put("schema", 6)
                .put("summary", new JSONObject().put("club", "Barcelona"))
                .put("tables", tables);
    }

    private static JSONObject readWrittenJson(SaveFileCodec.SaveDocument doc) throws Exception {
        byte[] bytes = SaveFileCodec.toGzipBytes(doc);
        GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(bytes));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int count;
        while ((count = gzip.read(buffer)) != -1) out.write(buffer, 0, count);
        return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
    }

    @Test public void signingSnapshotStripsOldSignatureAndNormalizesToSchemaOne() throws Exception {
        JSONObject envelope = new JSONObject()
                .put("format", "keeyx-career-save")
                .put("schema", 2)
                .put("career", new JSONObject().put("sourceSave", legacySave()))
                .put("integrity", new JSONObject().put("algorithm", "Ed25519")
                        .put("keyId", "old-key").put("signature", "invalid"));
        SaveFileCodec.SaveDocument doc = SaveFileCodec.read(new ByteArrayInputStream(
                envelope.toString().getBytes(StandardCharsets.UTF_8)));
        JSONObject unsigned = new JSONObject(new String(gunzip(SaveFileCodec.toUnsignedGzipBytes(doc)), StandardCharsets.UTF_8));
        assertEquals(1, unsigned.getInt("schema"));
        assertFalse(unsigned.has("integrity"));
        assertEquals("73ml-save", unsigned.getJSONObject("career").getJSONObject("sourceSave").getString("format"));
    }

    private static byte[] gunzip(byte[] packed) throws Exception {
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(packed));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024]; int count;
            while ((count = gzip.read(buffer)) != -1) out.write(buffer, 0, count);
            return out.toByteArray();
        }
    }

    @Test public void dirtyLegacySaveIsUpgradedToXsaveEnvelope() throws Exception {
        JSONObject original = legacySave();
        SaveFileCodec.SaveDocument doc = SaveFileCodec.read(new ByteArrayInputStream(
                original.toString().getBytes(StandardCharsets.UTF_8)));
        doc.getData().getJSONObject("summary").put("season", 13);
        doc.markDirty();

        JSONObject exported = readWrittenJson(doc);
        assertEquals("keeyx-career-save", exported.getString("format"));
        assertEquals(1, exported.getInt("schema"));
        JSONObject nested = exported.getJSONObject("career").getJSONObject("sourceSave");
        assertEquals(6, nested.getInt("schema"));
        assertEquals(13, nested.getJSONObject("summary").getInt("season"));
        assertEquals("Test Player", nested.getJSONObject("tables")
                .getJSONObject("players").getJSONArray("rows").getJSONArray(0).getString(1));
    }

    @Test public void existingXsaveMetadataSurvivesDirtyExport() throws Exception {
        JSONObject envelope = new JSONObject()
                .put("format", "keeyx-career-save")
                .put("schema", 1)
                .put("career", new JSONObject()
                        .put("manager", "Manager A")
                        .put("sourceSave", legacySave()));
        SaveFileCodec.SaveDocument doc = SaveFileCodec.read(new ByteArrayInputStream(
                envelope.toString().getBytes(StandardCharsets.UTF_8)));
        doc.getData().getJSONObject("summary").put("season", 14);
        doc.markDirty();

        JSONObject exported = readWrittenJson(doc);
        assertEquals("Manager A", exported.getJSONObject("career").getString("manager"));
        assertEquals(14, exported.getJSONObject("career").getJSONObject("sourceSave")
                .getJSONObject("summary").getInt("season"));
    }

    @Test public void untouchedLegacyImportIsMigratedToXsaveEnvelopeOnExport() throws Exception {
        JSONObject original = legacySave();
        SaveFileCodec.SaveDocument doc = SaveFileCodec.read(new ByteArrayInputStream(
                original.toString().getBytes(StandardCharsets.UTF_8)));
        JSONObject exported = readWrittenJson(doc);
        assertEquals("keeyx-career-save", exported.getString("format"));
        JSONObject nested = exported.getJSONObject("career").getJSONObject("sourceSave");
        assertEquals("73ml-save", nested.getString("format"));
        assertEquals(6, nested.getInt("schema"));
        assertEquals("Test Player", nested.getJSONObject("tables")
                .getJSONObject("players").getJSONArray("rows").getJSONArray(0).getString(1));
    }

    @Test public void encryptedXsaveOpensOnAnotherDeviceWithPasswordAndRejectsWrongPassword() throws Exception {
        SaveFileCodec.SaveDocument source = SaveFileCodec.read(new ByteArrayInputStream(
                legacySave().toString().getBytes(StandardCharsets.UTF_8)));
        ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
        char[] password = "KeeyX-Portable-2026".toCharArray();
        SaveFileCodec.write(source, encrypted, password);
        byte[] file = encrypted.toByteArray();
        assertTrue(SaveFileCodec.isEncrypted(file));

        SaveFileCodec.SaveDocument reopened = SaveFileCodec.read(
                new ByteArrayInputStream(file), "KeeyX-Portable-2026".toCharArray());
        assertEquals(1, reopened.getTotalRows());
        assertEquals("Test Player", reopened.getTables().getJSONObject("players")
                .getJSONArray("rows").getJSONArray(0).getString(1));

        try {
            SaveFileCodec.read(new ByteArrayInputStream(file), "wrong-password".toCharArray());
            fail("Expected wrong password to be rejected");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("Kata sandi salah"));
        }
    }

    @Test public void strictXsaveReaderRejectsUnsignedPasswordFreeEnvelope() throws Exception {
        SaveFileCodec.SaveDocument source = SaveFileCodec.read(new ByteArrayInputStream(
                legacySave().toString().getBytes(StandardCharsets.UTF_8)));
        byte[] packed = SaveFileCodec.toGzipBytes(source);
        try {
            SaveFileCodec.readXsave(new ByteArrayInputStream(packed));
            fail("Unsigned schema-1 .Xsave must not be accepted as an official portable file");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("belum memiliki tanda tangan"));
        }
    }

    @Test public void strictXsaveReaderRejectsLegacyPayloadEvenIfRenamedToXsave() throws Exception {
        byte[] rawLegacy = legacySave().toString().getBytes(StandardCharsets.UTF_8);
        try {
            SaveFileCodec.readXsave(new ByteArrayInputStream(rawLegacy));
            fail("Legacy JSON must not be accepted as .Xsave");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("bukan .Xsave"));
        }

        ByteArrayOutputStream gzipLegacy = new ByteArrayOutputStream();
        java.util.zip.GZIPOutputStream gzip = new java.util.zip.GZIPOutputStream(gzipLegacy);
        gzip.write(rawLegacy); gzip.finish(); gzip.close();
        try {
            SaveFileCodec.readXsave(new ByteArrayInputStream(gzipLegacy.toByteArray()));
            fail("Renamed legacy gzip must not be accepted as .Xsave");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("envelope KeeyX"));
        }
    }

    @Test public void strictXsaveReaderRejectsOldPasswordContainer() throws Exception {
        byte[] oldEncrypted = new byte[]{'K', 'X', 'S', 'V', '2', 0, 0, 0};
        try {
            SaveFileCodec.readXsave(new ByteArrayInputStream(oldEncrypted));
            fail("Password-protected legacy format must not be accepted");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("password/enkripsi lama"));
        }
    }

    @Test public void exportWithoutPasswordRoundTrips() throws Exception {
        SaveFileCodec.SaveDocument source = SaveFileCodec.read(new ByteArrayInputStream(
                legacySave().toString().getBytes(StandardCharsets.UTF_8)));
        ByteArrayOutputStream plain = new ByteArrayOutputStream();
        SaveFileCodec.write(source, plain);
        byte[] file = plain.toByteArray();
        assertFalse("Ekspor standar .Xsave tidak boleh terenkripsi", SaveFileCodec.isEncrypted(file));
        assertTrue("Ekspor standar .Xsave harus berupa gzip", file.length >= 2
                && (file[0] & 0xff) == 0x1f && (file[1] & 0xff) == 0x8b);
        SaveFileCodec.SaveDocument reopened = SaveFileCodec.read(new ByteArrayInputStream(file));
        assertEquals(source.getData().toString(), reopened.getData().toString());
    }


    @Test public void matchStatisticsSnapshotSurvivesXsaveExportAndStrictImport() throws Exception {
        JSONObject snapshot = MatchStatsSnapshot.create("season-4:comp-1:round-3:10-11",
                MatchStatsSnapshot.MODE_PLAYED, "keeyx-play-v1", 10, 11,
                1766332800000L, 2, 1,
                new JSONObject().put("shots_home", 7).put("possession_home_ticks", 120),
                new JSONObject().put("10:c1001", new JSONObject()
                        .put("goals", 1).put("minutes_played", 72)),
                new JSONObject().put("team_stats", MatchStatsSnapshot.ACTUAL)
                        .put("player_stats", MatchStatsSnapshot.ACTUAL)
                        .put("xg", MatchStatsSnapshot.UNAVAILABLE));
        JSONObject league = new JSONObject().put("played",
                new JSONObject().put("3", new JSONObject().put("match_stats_v1", snapshot)));
        JSONObject sourceJson = legacySave().put("meta",
                new JSONObject().put("my_league_state_v1", league.toString()));
        SaveFileCodec.SaveDocument source = SaveFileCodec.read(new ByteArrayInputStream(
                sourceJson.toString().getBytes(StandardCharsets.UTF_8)));

        ByteArrayOutputStream exported = new ByteArrayOutputStream();
        SaveFileCodec.write(source, exported);
        SaveFileCodec.SaveDocument reopened = SaveFileCodec.read(
                new ByteArrayInputStream(exported.toByteArray()));

        JSONObject meta = reopened.getData().getJSONObject("meta");
        JSONObject state = new JSONObject(meta.getString("my_league_state_v1"));
        JSONObject stored = state.getJSONObject("played").getJSONObject("3")
                .getJSONObject("match_stats_v1");
        JSONObject parsed = MatchStatsSnapshot.parse(stored);
        assertEquals(2, parsed.getJSONObject("score").getInt("home"));
        assertEquals(7, parsed.getJSONObject("team_stats").getInt("shots_home"));
        assertEquals(72, parsed.getJSONObject("player_stats")
                .getJSONObject("10:c1001").getInt("minutes_played"));
        assertEquals(MatchStatsSnapshot.UNAVAILABLE,
                parsed.getJSONObject("provenance").getString("xg"));
    }

    @Test public void seasonArchiveAndHistoricalClubNameSurviveXsaveExportAndStrictImport() throws Exception {
        JSONObject archivedSeason = new JSONObject()
                .put("season", 4)
                .put("competition", 1)
                .put("team", 10)
                .put("archived", true)
                .put("career_summary", new JSONObject()
                        .put("season", 4)
                        .put("team", 10)
                        .put("team_name", "Old Club"));
        JSONObject meta = new JSONObject().put("my_league_history_4", archivedSeason.toString());
        JSONObject sourceJson = legacySave().put("meta", meta);
        SaveFileCodec.SaveDocument source = SaveFileCodec.read(new ByteArrayInputStream(
                sourceJson.toString().getBytes(StandardCharsets.UTF_8)));

        ByteArrayOutputStream exported = new ByteArrayOutputStream();
        SaveFileCodec.write(source, exported);
        SaveFileCodec.SaveDocument reopened = SaveFileCodec.read(
                new ByteArrayInputStream(exported.toByteArray()));

        JSONObject storedMeta = reopened.getData().getJSONObject("meta");
        JSONObject storedArchive = new JSONObject(storedMeta.getString("my_league_history_4"));
        assertTrue(storedArchive.getBoolean("archived"));
        assertEquals(4, storedArchive.getInt("season"));
        assertEquals(10, storedArchive.getLong("team"));
        JSONObject historicalSummary = storedArchive.getJSONObject("career_summary");
        assertEquals(4, historicalSummary.getInt("season"));
        assertEquals(10, historicalSummary.getLong("team"));
        assertEquals("Old Club", historicalSummary.getString("team_name"));
    }

    @Test public void archivedMatchStatsRemainAggregatableAfterStrictXsaveRoundTrip() throws Exception {
        JSONObject snapshot = MatchStatsSnapshot.create("season-4:comp-1:round-1:10-11",
                MatchStatsSnapshot.MODE_PLAYED, "keeyx-play-v1", 10, 11,
                1766332800000L, 2, 1,
                new JSONObject().put("shots_home", 8).put("shots_away", 4),
                new JSONObject().put("10:c1001", new JSONObject().put("goals", 2)),
                new JSONObject().put("team_stats", MatchStatsSnapshot.ACTUAL)
                        .put("player_stats", MatchStatsSnapshot.ACTUAL)
                        .put("xg", MatchStatsSnapshot.UNAVAILABLE));
        JSONObject archivedSeason = new JSONObject()
                .put("season", 4).put("competition", 1).put("team", 10)
                .put("archived", true)
                .put("played", new JSONObject().put("1",
                        new JSONObject().put("match_stats_v1", snapshot)))
                .put("career_summary", new JSONObject()
                        .put("season", 4).put("team", 10).put("team_name", "Old Club"));
        JSONObject sourceJson = legacySave().put("meta",
                new JSONObject().put("my_league_history_4", archivedSeason.toString()));
        SaveFileCodec.SaveDocument source = SaveFileCodec.read(new ByteArrayInputStream(
                sourceJson.toString().getBytes(StandardCharsets.UTF_8)));

        ByteArrayOutputStream exported = new ByteArrayOutputStream();
        SaveFileCodec.write(source, exported);
        SaveFileCodec.SaveDocument reopened = SaveFileCodec.read(
                new ByteArrayInputStream(exported.toByteArray()));

        JSONObject storedArchive = new JSONObject(reopened.getData().getJSONObject("meta")
                .getString("my_league_history_4"));
        assertTrue(storedArchive.getBoolean("archived"));
        assertEquals("Old Club", storedArchive.getJSONObject("career_summary")
                .getString("team_name"));
        JSONObject storedSnapshot = storedArchive.getJSONObject("played").getJSONObject("1")
                .getJSONObject("match_stats_v1");
        assertEquals(8, MatchStatsSnapshot.parse(storedSnapshot)
                .getJSONObject("team_stats").getInt("shots_home"));

        ClubSeasonStats aggregate = ClubSeasonStats.from(storedArchive, 4, 10);
        assertNotNull(aggregate);
        assertEquals(1, aggregate.matches);
        assertEquals(1, aggregate.wins);
        assertEquals(3, aggregate.points());
        assertEquals(1, aggregate.goalDifference());
        assertEquals(2, aggregate.goalsFor);
        assertEquals(1, aggregate.goalsAgainst);
    }

    @Test public void standardXsaveStrictImportPreservesCareerTotalsAndSeasonArchive() throws Exception {
        JSONObject sourceJson = legacySave();
        JSONObject gameplayers = new JSONObject()
                .put("cols", new JSONArray().put("id").put("serial").put("json"))
                .put("rows", new JSONArray().put(new JSONArray().put(99).put(1)
                        .put(new JSONObject().put("games", 14).put("goal", 9)
                                .put("assist", 6).put("_iml_years", 2).toString())));
        JSONObject archivedMatch = MatchStatsSnapshot.create("season-2:comp-1:round-1:10-11",
                MatchStatsSnapshot.MODE_PLAYED, "keeyx-play-v1", 10, 11,
                1766332800000L, 2, 0, new JSONObject().put("shots_home", 6),
                new JSONObject().put("10:c99", new JSONObject().put("goals", 1)),
                new JSONObject().put("team_stats", MatchStatsSnapshot.ACTUAL)
                        .put("player_stats", MatchStatsSnapshot.ACTUAL));
        JSONObject archive = new JSONObject().put("season", 2).put("competition", 1)
                .put("team", 10).put("archived", true)
                .put("played", new JSONObject().put("1",
                        new JSONObject().put("match_stats_v1", archivedMatch)));
        sourceJson.put("tables", new JSONObject().put("gameplayers", gameplayers));
        sourceJson.put("meta", new JSONObject().put("my_league_history_2", archive.toString()));

        SaveFileCodec.SaveDocument source = SaveFileCodec.read(new ByteArrayInputStream(
                sourceJson.toString().getBytes(StandardCharsets.UTF_8)));
        ByteArrayOutputStream exported = new ByteArrayOutputStream();
        SaveFileCodec.write(source, exported);
        assertFalse(SaveFileCodec.isEncrypted(exported.toByteArray()));

        SaveFileCodec.SaveDocument reopened = SaveFileCodec.read(
                new ByteArrayInputStream(exported.toByteArray()));
        NativeCareerRepository career = new NativeCareerRepository(reopened);
        JSONObject player = career.player(0);
        assertEquals(14, player.getInt("games"));
        assertEquals(9, player.getInt("goal"));
        assertEquals(6, player.getInt("assist"));
        assertEquals(2, player.getInt("_iml_years"));

        JSONObject storedArchive = career.metaObject("my_league_history_2");
        assertTrue(storedArchive.getBoolean("archived"));
        JSONObject storedSnapshot = storedArchive.getJSONObject("played").getJSONObject("1")
                .getJSONObject("match_stats_v1");
        assertEquals(1, MatchStatsSnapshot.parse(storedSnapshot)
                .getJSONObject("player_stats").getJSONObject("10:c99").getInt("goals"));
    }

    @Test public void encryptedXsaveRoundTripPreservesCareerTotalsAndSeasonArchive() throws Exception {
        JSONObject sourceJson = legacySave();
        JSONObject gameplayers = new JSONObject()
                .put("cols", new JSONArray().put("id").put("serial").put("json"))
                .put("rows", new JSONArray().put(new JSONArray().put(99).put(1)
                        .put(new JSONObject().put("games", 14).put("goal", 9)
                                .put("assist", 6).put("_iml_years", 2).toString())));
        JSONObject archivedMatch = MatchStatsSnapshot.create("season-2:comp-1:round-1:10-11",
                MatchStatsSnapshot.MODE_PLAYED, "keeyx-play-v1", 10, 11,
                1766332800000L, 2, 0, new JSONObject().put("shots_home", 6),
                new JSONObject().put("10:c99", new JSONObject().put("goals", 1)),
                new JSONObject().put("team_stats", MatchStatsSnapshot.ACTUAL)
                        .put("player_stats", MatchStatsSnapshot.ACTUAL));
        JSONObject archive = new JSONObject().put("season", 2).put("competition", 1)
                .put("team", 10).put("archived", true)
                .put("played", new JSONObject().put("1",
                        new JSONObject().put("match_stats_v1", archivedMatch)));
        sourceJson.put("tables", new JSONObject().put("gameplayers", gameplayers));
        sourceJson.put("meta", new JSONObject().put("my_league_history_2", archive.toString()));

        SaveFileCodec.SaveDocument source = SaveFileCodec.read(new ByteArrayInputStream(
                sourceJson.toString().getBytes(StandardCharsets.UTF_8)));
        ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
        char[] password = "KeeyX-Career-RoundTrip".toCharArray();
        SaveFileCodec.write(source, encrypted, password);
        assertTrue(SaveFileCodec.isEncrypted(encrypted.toByteArray()));

        SaveFileCodec.SaveDocument reopened = SaveFileCodec.read(
                new ByteArrayInputStream(encrypted.toByteArray()), password);
        NativeCareerRepository career = new NativeCareerRepository(reopened);
        JSONObject player = career.player(0);
        assertEquals(14, player.getInt("games"));
        assertEquals(9, player.getInt("goal"));
        assertEquals(6, player.getInt("assist"));
        assertEquals(2, player.getInt("_iml_years"));

        JSONObject storedArchive = career.metaObject("my_league_history_2");
        assertTrue(storedArchive.getBoolean("archived"));
        JSONObject storedSnapshot = storedArchive.getJSONObject("played").getJSONObject("1")
                .getJSONObject("match_stats_v1");
        assertEquals(1, MatchStatsSnapshot.parse(storedSnapshot)
                .getJSONObject("player_stats").getJSONObject("10:c99").getInt("goals"));
    }

    @Test public void encryptedXsaveRejectsModifiedCiphertext() throws Exception {
        SaveFileCodec.SaveDocument source = SaveFileCodec.read(new ByteArrayInputStream(
                legacySave().toString().getBytes(StandardCharsets.UTF_8)));
        ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
        SaveFileCodec.write(source, encrypted, "KeeyX-Portable-2026".toCharArray());
        byte[] file = encrypted.toByteArray();
        file[file.length - 1] ^= 0x01;
        try {
            SaveFileCodec.read(new ByteArrayInputStream(file), "KeeyX-Portable-2026".toCharArray());
            fail("Expected modified ciphertext to be rejected");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("Kata sandi salah atau file .Xsave telah diubah"));
        }
    }

    @Test public void malformedLegacyTableRowsAreRejected() throws Exception {
        JSONObject invalid = legacySave();
        invalid.getJSONObject("tables").getJSONObject("players")
                .getJSONArray("rows").put(new JSONArray().put(8));
        try {
            SaveFileCodec.read(new ByteArrayInputStream(
                    invalid.toString().getBytes(StandardCharsets.UTF_8)));
            fail("Expected malformed row to be rejected");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("Lebar baris tidak cocok"));
        }
    }

    @Test public void invalidXsaveEnvelopeIsRejected() throws Exception {
        JSONObject invalid = new JSONObject()
                .put("format", "keeyx-career-save")
                .put("schema", 1)
                .put("career", new JSONObject());
        try {
            SaveFileCodec.read(new ByteArrayInputStream(
                    invalid.toString().getBytes(StandardCharsets.UTF_8)));
            fail("Expected invalid envelope to be rejected");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("career.sourceSave"));
        }
    }

    @Test public void gzipLegacySaveCanBeImportedAndExportedAgain() throws Exception {
        JSONObject original = legacySave();
        byte[] compressed = SaveFileCodec.toGzipBytes(SaveFileCodec.read(
                new ByteArrayInputStream(original.toString().getBytes(StandardCharsets.UTF_8))));
        SaveFileCodec.SaveDocument imported = SaveFileCodec.read(
                new ByteArrayInputStream(compressed));
        assertEquals(6, imported.getSchemaVersion());
        assertEquals(1, imported.getTotalRows());
        JSONObject exported = readWrittenJson(imported);
        assertEquals("keeyx-career-save", exported.getString("format"));
        JSONObject nested = exported.getJSONObject("career").getJSONObject("sourceSave");
        assertEquals("73ml-save", nested.getString("format"));
        assertEquals("Test Player", nested.getJSONObject("tables")
                .getJSONObject("players").getJSONArray("rows").getJSONArray(0).getString(1));
    }

    @Test public void untouchedXsavePreservesEnvelopeMetadata() throws Exception {
        JSONObject envelope = new JSONObject()
                .put("format", "keeyx-career-save")
                .put("schema", 1)
                .put("career", new JSONObject()
                        .put("manager", "Manager B")
                        .put("season", 22)
                        .put("sourceSave", legacySave()));
        SaveFileCodec.SaveDocument doc = SaveFileCodec.read(new ByteArrayInputStream(
                envelope.toString().getBytes(StandardCharsets.UTF_8)));
        JSONObject exported = readWrittenJson(doc);
        assertEquals("Manager B", exported.getJSONObject("career").getString("manager"));
        assertEquals(22, exported.getJSONObject("career").getInt("season"));
        assertEquals(6, exported.getJSONObject("career").getJSONObject("sourceSave").getInt("schema"));
    }

    @Test public void wrongLegacyFormatIsRejected() throws Exception {
        JSONObject invalid = legacySave();
        invalid.put("format", "unrelated-format");
        try {
            SaveFileCodec.read(new ByteArrayInputStream(
                    invalid.toString().getBytes(StandardCharsets.UTF_8)));
            fail("Expected unknown format to be rejected");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("Format file bukan"));
        }
    }

    @Test public void emptySaveInputIsRejected() throws Exception {
        try {
            SaveFileCodec.read(new ByteArrayInputStream(new byte[0]));
            fail("Expected empty input to be rejected");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("kosong"));
        }
    }

    @Test public void schemaZeroIsRejected() throws Exception {
        JSONObject invalid = legacySave();
        invalid.put("schema", 0);
        try {
            SaveFileCodec.read(new ByteArrayInputStream(
                    invalid.toString().getBytes(StandardCharsets.UTF_8)));
            fail("Expected invalid schema to be rejected");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("schema"));
        }
    }

}
