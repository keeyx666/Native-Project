package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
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
    private static final byte[] ENCRYPTED_MAGIC = new byte[]{'K','X','S','V','2'};
    private static final int SALT_BYTES = 16;
    private static final int NONCE_BYTES = 12;
    private static final int PBKDF2_ITERATIONS = 210_000;
    private static final int AES_KEY_BITS = 256;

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

        /** True only when this document was parsed from a legacy bare 73ml-save payload. */
        public boolean isLegacySource() {
            return careerEnvelope == null;
        }

        public boolean isDirty() {
            return dirty;
        }

        private volatile int changes;
        private int exportedChanges;
        private volatile Runnable dirtyListener;

        /** Listener lokal aplikasi; dipanggil setelah perubahan ditandai. */
        public void setDirtyListener(Runnable listener) {
            dirtyListener = listener;
        }

        /** Bertambah setiap markDirty(); dipakai cache tampilan (SeasonData) untuk tahu kapan harus dihitung ulang. */
        public int changeCount() {
            return changes;
        }

        /** true bila ada perubahan sejak impor atau ekspor terakhir. */
        public boolean hasUnexportedChanges() {
            return changes != exportedChanges;
        }

        /** Dipanggil setelah ekspor berhasil. Flag dirty tetap supaya ekspor berikutnya memakai data terbaru. */
        public void markExported() {
            exportedChanges = changes;
        }

        /** Call after changing the JSONObject returned by getData(). */
        public void markDirty() {
            changes++;
            dirty = true;
            Runnable listener = dirtyListener;
            if (listener != null) listener.run();
        }

        /** Snapshot JSON untuk autosave privat; pemanggil harus mengambilnya di thread pemilik data. */
        public String autosaveJsonSnapshot() throws JSONException {
            return jsonForExport();
        }

        private String jsonForExport() throws JSONException {
            // Existing .Xsave envelopes retain their metadata when untouched.
            if (!dirty && originalJson != null && careerEnvelope != null) return originalJson;
            if (careerEnvelope != null) {
                JSONObject career = careerEnvelope.optJSONObject("career");
                if (career == null) throw new JSONException("Bagian career tidak ditemukan");
                career.put("sourceSave", data);
                return careerEnvelope.toString();
            }

            // Every legacy 73ml-save import is migrated to a real KeeyX .Xsave
            // envelope on export, even when the user did not edit the save.
            JSONObject career = new JSONObject();
            career.put("sourceSave", data);
            JSONObject envelope = new JSONObject();
            envelope.put("format", "keeyx-career-save");
            envelope.put("schema", 1);
            envelope.put("career", career);
            return envelope.toString();
        }
    }

    public static boolean isEncrypted(byte[] bytes) {
        if (bytes == null || bytes.length < ENCRYPTED_MAGIC.length) return false;
        for (int i = 0; i < ENCRYPTED_MAGIC.length; i++) {
            if (bytes[i] != ENCRYPTED_MAGIC[i]) return false;
        }
        return true;
    }

    public static SaveDocument read(InputStream input) throws IOException, JSONException {
        return read(input, null);
    }

    public static SaveDocument read(InputStream input, char[] password)
            throws IOException, JSONException {
        if (input == null) throw new IllegalArgumentException("Input save kosong");
        byte[] bytes = readRawBounded(input, MAX_UNCOMPRESSED_BYTES + 1024);
        if (isEncrypted(bytes)) {
            if (password == null || password.length == 0) {
                throw new IOException("File .Xsave terenkripsi; kata sandi diperlukan");
            }
            bytes = decrypt(bytes, password);
        }
        bytes = gunzipIfNeeded(bytes, MAX_UNCOMPRESSED_BYTES);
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

    /** Ekspor .Xsave tanpa kata sandi (gzip biasa). File lama yang terenkripsi tetap bisa dibuka lewat read(input, password). */
    /**
     * Strict password-free reader for externally selected and cloud .Xsave files.
     * Internal autosave/slot/backup migration must continue using read(InputStream).
     */
    /** External imports and Cloud downloads must carry a valid server signature. */
    public static SaveDocument readXsave(InputStream input) throws IOException, JSONException {
        return readXsaveInternal(input, false);
    }

    /** Local autosave recovery may read pre-signature schema-1 snapshots; they are never portable exports. */
    public static SaveDocument readInternalXsave(InputStream input) throws IOException, JSONException {
        return readXsaveInternal(input, true);
    }

    private static SaveDocument readXsaveInternal(InputStream input, boolean allowUnsignedLocal)
            throws IOException, JSONException {
        if (input == null) throw new IllegalArgumentException("Input save kosong");
        byte[] packed = readBytesBounded(input, 70 * 1024 * 1024);
        if (isEncrypted(packed)) throw new IOException("File .Xsave password/enkripsi lama tidak didukung.");
        if (packed.length < 2 || (packed[0] & 0xff) != 0x1f || (packed[1] & 0xff) != 0x8b) {
            throw new IOException("File bukan .Xsave gzip KeeyX yang valid.");
        }
        byte[] jsonBytes = gunzipIfNeeded(packed, MAX_UNCOMPRESSED_BYTES);
        String json = new String(jsonBytes, StandardCharsets.UTF_8);
        JSONObject root = new JSONObject(json);
        if (!"keeyx-career-save".equals(root.optString("format"))) {
            throw new JSONException("Format .Xsave tidak valid; envelope KeeyX diperlukan.");
        }
        int envelopeSchema = root.optInt("schema", -1);
        if (envelopeSchema == 2) {
            if (!XsaveSignatureVerifier.verifyPacked(packed))
                throw new IOException("Tanda tangan .Xsave tidak valid atau file telah dimodifikasi.");
        } else if (!(allowUnsignedLocal && envelopeSchema == 1)) {
            throw new IOException("File .Xsave belum memiliki tanda tangan resmi KeeyX.");
        }
        JSONObject career = root.optJSONObject("career");
        JSONObject sourceSave = career == null ? null : career.optJSONObject("sourceSave");
        if (sourceSave == null) throw new JSONException("File .Xsave tidak memiliki career.sourceSave");
        validate(sourceSave);
        return new SaveDocument(sourceSave, json, root);
    }

    private static byte[] readBytesBounded(InputStream input, int maxBytes) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > maxBytes) throw new IOException("Ukuran file save melebihi batas aman");
            output.write(buffer, 0, count);
        }
        if (output.size() == 0) throw new IOException("File save kosong");
        return output.toByteArray();
    }

    public static void write(SaveDocument document, OutputStream output)
            throws IOException, JSONException {
        if (document == null) throw new IllegalArgumentException("Dokumen save kosong");
        if (output == null) throw new IllegalArgumentException("Output save kosong");
        String guard = SaveGuard.exportProblem(document.getData());
        if (guard != null) throw new IOException("Mode lihat saja, save tidak diekspor: " + guard);
        byte[] json = document.jsonForExport().getBytes(StandardCharsets.UTF_8);
        GZIPOutputStream gzip = new GZIPOutputStream(output);
        gzip.write(json);
        gzip.finish();
        output.flush();
    }

    /**
     * @deprecated Hanya dipertahankan untuk membuat fixture uji dan kompatibilitas
     * format terenkripsi lama. UI ekspor KeeyX tidak memanggil metode ini.
     */
    @Deprecated
    public static void write(SaveDocument document, OutputStream output, char[] password)
            throws IOException, JSONException {
        if (document == null) throw new IllegalArgumentException("Dokumen save kosong");
        if (output == null) throw new IllegalArgumentException("Output save kosong");
        if (password == null || password.length < 8) {
            throw new IOException("Kata sandi .Xsave minimal 8 karakter");
        }
        String guard = SaveGuard.exportProblem(document.getData());
        if (guard != null) throw new IOException("Mode lihat saja, save tidak diekspor: " + guard);
        byte[] json = document.jsonForExport().getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        GZIPOutputStream gzip = new GZIPOutputStream(compressed);
        gzip.write(json);
        gzip.finish();
        gzip.close();
        output.write(encrypt(compressed.toByteArray(), password));
        output.flush();
    }

    public static byte[] toGzipBytes(SaveDocument document) throws IOException, JSONException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        // Helper untuk membuat payload gzip tanpa kata sandi; ekspor standar memakai format yang sama.
        byte[] json = document.jsonForExport().getBytes(StandardCharsets.UTF_8);
        GZIPOutputStream gzip = new GZIPOutputStream(output);
        gzip.write(json);
        gzip.finish();
        gzip.close();
        return output.toByteArray();
    }

    /** Unsigned schema-1 request body for the authenticated server-signing endpoint. */
    public static byte[] toUnsignedGzipBytes(SaveDocument document) throws IOException, JSONException {
        if (document == null) throw new IllegalArgumentException("Dokumen save kosong");
        JSONObject envelope = new JSONObject(document.jsonForExport());
        if (!"keeyx-career-save".equals(envelope.optString("format"))
                || envelope.optJSONObject("career") == null
                || envelope.optJSONObject("career").optJSONObject("sourceSave") == null)
            throw new IOException("Envelope .Xsave tidak valid untuk ditandatangani");
        envelope.put("schema", 1);
        envelope.remove("integrity");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(output)) {
            gzip.write(envelope.toString().getBytes(StandardCharsets.UTF_8));
        }
        return output.toByteArray();
    }

    private static byte[] readRawBounded(InputStream input, int maxBytes) throws IOException {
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

    private static byte[] gunzipIfNeeded(byte[] bytes, int maxBytes) throws IOException {
        if (bytes.length < 2 || bytes[0] != (byte) 0x1f || bytes[1] != (byte) 0x8b) {
            return bytes;
        }
        return readRawBounded(new GZIPInputStream(new java.io.ByteArrayInputStream(bytes)), maxBytes);
    }

    private static byte[] encrypt(byte[] plain, char[] password) throws IOException {
        try {
            byte[] salt = new byte[SALT_BYTES];
            byte[] nonce = new byte[NONCE_BYTES];
            SecureRandom random = new SecureRandom();
            random.nextBytes(salt);
            random.nextBytes(nonce);
            SecretKeySpec key = deriveKey(password, salt);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(ENCRYPTED_MAGIC);
            byte[] encrypted = cipher.doFinal(plain);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(ENCRYPTED_MAGIC);
            out.write(salt);
            out.write(nonce);
            out.write(encrypted);
            return out.toByteArray();
        } catch (GeneralSecurityException error) {
            throw new IOException("Gagal mengenkripsi file .Xsave", error);
        }
    }

    private static byte[] decrypt(byte[] packed, char[] password) throws IOException {
        int header = ENCRYPTED_MAGIC.length + SALT_BYTES + NONCE_BYTES;
        if (packed.length <= header + 16) throw new IOException("File .Xsave terenkripsi tidak lengkap");
        try {
            int offset = ENCRYPTED_MAGIC.length;
            byte[] salt = java.util.Arrays.copyOfRange(packed, offset, offset + SALT_BYTES);
            offset += SALT_BYTES;
            byte[] nonce = java.util.Arrays.copyOfRange(packed, offset, offset + NONCE_BYTES);
            offset += NONCE_BYTES;
            byte[] ciphertext = java.util.Arrays.copyOfRange(packed, offset, packed.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(ENCRYPTED_MAGIC);
            return cipher.doFinal(ciphertext);
        } catch (javax.crypto.AEADBadTagException badPasswordOrTamper) {
            throw new IOException("Kata sandi salah atau file .Xsave telah diubah", badPasswordOrTamper);
        } catch (GeneralSecurityException error) {
            throw new IOException("File .Xsave tidak dapat dibuka", error);
        }
    }

    private static SecretKeySpec deriveKey(char[] password, byte[] salt)
            throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password, salt, PBKDF2_ITERATIONS, AES_KEY_BITS);
        try {
            byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
            return new SecretKeySpec(key, "AES");
        } finally {
            spec.clearPassword();
        }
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
