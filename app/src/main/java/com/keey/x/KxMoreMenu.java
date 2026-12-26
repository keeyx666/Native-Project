package com.keey.x;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** A real navigation hub for secondary sections; every tile opens an existing native route. */
final class KxMoreMenu {
    interface Navigator { void open(String section, String tab); }

    private static final String[][] ITEMS = {
            {"chat", "Dunia", "Chat dan komunitas", "home"},
            {"club", "Klub", "Skuad dan identitas klub", "club"},
            {"transfer", "Transfer", "Pasar dan kontrak", "transfer"},
            {"dev", "Perkembangan", "Akademi dan latihan", "dev"},
            {"finance", "Keuangan", "Gaji dan laporan dana", "finance"},
            {"coach", "Pelatih", "Profil dan dompet", "coach"},
            {"season", "Musim", "Jadwal dan klasemen", "season"},
            {"editor", "Editor", "Edit pemain dan formasi", "editor"},
            {"hist", "Sejarah", "Riwayat dan penghargaan", "starf"}
    };

    private KxMoreMenu() { }

    static String[] routes() {
        String[] out = new String[ITEMS.length];
        for (int i = 0; i < ITEMS.length; i++) out[i] = ITEMS[i][0] + "/" + firstTab(ITEMS[i][0]);
        return out;
    }

    private static String firstTab(String section) {
        switch (section) {
            case "chat": return "Dunia";
            case "club": return "Ikhtisar";
            case "transfer": return "Pasar";
            case "dev": return "Catatan";
            case "finance": return "Ikhtisar";
            case "coach": return "Profil";
            case "season": return "Klasemen";
            case "editor": return "Pemain";
            case "hist": return "Riwayat";
            default: return "Ikhtisar";
        }
    }

    static View build(Activity activity, KxUi ui, Navigator navigator) {
        LinearLayout page = ui.vbox();
        page.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(22));
        page.addView(ui.text("Lainnya", 23, ui.TEXT, true));
        page.addView(ui.text("Semua modul tambahan KeeyX dalam satu tempat.",
                12, ui.MUTED, false), ui.margins(0, 4, 0, 14));

        int widthDp = Math.max(1, Math.round(activity.getResources().getDisplayMetrics().widthPixels / ui.density));
        boolean landscape = activity.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        int columns = landscape ? (widthDp >= 1000 ? 3 : 2) : 2;
        LinearLayout grid = ui.vbox();
        LinearLayout row = null;
        for (int i = 0; i < ITEMS.length; i++) {
            if (i % columns == 0) {
                row = ui.hbox();
                row.setGravity(Gravity.TOP);
                grid.addView(row, ui.margins(0, i == 0 ? 0 : 10, 0, 0));
            }
            final String route = ITEMS[i][0];
            final String tab = firstTab(route);
            View tile = tile(activity, ui, ITEMS[i], () -> navigator.open(route, tab));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(112), 1f);
            if (i % columns != 0) lp.leftMargin = ui.dp(10);
            row.addView(tile, lp);
        }
        int remainder = ITEMS.length % columns;
        if (remainder != 0) for (int i = remainder; i < columns; i++) {
            row.addView(new View(activity), new LinearLayout.LayoutParams(0, ui.dp(112), 1f));
        }
        page.addView(grid);
        ScrollView scroll = ui.scroller(page);
        scroll.setFillViewport(true);
        return scroll;
    }

    private static View tile(Activity activity, KxUi ui, String[] item, Runnable action) {
        LinearLayout card = ui.vbox();
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(ui.dp(13), ui.dp(12), ui.dp(13), ui.dp(12));
        GradientDrawable surface = ui.lite
                ? new GradientDrawable()
                : new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{KxUi.alpha(ui.ACCENT, 0.18f), ui.PANEL});
        if (ui.lite) surface.setColor(ui.PANEL);
        surface.setCornerRadius(ui.dp(13));
        surface.setStroke(Math.max(1, ui.dp(1)), KxUi.alpha(ui.ACCENT, 0.48f));
        card.setBackground(ui.ripple(surface, 13));

        FrameLayout iconPlate = new FrameLayout(activity);
        iconPlate.setBackground(ui.rect(KxUi.alpha(ui.ACCENT, 0.14f), 10,
                KxUi.alpha(ui.ACCENT, 0.55f)));
        iconPlate.addView(new KxIconView(activity, item[3], ui.ACCENT),
                new FrameLayout.LayoutParams(ui.dp(22), ui.dp(22), Gravity.CENTER));
        card.addView(iconPlate, new LinearLayout.LayoutParams(ui.dp(38), ui.dp(38)));
        TextView title = ui.text(item[1], 13.5f, ui.TEXT, true);
        title.setPadding(0, ui.dp(8), 0, 0);
        card.addView(title);
        TextView subtitle = ui.text(item[2], 10.5f, ui.MUTED, false);
        subtitle.setMaxLines(2);
        subtitle.setPadding(0, ui.dp(3), 0, 0);
        card.addView(subtitle);
        card.setFocusable(true);
        card.setClickable(true);
        card.setContentDescription(item[1] + " — " + item[2]);
        card.setOnClickListener(v -> action.run());
        return card;
    }
}
