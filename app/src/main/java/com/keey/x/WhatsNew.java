package com.keey.x;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Layar "Yang baru" — muncul sekali tiap versi baru (setelah intro), seperti aplikasi rilis sungguhan. */
public final class WhatsNew {
    static final String PREF = "kx_seen_version";

    /** Sorotan rilis 1.0.0 (judul, keterangan). */
    static final String[][] ITEMS = {
            {"Karier baru tanpa save", "Pilih liga & klub (nama asli), pemain dibuat KeeyX, langsung main dari pekan 1."},
            {"Match online", "Laga realtime, simulasi & rank. Kekuatan pemain memakai nilai asli; taktik online terpisah."},
            {"Overlay musik baru", "Piringan sampul album yang berputar, lirik berjalan, playlist, timer, dan tombol volume melayang."},
            {"Tampilan KeeyX", "Ringkasan, Pemain, Keuangan, Pelatih, Sejarah; mode transparan; X disambar petir."},
            {"Mode karier lengkap", "Klub, skuad, transfer, kontrak, keuangan, akademi, latihan, musim & Eropa dalam satu tampilan."},
            {"Laga langsung", "Lewati, tonton, atau mainkan sendiri laga liga dengan stik sentuh atau gamepad."},
            {"Taktik & manajer", "Formasi, gaya main, stamina, dan rencana pergantian ikut menentukan hasil."},
            {"Tanding lokal", "Dua HP dalam satu Wi-Fi atau hotspot, hasil identik di kedua perangkat."},
            {"Statistik & rating", "Laporan laga: penguasaan bola, tembakan, operan, rating pemain, Pemain Terbaik."},
            {"Tema bebas", "Pilih sendiri warna aksen, latar, panel, dan teks; simpan sebagai preset."},
            {"Lancar di semua HP", "Kualitas otomatis menyesuaikan perangkat, frame rate ikut layar atau pilihanmu."}};

    private WhatsNew() { }

    /** Tampilkan bila versi ini belum pernah dilihat. Pemasangan baru (belum ada save/preferensi) cukup ditandai. */
    public static void showIfNew(Activity a) {
        SharedPreferences p = a.getSharedPreferences(GameShell.PREFS, Context.MODE_PRIVATE);
        String v = BuildConfig.VERSION_NAME;
        if (v.equals(p.getString(PREF, null))) return;
        p.edit().putString(PREF, v).apply();
        show(a);
    }

    public static void show(Activity a) {
        float d = a.getResources().getDisplayMetrics().density;
        KxUi theme = KxUi.current();
        int primary = theme == null ? 0xFFEEF3FF : theme.TEXT;
        int secondary = theme == null ? 0xFF93A4C6 : theme.MUTED;
        int accent = theme == null ? 0xFF93A4C6 : theme.ACCENT;
        int divider = theme == null ? 0xFF233752 : theme.LINE;
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding((int) (22 * d), (int) (6 * d), (int) (22 * d), (int) (6 * d));
        TextView ver = new TextView(a);
        ver.setText("KeeyX " + KxVersion.label());
        ver.setTextColor(accent);
        ver.setTextSize(12);
        col.addView(ver);
        for (String[] it : ITEMS) {
            TextView t = new TextView(a);
            t.setText("•  " + Lang.t(it[0]));
            t.setTextColor(primary);
            t.setTextSize(15);
            t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            t.setPadding(0, (int) (12 * d), 0, (int) (2 * d));
            col.addView(t);
            TextView s = new TextView(a);
            s.setText(Lang.t(it[1]));
            s.setTextColor(secondary);
            s.setTextSize(13);
            s.setPadding((int) (16 * d), 0, 0, 0);
            col.addView(s);
            if (it != ITEMS[ITEMS.length - 1]) {
                android.view.View line = new android.view.View(a);
                line.setBackgroundColor(KxUi.alpha(divider, 0.65f));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, (int) d));
                lp.topMargin = (int) (10 * d);
                col.addView(line, lp);
            }
        }
        TextView foot = new TextView(a);
        foot.setText("© 2026 KeeyX.Corp");
        foot.setTextColor(secondary);
        foot.setTextSize(12);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, (int) (16 * d), 0, 0);
        col.addView(foot);
        ScrollView sv = new ScrollView(a);
        sv.addView(col);
        new KxDialog(a)
                .setTitle(Lang.t("Yang baru di KeeyX") + " " + KxVersion.label())
                .setView(sv)
                .setPositiveButton(Lang.t("Mulai"), null)
                .show();
    }
}
