package com.keey.x;

import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** HTTPS-only exchange client for POST /v1/auth/session. Provider tokens are never logged or persisted. */
public final class NativeAccountAuthApiClient implements NativeAccountAuthCoordinator.BackendSessionExchange {
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 10_000;
    private static final int MAX_RESPONSE_BYTES = 16 * 1024;
    public interface ConnectionFactory { HttpURLConnection open(URL url) throws Exception; }
    private final String endpoint;
    private final ConnectionFactory connections;

    public NativeAccountAuthApiClient(String endpoint) {
        this(endpoint, url -> (HttpURLConnection) url.openConnection());
    }
    NativeAccountAuthApiClient(String endpoint, ConnectionFactory connections) {
        if (endpoint == null || !endpoint.startsWith("https://") || connections == null)
            throw new IllegalArgumentException("Endpoint autentikasi wajib HTTPS");
        this.endpoint = endpoint;
        this.connections = connections;
    }

    @Override public NativeAccountAuthCoordinator.SessionGrant exchange(String providerId, String identityIdToken) {
        if (!("google".equals(providerId) || "email_otp".equals(providerId))
                || identityIdToken == null || identityIdToken.trim().isEmpty()
                || identityIdToken.length() > 16_384) return null;
        HttpURLConnection connection = null;
        try {
            connection = connections.open(new URL(endpoint));
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setDoOutput(true);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Cache-Control", "no-store");
            JSONObject request = new JSONObject();
            request.put("provider", providerId);
            request.put("identity_token", identityIdToken);
            byte[] body = request.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(body.length);
            try (java.io.OutputStream out = connection.getOutputStream()) { out.write(body); }
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            JSONObject response = new JSONObject(readLimited(connection.getInputStream()));
            String accountId = response.getString("account_id");
            String accessToken = response.getString("access_token");
            long expiresAt = response.getLong("expires_at");
            String refreshToken = response.optString("refresh_token", null);
            if (blank(accountId) || blank(accessToken) || expiresAt <= 0L
                    || accountId.length() > 256 || accessToken.length() > 8192
                    || hasLineBreak(accountId) || hasLineBreak(accessToken)
                    || (refreshToken != null && (blank(refreshToken) || refreshToken.length() > 8192 || hasLineBreak(refreshToken)))) return null;
            return new NativeAccountAuthCoordinator.SessionGrant(accountId, accessToken, refreshToken, expiresAt);
        } catch (Exception failure) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String readLimited(InputStream input) throws Exception {
        try (InputStream in = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[2048]; int total = 0; int count;
            while ((count = in.read(buffer)) != -1) {
                total += count;
                if (total > MAX_RESPONSE_BYTES) throw new IllegalArgumentException("Respons autentikasi terlalu besar");
                out.write(buffer, 0, count);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
    private static boolean blank(String value) { return value == null || value.trim().isEmpty(); }
    private static boolean hasLineBreak(String value) { return value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0; }
}
