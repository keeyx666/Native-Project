package com.keey.x;

import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** HTTPS-only email OTP transport. The server must rate-limit, expire, and single-use challenges. */
public final class NativeEmailOtpApiClient {
    public interface ConnectionFactory { HttpURLConnection open(URL url) throws Exception; }
    public interface Backend {
        Challenge requestCode(String email) throws Exception;
        NativeAccountAuthCoordinator.SessionGrant verifyCode(String challengeId, String code) throws Exception;
    }
    public static final class Challenge {
        public final String challengeId;
        public final long expiresAtEpochSeconds;
        Challenge(String id, long expiry) { challengeId = id; expiresAtEpochSeconds = expiry; }
    }
    private static final int LIMIT = 16 * 1024;

    /** HTTP rejection with a user-safe explanation; OTP codes and response bodies are never exposed. */
    public static final class OtpHttpException extends Exception {
        public final int status;
        public final String code;
        OtpHttpException(int status, String code) {
            super("OTP request rejected: HTTP " + status);
            this.status = status;
            this.code = code == null ? "" : code;
        }
        public String userMessage() {
            if (status == 429 || "rate_limited".equalsIgnoreCase(code)) {
                return "Terlalu banyak permintaan OTP untuk alamat ini. Tunggu hingga batas pengiriman berakhir, lalu minta kode baru.";
            }
            if (status == 401 && "code_invalid".equalsIgnoreCase(code)) {
                return "Angka OTP tidak cocok. Periksa email KeeyX yang paling baru, lalu tempel 6 digit kodenya kembali.";
            }
            if (status == 401 && "challenge_invalid".equalsIgnoreCase(code)) {
                return "Sesi OTP sudah kedaluwarsa, sudah dipakai, atau batas percobaan tercapai. Tekan Kirim ulang kode untuk mendapat sesi baru.";
            }
            if (status == 401) return "Server menolak sesi OTP. Minta kode terbaru dan coba kembali.";
            if (status >= 500) return "Layanan email KeeyX sedang bermasalah. Coba lagi beberapa saat.";
            if (status == 400 || status == 422) return "Permintaan OTP tidak valid. Periksa kembali alamat email dan kode.";
            return "Permintaan OTP ditolak server (HTTP " + status + "). Coba lagi nanti.";
        }
    }

    private final String requestEndpoint, verifyEndpoint;
    private final ConnectionFactory connections;

    public NativeEmailOtpApiClient(String requestEndpoint, String verifyEndpoint) {
        this(requestEndpoint, verifyEndpoint, u -> (HttpURLConnection) u.openConnection());
    }
    NativeEmailOtpApiClient(String requestEndpoint, String verifyEndpoint, ConnectionFactory factory) {
        requireHttps(requestEndpoint); requireHttps(verifyEndpoint);
        if (factory == null) throw new IllegalArgumentException("Connection factory wajib tersedia");
        this.requestEndpoint=requestEndpoint; this.verifyEndpoint=verifyEndpoint; this.connections=factory;
    }
    /** Strict request path used by UI so rate-limit and server failures are not shown as bad email. */
    public Challenge requestCodeOrThrow(String email) throws Exception {
        if (!validEmail(email)) throw new IllegalArgumentException("Masukkan alamat email yang valid.");
        JSONObject body = new JSONObject();
        body.put("email", email.trim());
        JSONObject response = post(requestEndpoint, body);
        String id = response.getString("challenge_id");
        long expiry = response.getLong("expires_at");
        if (blank(id) || id.length() > 256 || hasBreak(id) || expiry <= 0) {
            throw new java.io.IOException("Respons OTP dari server tidak valid.");
        }
        return new Challenge(id, expiry);
    }

    /** Backwards-compatible nullable API for background callers that do not display errors. */
    public Challenge requestCode(String email) {
        try { return requestCodeOrThrow(email); }
        catch (Exception ignored) { return null; }
    }
    /** Strict verification path: preserve the server's safe error code for the login UI. */
    public NativeAccountAuthCoordinator.SessionGrant verifyCodeOrThrow(String challengeId, String code) throws Exception {
        if (blank(challengeId) || challengeId.length() > 256 || hasBreak(challengeId))
            throw new IllegalArgumentException("Sesi OTP tidak valid. Minta kode baru.");
        if (code == null || !code.matches("[0-9]{6,8}"))
            throw new IllegalArgumentException("Masukkan 6 digit kode OTP dari email KeeyX.");
        JSONObject body = new JSONObject();
        body.put("challenge_id", challengeId);
        body.put("code", code);
        JSONObject response = post(verifyEndpoint, body);
        String account = response.getString("account_id");
        String access = response.getString("access_token");
        String refresh = response.optString("refresh_token", null);
        long expiry = response.getLong("expires_at");
        if (blank(account) || blank(access) || account.length() > 256 || access.length() > 8192
                || hasBreak(account) || hasBreak(access) || expiry <= 0
                || (refresh != null && (blank(refresh) || refresh.length() > 8192 || hasBreak(refresh)))) {
            throw new java.io.IOException("Respons sesi login dari server tidak valid. Coba login kembali.");
        }
        return new NativeAccountAuthCoordinator.SessionGrant(account, access, refresh, expiry);
    }

    /** Backwards-compatible nullable API for non-interactive callers. */
    public NativeAccountAuthCoordinator.SessionGrant verifyCode(String challengeId, String code) {
        try { return verifyCodeOrThrow(challengeId, code); }
        catch (Exception ignored) { return null; }
    }
    private JSONObject post(String endpoint, JSONObject payload) throws Exception {
        HttpURLConnection c=null;
        try {
            c=connections.open(new URL(endpoint)); c.setRequestMethod("POST"); c.setConnectTimeout(10000); c.setReadTimeout(10000);
            c.setInstanceFollowRedirects(false); c.setUseCaches(false); c.setDoOutput(true);
            c.setRequestProperty("Accept","application/json"); c.setRequestProperty("Content-Type","application/json; charset=utf-8"); c.setRequestProperty("Cache-Control","no-store");
            byte[] data=payload.toString().getBytes(StandardCharsets.UTF_8); c.setFixedLengthStreamingMode(data.length);
            try(java.io.OutputStream out=c.getOutputStream()){out.write(data);}
            int status = c.getResponseCode();
            InputStream responseStream = status == 200 ? c.getInputStream() : c.getErrorStream();
            byte[] responseBytes;
            try (InputStream in = responseStream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                if (in == null) responseBytes = new byte[0];
                else {
                    byte[] b = new byte[1024]; int n, total = 0;
                    while ((n = in.read(b)) != -1) {
                        total += n;
                        if (total > LIMIT) throw new java.io.IOException("Respons server terlalu besar.");
                        out.write(b, 0, n);
                    }
                    responseBytes = out.toByteArray();
                }
            }
            String text = new String(responseBytes, StandardCharsets.UTF_8);
            if (status != 200) {
                String code = "";
                try { code = new JSONObject(text).optString("error", ""); } catch (Exception ignored) { }
                throw new OtpHttpException(status, code);
            }
            return new JSONObject(text);
        } finally { if(c!=null)c.disconnect(); }
    }
    private static void requireHttps(String s){if(s==null||!s.startsWith("https://")||s.length()>2048)throw new IllegalArgumentException("Endpoint OTP wajib HTTPS");}
    private static boolean validEmail(String s){return s!=null&&s.length()<=254&&s.trim().matches("(?i)[A-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?(?:\\.[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?)+");}
    private static boolean blank(String s){return s==null||s.trim().isEmpty();}
    private static boolean hasBreak(String s){return s.indexOf('\r')>=0||s.indexOf('\n')>=0;}
}
