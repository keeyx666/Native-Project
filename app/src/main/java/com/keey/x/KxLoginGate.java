package com.keey.x;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.ImageView;

/**
 * Gerbang login saat aplikasi dibuka.
 *
 * Aturan: gerbang hanya WAJIB bila server KeeyX sudah dikonfigurasi (KEEYX_API_BASE_URL terisi) dan
 * belum ada sesi akun tersimpan. Tanpa server, aplikasi dibuka seperti biasa supaya tidak ada orang
 * yang terkunci di luar. Masuk memakai Google atau Email/OTP; akun baru dibuat otomatis oleh server
 * saat pertama masuk, jadi "daftar" dan "login" adalah satu langkah yang sama.
 */
public final class KxLoginGate {
    private static final String TAG = "keeyx-login-gate";

    private KxLoginGate() { }

    /** True bila server aktif dan belum ada sesi akun: gerbang harus ditampilkan. */
    public static boolean required(Activity a) {
        try {
            return NativeBackendConfig.fromBuildConfig().isAuthConfigured() && !KxAccount.hasLogin(a);
        } catch (RuntimeException e) {
            return false; // jangan mengunci pengguna bila konfigurasi/penyimpanan bermasalah
        }
    }

    public static boolean showing(Activity a) {
        return a.findViewById(android.R.id.content).findViewWithTag(TAG) != null;
    }

    /** Pasang layar penuh di atas aplikasi; {@code onDone} dipanggil sekali setelah login berhasil. */
    public static void show(final Activity a, final Runnable onDone) {
        if (showing(a)) return;
        KxUi ui = KxUi.current();
        if (ui == null || ui.a != a) ui = new KxUi(a, KxUi.lastColors(a));
        final KxUi design = ui;
        final float d = design.density;

        final FrameLayout gate = new FrameLayout(a);
        gate.setTag(TAG);
        gate.setBackground(design.pageBackground());
        gate.setClickable(true);

        int widthDp = Math.round(a.getResources().getDisplayMetrics().widthPixels / d);
        boolean wide = a.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE && widthDp >= 650;

        LinearLayout layout = new LinearLayout(a);
        layout.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        int outer = design.dp(wide ? 28 : 18);
        layout.setPadding(outer, outer, outer, outer);

        LinearLayout brand = design.vbox();
        brand.setGravity(Gravity.CENTER);
        brand.setPadding(design.dp(18), design.dp(18), design.dp(18), design.dp(18));
        ImageView mark = new ImageView(a);
        mark.setImageResource(VipStatus.active(a)
                ? R.drawable.keeyx_icon_vip : R.drawable.keeyx_icon_regular);
        mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int markSize = design.dp(wide ? 92 : 76);
        brand.addView(mark, new LinearLayout.LayoutParams(markSize, markSize));
        brand.addView(design.single("KeeyX", wide ? 30 : 28, design.TEXT, true),
                new LinearLayout.LayoutParams(-2, -2));
        brand.addView(design.text("Three Worlds. One Football Universe.", 11, design.TEXT, true),
                topMargin(design, 5));
        brand.addView(design.text("Your Football Career, Your Control.", 10, design.ACCENT, true),
                topMargin(design, 3));

        LinearLayout card = design.design().card();
        card.setPadding(design.dp(22), design.dp(22), design.dp(22), design.dp(22));
        LinearLayout auth = design.vbox();
        auth.addView(design.caps("KEEYX ACCOUNT", 9, design.ACCENT));
        auth.addView(design.design().title("Masuk ke KeeyX"), topMargin(design, 6));
        TextView info = design.text("Daftar atau login memakai akun Google atau email. "
                + "Akun baru dibuat otomatis saat pertama masuk.", 12.5f, design.MUTED, false);
        info.setSingleLine(false);
        info.setMaxLines(4);
        auth.addView(info, topMargin(design, 8));

        final Runnable finish = () -> {
            if (!KxAccount.hasLogin(a)) return;
            ViewGroup p = (ViewGroup) gate.getParent();
            if (p != null) p.removeView(gate);
            if (onDone != null) onDone.run();
        };

        String gid = BuildConfig.KEEYX_GOOGLE_WEB_CLIENT_ID == null
                ? "" : BuildConfig.KEEYX_GOOGLE_WEB_CLIENT_ID.trim();
        if (!gid.isEmpty()) {
            TextView google = design.design().textButton("Login dengan Google", true);
            google.setMinHeight(design.dp(48));
            google.setOnClickListener(v -> KxAccount.googleLogin(a, finish));
            auth.addView(google, topMargin(design, 18));
        }
        TextView email = design.design().textButton("Login dengan Email / OTP", false);
        email.setMinHeight(design.dp(48));
        email.setOnClickListener(v -> KxAccount.emailLogin(a, finish));
        auth.addView(email, topMargin(design, gid.isEmpty() ? 18 : 10));

        card.addView(auth);
        if (wide) {
            LinearLayout.LayoutParams brandLp = new LinearLayout.LayoutParams(0, -2, 0.9f);
            brandLp.rightMargin = design.dp(18);
            layout.addView(brand, brandLp);
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(0, -2, 1.1f);
            cardLp.leftMargin = design.dp(18);
            layout.addView(card, cardLp);
        } else {
            layout.addView(brand, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
            cardLp.topMargin = design.dp(12);
            layout.addView(card, cardLp);
        }

        FrameLayout holder = new FrameLayout(a);
        int maxWidth = design.dp(wide ? 960 : 480);
        int availableWidth = Math.max(design.dp(1),
                a.getResources().getDisplayMetrics().widthPixels - outer * 2);
        FrameLayout.LayoutParams inner = new FrameLayout.LayoutParams(
                Math.min(availableWidth, maxWidth), -2, Gravity.CENTER);
        holder.addView(layout, inner);
        ScrollView scroll = new ScrollView(a);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(holder, new FrameLayout.LayoutParams(-1, -1));
        gate.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        a.addContentView(gate, new ViewGroup.LayoutParams(-1, -1));
    }

    private static LinearLayout.LayoutParams topMargin(KxUi ui, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = ui.dp(topDp);
        return lp;
    }
}
