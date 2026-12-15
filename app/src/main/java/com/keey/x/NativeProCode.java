package com.keey.x;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

/**
 * VIP offline lewat "Kode VIP" (format sama dengan Kode Pro KeeyX versi lama / ProBridge, jadi kode lama tetap berlaku).
 *
 * Kode = tanda tangan ECDSA P-256 (SHA256withECDSA, DER, Base64 URL tanpa '=') atas
 * "KEEYX-PRO|&lt;ID perangkat&gt;" atau "KEEYX-PRO|*" (universal), ditambah "|&lt;habis, detik&gt;" untuk kode bermasa berlaku.
 * Bentuk kode: "&lt;tanda tangan&gt;" (permanen) atau "&lt;habis detik&gt;.&lt;tanda tangan&gt;".
 * Kode dibuat workflow "Buat Kode VIP" dengan kunci privat di secret PRO_PRIVATE_KEY; aplikasi hanya memegang kunci publik.
 *
 * Batasan jujur: pemeriksaan ini terjadi di aplikasi. APK yang dibongkar/dimodifikasi tetap bisa melewatinya,
 * dan kode yang sudah dibagikan tidak bisa dicabut, jadi paket berbayar sebaiknya memakai masa berlaku.
 */
public final class NativeProCode {
    /** Kunci publik KeeyX versi lama (ProBridge). Kode yang sudah pernah dibeli tetap sah. */
    static final String LEGACY_PUBLIC_KEY =
            "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAETKbotHqi2xQoW8jLn/OCdcibypn2OpWAWCZcJ9Qd94ZX1QJjJFQ8f7qXikGeNXYmOAr7mz+F/WaTFYwuoxNhhw==";
    /** Kunci publik kedua (Desember 2026), pasangan kunci privat baru di secret PRO_PRIVATE_KEY. */
    static final String CURRENT_PUBLIC_KEY =
            "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE1Ue5XPWVdscpr/GqEDGfNWNJbRnISzuxwmesdyuJbsadpWfTFOfns3FOD8slkktTQl/RyCASBV8s4syn1rC6Iw==";
    /** Sama dengan versi lama supaya kode yang tersimpan ikut terbaca setelah update. */
    private static final String PREFS = "pro";
    public static final long PERMANENT = Long.MAX_VALUE;

    private static String cachedCode;
    private static long cachedExpiry;
    private static List<PublicKey> cachedKeys;

    private NativeProCode() { }

    // ------------------------------------------------------------------ logika murni (diuji di JVM)

    /** ID perangkat 20 karakter hex "XXXX-XXXX-XXXX-XXXX-XXXX", sama persis dengan versi lama. */
    public static String deviceIdFromAndroidId(String androidId) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256")
                    .digest(("keeyx-pro|" + androidId).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 10; i++) {
                if (i > 0 && i % 2 == 0) sb.append('-');
                sb.append(String.format("%02X", d[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            return "0000-0000-0000-0000-0000";
        }
    }

    public static String normalize(String code) {
        return code == null ? "" : code.replaceAll("\\s+", "");
    }

    static PublicKey parseKey(String base64) {
        try {
            return KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(base64.trim())));
        } catch (Exception e) {
            return null;
        }
    }

    /** Kunci lama + kunci tambahan dari build (KEEYX_PRO_PUBLIC_KEY, boleh beberapa dipisah koma). */
    static List<PublicKey> keysFrom(String extraCommaSeparated) {
        List<PublicKey> out = new ArrayList<>();
        PublicKey legacy = parseKey(LEGACY_PUBLIC_KEY);
        if (legacy != null) out.add(legacy);
        PublicKey current = parseKey(CURRENT_PUBLIC_KEY);
        if (current != null) out.add(current);
        if (extraCommaSeparated != null) {
            for (String part : extraCommaSeparated.split(",")) {
                if (part.trim().isEmpty()) continue;
                PublicKey k = parseKey(part);
                if (k != null) out.add(k);
            }
        }
        return out;
    }

    private static boolean verify(List<PublicKey> keys, byte[] sig, String message) {
        byte[] msg = message.getBytes(StandardCharsets.UTF_8);
        for (PublicKey k : keys) {
            try {
                Signature s = Signature.getInstance("SHA256withECDSA");
                s.initVerify(k);
                s.update(msg);
                if (s.verify(sig)) return true;
            } catch (Exception ignored) {
                // coba kunci berikutnya
            }
        }
        return false;
    }

    /**
     * Masa berlaku kode untuk perangkat ini (milidetik sejak 1970).
     * 0 = tidak sah, {@link #PERMANENT} = permanen. Tidak membandingkan dengan jam; lihat {@link #isActive}.
     */
    public static long expiryMillis(String code, String deviceId, List<PublicKey> keys) {
        try {
            String n = normalize(code);
            if (n.isEmpty() || keys == null || keys.isEmpty()) return 0;
            long expSec = -1;
            String sig64 = n;
            int dot = n.indexOf('.');
            if (dot > 0) {
                expSec = Long.parseLong(n.substring(0, dot));
                sig64 = n.substring(dot + 1);
                if (expSec <= 0) return 0;
            }
            if (sig64.length() < 60) return 0;
            byte[] sig = Base64.getUrlDecoder().decode(sig64);
            String suffix = expSec >= 0 ? "|" + expSec : "";
            boolean ok = verify(keys, sig, "KEEYX-PRO|" + deviceId + suffix) || verify(keys, sig, "KEEYX-PRO|*" + suffix);
            if (!ok) return 0;
            return expSec >= 0 ? expSec * 1000L : PERMANENT;
        } catch (Exception e) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ Android

    public static String deviceId(Context c) {
        String a = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ANDROID_ID);
        return deviceIdFromAndroidId(a == null ? "" : a);
    }

    private static synchronized List<PublicKey> keys() {
        if (cachedKeys == null) cachedKeys = Collections.unmodifiableList(keysFrom(BuildConfig.KEEYX_PRO_PUBLIC_KEY_BASE64));
        return cachedKeys;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Waktu yang tidak bisa dimundurkan lewat jam HP: dipakai nilai terbesar yang pernah terlihat. */
    static long now(Context c) {
        long t = System.currentTimeMillis();
        try {
            SharedPreferences p = prefs(c);
            long seen = p.getLong("seen", 0);
            if (t < seen) return seen;
            if (t - seen > 60000) p.edit().putLong("seen", t).apply();
        } catch (Exception ignored) {
            // pakai jam biasa
        }
        return t;
    }

    public static String storedCode(Context c) {
        return prefs(c).getString("code", "");
    }

    private static synchronized long storedExpiry(Context c) {
        String code = storedCode(c);
        if (code == null || code.isEmpty()) return 0;
        if (!code.equals(cachedCode)) {
            cachedExpiry = expiryMillis(code, deviceId(c), keys());
            cachedCode = code;
        }
        return cachedExpiry;
    }

    public static boolean isActive(Context c) {
        long e = storedExpiry(c);
        return e > 0 && e > now(c);
    }

    /** -1 = permanen, 0 = tidak aktif, selain itu waktu habis (ms). */
    public static long activeUntil(Context c) {
        long e = storedExpiry(c);
        if (e == PERMANENT) return -1;
        return e > now(c) ? e : 0;
    }

    /** Menyimpan kode bila sah dan belum habis untuk perangkat ini. */
    public static boolean redeem(Context c, String code) {
        String n = normalize(code);
        long e = expiryMillis(n, deviceId(c), keys());
        if (e <= 0 || e <= now(c)) return false;
        prefs(c).edit().putString("code", n).apply();
        synchronized (NativeProCode.class) { cachedCode = null; cachedExpiry = 0; }
        return true;
    }

    public static void clear(Context c) {
        prefs(c).edit().remove("code").apply();
        synchronized (NativeProCode.class) { cachedCode = null; cachedExpiry = 0; }
    }
}
