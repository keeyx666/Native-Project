package com.keey.x;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import android.util.Base64;

/**
 * Encrypted local storage for a session already authenticated by a trusted identity provider.
 * This class does not authenticate users, mint tokens, or decide VIP status.
 */
public final class NativeAccountSessionStore implements NativeVipSessionCoordinator.SessionSource, NativeAccountAuthCoordinator.SessionWriter, NativeAccountTokenLifecycle.TokenStore, NativeCloudSaveCoordinator.SessionFence {
    private static final String PREFS = "keeyx_secure_account_session";
    private static final String CIPHER_TEXT = "session_ciphertext";
    private static final String KEY_ALIAS = "keeyx_account_session_aes_v1";
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;

    private final SharedPreferences preferences;
    private final NativeVipEntitlement.Clock clock;
    // Process-local fencing generation: every successful session replacement or clear advances it.
    private long sessionGeneration;

    public NativeAccountSessionStore(Context context, NativeVipEntitlement.Clock clock) {
        if (context == null || clock == null) throw new IllegalArgumentException("Session store tidak lengkap");
        this.preferences = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.clock = clock;
    }

    /** Call only after the identity provider has verified the account and token. */
    public synchronized boolean storeVerifiedSession(String accountId, String accessToken,
                                                     long tokenExpiresAtEpochSeconds) {
        return storeVerifiedSession(accountId, accessToken, null, tokenExpiresAtEpochSeconds);
    }

    /** Stores a rotated refresh token in the same authenticated-encryption payload. */
    @Override public synchronized boolean storeVerifiedSession(String accountId, String accessToken, String refreshToken,
                                                     long tokenExpiresAtEpochSeconds) {
        if (blank(accountId) || blank(accessToken) || tokenExpiresAtEpochSeconds <= clock.nowEpochSeconds()
                || accountId.length() > 256 || accessToken.length() > 8192
                || (refreshToken != null && (blank(refreshToken) || refreshToken.length() > 8192 || hasLineBreak(refreshToken)))
                || hasLineBreak(accountId) || hasLineBreak(accessToken)) return false;
        try {
            JSONObject payload = new JSONObject();
            payload.put("account_id", accountId);
            payload.put("access_token", accessToken);
            if (refreshToken != null) payload.put("refresh_token", refreshToken);
            payload.put("expires_at", tokenExpiresAtEpochSeconds);
            byte[] iv;
            byte[] encrypted;
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
            iv = cipher.getIV();
            encrypted = cipher.doFinal(payload.toString().getBytes(StandardCharsets.UTF_8));
            String packed = Base64.encodeToString(iv, Base64.NO_WRAP) + "."
                    + Base64.encodeToString(encrypted, Base64.NO_WRAP);
            boolean stored = preferences.edit().putString(CIPHER_TEXT, packed).commit();
            if (stored) sessionGeneration++;
            return stored;
        } catch (Exception failure) {
            clear();
            return false;
        }
    }

    @Override public synchronized String currentAccountId() { return readSessionString("account_id"); }
    @Override public synchronized String currentAccessToken() { return readSessionString("access_token"); }
    public synchronized String currentRefreshToken() { return readSessionString("refresh_token"); }
    @Override public synchronized String accountId() { return currentAccountId(); }
    @Override public synchronized String accessToken() { return currentAccessToken(); }
    @Override public synchronized String refreshToken() { return currentRefreshToken(); }
    @Override public synchronized long accessExpiresAt() { JSONObject p=decryptPayload(); return p==null?0L:p.optLong("expires_at",0L); }
    @Override public synchronized boolean replaceTokens(String accountId, String accessToken, String refreshToken, long expiresAt) {
        return storeVerifiedSession(accountId, accessToken, refreshToken, expiresAt);
    }

    public synchronized boolean hasValidSession() {
        JSONObject payload = decryptPayload();
        return payload != null && !blank(payload.optString("account_id", ""))
                && !blank(payload.optString("access_token", ""))
                && payload.optLong("expires_at", 0L) > clock.nowEpochSeconds();
    }

    /** Removes the encrypted session; callers must also clear NativeVipSessionCoordinator. */
    public synchronized void clear() {
        boolean existed = !blank(preferences.getString(CIPHER_TEXT, null));
        boolean removed = preferences.edit().remove(CIPHER_TEXT).commit();
        if (removed && existed) sessionGeneration++;
    }

    /** Captures account and bearer token atomically for one cloud operation. */
    @Override public synchronized NativeCloudSaveCoordinator.SessionSnapshot capture() {
        JSONObject payload = decryptPayload();
        if (payload == null) return null;
        String account = payload.optString("account_id", "");
        String token = payload.optString("access_token", "");
        long expiry = payload.optLong("expires_at", 0L);
        if (blank(account) || blank(token) || expiry <= clock.nowEpochSeconds()) return null;
        try {
            return new NativeCloudSaveCoordinator.SessionSnapshot(account, sessionGeneration, token);
        } catch (IllegalArgumentException invalid) { return null; }
    }

    @Override public synchronized boolean isCurrent(NativeCloudSaveCoordinator.SessionSnapshot snapshot) {
        if (snapshot == null || snapshot.generation != sessionGeneration) return false;
        JSONObject payload = decryptPayload();
        return payload != null
                && snapshot.accountId.equals(payload.optString("account_id", ""))
                && snapshot.credential.equals(payload.optString("access_token", ""))
                && payload.optLong("expires_at", 0L) > clock.nowEpochSeconds();
    }

    /** Prevents login/logout/token replacement while a downloaded .Xsave is committed locally. */
    @Override public synchronized boolean commitIfCurrent(
            NativeCloudSaveCoordinator.SessionSnapshot snapshot,
            NativeCloudSaveCoordinator.CommitAction action) throws Exception {
        if (!isCurrent(snapshot)) return false;
        action.run();
        return true;
    }

    private String readSessionString(String field) {
        JSONObject payload = decryptPayload();
        if (payload == null) return null;
        // An expired access token must not erase the still-valid refresh token.
        // Keep account/refresh credentials so NativeAccountTokenLifecycle can rotate them.
        if ("access_token".equals(field)
                && payload.optLong("expires_at", 0L) <= clock.nowEpochSeconds()) return null;
        String value = payload.optString(field, null);
        return blank(value) ? null : value;
    }

    private JSONObject decryptPayload() {
        String packed = preferences.getString(CIPHER_TEXT, null);
        if (blank(packed)) return null;
        try {
            int separator = packed.indexOf('.');
            if (separator <= 0 || separator == packed.length() - 1) throw new IllegalArgumentException("Format sesi salah");
            byte[] iv = Base64.decode(packed.substring(0, separator), Base64.NO_WRAP);
            byte[] encrypted = Base64.decode(packed.substring(separator + 1), Base64.NO_WRAP);
            if (iv.length != 12 || encrypted.length < 17 || encrypted.length > 16384) throw new IllegalArgumentException("Ukuran sesi salah");
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, getExistingKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new JSONObject(new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8));
        } catch (Exception failure) {
            clear();
            return null;
        }
    }

    private SecretKey getOrCreateKey() throws Exception {
        KeyStore store = KeyStore.getInstance(ANDROID_KEYSTORE);
        store.load(null);
        java.security.Key existing = store.getKey(KEY_ALIAS, null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setKeySize(256).build());
        return generator.generateKey();
    }

    private SecretKey getExistingKey() throws Exception {
        KeyStore store = KeyStore.getInstance(ANDROID_KEYSTORE);
        store.load(null);
        java.security.Key key = store.getKey(KEY_ALIAS, null);
        if (!(key instanceof SecretKey)) throw new IllegalStateException("Kunci sesi tidak tersedia");
        return (SecretKey) key;
    }

    private static boolean blank(String value) { return value == null || value.trim().isEmpty(); }
    private static boolean hasLineBreak(String value) { return value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0; }
}
