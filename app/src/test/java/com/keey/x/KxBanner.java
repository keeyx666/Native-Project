package com.keey.x;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Banner di bawah header, seperti #promoBn di index.html:
 *  - rilis  : "KeeyX v1.0.0 sudah rilis!" (sekali per versi, sampai ditutup) → layar Yang baru;
 *  - promo  : Basic + promo berjalan → "KeeyX VIP sudah hadir!" Rp12.000 (coret Rp15.000) / 7 hari + sisa waktu;
 *  - end    : Basic + VIP sudah habis → "VIP kamu sudah berakhir";
 *  - rem    : VIP aktif, sisa hari ≤ angka acak 2–7 (tetap per masa aktif) → pengingat perpanjang.
 * Tombol ✕ menyembunyikan banner promo/VIP sampai besok (rilis: untuk versi ini).
 */
public final class KxBanner {
    private static final String PREF = "kx_banner";

    private KxBanner() { }

    /** Banner yang ditutup lewat "Tutup": tersembunyi sampai proses aplikasi mati (muncul lagi saat dibuka ulang). */
    private static final java.util.Set<String> SESSION_HIDDEN = new java.util.HashSet<>();

    public interface Opener { void openVip(); void openWhatsNew(); }

    private static SharedPreferences prefs(Activity a) { return a.getSharedPreferences(PREF, 0); }


    private static boolean en() { return "en".equals(Lang.current()); }

    private static String t(String id, String enText) { return en() ? enText : id; }

    /** Akhir promo (ms, akhir hari), 0 bila promo mati. */
    static long promoEnd() {
        String s = BuildConfig.KEEYX_PROMO_END == null ? "" : BuildConfig.KEEYX_PROMO_END.trim();
        if (s.isEmpty() || "0".equals(s)) return 0;
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(s);
            if (d == null) return 0;
            Calendar c = Calendar.getInstance();
            c.setTime(d);
            c.set(Calendar.HOUR_OF_DAY, 23); c.set(Calendar.MINUTE, 59); c.set(Calendar.SECOND, 59);
            return c.getTimeInMillis();
        } catch (Exception e) { return 0; }
    }

    /** Sisa waktu promo seperti left() di index: "11 hari 3 jam lagi". */
    static String left(long end, long now, boolean en) {
        long ms = Math.max(0, end - now);
        long d = ms / 86_400_000L, h = ms % 86_400_000L / 3_600_000L, m = ms % 3_600_000L / 60_000L;
        if (d > 0) return d + (en ? " d " : " hari ") + h + (en ? " h left" : " jam lagi");
        if (h > 0) return h + (en ? " h " : " jam ") + m + (en ? " min left" : " menit lagi");
        return m + (en ? " min left" : " menit lagi");
    }

    /** Semua banner yang perlu tampil sekarang (bisa kosong). */
    public static View build(final Activity a, final KxUi ui, final Opener open) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        final SharedPreferences p = prefs(a);
        String ver = BuildConfig.VERSION_NAME;
        if (!p.getBoolean("nv_rel_" + ver, false) && !SESSION_HIDDEN.contains("rel")) {
            box.addView(card(a, ui, "🚀", 0, t("KeeyX v" + ver + " sudah rilis!", "KeeyX v" + ver + " is out!"),
                    t("Karier baru tanpa save, match online, overlay musik baru, tombol volume, dan tampilan baru.",
                      "New career without a save, online match, new music overlay, volume buttons and a new look."),
                    t("Lihat yang baru ›", "See what's new ›"),
                    open::openWhatsNew,
                    () -> p.edit().putBoolean("nv_rel_" + ver, true).apply(), "rel"), lp(a, 0));
        }
        final String k = state(a);
        final String nk = nvKey(a, k);
        if (k != null && !p.getBoolean(nk, false) && !SESSION_HIDDEN.contains(k)) {
            String title, sub = null, pill;
            CharSequence subCs = null;
            String icon;
            int style;
            long now = System.currentTimeMillis();
            SimpleDateFormat df = new SimpleDateFormat("d MMM yyyy", en() ? Locale.UK : new Locale("id", "ID"));
            if ("rem".equals(k)) {
                long e = NativeProCode.activeUntil(a);
                int days = (int) Math.ceil((e - now) / 86_400_000.0);
                icon = "⏰"; style = 1;
                title = days <= 1 ? t("VIP kamu habis hari ini/besok", "Your VIP ends today/tomorrow")
                        : t("VIP kamu habis " + days + " hari lagi", "Your VIP ends in " + days + " days");
                sub = t("Berakhir " + df.format(new Date(e)) + ". Perpanjang supaya fitur tidak terkunci.",
                        "Ends " + df.format(new Date(e)) + ". Renew to keep every feature.");
                pill = t("Perpanjang ›", "Renew ›");
            } else if ("end".equals(k)) {
                long e = p.getLong("last_exp", 0);
                icon = "🔒"; style = 2;
                title = t("VIP kamu sudah berakhir", "Your VIP has ended");
                sub = t("Berakhir pada " + df.format(new Date(e)) + ". Perpanjang untuk membuka lagi semua fitur.",
                        "Ended on " + df.format(new Date(e)) + ". Renew to unlock every feature again.");
                pill = t("Perpanjang ›", "Renew ›");
            } else {
                KxPromo.Info pr = KxPromo.current(a);
                long end = pr == null ? now : pr.end;
                icon = "👑"; style = 0;
                title = t("KeeyX VIP sudah hadir!", "KeeyX VIP is here!");
                SpannableStringBuilder sb = new SpannableStringBuilder(t("Harga promo mulai ", "Promo price from "));
                int s0 = sb.length();
                sb.append(KxPromo.rupiah(pr == null ? 12000 : pr.price, en()));
                sb.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), s0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                if (pr != null && pr.normal > pr.price) {
                    sb.append("  ");
                    int s1 = sb.length();
                    sb.append(KxPromo.rupiah(pr.normal, en()));
                    sb.setSpan(new StrikethroughSpan(), s1, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                int vd = pr == null ? 7 : pr.vipDays;
                sb.append(t(" / " + vd + " hari", " / " + vd + " days"));
                subCs = sb;
                pill = "⏳ " + t("Promo berakhir ", "Promo ends ")
                        + new SimpleDateFormat("d MMM", en() ? Locale.UK : new Locale("id", "ID")).format(new Date(end))
                        + " · " + left(end, now, en());
            }
            box.addView(card(a, ui, icon, style, title, subCs != null ? subCs : sub, pill, open::openVip,
                    () -> p.edit().putBoolean(nk, true).apply(), k), lp(a, box.getChildCount() > 0 ? 10 : 0));
        }
        return box.getChildCount() == 0 ? null : box;
    }

    /** Kunci "jangan tampilkan lagi" per banner; promo/VIP baru (tanggal akhir beda) tampil lagi. */
    private static String nvKey(Activity a, String k) {
        if (k == null) return null;
        SharedPreferences p = prefs(a);
        if ("rem".equals(k)) return "nv_rem_" + NativeProCode.activeUntil(a);
        if ("end".equals(k)) return "nv_end_" + p.getLong("last_exp", 0);
        KxPromo.Info pr = KxPromo.current(a);
        return "nv_promo_" + (pr == null ? 0 : pr.end);
    }

    /** rem / end / promo / null, sama dengan state() di index.html. */
    static String state(Activity a) {
        SharedPreferences p = prefs(a);
        long now = System.currentTimeMillis();
        long until = NativeProCode.activeUntil(a);
        if (VipStatus.active(a)) {
            if (until > 0) {
                p.edit().putLong("last_exp", until).apply();
                String key = "rem_" + until;
                int lim = p.getInt(key, 0);
                if (lim < 2 || lim > 7) { lim = 2 + new java.util.Random().nextInt(6); p.edit().putInt(key, lim).apply(); }
                int d = (int) Math.ceil((until - now) / 86_400_000.0);
                if (d <= lim) return "rem";
            }
            return null;
        }
        long le = p.getLong("last_exp", 0);
        if (le > 0 && le < now) return "end";
        if (KxPromo.current(a) != null) return "promo";
        return null;
    }

    private static LinearLayout.LayoutParams lp(Activity a, int topDp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Math.round(topDp * a.getResources().getDisplayMetrics().density);
        return l;
    }

    private static void hide(final View f) {
        f.animate().alpha(0f).setDuration(160).withEndAction(() -> f.setVisibility(View.GONE)).start();
    }

    private static View card(Activity a, KxUi ui, String icon, int style, String title, CharSequence sub, String pill,
                             final Runnable go, final Runnable never, final String sessionKey) {
        final FrameLayout f = new FrameLayout(a);
        int[] cols = style == 1 ? new int[]{0xFFC2410C, 0xFFF59E0B}
                : style == 2 ? new int[]{0xFF334155, 0xFF64748B}
                : new int[]{ui.ACCENT2, ui.ACCENT, KxUi.mix(ui.ACCENT, 0xFFFFB454, 0.55f)};
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, cols);
        g.setCornerRadius(ui.dp(16));
        g.setStroke(Math.max(1, ui.dp(1)), 0x47FFFFFF);
        f.setBackground(g);
        f.setElevation(ui.dp(6));
        LinearLayout row = ui.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(12), ui.dp(12), ui.dp(40), ui.dp(12));
        TextView ic = ui.text(icon, 22, 0xFFFFFFFF, false);
        ic.setGravity(Gravity.CENTER);
        ic.setBackground(ui.rect(0x33FFFFFF, 13, 0));
        row.addView(ic, new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)));
        LinearLayout tx = ui.vbox();
        tx.setPadding(ui.dp(12), 0, 0, 0);
        tx.addView(ui.text(title, 14.5f, 0xFFFFFFFF, true));
        if (sub != null) {
            TextView s = ui.text("", 11.5f, 0xEBFFFFFF, false);
            s.setText(sub);
            tx.addView(s, ui.margins(0, 2, 0, 0));
        }
        if (pill != null) {
            TextView em = ui.single(pill, 10.5f, 0xFFFFFFFF, true);
            em.setPadding(ui.dp(9), ui.dp(2), ui.dp(9), ui.dp(3));
            em.setBackground(ui.rect(0x42000000, 99, 0));
            LinearLayout pr = ui.hbox();
            pr.addView(em);
            tx.addView(pr, ui.margins(0, 5, 0, 0));
        }
        row.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        f.addView(row, new FrameLayout.LayoutParams(-1, -2));
        TextView x = ui.text("✕", 13, 0xFFFFFFFF, true);
        x.setGravity(Gravity.CENTER);
        x.setBackground(ui.rect(0x33000000, 13, 0));
        x.setContentDescription(t("Tutup", "Close"));
        FrameLayout.LayoutParams xl = new FrameLayout.LayoutParams(ui.dp(26), ui.dp(26), Gravity.TOP | Gravity.END);
        xl.topMargin = ui.dp(6);
        xl.rightMargin = ui.dp(6);
        f.addView(x, xl);
        x.setOnClickListener(v -> new KxDialog(f.getContext())
                .setTitle(t("Sembunyikan banner ini?", "Hide this banner?"))
                .setMessage(t("Tutup: banner hilang sekarang dan muncul lagi saat aplikasi dibuka ulang.\n"
                                + "Jangan tampilkan lagi: banner ini tidak muncul lagi.",
                        "Close: hides it now and shows it again the next time you open the app.\n"
                                + "Don't show again: this banner never appears again."))
                .setPositiveButton(t("Jangan tampilkan lagi", "Don't show again"), (d, w) -> {
                    never.run();
                    hide(f);
                })
                .setNegativeButton(t("Tutup", "Close"), (d, w) -> {
                    SESSION_HIDDEN.add(sessionKey);
                    hide(f);
                })
                .show());
        f.setOnClickListener(v -> go.run());
        return f;
    }
}
