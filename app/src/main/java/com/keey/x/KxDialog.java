package com.keey.x;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.view.Window;
import android.widget.Button;
import android.widget.TextView;

/**
 * Pengganti AlertDialog.Builder bergaya KeeyX (index.html): kartu gelap membulat bergaris tipis,
 * tombol warna aksen tanpa huruf kapital semua. Warna ikut tema aktif (KxUi.current()).
 */
public final class KxDialog extends AlertDialog.Builder {
    public KxDialog(Context c) { super(c); }

    // Latar jendela dipasang saat create() (sebelum tampil), jadi pemanggil yang mengganti latar
    // setelah show() tetap menang. Tombol baru ada setelah tampil: digaya langsung setelah show(),
    // dan lewat OnShowListener untuk pemanggil yang memanggil create() lalu show() sendiri.
    @Override public AlertDialog create() {
        final AlertDialog d = super.create();
        styleWindow(d);
        d.setOnShowListener(x -> styleContent(d));
        return d;
    }

    @Override public AlertDialog show() {
        AlertDialog d = create();
        d.show();
        styleContent(d);
        return d;
    }

    private static void styleWindow(AlertDialog d) {
        KxUi ui = KxUi.current();
        Window w = d.getWindow();
        if (ui == null || w == null) return;
        try {
            float den = d.getContext().getResources().getDisplayMetrics().density;
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(ui.PANEL);
            bg.setCornerRadius(18 * den);
            bg.setStroke(Math.max(1, Math.round(den)), ui.LINE);
            int in = Math.round(16 * den);
            w.setBackgroundDrawable(new InsetDrawable(bg, in, in, in, in));
        } catch (RuntimeException ignored) { }
    }

    static void styleContent(AlertDialog d) {
        KxUi ui = KxUi.current();
        if (ui == null) return;
        try {
            int[] ids = {AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL};
            for (int id : ids) {
                Button b = d.getButton(id);
                if (b == null) continue;
                boolean main = id == AlertDialog.BUTTON_POSITIVE;
                int col = main ? ui.ACCENT : ui.MUTED;
                b.setAllCaps(false);
                b.setTextSize(15);
                b.setTypeface(Typeface.DEFAULT, main ? Typeface.BOLD : Typeface.NORMAL);
                b.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
                        new int[]{KxUi.alpha(col, 0.4f), col}));
            }
            TextView m = d.findViewById(android.R.id.message);
            if (m != null) m.setTextColor(KxUi.alpha(ui.TEXT, 0.85f));
        } catch (RuntimeException ignored) {
            // Gaya hanya kosmetik: dialog tetap tampil dengan gaya bawaan.
        }
    }
}
