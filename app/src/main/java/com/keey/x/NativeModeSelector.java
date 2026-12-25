package com.keey.x;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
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
            0xFF5AA8FF, // Legacy: professional career
            0xFF39BDF8, // League: online competition
            0xFFE4BB58  // Majesty: global prestige
    };
    private static final String[] WORLD_ICONS = {"club", "trophy", "starf"};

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
        ImageView brandMark = new ImageView(activity);
        brandMark.setImageResource(R.drawable.keeyx_icon);
        brandMark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams markLp = new LinearLayout.LayoutParams(dp(activity, 29), dp(activity, 29));
        markLp.rightMargin = dp(activity, 8);
        brandRow.addView(brandMark, markLp);
        TextView brand = label(activity, "KEEYX  /  FOOTBALL SYSTEM", 10, accent, true);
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
        heroBg.setCornerRadius(dp(activity, 9));
        heroBg.setStroke(dp(activity, 1), mix(line, accent, 0.48f));
        hero.setBackground(heroBg);
        hero.setClipToOutline(true);
        hero.setPadding(dp(activity, 18), dp(activity, wideLayout ? 15 : 18),
                dp(activity, 18), dp(activity, wideLayout ? 15 : 18));
        hero.addView(new StadiumBackdrop(activity, accent),
                new FrameLayout.LayoutParams(-1, -1));
        LinearLayout heroContent = new LinearLayout(activity);
        heroContent.setOrientation(LinearLayout.VERTICAL);
        TextView eyebrow = label(activity, "ONE PLATFORM  ·  THREE DISTINCT WORLDS", 9.5f, accent, true);
        eyebrow.setLetterSpacing(0.1f);
        heroContent.addView(eyebrow);
        TextView title = label(activity, "X UNIVERSE", wideLayout ? 28 : 31, text, true);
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
        card.setClipToOutline(true);
        card.setPadding(dp(a, 13), dp(a, 12), dp(a, 13), dp(a, 12));
        GradientDrawable shape = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{mix(panel, tone, 0.17f), panel, mix(panel, 0xFF050A13, 0.18f)});
        shape.setCornerRadius(dp(a, 8));
        shape.setStroke(Math.max(1, dp(a, 1)), mix(line, tone, 0.72f));
        card.setBackground(shape);
        card.setClickable(true);
        card.setFocusable(true);
        card.setElevation(dp(a, 3));

        View accentRail = new View(a);
        accentRail.setBackgroundColor(tone);
        card.addView(accentRail, new LinearLayout.LayoutParams(-1, dp(a, 2)));

        LinearLayout identity = new LinearLayout(a);
        identity.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout emblem = new FrameLayout(a);
        GradientDrawable emblemBg = new GradientDrawable();
        emblemBg.setColor(mix(panel, tone, 0.24f));
        emblemBg.setCornerRadius(dp(a, 7));
        emblemBg.setStroke(Math.max(1, dp(a, 1)), KxUi.alpha(tone, 0.82f));
        emblem.setBackground(emblemBg);
        KxIconView symbol = new KxIconView(a, WORLD_ICONS[index], tone);
        emblem.addView(symbol, new FrameLayout.LayoutParams(dp(a, 25), dp(a, 25), Gravity.CENTER));
        identity.addView(emblem, new LinearLayout.LayoutParams(dp(a, 42), dp(a, 42)));

        LinearLayout names = new LinearLayout(a);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(a, 10), 0, 0, 0);
        TextView name = label(a, NAMES[index], horizontal ? 17 : 19, text, true);
        name.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        name.setLetterSpacing(0.015f);
        names.addView(name);
        TextView tag = label(a, TAGS[index], 8.5f, tone, true);
        tag.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(-1, -2);
        tagLp.topMargin = dp(a, 4);
        names.addView(tag, tagLp);
        identity.addView(names, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView number = label(a, "0" + (index + 1), 10, tone, true);
        number.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        identity.addView(number);
        LinearLayout.LayoutParams identityLp = new LinearLayout.LayoutParams(-1, -2);
        identityLp.topMargin = dp(a, 9);
        card.addView(identity, identityLp);

        View divider = new View(a);
        divider.setBackgroundColor(KxUi.alpha(tone, 0.35f));
        LinearLayout.LayoutParams dividerLp = new LinearLayout.LayoutParams(-1, dp(a, 1));
        dividerLp.topMargin = dp(a, 10);
        dividerLp.bottomMargin = dp(a, 8);
        card.addView(divider, dividerLp);

        TextView description = label(a, DESCRIPTIONS[index], 11.5f, muted, false);
        description.setLineSpacing(dp(a, 1), 1f);
        description.setMaxLines(horizontal ? 3 : 2);
        description.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams descriptionLp = new LinearLayout.LayoutParams(
                -1, horizontal ? 0 : -2, horizontal ? 1f : 0f);
        card.addView(description, descriptionLp);

        LinearLayout bottom = new LinearLayout(a);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        TextView detail = label(a, DETAILS[index], 8f, muted, true);
        detail.setLetterSpacing(0.04f);
        bottom.addView(detail, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView enter = label(a, "MASUK  ›", 9.5f, tone, true);
        enter.setGravity(Gravity.CENTER);
        enter.setPadding(dp(a, 9), dp(a, 7), dp(a, 9), dp(a, 7));
        enter.setBackground(pill(a, mix(panel, tone, 0.16f), KxUi.alpha(tone, 0.78f)));
        bottom.addView(enter);
        LinearLayout.LayoutParams bottomLp = new LinearLayout.LayoutParams(-1, -2);
        bottomLp.topMargin = dp(a, 9);
        card.addView(bottom, bottomLp);

        card.setContentDescription(Lang.t("Masuk ") + NAMES[index]);
        card.setOnClickListener(v -> {
            if (listener != null) listener.onSelect(MODES[index]);
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                horizontal ? 0 : -1, horizontal ? dp(a, 202) : -2,
                horizontal ? 1f : 0f);
        if (horizontal) {
            if (index > 0) lp.leftMargin = dp(a, 5);
            if (index < 2) lp.rightMargin = dp(a, 5);
        } else if (index < 2) {
            lp.bottomMargin = dp(a, 8);
        }
        parent.addView(card, lp);
    }

    /** Subtle stadium roof and floodlight lines, drawn in the active KeeyX accent. */
    private static final class StadiumBackdrop extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int accent;

        StadiumBackdrop(Activity a, int accent) {
            super(a);
            this.accent = accent;
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            if (w <= 0f || h <= 0f) return;
            float d = getResources().getDisplayMetrics().density;

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, d));
            paint.setColor(KxUi.alpha(accent, 0.20f));
            RectF roof = new RectF(-w * 0.14f, h * 0.18f, w * 1.14f, h * 1.75f);
            canvas.drawArc(roof, 205f, 130f, false, paint);
            RectF inner = new RectF(w * 0.05f, h * 0.34f, w * 0.95f, h * 1.58f);
            paint.setColor(KxUi.alpha(accent, 0.10f));
            canvas.drawArc(inner, 205f, 130f, false, paint);

            paint.setStrokeWidth(Math.max(1f, d * 1.2f));
            paint.setColor(KxUi.alpha(accent, 0.16f));
            canvas.drawLine(w * 0.04f, h * 0.18f, w * 0.27f, h * 0.75f, paint);
            canvas.drawLine(w * 0.96f, h * 0.18f, w * 0.73f, h * 0.75f, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(KxUi.alpha(accent, 0.15f));
            canvas.drawCircle(w * 0.07f, h * 0.18f, 3.2f * d, paint);
            canvas.drawCircle(w * 0.93f, h * 0.18f, 3.2f * d, paint);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
            paint.setTextSize(h * 0.86f);
            paint.setColor(KxUi.alpha(accent, 0.055f));
            canvas.drawText("X", w * 0.82f, h * 0.92f, paint);
        }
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
