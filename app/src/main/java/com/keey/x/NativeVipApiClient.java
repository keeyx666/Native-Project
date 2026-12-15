package com.keey.x;

import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Small HTTPS-only client for GET /v1/me/entitlement. Fails closed on all errors. */
public final class NativeVipApiClient {
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 10_000;
    private static final int MAX_RESPONSE_BYTES = 16 * 1024;

    public interface ConnectionFactory { HttpURLConnection open(URL url) throws Exception; }

    private final String endpoint;
    private final ConnectionFactory connectionFactory;

    public NativeVipApiClient(String endpoint) {
        this(endpoint, url -> (HttpURLConnection) url.openConnection());
    }

    NativeVipApiClient(String endpoint, ConnectionFactory factory) {
        if (endpoint == null || !endpoint.startsWith("https://") || factory == null) {
            throw new IllegalArgumentException("Endpoint VIP wajib HTTPS");
        }
        this.endpoint = endpoint;
        this.connectionFactory = factory;
    }

    /** Returns null on network, HTTP, parsing, or validation failure. */
    public NativeVipEntitlement.EntitlementResponse fetch(String bearerToken) {
        if (bearerToken == null || bearerToken.trim().isEmpty()
                || bearerToken.indexOf('\r') >= 0 || bearerToken.indexOf('\n') >= 0) return null;
        HttpURLConnection connection = null;
        try {
            URL url = new URL(endpoint);
            connection = connectionFactory.open(url);
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Authorization", "Bearer " + bearerToken);
            connection.setRequestProperty("Cache-Control", "no-store");
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) return null;
            String body = readLimited(connection.getInputStream());
            JSONObject json = new JSONObject(body);
            String accountId = json.getString("account_id");
            boolean active = json.getBoolean("active");
            long expiry = json.getLong("expires_at");
            String signature = json.getString("signature");
            if (accountId.trim().isEmpty() || expiry <= 0L || signature.trim().isEmpty()) return null;
            return new NativeVipEntitlement.EntitlementResponse(accountId, active, expiry, signature);
        } catch (Exception failure) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String readLimited(InputStream input) throws Exception {
        try (InputStream in = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[2048];
            int total = 0;
            int count;
            while ((count = in.read(buffer)) != -1) {
                total += count;
                if (total > MAX_RESPONSE_BYTES) throw new IllegalArgumentException("Respons VIP terlalu besar");
                out.write(buffer, 0, count);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
