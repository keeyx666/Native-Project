package com.x.keeyx2;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Native codec for KeeyX .Xsave career files and legacy 73ml-save payloads.
 *
 * The untouched JSON source is retained so an import/export cycle that does not
 * edit the save does not rewrite numeric values or metadata unnecessarily.
 * Call markDirty() after changing the JSONObject.
 */
public final class SaveFileCodec {
    private static final int MAX_UNCOMPRESSED_BYTES = 64 * 1024 * 1024;
    private static final String EXPECTED_FORMAT = "73ml-save";

    private SaveFileCodec() {}

    public static final class SaveDocument {
        private final JSONObject data;
        private final String originalJson;
        private final JSONObject careerEnvelope;
        private boolean dirty;

        private SaveDocument(JSONObject data, String originalJson, JSONObject careerEnvelope) {
            this.data = data;
            this.originalJson = originalJson;
            this.careerEnvelope = careerEnvelope;
            this.dirty = false;
        }

        public JSONObject getData() {
            return data;
        }

        public JSONObject getSummary() {
            return data.optJSONObject("summary");
        }

        public JSONObject getTables() {
            return data.optJSONObject("tables");
        }

        public int getSchemaVersion() {
            return data.optInt("schema", -1);
        }

        public int getTotalRows() {
            JSONObject tables = getTables();
            if (tables == null) return 0;
            int total = 0;
            Iterator<String> keys = tables.keys();
            while (keys.hasNext()) {
                JSONObject table = tables.optJSONObject(keys.next());
                JSONArray rows = table == null ? null : table.optJSONArray("rows");
                if (rows != null) total += rows.length();
            }
            return total;
        }

        /** Call after changing the JSONObject returned by getData(). */
        public void markDirty() {
            dirty = true;
        }

        private String jsonForExport() throws JSONException {
            if (!dirty && originalJson != null) return originalJson;
            if (careerEnvelope != null) {
                JSONObject career = careerEnvelope.optJSONObject("career");
                if (career == null) throw new JSONException("Bagian career tidak ditemukan");
                career.put("sourceSave", data);
                return careerEnvelope.toString();
            }

            // A modified legacy 73ml-save is upgraded to the current .Xsave
            // envelope. Untouched legacy imports still round-trip byte-for-byte
            // through originalJson above; only an explicitly dirty save migrates.
            JSONObject career = new JSONObject();
            career.put("sourceSave", data);
            JSONObject envelope = new JSONObject();
            envelope.put("format", "keeyx-career-save");
            envelope.put("schema", 1);
            envelope.put("career", career);
            return envelope.toString();
        }
    }

    public static SaveDocument read(InputStream input) throws IOException, JSONException {
        if (input == null) throw new IllegalArgumentException("Input save kosong");
        byte[] bytes = readBounded(input, MAX_UNCOMPRESSED_BYTES);
        String json = new String(bytes, StandardCharsets.UTF_8);
        JSONObject root = new JSONObject(json);
        if ("keeyx-career-save".equals(root.optString("format"))) {
            JSONObject career = root.optJSONObject("career");
            JSONObject sourceSave = career == null ? null : career.optJSONObject("sourceSave");
            if (sourceSave == null) {
                throw new JSONException("File .Xsave tidak memiliki career.sourceSave");
            }
            validate(sourceSave);
            return new SaveDocument(sourceSave, json, root);
        }
        // Backward compatibility: legacy 73ml-save payloads can still be imported.
        validate(root);
        return new SaveDocument(root, json, null);
    }

    public static void write(SaveDocument document, OutputStream output)
            throws IOException, JSONException {
        if (document == null) throw new IllegalArgumentException("Dokumen save kosong");
        if (output == null) throw new IllegalArgumentException("Output save kosong");
        byte[] json = document.jsonForExport().getBytes(StandardCharsets.UTF_8);
        GZIPOutputStream gzip = new GZIPOutputStream(output);
        gzip.write(json);
        gzip.finish();
        gzip.flush();
    }

    public static byte[] toGzipBytes(SaveDocument document) throws IOException, JSONException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        write(document, output);
        return output.toByteArray();
    }

    private static byte[] readBounded(InputStream input, int maxBytes) throws IOException {
        int first = input.read();
        if (first < 0) throw new IOException("File save kosong");
        int second = input.read();
        InputStream source;
        if (second >= 0 && first == 0x1f && second == 0x8b) {
            source = new GZIPInputStream(new PrefixInputStream(first, second, input));
        } else {
            source = new PrefixInputStream(first, second, input);
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = source.read(buffer)) != -1) {
            if (output.size() + count > maxBytes) {
                throw new IOException("Ukuran save setelah dibuka melebihi batas aman");
            }
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private static void validate(JSONObject root) throws JSONException {
        if (!EXPECTED_FORMAT.equals(root.optString("format"))) {
            throw new JSONException("Format file bukan 73ml-save");
        }
        if (root.optInt("schema", -1) < 1) {
            throw new JSONException("Versi schema save tidak valid");
        }
        JSONObject tables = root.optJSONObject("tables");
        if (tables == null) throw new JSONException("Bagian tables tidak ditemukan");

        Iterator<String> keys = tables.keys();
        while (keys.hasNext()) {
            String name = keys.next();
            JSONObject table = tables.optJSONObject(name);
            if (table == null) throw new JSONException("Tabel tidak valid: " + name);
            JSONArray columns = table.optJSONArray("cols");
            JSONArray rows = table.optJSONArray("rows");
            if (columns == null || rows == null) {
                throw new JSONException("Struktur kolom/baris tidak valid: " + name);
            }
            for (int i = 0; i < rows.length(); i++) {
                JSONArray row = rows.optJSONArray(i);
                if (row == null || row.length() != columns.length()) {
                    throw new JSONException("Lebar baris tidak cocok pada tabel " + name
                            + ", baris " + i);
                }
            }
        }
    }

    /** Replays the two bytes already consumed while detecting gzip. */
    private static final class PrefixInputStream extends InputStream {
        private final int first;
        private final int second;
        private final InputStream tail;
        private int position = 0;

        PrefixInputStream(int first, int second, InputStream tail) {
            this.first = first;
            this.second = second;
            this.tail = tail;
        }

        @Override public int read() throws IOException {
            if (position == 0) { position++; return first; }
            if (position == 1) {
                position++;
                return second;
            }
            return tail.read();
        }

        @Override public int read(byte[] buffer, int offset, int length) throws IOException {
            if (length == 0) return 0;
            int written = 0;
            while (written < length && position < 2) {
                int value = read();
                if (value < 0) break;
                buffer[offset + written++] = (byte) value;
            }
            if (written == length) return written;
            int count = tail.read(buffer, offset + written, length - written);
            if (count < 0) return written == 0 ? -1 : written;
            return written + count;
        }

        @Override public void close() throws IOException { tail.close(); }
    }
}
