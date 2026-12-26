package com.keey.x;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** X Universe portal rendered with the same KeeyX design system as every other screen. */
public final class NativeModeSelector {
    public interface Listener { void onSelect(String mode); }

    private static final String[] MODES = {"legacy", "league", "majesty"};
    private static final String[] NAMES = {"X LEGACY", "X LEAGUE", "X MAJESTY"};
    private static final String[] TAGS = {"OFFLINE CAREER", "OFFICIAL COMPETITION", "GLOBAL RANK"};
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
    private static final int[] TONES = {0xFFD7A84F, 0xFF579BE5, 0xFFA68AF0};

    private NativeModeSelector() { }

    public static View build(Activity activity, int[] palette, boolean landscape,
                             Listener listener, View.OnClickListener languagePicker) {
        KxUi shared = KxUi.current();
        if (shared == null || shared.a != activity) shared = new KxUi(activity, palette);
        KxDesignSystem ds = shared.design();

        FrameLayout root = new FrameLayout(activity);
        root.setBackground(ds.pageBackground());

        ScrollView scroll = ds.scroll(ds.group(), true);
        LinearLayout page = (LinearLayout) scroll.getChildAt(0);
        int widthDp = Math.round(activity.getResources().getDisplayMetrics().widthPixels
                / activity.getResources().getDisplayMetrics().density);
        boolean columns = landscape && widthDp >= 760;
        int gutter = KxDesignSystem.pageHorizontalPaddingDp(landscape, widthDp);
        page.setPadding(shared.dp(gutter), shared.dp(landscape ? 18 : 22),
                shared.dp(gutter), shared.dp(landscape ? 22 : 28));

        LinearLayout brand = ds.group();
        brand.setOrientation(LinearLayout.HORIZONTAL);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark = new ImageView(activity);
        mark.setImageResource(VipStatus.active(activity)
                ? R.drawable.keeyx_icon_vip : R.drawable.keeyx_icon_regular);
        mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        brand.addView(mark, new LinearLayout.LayoutParams(shared.dp(38), shared.dp(38)));

        LinearLayout brandCopy = ds.group();
        brandCopy.setPadding(shared.dp(10), 0, 0, 0);
        brandCopy.addView(ds.eyebrow("KEEYX FOOTBALL SYSTEM"));
        brandCopy.addView(ds.text("Three Worlds. One Football Universe.", 12, shared.TEXT, true),
                topMargin(shared, 3));
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(0, -2, 1f);
        brand.addView(brandCopy, copyLp);

        TextView language = ds.chip(
                "en".equals(KeeyXLocale.getTag(activity)) ? "EN" : "ID",
                shared.TEXT, shared.PANEL2);
        language.setMinHeight(shared.dp(48));
        language.setMinWidth(shared.dp(48));
        language.setContentDescription(activity.getString(R.string.choose_language) + ", "
                + KeeyXLocale.displayName(activity, KeeyXLocale.selected(activity)));
        language.setFocusable(true);
        language.setOnClickListener(languagePicker);
        brand.addView(language);
        page.addView(brand);

        LinearLayout hero = ds.card();
        hero.setPadding(shared.dp(20), shared.dp(18), shared.dp(20), shared.dp(18));
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(-1, -2);
        heroLp.topMargin = shared.dp(18);
        page.addView(hero, heroLp);
        hero.addView(ds.eyebrow("ONE PLATFORM · THREE DISTINCT WORLDS"));
        TextView headline = ds.title("X UNIVERSE");
        headline.setTextSize(columns ? 32 : 29);
        headline.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = shared.dp(7);
        hero.addView(headline, titleLp);
        hero.addView(ds.text("Satu gerbang. Tiga cara menjalani sepak bola.", 13,
                shared.MUTED, false), topMargin(shared, 6));
        hero.addView(ds.text("Your Football Career, Your Control.", 11,
                shared.ACCENT, true), topMargin(shared, 8));

        LinearLayout titleRow = ds.group();
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView choose = ds.eyebrow("PILIH DUNIA");
        titleRow.addView(choose, new LinearLayout.LayoutParams(0, -2, 1f));
        titleRow.addView(ds.text("03 WORLDS", 10, shared.MUTED, true));
        LinearLayout.LayoutParams chooseLp = new LinearLayout.LayoutParams(-1, -2);
        chooseLp.topMargin = shared.dp(22);
        chooseLp.bottomMargin = shared.dp(10);
        page.addView(titleRow, chooseLp);

        LinearLayout cards = ds.group();
        cards.setOrientation(columns ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        for (int i = 0; i < MODES.length; i++) {
            View card = worldCard(activity, shared, ds, i, listener, columns);
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    columns ? 0 : -1, -2, columns ? 1f : 0f);
            if (columns) {
                if (i > 0) cardLp.leftMargin = shared.dp(10);
            } else if (i > 0) {
                cardLp.topMargin = shared.dp(10);
            }
            cards.addView(card, cardLp);
        }
        page.addView(cards);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        return root;
    }

    private static View worldCard(Activity activity, KxUi ui, KxDesignSystem ds,
                                  int index, Listener listener, boolean compact) {
        int tone = TONES[index];
        LinearLayout card = ds.group();
        card.setPadding(ui.dp(16), ui.dp(15), ui.dp(16), ui.dp(15));
        card.setBackground(ds.surface(ui.PANEL, KxDesignSystem.CARD_RADIUS,
                KxUi.mix(ui.LINE, tone, 0.48f)));
        card.setClickable(true);
        card.setFocusable(true);

        LinearLayout top = ds.group();
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView number = ds.text("0" + (index + 1), 11, tone, true);
        top.addView(number, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView tag = ds.chip(TAGS[index], tone, KxUi.alpha(tone, 0.12f));
        top.addView(tag);
        card.addView(top);

        LinearLayout identity = ds.group();
        identity.setOrientation(LinearLayout.HORIZONTAL);
        identity.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout iconFrame = new FrameLayout(activity);
        iconFrame.setBackground(ds.surface(KxUi.alpha(tone, 0.12f), 12,
                KxUi.alpha(tone, 0.35f)));
        KxIconView icon = new KxIconView(activity, index == 2 ? "starf" : "trophy", tone);
        iconFrame.addView(icon, new FrameLayout.LayoutParams(ui.dp(24), ui.dp(24), Gravity.CENTER));
        identity.addView(iconFrame, new LinearLayout.LayoutParams(ui.dp(46), ui.dp(46)));
        TextView name = ds.title(NAMES[index]);
        name.setTextSize(compact ? 18 : 21);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(0, -2, 1f);
        nameLp.leftMargin = ui.dp(11);
        identity.addView(name, nameLp);
        LinearLayout.LayoutParams identityLp = new LinearLayout.LayoutParams(-1, -2);
        identityLp.topMargin = ui.dp(12);
        card.addView(identity, identityLp);

        TextView description = ds.text(DESCRIPTIONS[index], 12.5f, ui.MUTED, false);
        description.setLineSpacing(ui.dp(2), 1f);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(-1, -2);
        descLp.topMargin = ui.dp(9);
        card.addView(description, descLp);

        LinearLayout footer = ds.group();
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        TextView detail = ds.text(DETAILS[index], 9, ui.MUTED, true);
        footer.addView(detail, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView enter = ds.text("MASUK  ↗", 10, tone, true);
        enter.setGravity(Gravity.CENTER);
        footer.addView(enter);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(-1, -2);
        footerLp.topMargin = ui.dp(16);
        card.addView(footer, footerLp);

        card.setContentDescription(Lang.t("Masuk ") + NAMES[index]);
        card.setOnClickListener(v -> {
            if (listener != null) listener.onSelect(MODES[index]);
        });
        return card;
    }

    private static LinearLayout.LayoutParams topMargin(KxUi ui, int marginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = ui.dp(marginDp);
        return lp;
    }
}
