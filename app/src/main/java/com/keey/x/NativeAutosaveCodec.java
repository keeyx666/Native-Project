package com.keey.x;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Cadangan sesi internal yang dienkripsi dengan kunci khusus perangkat melalui
 * Android Keystore. Ini bukan file ekspor .Xsave dan tidak meminta password pengguna.
 * File .Xsave portabel memakai ekspor gzip tanpa password melalui SaveFileCodec.
 */
public final class NativeAutosaveCodec {
    private static final byte[] MAGIC = new byte[]{'K','X','A','U','T','O','1'};
    private static final String KEY_ALIAS = "com.keey.x.autosave.v1";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int MAX_PACKED = 70 * 1024 * 1024;
    private static final int MAX_PLAIN = 64 * 1024 * 1024;

    private NativeAutosaveCodec() {}

    public static boolean isInternalAutosave(byte[] bytes) {
        if (bytes == null || bytes.length < MAGIC.length) return false;
        for (int i = 0; i < MAGIC.length; i++) if (bytes[i] != MAGIC[i]) return false;
        return true;
    }

    public static void write(Context context, File target, String json) throws IOException {
        if (context == null || target == null || json == null) throw new IllegalArgumentException("Autosave tidak lengkap");
        byte[] plain = json.getBytes(StandardCharsets.UTF_8);
        if (plain.length == 0 || plain.length > MAX_PLAIN) throw new IOException("Ukuran autosave tidak valid");
        try {
            ByteArrayOutputStream compressed = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(compressed)) { gzip.write(plain); }
            byte[] nonce = new byte[NONCE_BYTES];
            new SecureRandom().nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, getKey(), new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(MAGIC);
            byte[] ciphertext = cipher.doFinal(compressed.toByteArray());
            try (FileOutputStream out = new FileOutputStream(target)) {
                out.write(MAGIC);
                out.write(nonce);
                out.write(ciphertext);
                out.flush();
                out.getFD().sync();
            }
        } catch (GeneralSecurityException error) {
            throw new IOException("Keystore tidak dapat mengenkripsi autosave", error);
        }
    }

    public static byte[] read(Context context, File source) throws IOException {
        if (context == null || source == null) throw new IllegalArgumentException("Autosave tidak lengkap");
        byte[] packed;
        try (FileInputStream in = new FileInputStream(source);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) {
                if (out.size() + n > MAX_PACKED) throw new IOException("Autosave terlalu besar");
                out.write(buffer, 0, n);
            }
            packed = out.toByteArray();
        }
        if (!isInternalAutosave(packed)) throw new IOException("Format autosave internal tidak dikenali");
        int header = MAGIC.length + NONCE_BYTES;
        if (packed.length <= header + 16) throw new IOException("Autosave tidak lengkap");
        try {
            byte[] nonce = Arrays.copyOfRange(packed, MAGIC.length, header);
            byte[] ciphertext = Arrays.copyOfRange(packed, header, packed.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, getExistingKey(), new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(MAGIC);
            byte[] compressed = cipher.doFinal(ciphertext);
            try (GZIPInputStream gzip = new GZIPInputStream(new java.io.ByteArrayInputStream(compressed));
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int n;
                while ((n = gzip.read(buffer)) != -1) {
                    if (out.size() + n > MAX_PLAIN) throw new IOException("Isi autosave terlalu besar");
                    out.write(buffer, 0, n);
                }
                return out.toByteArray();
            }
        } catch (javax.crypto.AEADBadTagException tampered) {
            throw new IOException("Autosave tidak cocok dengan kunci perangkat atau telah diubah", tampered);
        } catch (GeneralSecurityException error) {
            throw new IOException("Autosave tidak dapat dibuka dengan kunci perangkat", error);
        }
    }

    /** Read must never create a replacement key: doing so would permanently mask a lost Keystore key. */
    private static SecretKey getExistingKey() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        java.security.Key existing = store.getKey(KEY_ALIAS, null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        if (existing == null) throw new IOException("Kunci autosave perangkat tidak tersedia; file dipertahankan untuk pemulihan.");
        throw new IOException("Jenis kunci autosave tidak valid");
    }

    private static SecretKey getKey() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        java.security.Key existing = store.getKey(KEY_ALIAS, null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        if (existing != null) throw new IOException("Jenis kunci autosave tidak valid");
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }
}
