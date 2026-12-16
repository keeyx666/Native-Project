package com.keey.x;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Promo VIP dari workflow "Atur Promo VIP" (promo/promo.json di repo). Dibaca di latar saat aplikasi dibuka /
 * Ringkasan tampil, paling sering tiap 30 menit, dan disimpan supaya tetap jalan tanpa internet.
 *
 * Skema 2 (sekarang): {active, start_ms, end_ms, discount} — diskon persen berlaku untuk SEMUA paket VIP.
 * Server membaca file yang sama (PROMO_JSON_URL), jadi harga yang ditagih sama dengan yang tampil di aplikasi.
 * Skema 1 lama (price/normal/vip_days) tetap dibaca dan diubah menjadi persen.
 */
public final class KxPromo {
    private static final String PREF = "kx_promo";
    private static final long EVERY_MS = 30 * 60 * 1000L;
    private static volatile boolean busy;

    /** Katalog VIP: {label, id, hari, harga normal}. Sama dengan vip_catalog di server. */
    public static final Object[][] PLANS = {
            {"7 Hari", "vip-7d", 7, 50000L}, {"14 Hari", "vip-14d", 14, 100000L},
            {"30 Hari", "vip-30d", 30, 200000L}, {"90 Hari", "vip-90d", 90, 500000L},
            {"120 Hari", "vip-120d", 120, 650000L}, {"180 Hari", "vip-180d", 180, 900000L},
            {"1 Tahun", "vip-365d", 365, 1500000L}
    };

    private KxPromo() { }

    public static final class Info {
        public long start, end;
        /** Diskon persen untuk semua paket (1–80). */
        public int discount = 20;
        public boolean running(long now) { return end > 0 && now >= start && now < end && discount > 0; }
        /** Harga promo paket termurah (untuk banner "mulai ..."). */
        public long price() { return promoPrice((Long) PLANS[0][3], discount); }
        public long normal() { return (Long) PLANS[0][3]; }
        public int vipDays() { return (Integer) PLANS[0][2]; }
    }

    /** Rumus sama dengan server: max(1, round(normal × (1 − diskon/100))). */
    public static long promoPrice(long normal, int discount) {
        int d = Math.max(0, Math.min(80, discount));
        return Math.max(1, Math.round(normal * (1 - d / 100.0)));
    }

    /** Harga paket sekarang (promo bila berjalan). */
    public static long priceNow(Context c, long normal) {
        Info i = current(c);
        return i == null ? normal : promoPrice(normal, i.discount);
    }

    /** "Rp40.000 (Rp50.000)" bila promo, atau "Rp50.000". */
    public static CharSequence label(Context c, long normal, boolean en) {
        Info i = current(c);
        if (i == null) return rupiah(normal, en);
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(rupiah(promoPrice(normal, i.discount), en));
        sb.append("  ");
        int s = sb.length();
        sb.append(rupiah(normal, en));
        sb.setSpan(new android.text.style.StrikethroughSpan(), s, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append("  −").append(String.valueOf(i.discount)).append("%");
        return sb;
    }

    /** Promo yang berlaku sekarang menurut data terakhir (null = tidak ada promo). */
    public static Info current(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREF, 0);
        Info i = new Info();
        if (p.contains("end")) {
            if (!p.getBoolean("active", false)) return null;
            i.start = p.getLong("start", 0);
            i.end = p.getLong("end", 0);
            i.discount = p.getInt("discount", 0);
        } else {
            i.start = 0;
            i.end = KxBanner.promoEnd(); // cadangan: tanggal bawaan build
        }
        return i.running(System.currentTimeMillis()) ? i : null;
    }

    /** Diskon dari promo.json (skema 2: discount; skema 1: dihitung dari price/normal). */
    static int discountOf(JSONObject j) {
        if (j.has("discount")) return Math.max(0, Math.min(80, j.optInt("discount", 0)));
        long price = j.optLong("price", 0), normal = j.optLong("normal", 0);
        if (price > 0 && normal > price) return Math.max(1, Math.min(80, (int) Math.round((1 - price / (double) normal) * 100)));
        return 0;
    }

    /** Perbarui dari internet di latar bila sudah lewat 30 menit; done dipanggil di thread UI bila data berubah. */
    public static void refresh(final Context ctx, final Runnable done) {
        final Context c = ctx.getApplicationContext();
        final SharedPreferences p = c.getSharedPreferences(PREF, 0);
        final String url = BuildConfig.KEEYX_PROMO_URL == null ? "" : BuildConfig.KEEYX_PROMO_URL.trim();
        if (!url.startsWith("https://") || busy || System.currentTimeMillis() - p.getLong("checked", 0) < EVERY_MS) return;
        busy = true;
        new Thread(() -> {
            boolean changed = false;
            HttpURLConnection h = null;
            try {
                h = (HttpURLConnection) new URL(url + (url.contains("?") ? "&" : "?") + "t=" + (System.currentTimeMillis() / EVERY_MS)).openConnection();
                h.setConnectTimeout(6000);
                h.setReadTimeout(8000);
                h.setUseCaches(false);
                if (h.getResponseCode() == 200) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    try (InputStream in = h.getInputStream()) {
                        byte[] b = new byte[4096];
                        int n;
                        while ((n = in.read(b)) > 0 && out.size() < 64 * 1024) out.write(b, 0, n);
                    }
                    JSONObject j = new JSONObject(out.toString("UTF-8"));
                    String before = p.getBoolean("active", false) + "|" + p.getLong("start", 0) + "|" + p.getLong("end", 0)
                            + "|" + p.getInt("discount", -1);
                    boolean active = j.optBoolean("active", false);
                    long start = Math.max(0, j.optLong("start_ms", 0)), end = Math.max(0, j.optLong("end_ms", 0));
                    int disc = discountOf(j);
                    p.edit().putBoolean("active", active).putLong("start", start).putLong("end", end)
                            .putInt("discount", disc).apply();
                    changed = !before.equals(active + "|" + start + "|" + end + "|" + disc);
                }
                p.edit().putLong("checked", System.currentTimeMillis()).apply();
            } catch (Exception ignored) {
                // tanpa internet / repo privat: pakai data terakhir
            } finally {
                if (h != null) h.disconnect();
                busy = false;
            }
            if (changed && done != null) new android.os.Handler(android.os.Looper.getMainLooper()).post(done);
        }, "keeyx-promo").start();
    }

    /** Rp50.000 / Rp50,000 */
    public static String rupiah(long v, boolean en) {
        String s = String.format(java.util.Locale.US, "%,d", v);
        return "Rp" + (en ? s : s.replace(',', '.'));
    }
}
