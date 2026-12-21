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


    @Test public void strictXsaveReaderAcceptsPasswordFreeKeeyXEnvelope() throws Exception {
        SaveFileCodec.SaveDocument source = SaveFileCodec.read(new ByteArrayInputStream(
                legacySave().toString().getBytes(StandardCharsets.UTF_8)));
        byte[] packed = SaveFileCodec.toGzipBytes(source);
        SaveFileCodec.SaveDocument reopened = SaveFileCodec.readXsave(new ByteArrayInputStream(packed));
        assertEquals(1, reopened.getTotalRows());
        assertEquals("Test Player", reopened.getTables().getJSONObject("players")
                .getJSONArray("rows").getJSONArray(0).getString(1));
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
        SaveFileCodec.SaveDocument source = SaveFileCodec.read(new ByteArrayInputStream(
                legacySave().toString().getBytes(StandardCharsets.UTF_8)));
        ByteArrayOutputStream oldEncrypted = new ByteArrayOutputStream();
        SaveFileCodec.write(source, oldEncrypted, "KeeyX-Portable-2026".toCharArray());
        try {
            SaveFileCodec.readXsave(new ByteArrayInputStream(oldEncrypted.toByteArray()));
            fail("Password-protected legacy format must not be accepted");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("password/enkripsi lama"));
        }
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
