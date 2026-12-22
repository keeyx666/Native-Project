package com.keey.x;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Native entry screen for the three independent KeeyX game worlds. */
public final class NativeModeSelector {
    public interface Listener { void onSelect(String mode); }

    private NativeModeSelector() { }

    public static View build(Activity activity, int[] palette, boolean landscape, Listener listener) {
        final int bg = palette != null && palette.length > 0 ? palette[0] : 0xFF080D16;
        final int panel = palette != null && palette.length > 1 ? palette[1] : 0xFF121B29;
        final int text = palette != null && palette.length > 2 ? palette[2] : 0xFFF3F5F8;
        final int muted = palette != null && palette.length > 3 ? palette[3] : 0xFF9AA7B8;
        final int accent = palette != null && palette.length > 4 ? palette[4] : 0xFF6F91B8;
        final int line = palette != null && palette.length > 6 ? palette[6] : 0xFF293548;

        LinearLayout page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(activity, landscape ? 28 : 20), dp(activity, 24),
                dp(activity, landscape ? 28 : 20), dp(activity, 28));
        page.setBackgroundColor(bg);

        TextView brand = label(activity, "KEEY X", 13, accent, true);
        brand.setLetterSpacing(0.18f);
        page.addView(brand);

        TextView title = label(activity, "Three Worlds. One Football Universe.", landscape ? 28 : 25, text, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(activity, 14);
        page.addView(title, titleLp);

        TextView subtitle = label(activity, "Pilih dunia sepak bola yang ingin kamu jalani.", 14, muted, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
        subLp.topMargin = dp(activity, 7);
        page.addView(subtitle, subLp);

        LinearLayout worlds = new LinearLayout(activity);
        worlds.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        worlds.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams worldsLp = new LinearLayout.LayoutParams(-1, -2);
        worldsLp.topMargin = dp(activity, 24);
        page.addView(worlds, worldsLp);

        addWorld(activity, worlds, landscape, panel, line, text, muted, accent,
                "01  /  MASTER LEAGUE", "KARIER OFFLINE",
                "Bangun klub, atur skuad, jalani musim, dan simpan perjalanan karier dalam format .Xsave.",
                "KARIER LOKAL  ·  .XSAVE", "BUKA MASTER LEAGUE", "legacy", listener);
        addWorld(activity, worlds, landscape, panel, line, text, muted, accent,
                "02  /  ONLINE LEAGUE", "KOMPETISI RESMI",
                "Bersaing di divisi resmi dengan jadwal, klasemen, dan progres yang dikelola server.",
                "KOMPETISI ONLINE  ·  DATA SERVER", "BUKA ONLINE LEAGUE", "league", listener);
        addWorld(activity, worlds, landscape, panel, line, text, muted, accent,
                "03  /  ALL RANK", "GLOBAL RANK",
                "Kejar peringkat dunia melalui poin kompetitif, rekam jejak musim, dan penghargaan prestise.",
                "POIN KOMPETITIF  ·  TANPA TARUHAN GM", "BUKA ALL RANK", "majesty", listener);

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));
        return scroll;
    }

    private static void addWorld(Activity a, LinearLayout parent, boolean horizontal,
                                 int panel, int line, int text, int muted, int accent,
                                 String eyebrow, String heading, String description,
                                 String meta, String action, String mode, Listener listener) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(a, 18), dp(a, 18), dp(a, 18), dp(a, 18));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(panel);
        shape.setCornerRadius(dp(a, 16));
        shape.setStroke(dp(a, 1), line);
        card.setBackground(shape);

        TextView top = label(a, eyebrow, 11, accent, true);
        top.setLetterSpacing(0.09f);
        card.addView(top);
        TextView name = label(a, heading, 19, text, true);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(-1, -2);
        nameLp.topMargin = dp(a, 12);
        card.addView(name, nameLp);
        TextView desc = label(a, description, 13, muted, false);
        desc.setLineSpacing(dp(a, 2), 1f);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(-1, -2);
        descLp.topMargin = dp(a, 9);
        card.addView(desc, descLp);
        TextView detail = label(a, meta, 10, muted, true);
        detail.setLetterSpacing(0.035f);
        LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(-1, -2);
        detailLp.topMargin = dp(a, 16);
        card.addView(detail, detailLp);
        TextView button = label(a, action, 13, text, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(a, 12), dp(a, 12), dp(a, 12), dp(a, 12));
        GradientDrawable buttonBg = new GradientDrawable();
        buttonBg.setColor(0xFF202C3D);
        buttonBg.setCornerRadius(dp(a, 10));
        buttonBg.setStroke(dp(a, 1), accent);
        button.setBackground(buttonBg);
        LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(-1, -2);
        buttonLp.topMargin = dp(a, 16);
        card.addView(button, buttonLp);

        View.OnClickListener click = v -> listener.onSelect(mode);
        card.setOnClickListener(click);
        button.setOnClickListener(click);
        card.setFocusable(true);
        card.setClickable(true);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                horizontal ? 0 : -1, horizontal ? dp(a, 250) : -2, horizontal ? 1f : 0f);
        if (horizontal) {
            lp.leftMargin = dp(a, 6);
            lp.rightMargin = dp(a, 6);
        } else {
            lp.bottomMargin = dp(a, 12);
        }
        parent.addView(card, lp);
    }

    private static TextView label(Activity a, String value, float size, int color, boolean bold) {
        TextView v = new TextView(a);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        v.setIncludeFontPadding(false);
        return v;
    }

    private static int dp(Activity a, float value) {
        return Math.round(value * a.getResources().getDisplayMetrics().density);
    }
}
