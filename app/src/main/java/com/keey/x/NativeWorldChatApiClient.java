package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Authenticated API for persisted, cross-device KeeyX World Chat. */
public final class NativeWorldChatApiClient {
    static final class ChatError extends Exception {
        final int message;
        ChatError(int message) { this.message = message; }
    }

    private final String baseUrl;

    public NativeWorldChatApiClient(NativeBackendConfig config) {
        if (config == null || !config.hasApiEndpoint())
            throw new IllegalArgumentException("Backend KeeyX belum dikonfigurasi");
        this.baseUrl = config.apiBaseUrl;
    }

    static String messagesPath(String room, long afterId) {
        if (!validRoom(room) || afterId < 0L || afterId > 999999999999999L) throw new IllegalArgumentException("Room chat tidak valid");
        return "/v1/chat/messages?room=" + room + "&after_id=" + afterId;
    }

    public JSONArray messages(String token, String room, long afterId) throws Exception {
        String path = messagesPath(room, afterId);
        JSONObject response = request("GET", path, token, null);
        JSONArray messages = response.optJSONArray("messages");
        return messages != null ? messages : new JSONArray();
    }

    public JSONObject send(String token, String room, String message) throws Exception {
        if (!validRoom(room)) throw new IllegalArgumentException("Room chat tidak valid");
        return request("POST", "/v1/chat/messages", token,
                new JSONObject().put("room", room).put("body", message)).optJSONObject("message");
    }

    public void report(String token, long messageId, String reason) throws Exception {
        request("POST", "/v1/chat/reports", token,
                new JSONObject().put("message_id", messageId).put("reason", reason));
    }

    public JSONArray restrictions(String token) throws Exception {
        return request("GET", "/v1/chat/restrictions", token, null).getJSONArray("restrictions");
    }

    static String appealReason(String value) throws ChatError {
        String reason = value == null ? "" : value.replaceAll(
                "^[\\p{Z}\\t-\\r\\uFEFF]+|[\\p{Z}\\t-\\r\\uFEFF]+$", "");
        int length = reason.codePointCount(0, reason.length());
        if (length < 10 || length > 500 || java.util.regex.Pattern.compile(
                "[\\x00-\\x08\\x0b\\x0c\\x0e-\\x1f\\x7f]").matcher(reason).find())
            throw new ChatError(R.string.world_chat_appeal_hint);
        return reason;
    }

    public void appeal(String token, String restrictionId, String reason) throws Exception {
        if (restrictionId == null || !java.util.UUID.fromString(restrictionId).toString().equalsIgnoreCase(restrictionId))
            throw new ChatError(R.string.world_chat_error);
        JSONObject response = request("POST", "/v1/chat/appeals", token,
                new JSONObject().put("restriction_id", restrictionId).put("reason", appealReason(reason)));
        if (!response.getBoolean("submitted")) throw new ChatError(R.string.world_chat_error);
    }

    public void block(String token, String accountId) throws Exception {
        request("POST", "/v1/chat/blocks", token,
                new JSONObject().put("blocked_account_id", accountId));
    }

    private JSONObject request(String method, String path, String token, JSONObject payload) throws Exception {
        if (token == null || token.trim().isEmpty() || token.length() > 8192 || token.contains("\r") || token.contains("\n"))
            throw new IllegalArgumentException("Sesi akun tidak valid");
        HttpURLConnection connection = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        try {
            connection.setRequestMethod(method);
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Cache-Control", "no-store");
            connection.setRequestProperty("Authorization", "Bearer " + token);
            if (payload != null) {
                byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(bytes.length);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream out = connection.getOutputStream()) { out.write(bytes); }
            }
            int status = connection.getResponseCode();
            InputStream input = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            if (input == null) throw new IllegalStateException("Backend tidak memberikan respons");
            String response;
            try (InputStream in = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int count, total = 0;
                while ((count = in.read(buffer)) != -1) {
                    total += count;
                    if (total > 262144) throw new IllegalStateException("Respons chat terlalu besar");
                    out.write(buffer, 0, count);
                }
                response = new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
            JSONObject json = new JSONObject(response);
            if (status < 200 || status >= 300) {
                String error = json.optString("error", "");
                if ("unauthorized".equals(error))
                    throw new ChatError(R.string.world_chat_expired);
                if ("chat_rate_limited".equals(error))
                    throw new ChatError(R.string.world_chat_rate);
                if ("chat_muted".equals(error))
                    throw new ChatError(R.string.world_chat_muted);
                if ("invalid_appeal".equals(error))
                    throw new ChatError(R.string.world_chat_appeal_hint);
                if ("appeal_unavailable".equals(error))
                    throw new ChatError(R.string.world_chat_appeal_unavailable);
                if ("message_not_found".equals(error))
                    throw new ChatError(R.string.world_chat_missing);
                throw new IllegalStateException("Chat gagal (HTTP " + status + ").");
            }
            return json;
        } finally {
            connection.disconnect();
        }
    }

    private static boolean validRoom(String room) {
        return "global".equals(room) || "indonesia".equals(room);
    }
}
