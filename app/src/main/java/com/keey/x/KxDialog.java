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

    // Keep fixed dialog copy bilingual even when a screen uses a direct string literal.
    @Override public KxDialog setTitle(CharSequence title) {
        super.setTitle(title == null ? null : Lang.t(title.toString()));
        return this;
    }

    @Override public KxDialog setMessage(CharSequence message) {
        super.setMessage(message == null ? null : Lang.t(message.toString()));
        return this;
    }

    @Override public KxDialog setPositiveButton(CharSequence text, android.content.DialogInterface.OnClickListener listener) {
        super.setPositiveButton(text == null ? null : Lang.t(text.toString()), listener);
        return this;
    }

    @Override public KxDialog setNegativeButton(CharSequence text, android.content.DialogInterface.OnClickListener listener) {
        super.setNegativeButton(text == null ? null : Lang.t(text.toString()), listener);
        return this;
    }

    @Override public KxDialog setNeutralButton(CharSequence text, android.content.DialogInterface.OnClickListener listener) {
        super.setNeutralButton(text == null ? null : Lang.t(text.toString()), listener);
        return this;
    }

    @Override public KxDialog setItems(CharSequence[] items, android.content.DialogInterface.OnClickListener listener) {
        CharSequence[] localized = items == null ? null : new CharSequence[items.length];
        if (items != null) for (int i = 0; i < items.length; i++)
            localized[i] = items[i] == null ? null : Lang.t(items[i].toString());
        super.setItems(localized, listener);
        return this;
    }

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

    /**
     * Latar popup/dropdown seperti index.html: kartu pekat, bingkai aksen, dan (hanya VIP) logo klub aktif samar di
     * pojok kanan atas (lebar 58%, geser keluar 9% kanan / 12% atas, opasitas .26, memudar ke kiri).
     */
    private static android.graphics.drawable.Drawable cardBody(android.content.Context ctx, KxUi ui, android.graphics.Bitmap logo) {
        float den = ctx.getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ui.PANEL);
        bg.setCornerRadius(18 * den);
        bg.setStroke(Math.max(1, Math.round(den)), KxUi.mix(ui.ACCENT, ui.LINE, 0.5f));
        android.graphics.drawable.Drawable body = bg;
        if (logo != null) {
            body = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
                    bg, new KxCornerLogo(logo, 0.58f, 0.09f, 0.12f, 0.26f, 18 * den)});
        }
        int in = Math.round(16 * den);
        return new InsetDrawable(body, in, in, in, in);
    }

    private static void styleWindow(AlertDialog d) {
        KxUi ui = KxUi.current();
        Window w = d.getWindow();
        if (ui == null || w == null) return;
        try {
            android.graphics.Bitmap logo = null;
            // index.html: logo klub hanya untuk Pro (--clogo kosong di Basic)
            if (VipStatus.active(d.getContext()) && ClubCrests.activeClub > 0) {
                logo = ClubCrests.get(d.getContext()).peek(ClubCrests.activeClub);
                if (logo == null) {
                    final long clubId = ClubCrests.activeClub;
                    final String clubName = ClubCrests.activeName;
                    ClubCrests.get(d.getContext()).fetch(clubId, clubName, loaded -> {
                        if (loaded != null && d.isShowing()) {
                            try { applyClubWatermark(d, loaded); } catch (RuntimeException ignored) { }
                        }
                    });
                }
            }
            w.setBackgroundDrawable(cardBody(d.getContext(), ui, logo));
        } catch (RuntimeException ignored) { }
    }

    private static void applyClubWatermark(AlertDialog d, android.graphics.Bitmap logo) {
        KxUi ui = KxUi.current();
        if (ui == null || d.getWindow() == null || logo == null) return;
        d.getWindow().setBackgroundDrawable(cardBody(d.getContext(), ui, logo));
    }

    private static void styleListRow(android.view.View view, KxUi ui) {
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            text.setTextColor(ui.TEXT);
            text.setTextSize(14);
            // index.html .selrow: padding 13/20, tinggi minimal 52
            text.setPadding(Math.max(text.getPaddingLeft(), ui.dp(20)), Math.max(text.getPaddingTop(), ui.dp(13)),
                    Math.max(text.getPaddingRight(), ui.dp(20)), Math.max(text.getPaddingBottom(), ui.dp(13)));
            text.setMinHeight(ui.dp(52));
            text.setGravity(android.view.Gravity.CENTER_VERTICAL);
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
                    pressed.setColor(KxUi.alpha(ui.ACCENT, 0.14f)); // .selrow:active = aksen 14%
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
