package com.keey.x;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * Toast bergaya index.html (#toast): kartu pekat sudut 12, garis aksen (merah untuk galat), padding 10/16,
 * lebar maksimal 90%, di tengah bawah (86dp dari dasar), plus logo klub samar di pojok kanan atas (hanya VIP).
 * Pemakaian sama dengan Toast.makeText. Bila tema belum siap, jatuh ke Toast bawaan.
 */
final class KxToast {
    private KxToast() { }

    static Toast make(Context c, CharSequence msg, int duration) {
        CharSequence localized = msg instanceof String ? Lang.t(msg.toString()) : msg;
        Toast t = Toast.makeText(c, localized, duration);
        KxUi ui = KxUi.current();
        if (ui == null) return t;
        try {
            float den = c.getResources().getDisplayMetrics().density;
            boolean err = isError(msg);
            TextView v = new TextView(c);
            v.setText(localized);
            v.setTextColor(ui.TEXT);
            v.setTextSize(14);
            v.setIncludeFontPadding(false);
            v.setGravity(Gravity.CENTER_VERTICAL);
            v.setLineSpacing(Math.round(2 * den), 1f);
            v.setPadding(Math.round(16 * den), Math.round(10 * den), Math.round(16 * den), Math.round(10 * den));
            android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
            // Lanskap memakai sisi pendek sebagai batas agar toast tetap ringkas dan tidak melebar hampir selebar layar.
            v.setMaxWidth(Math.round(Math.min(dm.widthPixels, dm.heightPixels) * 0.9f));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(ui.PANEL);
            bg.setCornerRadius(12 * den);
            bg.setStroke(Math.max(1, Math.round(den)), err ? KxUi.RED : ui.ACCENT2);
            Drawable body = bg;
            final long clubId = ClubCrests.activeClub;
            if (VipStatus.active(c) && clubId > 0) {
                Bitmap logo = ClubCrests.get(c).peek(clubId);
                if (logo != null) {
                    body = new LayerDrawable(new Drawable[]{bg, new KxCornerLogo(logo, 0.58f, 0.09f, 0.12f, 0.26f, 12 * den)});
                } else {
                    final GradientDrawable base = bg;
                    ClubCrests.get(c).fetch(clubId, ClubCrests.activeName, loaded -> {
                        if (loaded != null) {
                            try {
                                v.setBackground(new LayerDrawable(new Drawable[]{base,
                                        new KxCornerLogo(loaded, 0.58f, 0.09f, 0.12f, 0.26f, 12 * den)}));
                                v.invalidate();
                            } catch (RuntimeException ignored) { }
                        }
                    });
                }
            }
            v.setBackground(body);
            t.setView(v);
            t.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, Math.round(86 * den));
        } catch (RuntimeException ignored) {
            // kosmetik saja: tetap tampil dengan toast bawaan
        }
        return t;
    }

    /** index.html: toast(msg, err) memberi garis merah; di sini dikenali dari kata kunci pesan. */
    static boolean isError(CharSequence m) {
        if (m == null) return false;
        String s = m.toString().toLowerCase(Locale.ROOT);
        return s.contains("gagal") || s.contains("tidak dapat") || s.contains("tidak bisa") || s.contains("tidak valid")
                || s.contains("tidak tersedia") || s.contains("error") || s.contains("failed") || s.contains("unable");
    }
}
