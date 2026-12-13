package com.x.keeyx;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Basic / Pro. Pro dibuka dengan kode yang ditandatangani (ECDSA P-256) untuk ID perangkat ini.
 * Kunci publik ada di sini; kunci privat hanya ada pada pemilik (GitHub Secret PRO_PRIVATE_KEY).
 * Kode tidak bisa dibuat tanpa kunci privat, kode untuk HP lain tidak berlaku di HP ini, dan kode berisi tanggal habis (format "detik.tandatangan").
 */
public class ProBridge {
    private static final String PUB = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAETKbotHqi2xQoW8jLn/OCdcibypn2OpWAWCZcJ9Qd94ZX1QJjJFQ8f7qXikGeNXYmOAr7mz+F/WaTFYwuoxNhhw==";
    private static final String PREFS = "pro";

    private final Context ctx;
    private static String cCode = null;

    ProBridge(Context c) { ctx = c.getApplicationContext(); }

    /** ID perangkat: 20 karakter hex dikelompokkan 4-4-4-4-4, stabil selama tanda tangan aplikasi sama. */
    static String deviceId(Context c) {
        try {
            String a = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ANDROID_ID);
            byte[] d = MessageDigest.getInstance("SHA-256").digest(("keeyx-pro|" + a).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 10; i++) {
                if (i > 0 && i % 2 == 0) sb.append('-');
                sb.append(String.format("%02X", d[i]));
            }
            return sb.toString();
        } catch (Throwable t) { return "0000-0000-0000-0000-0000"; }
    }

    private static boolean sig(byte[] sig, String msg) {
        try {
            PublicKey k = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(PUB)));
            Signature s = Signature.getInstance("SHA256withECDSA");
            s.initVerify(k);
            s.update(msg.getBytes(StandardCharsets.UTF_8));
            return s.verify(sig);
        } catch (Throwable t) { return false; }
    }

    /** Waktu sekarang yang tidak bisa dimundurkan lewat jam HP: dipakai nilai terbesar yang pernah terlihat. */
    private static long now(Context c) {
        long t = System.currentTimeMillis();
        try {
            SharedPreferences p = c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            long seen = p.getLong("seen", 0);
            if (t < seen) return seen;
            if (t - seen > 60000) p.edit().putLong("seen", t).apply();
        } catch (Throwable e) { }
        return t;
    }

    /** Kembalikan kapan kode habis (ms). 0 = kode tidak sah, Long.MAX_VALUE = permanen (kode lama tanpa tanggal). */
    static long expiry(Context c, String code) {
        try {
            if (code == null) return 0;
            String n = code.replaceAll("\\s+", "");
            long expSec = -1;
            String sg64 = n;
            int dot = n.indexOf('.');
            if (dot > 0) { expSec = Long.parseLong(n.substring(0, dot)); sg64 = n.substring(dot + 1); }
            if (sg64.length() < 60) return 0;
            byte[] sg = Base64.getUrlDecoder().decode(sg64);
            String suffix = expSec >= 0 ? "|" + expSec : "";
            boolean okSig = sig(sg, "KEEYX-PRO|" + deviceId(c) + suffix) || sig(sg, "KEEYX-PRO|*" + suffix);
            if (!okSig) return 0;
            return expSec >= 0 ? expSec * 1000L : Long.MAX_VALUE;
        } catch (Throwable t) { return 0; }
    }

    static boolean verify(Context c, String code) {
        long e = expiry(c, code);
        return e > 0 && e > now(c);
    }

    private static long cExp = 0;

    /** Dipakai juga oleh layanan native (tombol volume, musik) supaya Pro tidak hanya dikunci di tampilan. */
    static synchronized boolean isPro(Context c) {
        try {
            String code = c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("code", "");
            if (code == null || code.isEmpty()) return false;
            if (!code.equals(cCode)) { cExp = expiry(c, code); cCode = code; }
            return cExp > 0 && cExp > now(c);
        } catch (Throwable t) { return false; }
    }

    @JavascriptInterface public String id() { return deviceId(ctx); }

    @JavascriptInterface public boolean isPro() { return isPro(ctx); }

    /** Kapan Pro habis (ms sejak 1970). -1 = permanen, 0 = tidak aktif. */
    @JavascriptInterface
    public double expiry() {
        try {
            String code = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("code", "");
            long e = expiry(ctx, code);
            if (e == Long.MAX_VALUE) return -1;
            return e > now(ctx) ? e : 0;
        } catch (Throwable t) { return 0; }
    }

    @JavascriptInterface
    public boolean redeem(String code) {
        if (!verify(ctx, code)) return false;
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit().putString("code", code.replaceAll("\\s+", "")).apply();
        return true;
    }

    @JavascriptInterface
    public void clear() {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("code").apply();
        synchronized (ProBridge.class) { cCode = null; cExp = 0; }
    }

    /** Sisa jatah pakai fitur Basic (disimpan di sisi native, bukan di tampilan). */
    @JavascriptInterface
    public int quotaLeft(String key, int max) {
        try {
            int u = ctx.getSharedPreferences("pro_quota", Context.MODE_PRIVATE).getInt("u_" + key, 0);
            return max - u;
        } catch (Throwable t) { return 0; }
    }

    @JavascriptInterface
    public int quotaUse(String key, int max) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences("pro_quota", Context.MODE_PRIVATE);
            int u = sp.getInt("u_" + key, 0) + 1;
            sp.edit().putInt("u_" + key, u).commit();
            return max - u;
        } catch (Throwable t) { return 0; }
    }
}
