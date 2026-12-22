package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** HTTPS client for account-scoped, revisioned, password-free .Xsave cloud storage. Use off the UI thread. */
public final class NativeCloudSaveApiClient {
    public static final int MAX_SAVE_BYTES = 70 * 1024 * 1024;
    public interface TokenSource { String accessToken(); }
    public interface ConnectionFactory { HttpURLConnection open(URL url) throws Exception; }
    public static final class Download {
        public final byte[] bytes;
        public final long revision;
        public final String sha256;
        Download(byte[] bytes, long revision, String sha256) { this.bytes=bytes; this.revision=revision; this.sha256=sha256; }
    }
    private final String baseUrl;
    private final TokenSource tokens;
    private final ConnectionFactory connections;

    public NativeCloudSaveApiClient(String apiBaseUrl, TokenSource tokens) {
        this(apiBaseUrl, tokens, url -> (HttpURLConnection) url.openConnection());
    }
    NativeCloudSaveApiClient(String apiBaseUrl, TokenSource tokens, ConnectionFactory connections) {
        NativeBackendConfig config = new NativeBackendConfig(apiBaseUrl, null);
        if (!config.hasApiEndpoint() || tokens == null || connections == null)
            throw new IllegalArgumentException("Konfigurasi cloud save belum lengkap");
        this.baseUrl = config.apiBaseUrl;
        this.tokens = tokens;
        this.connections = connections;
    }

    public JSONArray list() throws Exception {
        JSONObject result = jsonRequest("GET", "/v1/cloud/saves", null, -1);
        JSONArray saves = result.optJSONArray("saves");
        return saves == null ? new JSONArray() : saves;
    }

    /** Account-scoped Cloud storage usage; no payload data is returned. */
    public JSONObject storageUsage() throws Exception {
        return jsonRequest("GET", "/v1/cloud/usage", null, -1);
    }

    /** expectedRevision=0 creates a slot; otherwise upload only succeeds if the server is still at that revision. */
    /** Requests an authenticated server signature for a password-free local career snapshot. */
    public byte[] signXsave(byte[] unsignedGzipXsave) throws Exception {
        if (unsignedGzipXsave == null || unsignedGzipXsave.length < 3
                || unsignedGzipXsave.length > MAX_SAVE_BYTES
                || (unsignedGzipXsave[0] & 255) != 0x1f || (unsignedGzipXsave[1] & 255) != 0x8b)
            throw new IllegalArgumentException("Snapshot .Xsave gzip tidak valid");
        HttpURLConnection c = open("POST", "/v1/xsave/sign");
        try {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/gzip");
            c.setFixedLengthStreamingMode(unsignedGzipXsave.length);
            try (java.io.OutputStream out = c.getOutputStream()) { out.write(unsignedGzipXsave); }
            int status = c.getResponseCode();
            if (status != 200) throw responseError(c, status);
            byte[] signed;
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192]; int count;
                while ((count = in.read(buffer)) != -1) {
                    if (out.size() + count > MAX_SAVE_BYTES) throw new IllegalStateException("Hasil tanda tangan .Xsave terlalu besar");
                    out.write(buffer, 0, count);
                }
                signed = out.toByteArray();
            }
            validateXsave(signed);
            return signed;
        } finally { c.disconnect(); }
    }

    public JSONObject upload(String slotId, long expectedRevision, byte[] gzipXsave) throws Exception {
        checkSlot(slotId);
        if (expectedRevision < 0 || gzipXsave == null || gzipXsave.length < 3 || gzipXsave.length > MAX_SAVE_BYTES
                || (gzipXsave[0] & 255) != 0x1f || (gzipXsave[1] & 255) != 0x8b)
            throw new IllegalArgumentException("File .Xsave gzip atau revisi tidak valid");
        validateXsave(gzipXsave);
        HttpURLConnection c = open("PUT", "/v1/cloud/saves/" + slotId);
        try {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/gzip");
            c.setRequestProperty("X-KeeyX-Expected-Revision", String.valueOf(expectedRevision));
            c.setFixedLengthStreamingMode(gzipXsave.length);
            try (java.io.OutputStream out = c.getOutputStream()) { out.write(gzipXsave); }
            return readJsonResponse(c);
        } finally { c.disconnect(); }
    }

    public static final class RevisionPage {
        public final JSONArray revisions;
        public final boolean hasMore;
        public final long nextBeforeRevision;
        RevisionPage(JSONArray revisions, boolean hasMore, long nextBeforeRevision) {
            this.revisions = revisions;
            this.hasMore = hasMore;
            this.nextBeforeRevision = nextBeforeRevision;
        }
    }

    /** Lists all immutable revisions through bounded cursor pages. */
    public JSONArray listRevisions(String slotId) throws Exception {
        return listRevisionPage(slotId, 0L).revisions;
    }

    public JSONArray listRevisions(String slotId, long beforeRevision) throws Exception {
        return listRevisionPage(slotId, beforeRevision).revisions;
    }

    public RevisionPage listRevisionPage(String slotId, long beforeRevision) throws Exception {
        checkSlot(slotId);
        if (beforeRevision < 0 || beforeRevision > 0 && beforeRevision > 999999999999999L)
            throw new IllegalArgumentException("Cursor riwayat Cloud tidak valid");
        String path = "/v1/cloud/saves/" + slotId + "/revisions";
        if (beforeRevision > 0) path += "?before_revision=" + beforeRevision;
        JSONObject result = jsonRequest("GET", path, null, -1);
        JSONArray revisions = result.optJSONArray("revisions");
        if (revisions == null) revisions = new JSONArray();
        long next = parseLongHeader(String.valueOf(result.optLong("next_before_revision", -1L)));
        if (next < 1) next = -1L;
        return new RevisionPage(revisions, result.optBoolean("has_more", false), next);
    }

    public Download download(String slotId) throws Exception {
        checkSlot(slotId);
        return downloadPath("/v1/cloud/saves/" + slotId);
    }

    /** Downloads one immutable historical revision; it never changes the current Cloud head. */
    public Download downloadRevision(String slotId, long revision) throws Exception {
        checkSlot(slotId);
        if (revision < 1) throw new IllegalArgumentException("Revisi Cloud tidak valid");
        return downloadPath("/v1/cloud/saves/" + slotId + "/revisions/" + revision);
    }

    private Download downloadPath(String path) throws Exception {
        HttpURLConnection c = open("GET", path);
        try {
            int status = c.getResponseCode();
            if (status != 200) throw responseError(c, status);
            byte[] bytes;
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192]; int count;
                while ((count = in.read(buffer)) != -1) {
                    if (out.size() + count > MAX_SAVE_BYTES) throw new IllegalStateException("Cloud save melebihi batas ukuran");
                    out.write(buffer, 0, count);
                }
                bytes = out.toByteArray();
            }
            if (bytes.length < 3 || (bytes[0] & 255) != 0x1f || (bytes[1] & 255) != 0x8b)
                throw new IllegalStateException("Data cloud save bukan gzip .Xsave");
            long revision = parseLongHeader(c.getHeaderField("X-KeeyX-Revision"));
            String digest = c.getHeaderField("X-KeeyX-SHA256");
            if (revision < 1 || digest == null || !digest.matches("[0-9a-f]{64}"))
                throw new IllegalStateException("Metadata cloud save tidak valid");
            String actualDigest = hex(MessageDigest.getInstance("SHA-256").digest(bytes));
            if (!MessageDigest.isEqual(actualDigest.getBytes(StandardCharsets.US_ASCII), digest.getBytes(StandardCharsets.US_ASCII)))
                throw new IllegalStateException("Integritas cloud save tidak cocok");
            validateXsave(bytes);
            return new Download(bytes, revision, digest);
        } finally { c.disconnect(); }
    }

    private JSONObject jsonRequest(String method, String path, byte[] body, long ignored) throws Exception {
        HttpURLConnection c = open(method, path);
        try {
            if (body != null) {
                c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                c.setFixedLengthStreamingMode(body.length);
                try (java.io.OutputStream out = c.getOutputStream()) { out.write(body); }
            }
            return readJsonResponse(c);
        } finally { c.disconnect(); }
    }
    private JSONObject readJsonResponse(HttpURLConnection c) throws Exception {
        int status = c.getResponseCode();
        if (status < 200 || status >= 300) throw responseError(c, status);
        try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[2048]; int count;
            while ((count = in.read(buffer)) != -1) {
                if (out.size() + count > 16384) throw new IllegalStateException("Respons cloud save terlalu besar");
                out.write(buffer, 0, count);
            }
            return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
        }
    }
    private Exception responseError(HttpURLConnection c, int status) {
        String message = "cloud_save_http_" + status;
        try (InputStream in = c.getErrorStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in != null) {
                byte[] buffer = new byte[1024]; int count;
                while ((count = in.read(buffer)) != -1 && out.size() < 8192) out.write(buffer, 0, count);
                message = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8)).optString("error", message);
            }
        } catch (Exception ignored) { }
        return new CloudSaveApiException(status, message);
    }
    private HttpURLConnection open(String method, String path) throws Exception {
        String token = tokens.accessToken();
        if (token == null || token.trim().isEmpty() || token.length() > 8192 || token.indexOf('\r') >= 0 || token.indexOf('\n') >= 0)
            throw new IllegalStateException("Sesi akun tidak tersedia");
        HttpURLConnection c = connections.open(new URL(baseUrl + path));
        c.setRequestMethod(method); c.setConnectTimeout(15000); c.setReadTimeout(180000);
        c.setInstanceFollowRedirects(false); c.setUseCaches(false);
        c.setRequestProperty("Authorization", "Bearer " + token);
        c.setRequestProperty("Accept", "application/json, application/gzip");
        c.setRequestProperty("Cache-Control", "no-store");
        return c;
    }
    /** Validasi struktur .Xsave, bukan sekadar magic-byte gzip, sebelum data keluar/masuk cloud. */
    static void validateXsave(byte[] packed) throws Exception {
        if (packed == null) throw new IllegalArgumentException("Data .Xsave kosong");
        SaveFileCodec.SaveDocument document = SaveFileCodec.readXsave(
                new java.io.ByteArrayInputStream(packed));
        String problem = SaveGuard.problem(document.getData());
        if (problem != null) throw new IllegalArgumentException("Cloud save ditolak: " + problem);
        String exportProblem = SaveGuard.exportProblem(document.getData());
        if (exportProblem != null) throw new IllegalArgumentException("Cloud save ditolak: " + exportProblem);
    }

    private static void checkSlot(String slot) {
        if (slot == null || !slot.matches("[a-zA-Z0-9_-]{1,48}")) throw new IllegalArgumentException("ID slot tidak valid");
    }
    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) out.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
        return out.toString();
    }
    private static long parseLongHeader(String value) {
        try { return Long.parseLong(value); } catch (Exception ignored) { return -1; }
    }
    public static final class CloudSaveApiException extends Exception {
        public final int httpStatus;
        public final String errorCode;
        CloudSaveApiException(int status, String code) { super(code); httpStatus=status; errorCode=code; }
    }
}
