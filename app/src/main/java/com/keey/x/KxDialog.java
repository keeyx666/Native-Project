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
    private final Context origin;

    public KxDialog(Context c) { super(c); origin = c; }

    /** Activity pemilik masih hidup? (dialog dari kerja latar bisa datang setelah layar ditutup). */
    static boolean alive(Context c) {
        while (c instanceof android.content.ContextWrapper) {
            if (c instanceof android.app.Activity) {
                android.app.Activity act = (android.app.Activity) c;
                return !act.isFinishing() && !act.isDestroyed();
            }
            c = ((android.content.ContextWrapper) c).getBaseContext();
        }
        return true;
    }

    /** Tutup dialog dengan aman: jendela Activity bisa sudah hilang saat kerja latar selesai. */
    public static void close(android.content.DialogInterface d) {
        if (d == null) return;
        try { d.dismiss(); } catch (RuntimeException ignored) { }
    }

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
        if (!alive(origin)) return d;
        try { d.show(); } catch (RuntimeException e) { return d; } // jendela Activity sudah tidak ada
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
            android.graphics.drawable.Drawable body = bg;
            // index.html: logo klub aktif samar di pojok kanan atas setiap dialog/popup.
            try {
                android.graphics.Bitmap logo = ClubCrests.activeClub > 0
                        ? ClubCrests.get(d.getContext()).peek(ClubCrests.activeClub) : null;
                if (logo == null && ClubCrests.activeClub > 0) {
                    final long clubId = ClubCrests.activeClub;
                    final String clubName = ClubCrests.activeName;
                    ClubCrests.get(d.getContext()).fetch(clubId, clubName, loaded -> {
                        if (loaded != null && d.isShowing()) {
                            try { applyClubWatermark(d, loaded); } catch (RuntimeException ignored) { }
                        }
                    });
                }
                if (logo != null) {
                    android.graphics.drawable.BitmapDrawable bd = new android.graphics.drawable.BitmapDrawable(d.getContext().getResources(), logo);
                    bd.setAlpha(46);
                    bd.setFilterBitmap(true);
                    android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(
                            new android.graphics.drawable.Drawable[]{bg, bd});
                    int sz = Math.round(120 * den);
                    ld.setLayerSize(1, sz, sz);
                    ld.setLayerGravity(1, android.view.Gravity.TOP | android.view.Gravity.END);
                    ld.setLayerInsetTop(1, -Math.round(18 * den));
                    ld.setLayerInsetEnd(1, -Math.round(18 * den));
                    body = ld;
                }
            } catch (RuntimeException ignored) { }
            w.setBackgroundDrawable(new InsetDrawable(body, in, in, in, in));
        } catch (RuntimeException ignored) { }
    }

    private static void applyClubWatermark(AlertDialog d, android.graphics.Bitmap logo) {
        KxUi ui = KxUi.current();
        if (ui == null || d.getWindow() == null || logo == null) return;
        float den = d.getContext().getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ui.PANEL); bg.setCornerRadius(18 * den);
        bg.setStroke(Math.max(1, Math.round(den)), ui.LINE);
        android.graphics.drawable.BitmapDrawable bd = new android.graphics.drawable.BitmapDrawable(d.getContext().getResources(), logo);
        bd.setAlpha(46); bd.setFilterBitmap(true);
        android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{bg, bd});
        int sz = Math.round(120 * den); ld.setLayerSize(1, sz, sz);
        ld.setLayerGravity(1, android.view.Gravity.TOP | android.view.Gravity.END);
        ld.setLayerInsetTop(1, -Math.round(18 * den)); ld.setLayerInsetEnd(1, -Math.round(18 * den));
        int in = Math.round(16 * den);
        d.getWindow().setBackgroundDrawable(new InsetDrawable(ld, in, in, in, in));
    }

    private static void styleListRow(android.view.View view, KxUi ui) {
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            text.setTextColor(ui.TEXT);
            text.setTextSize(14);
            text.setPadding(Math.max(text.getPaddingLeft(), ui.dp(16)), text.getPaddingTop(),
                    Math.max(text.getPaddingRight(), ui.dp(16)), text.getPaddingBottom());
        } else if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) styleListRow(group.getChildAt(i), ui);
        }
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

            // Semua daftar pilihan AlertDialog (setItems/setAdapter) ikut palet aktif,
            // termasuk dropdown pilihan yang dipakai Beranda dan Master League.
            android.widget.ListView list = d.getListView();
            if (list != null) {
                list.setBackgroundColor(ui.PANEL);
                list.setDivider(new android.graphics.drawable.ColorDrawable(ui.LINE));
                list.setDividerHeight(Math.max(1, Math.round(d.getContext().getResources()
                        .getDisplayMetrics().density)));
                list.setSelector(new android.graphics.drawable.StateListDrawable() {{
                    android.graphics.drawable.GradientDrawable pressed = new android.graphics.drawable.GradientDrawable();
                    pressed.setColor(KxUi.alpha(ui.ACCENT, 0.18f));
                    pressed.setCornerRadius(8 * d.getContext().getResources().getDisplayMetrics().density);
                    addState(new int[]{android.R.attr.state_pressed}, pressed);
                    android.graphics.drawable.GradientDrawable normal = new android.graphics.drawable.GradientDrawable();
                    normal.setColor(android.graphics.Color.TRANSPARENT);
                    addState(new int[]{}, normal);
                }});
                list.setOnHierarchyChangeListener(new android.view.ViewGroup.OnHierarchyChangeListener() {
                    @Override public void onChildViewAdded(android.view.View parent, android.view.View child) {
                        styleListRow(child, ui);
                    }
                    @Override public void onChildViewRemoved(android.view.View parent, android.view.View child) { }
                });
                for (int i = 0; i < list.getChildCount(); i++) styleListRow(list.getChildAt(i), ui);
            }
        } catch (RuntimeException ignored) {
            // Gaya hanya kosmetik: dialog tetap tampil dengan gaya bawaan.
        }
    }
}
