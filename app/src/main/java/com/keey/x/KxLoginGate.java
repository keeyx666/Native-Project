package com.keey.x;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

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
        final int bg = ui != null ? ui.BG : 0xFF0B0F1A;
        final int text = ui != null ? ui.TEXT : 0xFFFFFFFF;
        final int muted = ui != null ? ui.MUTED : 0xFF9AA3C4;
        final int acc = ui != null ? ui.ACCENT : 0xFF3D8BFF;
        final int acc2 = ui != null ? ui.ACCENT2 : 0xFF1E4FD4;
        final float d = a.getResources().getDisplayMetrics().density;

        final FrameLayout gate = new FrameLayout(a);
        gate.setTag(TAG);
        gate.setBackgroundColor(bg);
        gate.setClickable(true); // tidak meneruskan sentuhan ke layar di bawahnya

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = (int) (24 * d);
        col.setPadding(pad, pad, pad, pad);

        col.addView(label(a, "KeeyX", 34, text, true), lp(-2, -2, 0, 0, 0, 6, d));
        col.addView(label(a, "Masuk dulu", 20, text, true), lp(-2, -2, 0, 0, 0, 8, d));
        TextView info = label(a, "Daftar atau login memakai akun Google atau email. "
                + "Akun baru dibuat otomatis saat pertama masuk.", 13, muted, false);
        info.setSingleLine(false);
        info.setGravity(Gravity.CENTER);
        col.addView(info, lp(-1, -2, 0, 0, 0, 28, d));

        final Runnable finish = () -> {
            if (!KxAccount.hasLogin(a)) return;
            ViewGroup p = (ViewGroup) gate.getParent();
            if (p != null) p.removeView(gate);
            if (onDone != null) onDone.run();
        };

        String gid = BuildConfig.KEEYX_GOOGLE_WEB_CLIENT_ID == null ? "" : BuildConfig.KEEYX_GOOGLE_WEB_CLIENT_ID.trim();
        if (!gid.isEmpty()) {
            TextView g = button(a, "Login dengan Google", text, acc, acc2, d);
            g.setOnClickListener(v -> KxAccount.googleLogin(a, finish));
            col.addView(g, lp(-1, (int) (50 * d), 0, 0, 0, 12, d, true));
        }
        TextView em = button(a, "Login dengan Email / OTP", text, acc, acc2, d);
        em.setOnClickListener(v -> KxAccount.emailLogin(a, finish));
        col.addView(em, lp(-1, (int) (50 * d), 0, 0, 0, 12, d, true));

        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        FrameLayout holder = new FrameLayout(a);
        FrameLayout.LayoutParams narrow = new FrameLayout.LayoutParams((int) Math.min(
                a.getResources().getDisplayMetrics().widthPixels, 460 * d), -2, Gravity.CENTER);
        holder.addView(col, narrow);
        ScrollView sv = new ScrollView(a);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(holder, new FrameLayout.LayoutParams(-1, -1));
        gate.addView(sv, new FrameLayout.LayoutParams(-1, -1));

        a.addContentView(gate, new ViewGroup.LayoutParams(-1, -1));
    }

    private static TextView label(Activity a, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(Lang.t(s));
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        if (bold) t.setTypeface(KxMasterLeague.heavy());
        return t;
    }

    private static TextView button(Activity a, String s, int text, int acc, int acc2, float d) {
        TextView b = label(a, s, 15, ThemeManager.onColor(KxUi.mix(acc, acc2, 0.5f)), true);
        b.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{acc2, acc});
        g.setCornerRadius(8 * d);
        b.setBackground(g);
        b.setClickable(true);
        return b;
    }

    private static LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int bDp, float d) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.bottomMargin = (int) (bDp * d);
        return p;
    }

    private static LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int bDp, float d, boolean fill) {
        return lp(w, h, l, t, r, bDp, d);
    }
}
