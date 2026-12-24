package com.keey.x;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Premium X Universe portal with exactly three independent KeeyX game worlds. */
public final class NativeModeSelector {
    public interface Listener { void onSelect(String mode); }

    private static final String[] MODES = {"legacy", "league", "majesty"};
    private static final String[] NAMES = {"X LEGACY", "X LEAGUE", "X MAJESTY"};
    private static final String[] TAGS = {
            "OFFLINE CAREER",
            "OFFICIAL COMPETITION",
            "GLOBAL RANK"
    };
    private static final String[] DESCRIPTIONS = {
            "Bangun klub dari nol, bentuk skuad, atur taktik, dan tulis sejarah kariermu dalam file .Xsave.",
            "Masuk ke kompetisi resmi. Hadapi klub lain melalui jadwal, klasemen, dan progres yang dikelola server.",
            "Buktikan kemampuan di panggung global. Kumpulkan poin kompetitif dan kejar posisi terbaik dunia."
    };
    private static final String[] DETAILS = {
            "LOCAL SAVE  ·  .XSAVE",
            "ONLINE  ·  SERVER-OWNED",
            "ALL RANK  ·  GLOBAL"
    };
    private static final int[] TONES = {
            0xFFD7A84F, // legacy: heritage gold
            0xFF579BE5, // league: competition blue
            0xFFA68AF0  // majesty: prestige violet
    };

    private NativeModeSelector() { }

    public static View build(Activity activity, int[] palette, boolean landscape,
                             Listener listener, View.OnClickListener languagePicker) {
        final int bg = color(palette, 0, 0xFF080D16);
        final int panel = color(palette, 1, 0xFF121B29);
        final int text = color(palette, 2, 0xFFF3F5F8);
        final int muted = color(palette, 3, 0xFF9AA7B8);
        final int accent = color(palette, 4, 0xFF6F91B8);
        final int line = color(palette, 6, 0xFF293548);
        // Three world cards need a real minimum width; compact landscape phones stack them.
        boolean wideLayout = landscape && UiLayoutPolicy.useColumns(
                activity.getResources().getDisplayMetrics().widthPixels,
                activity.getResources().getDisplayMetrics().density, 3);

        FrameLayout backdrop = new FrameLayout(activity);
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{mix(bg, accent, 0.11f), bg, mix(bg, 0xFF000000, 0.18f)});
        backdrop.setBackground(background);

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        int horizontal = dp(activity, wideLayout ? 30 : 20);
        page.setPadding(horizontal, dp(activity, wideLayout ? 18 : 24),
                horizontal, dp(activity, wideLayout ? 22 : 28));

        LinearLayout brandRow = new LinearLayout(activity);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand = label(activity, "KEEY X  /  FOOTBALL SYSTEM", 10, accent, true);
        brand.setLetterSpacing(0.17f);
        brandRow.addView(brand, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView count = label(activity, "03 WORLDS", 9.5f, muted, true);
        count.setPadding(dp(activity, 10), dp(activity, 6), dp(activity, 10), dp(activity, 6));
        count.setBackground(pill(activity, panel, line));
        brandRow.addView(count);
        page.addView(brandRow);

        FrameLayout hero = new FrameLayout(activity);
        GradientDrawable heroBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{mix(panel, accent, 0.24f), panel, mix(panel, bg, 0.2f)});
        heroBg.setCornerRadius(dp(activity, 22));
        heroBg.setStroke(dp(activity, 1), mix(line, accent, 0.48f));
        hero.setBackground(heroBg);
        hero.setPadding(dp(activity, 20), dp(activity, wideLayout ? 17 : 21),
                dp(activity, 20), dp(activity, wideLayout ? 17 : 21));
        LinearLayout heroContent = new LinearLayout(activity);
        heroContent.setOrientation(LinearLayout.VERTICAL);
        TextView eyebrow = label(activity, "ONE PLATFORM  ·  THREE DISTINCT WORLDS", 9.5f, accent, true);
        eyebrow.setLetterSpacing(0.1f);
        heroContent.addView(eyebrow);
        TextView title = label(activity, "X UNIVERSE", wideLayout ? 31 : 34, text, true);
        title.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        title.setLetterSpacing(0.035f);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(activity, 8);
        heroContent.addView(title, titleLp);
        TextView universe = label(activity, "Three Worlds, One Universe", 12, accent, true);
        LinearLayout.LayoutParams universeLp = new LinearLayout.LayoutParams(-1, -2);
        universeLp.topMargin = dp(activity, 5);
        heroContent.addView(universe, universeLp);
        TextView subtitle = label(activity, "Satu gerbang. Tiga cara menjalani sepak bola.", 13, muted, false);
        LinearLayout.LayoutParams subtitleLp = new LinearLayout.LayoutParams(-1, -2);
        subtitleLp.topMargin = dp(activity, 5);
        heroContent.addView(subtitle, subtitleLp);
        TextView motto = label(activity, "Your Football, Your Control.", 10.5f, muted, false);
        LinearLayout.LayoutParams mottoLp = new LinearLayout.LayoutParams(-1, -2);
        mottoLp.topMargin = dp(activity, 5);
        heroContent.addView(motto, mottoLp);

        String languageLabel = "en".equals(KeeyXLocale.getTag(activity))
                ? "EN  ·  English" : "ID  ·  Bahasa Indonesia";
        TextView language = label(activity, languageLabel, 9.5f, accent, true);
        language.setGravity(Gravity.CENTER);
        language.setPadding(dp(activity, 11), dp(activity, 7), dp(activity, 11), dp(activity, 7));
        language.setBackground(pill(activity, mix(panel, accent, 0.12f), mix(line, accent, 0.62f)));
        language.setContentDescription(Lang.t("Choose app language"));
        language.setFocusable(true);
        language.setClickable(true);
        language.setOnClickListener(languagePicker);
        LinearLayout.LayoutParams languageLp = new LinearLayout.LayoutParams(-2, -2);
        languageLp.topMargin = dp(activity, 12);
        heroContent.addView(language, languageLp);

        hero.addView(heroContent, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL));
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(-1, -2);
        heroLp.topMargin = dp(activity, wideLayout ? 13 : 18);
        page.addView(hero, heroLp);

        TextView choose = label(activity, "PILIH DUNIA", 10, muted, true);
        choose.setLetterSpacing(0.15f);
        LinearLayout.LayoutParams chooseLp = new LinearLayout.LayoutParams(-1, -2);
        chooseLp.topMargin = dp(activity, wideLayout ? 17 : 22);
        chooseLp.bottomMargin = dp(activity, 9);
        page.addView(choose, chooseLp);

        LinearLayout worlds = new LinearLayout(activity);
        worlds.setOrientation(wideLayout ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        worlds.setGravity(Gravity.TOP);
        page.addView(worlds, new LinearLayout.LayoutParams(-1, -2));

        for (int i = 0; i < MODES.length; i++) {
            addWorld(activity, worlds, wideLayout, i, panel, line, text, muted,
                    listener);
        }

        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));
        backdrop.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        return backdrop;
    }

    private static void addWorld(Activity a, LinearLayout parent, boolean horizontal,
                                 int index, int panel, int line, int text, int muted,
                                 Listener listener) {
        final int tone = TONES[index];
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(a, 16), dp(a, 15), dp(a, 16), dp(a, 15));
        GradientDrawable shape = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{mix(panel, tone, 0.13f), panel});
        shape.setCornerRadius(dp(a, 17));
        shape.setStroke(dp(a, 1), mix(line, tone, 0.48f));
        card.setBackground(shape);
        card.setClickable(true);
        card.setFocusable(true);
        card.setElevation(dp(a, 2));

        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView number = label(a, "0" + (index + 1), 11, tone, true);
        number.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        top.addView(number, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView tag = label(a, TAGS[index], 8.5f, tone, true);
        tag.setLetterSpacing(0.045f);
        tag.setPadding(dp(a, 8), dp(a, 5), dp(a, 8), dp(a, 5));
        tag.setBackground(pill(a, mix(panel, tone, 0.10f), mix(line, tone, 0.6f)));
        top.addView(tag);
        card.addView(top);

        TextView name = label(a, NAMES[index], horizontal ? 20 : 22, text, true);
        name.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        name.setLetterSpacing(0.025f);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(-1, -2);
        nameLp.topMargin = dp(a, 13);
        card.addView(name, nameLp);

        TextView description = label(a, DESCRIPTIONS[index], 12.5f, muted, false);
        description.setLineSpacing(dp(a, 2), 1f);
        LinearLayout.LayoutParams descriptionLp = new LinearLayout.LayoutParams(
                -1, horizontal ? 0 : -2, horizontal ? 1f : 0f);
        descriptionLp.topMargin = dp(a, 7);
        card.addView(description, descriptionLp);

        View divider = new View(a);
        divider.setBackgroundColor(mix(line, tone, 0.27f));
        LinearLayout.LayoutParams dividerLp = new LinearLayout.LayoutParams(-1, dp(a, 1));
        dividerLp.topMargin = dp(a, 13);
        dividerLp.bottomMargin = dp(a, 10);
        card.addView(divider, dividerLp);

        LinearLayout bottom = new LinearLayout(a);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        TextView detail = label(a, DETAILS[index], 8.5f, muted, true);
        detail.setLetterSpacing(0.045f);
        bottom.addView(detail, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView enter = label(a, "MASUK  ↗", 10, tone, true);
        enter.setGravity(Gravity.CENTER);
        enter.setPadding(dp(a, 11), dp(a, 8), dp(a, 11), dp(a, 8));
        enter.setBackground(pill(a, mix(panel, tone, 0.14f), mix(line, tone, 0.75f)));
        bottom.addView(enter);
        card.addView(bottom);

        card.setContentDescription(Lang.t("Masuk ") + NAMES[index]);
        View.OnClickListener click = v -> {
            if (listener != null) listener.onSelect(MODES[index]);
        };
        card.setOnClickListener(click);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                horizontal ? 0 : -1, horizontal ? dp(a, 235) : -2,
                horizontal ? 1f : 0f);
        if (horizontal) {
            if (index > 0) lp.leftMargin = dp(a, 7);
            if (index < 2) lp.rightMargin = dp(a, 7);
        } else if (index < 2) {
            lp.bottomMargin = dp(a, 10);
        }
        parent.addView(card, lp);
    }

    private static GradientDrawable pill(Activity a, int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(a, 99));
        d.setStroke(dp(a, 1), stroke);
        return d;
    }

    private static TextView label(Activity a, String value, float size, int color, boolean bold) {
        TextView v = new TextView(a);
        v.setText(Lang.t(value));
        v.setTextSize(size);
        v.setTextColor(color);
        v.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        v.setIncludeFontPadding(false);
        return v;
    }

    private static int color(int[] palette, int index, int fallback) {
        return palette != null && palette.length > index ? palette[index] : fallback;
    }

    private static int mix(int from, int to, float amount) {
        float t = Math.max(0f, Math.min(1f, amount));
        int a = Math.round(((from >>> 24) & 255) * (1f - t) + ((to >>> 24) & 255) * t);
        int r = Math.round(((from >>> 16) & 255) * (1f - t) + ((to >>> 16) & 255) * t);
        int g = Math.round(((from >>> 8) & 255) * (1f - t) + ((to >>> 8) & 255) * t);
        int b = Math.round((from & 255) * (1f - t) + (to & 255) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int dp(Activity a, float value) {
        return Math.round(value * a.getResources().getDisplayMetrics().density);
    }
}
