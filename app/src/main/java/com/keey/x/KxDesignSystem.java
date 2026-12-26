package com.keey.x;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.LinearGradient;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Single KeeyX visual system. All screen families use the same typography,
 * surfaces, controls, spacing rules, and responsive sizing through this class.
 * It contains presentation only; repositories, entitlement checks and actions
 * remain owned by their existing feature controllers.
 */
public final class KxDesignSystem {
    public static final int PAGE_GUTTER = 16;
    public static final int PAGE_GUTTER_WIDE = 24;
    public static final int CARD_GAP = 12;
    public static final int CONTROL_HEIGHT = 48;
    public static final int INPUT_HEIGHT = 48;
    public static final int CARD_RADIUS = 16;
    public static final int CONTROL_RADIUS = 12;

    private final KxUi ui;

    public KxDesignSystem(KxUi ui) {
        if (ui == null) throw new IllegalArgumentException("KxUi is required");
        this.ui = ui;
    }

    public TextView text(String value, float sp, int color, boolean bold) {
        TextView view = new TextView(ui.a);
        view.setText(value == null ? "" : Lang.t(value));
        view.setTextSize(Math.max(KxUi.MIN_SP, sp));
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        if (bold) view.setTypeface(ui.BOLD);
        return view;
    }

    public TextView eyebrow(String value) {
        TextView view = text(value == null ? "" : value.toUpperCase(java.util.Locale.ROOT),
                10, ui.MUTED, true);
        view.setLetterSpacing(0.10f);
        return view;
    }

    public TextView title(String value) {
        TextView view = text(value, 21, ui.TEXT, true);
        view.setMaxLines(2);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    /** Layered stadium surface: deep navy body, cyan top light and a crisp neon edge. */
    public GradientDrawable surface(int fill, float radiusDp, int stroke) {
        GradientDrawable shape;
        if (Color.alpha(fill) == 0) {
            shape = new GradientDrawable();
            shape.setColor(fill);
        } else {
            boolean accentFill = (fill & 0x00FFFFFF) == (ui.ACCENT & 0x00FFFFFF);
            int upper = accentFill
                    ? KxUi.mix(fill, 0xFFFFFFFF, 0.07f)
                    : KxUi.mix(fill, ui.ACCENT, 0.07f);
            int center = accentFill ? fill : KxUi.mix(fill, ui.BG, 0.07f);
            int lower = accentFill
                    ? KxUi.mix(fill, ui.ACCENT2, 0.14f)
                    : KxUi.mix(fill, ui.BG, 0.16f);
            shape = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{upper, center, lower});
        }
        shape.setCornerRadius(ui.dp(Math.max(0f, radiusDp)));
        if (stroke != 0) {
            int edge = KxUi.mix(stroke, ui.ACCENT, 0.18f);
            shape.setStroke(Math.max(1, ui.dp(1)), edge);
        }
        shape.setDither(true);
        return shape;
    }

    /** Surface for bottom-anchored controls: rounded top corners and a flush lower edge. */
    public GradientDrawable topSurface(int fill, float radiusDp, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        float radius = ui.dp(Math.max(0f, radiusDp));
        shape.setCornerRadii(new float[]{radius, radius, radius, radius, 0f, 0f, 0f, 0f});
        if (stroke != 0) {
            shape.setStroke(Math.max(1, ui.dp(1)), KxUi.mix(stroke, ui.ACCENT, 0.12f));
        }
        shape.setDither(true);
        return shape;
    }

    public LinearLayout card() {
        LinearLayout card = new LinearLayout(ui.a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
        card.setBackground(surface(ui.PANEL, CARD_RADIUS, ui.LINE));
        if (!ui.lite) card.setElevation(ui.dp(5));
        card.setClipChildren(false);
        card.setClipToPadding(false);
        return card;
    }

    /** Transparent grouping container, for layouts whose children already own surfaces. */
    public LinearLayout group() {
        LinearLayout group = new LinearLayout(ui.a);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setClipChildren(false);
        group.setClipToPadding(false);
        return group;
    }

    public LinearLayout header(String heading, String trailing) {
        LinearLayout row = new LinearLayout(ui.a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = eyebrow(heading);
        row.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        if (trailing != null && !trailing.trim().isEmpty()) {
            TextView value = text(trailing, 11, ui.MUTED, false);
            value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            value.setMaxLines(1);
            value.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(value);
        }
        return row;
    }

    public LinearLayout section(String heading, String trailing) {
        // Every menu/tab uses the same raised stadium panel instead of loose headings
        // floating over the page. This makes independent screen builders share one visual grid.
        LinearLayout section = group();
        section.setPadding(ui.dp(13), ui.dp(11), ui.dp(13), ui.dp(13));
        section.setBackground(surface(ui.PANEL, CARD_RADIUS, KxUi.alpha(ui.ACCENT, 0.22f)));
        if (!ui.lite) section.setElevation(ui.dp(4));
        section.addView(header(heading, trailing));
        View rule = new View(ui.a);
        rule.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{KxUi.alpha(ui.ACCENT, 0.52f),
                        KxUi.alpha(ui.ACCENT, 0.20f), KxUi.alpha(ui.LINE, 0.12f)}));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, ui.dp(1)));
        lp.topMargin = ui.dp(9);
        lp.bottomMargin = ui.dp(10);
        section.addView(rule, lp);
        return section;
    }

    public View divider() {
        View rule = new View(ui.a);
        rule.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{KxUi.alpha(ui.ACCENT, 0.24f), KxUi.alpha(ui.LINE, 0.72f),
                        KxUi.alpha(ui.LINE, 0.16f)}));
        return rule;
    }

    public TextView chip(String label, int foreground, int background) {
        TextView chip = text(label, 10.5f, foreground, true);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        chip.setBackground(surface(background, 99, KxUi.alpha(ui.ACCENT, 0.18f)));
        chip.setSingleLine(true);
        chip.setEllipsize(TextUtils.TruncateAt.END);
        return chip;
    }

    public TextView outlineChip(String label, int color) {
        TextView chip = text(label, 10.5f, color, true);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        chip.setBackground(surface(0x00000000, 99, KxUi.alpha(color, 0.42f)));
        chip.setSingleLine(true);
        chip.setEllipsize(TextUtils.TruncateAt.END);
        return chip;
    }

    public LinearLayout stat(String label, String value, int valueColor) {
        LinearLayout tile = group();
        tile.setPadding(ui.dp(13), ui.dp(11), ui.dp(13), ui.dp(11));
        tile.setBackground(surface(ui.PANEL2, 13, KxUi.alpha(ui.ACCENT, 0.34f)));
        tile.addView(eyebrow(label));
        TextView amount = text(value, 20, valueColor, true);
        amount.setPadding(0, ui.dp(6), 0, 0);
        amount.setSingleLine(true);
        amount.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(amount);
        return tile;
    }

    public TextView textButton(String label, boolean primary) {
        TextView button = text(label, 12.5f, primary ? ui.ON_ACCENT : ui.TEXT, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(ui.dp(12), ui.dp(7), ui.dp(12), ui.dp(7));
        button.setMinHeight(ui.dp(34));
        button.setBackground(ui.ripple(surface(primary ? ui.ACCENT : ui.PANEL2,
                CONTROL_RADIUS, primary ? KxUi.alpha(ui.ACCENT, 0.88f) : ui.LINE),
                CONTROL_RADIUS));
        if (primary && !ui.lite) button.setElevation(ui.dp(3));
        button.setFocusable(true);
        button.setClickable(true);
        return button;
    }

    public Button button(String label, boolean primary) {
        Button button = new Button(ui.a);
        button.setText(Lang.t(label));
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTypeface(primary ? ui.BOLD : android.graphics.Typeface.create(
                "sans-serif-medium", android.graphics.Typeface.NORMAL));
        button.setMinHeight(ui.dp(CONTROL_HEIGHT));
        button.setMinimumHeight(ui.dp(CONTROL_HEIGHT));
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8));
        button.setStateListAnimator(null);
        int fill = primary ? ui.ACCENT : ui.PANEL2;
        int border = primary ? KxUi.alpha(ui.ACCENT, 0.92f) : ui.LINE;
        button.setBackground(ui.ripple(surface(fill, CONTROL_RADIUS, border), CONTROL_RADIUS));
        button.setTextColor(primary ? ui.ON_ACCENT : ui.TEXT);
        if (primary && !ui.lite) button.setElevation(ui.dp(3));
        return button;
    }

    public void styleInput(EditText input) {
        input.setTextColor(ui.TEXT);
        input.setHintTextColor(ui.MUTED);
        input.setTextSize(15);
        input.setMinHeight(ui.dp(INPUT_HEIGHT));
        input.setMinimumHeight(ui.dp(INPUT_HEIGHT));
        input.setHighlightColor(KxUi.alpha(ui.ACCENT, 0.28f));
        GradientDrawable idle = surface(KxUi.mix(ui.BG, ui.PANEL, 0.52f),
                CONTROL_RADIUS, ui.LINE);
        GradientDrawable focus = surface(KxUi.mix(ui.BG, ui.PANEL, 0.68f),
                CONTROL_RADIUS, ui.ACCENT);
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, focus);
        states.addState(new int[]{}, idle);
        input.setBackground(states);
        input.setPadding(ui.dp(12), ui.dp(9), ui.dp(12), ui.dp(9));
    }

    public LinearLayout page(boolean embedded) {
        LinearLayout page = group();
        int horizontal = embedded ? PAGE_GUTTER : PAGE_GUTTER_WIDE;
        page.setPadding(ui.dp(horizontal), ui.dp(embedded ? 14 : 20),
                ui.dp(horizontal), ui.dp(embedded ? 24 : 32));
        return page;
    }

    public ScrollView scroll(View content, boolean fillViewport) {
        ScrollView scroll = new ScrollView(ui.a);
        scroll.setFillViewport(fillViewport);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        if (content.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) content.getParent()).removeView(content);
        }
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        return scroll;
    }

    public LinearLayout columns(boolean landscape, float[] weights, View... children) {
        LinearLayout row = new LinearLayout(ui.a);
        row.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        row.setGravity(landscape ? Gravity.TOP : Gravity.CENTER_VERTICAL);
        for (int i = 0; i < children.length; i++) {
            View child = children[i];
            if (child == null) continue;
            if (child.getParent() instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) child.getParent()).removeView(child);
            }
            if (landscape) {
                float weight = weights != null && i < weights.length ? weights[i] : 1f;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, weight);
                lp.leftMargin = i == 0 ? 0 : ui.dp(CARD_GAP);
                row.addView(child, lp);
            } else {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.topMargin = i == 0 ? 0 : ui.dp(CARD_GAP);
                row.addView(child, lp);
            }
        }
        return row;
    }

    public Drawable pageBackground() {
        android.content.SharedPreferences prefs = ui.a.getSharedPreferences(GameShell.PREFS, 0);
        if (VipStatus.active(ui.a) && prefs.getBoolean("glass", false)) {
            int transparency = Math.max(0, Math.min(85, prefs.getInt("glass_t", 45)));
            int darkness = Math.max(0, Math.min(90, prefs.getInt("glass_d", 0)));
            int base = KxUi.mix(0xFF000000, ui.BG, darkness / 100f);
            return new ColorDrawable(KxUi.alpha(base, 1f - transparency / 100f));
        }
        return new NeonBackdropDrawable(ui.BG, ui.ACCENT, ui.ACCENT2);
    }

    /** Soft radial stadium lights over an obsidian/navy base; drawn once per invalidation. */
    private static final class NeonBackdropDrawable extends android.graphics.drawable.Drawable {
        private final int background, accent, accent2;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private int alpha = 255;

        NeonBackdropDrawable(int background, int accent, int accent2) {
            this.background = background;
            this.accent = accent;
            this.accent2 = accent2;
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            float w = b.width(), h = b.height();
            paint.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                    new int[]{KxUi.mix(background, accent2, 0.12f), background,
                            KxUi.mix(background, 0xFF000000, 0.22f)},
                    new float[]{0f, 0.56f, 1f}, Shader.TileMode.CLAMP));
            paint.setAlpha(alpha);
            canvas.drawRect(b, paint);

            paint.setShader(new RadialGradient(b.left + w * 0.13f, b.top + h * 0.10f,
                    Math.max(w, h) * 0.76f,
                    new int[]{KxUi.alpha(accent, 0.075f), KxUi.alpha(accent, 0.025f), 0x00000000},
                    new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
            paint.setAlpha(alpha);
            canvas.drawRect(b, paint);

            paint.setShader(new RadialGradient(b.left + w * 0.88f, b.top + h * 0.76f,
                    Math.max(w, h) * 0.55f,
                    new int[]{KxUi.alpha(accent2, 0.035f), 0x00000000},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            paint.setAlpha(alpha);
            canvas.drawRect(b, paint);
            paint.setShader(null);
        }

        @Override public void setAlpha(int value) { alpha = Math.max(0, Math.min(255, value)); invalidateSelf(); }
        @Override public void setColorFilter(android.graphics.ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }

    /** Width is dp after system insets and navigation rails have been removed. */
    public static int gridColumns(int availableWidthDp, int minimumCardWidthDp, int maximumColumns) {
        if (minimumCardWidthDp <= 0 || maximumColumns <= 0) return 1;
        int columns = Math.max(1, availableWidthDp / minimumCardWidthDp);
        return Math.min(maximumColumns, columns);
    }

    public static int pageHorizontalPaddingDp(boolean landscape, int availableWidthDp) {
        if (availableWidthDp <= 0) return PAGE_GUTTER;
        if (landscape) return availableWidthDp >= 900 ? PAGE_GUTTER_WIDE : PAGE_GUTTER;
        return availableWidthDp >= 600 ? PAGE_GUTTER_WIDE : PAGE_GUTTER;
    }

    public static int usableContentWidthDp(int viewportWidthDp, int leftRailDp, int rightInsetDp) {
        return Math.max(1, viewportWidthDp - Math.max(0, leftRailDp) - Math.max(0, rightInsetDp));
    }
}
