package com.keey.x;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Penghargaan bergaya Master League: ruang trofi, ringkasan karier, tren posisi liga, dan daftar musim lalu.
 * Hanya membaca save (iml_honors_v1); tidak mengubah data.
 */
final class KxMlHonors {
    private static final int[] CUP = {0xFFF2C14E, 0xFF3ECF8E, 0xFFB8C4DC, 0xFF6EA8FF, 0xFFFF9F43};
    private static boolean showPast;

    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final NativeCareerRepository repo;
    private final SeasonData sd;
    private final KxMasterLeague.Actions act;

    KxMlHonors(KxMasterLeague ml, Activity a, KxUi ui, NativeCareerRepository repo,
               SeasonData sd, KxMasterLeague.Actions act) {
        this.ml = ml;
        this.a = a;
        this.ui = ui;
        this.repo = repo;
        this.sd = sd;
        this.act = act;
    }

    View page() throws JSONException {
        JSONArray h = repo.honors();
        String[][] types = NativeCareerRepository.TROPHY_TYPES;
        int[] counts = new int[types.length];
        int total = 0;
        for (int i = 0; i < h.length(); i++) {
            JSONObject x = h.optJSONObject(i);
            if (x == null) continue;
            for (int k = 0; k < types.length; k++) if (repo.hasTrophy(x, types[k][0])) { counts[k]++; total++; }
        }

        LinearLayout p = ml.pageBox();
        p.addView(ml.title("Penghargaan"));

        LinearLayout room = panel();
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(label("Ruang trofi", 15, KxMasterLeague.TXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(label(total + " trofi · " + h.length() + " musim", 12, KxMasterLeague.MUT, false));
        room.addView(head, ml.margins(0, 0, 0, 8));
        room.addView(shelf(counts, types));
        room.addView(summary(counts, types), ml.margins(0, 10, 0, 0));

        TextView past = KxMasterLeague.whiteButton(a, ui, showPast ? "Sembunyikan musim lalu" : "Musim-musim lalu ›");
        past.setOnClickListener(v -> { showPast = !showPast; act.refresh(); });
        room.addView(past, new LinearLayout.LayoutParams(-1, ui.dp(38)));
        ((LinearLayout.LayoutParams) past.getLayoutParams()).topMargin = ui.dp(10);

        LinearLayout trend = panel();
        trend.addView(label("Tren posisi liga", 15, KxMasterLeague.TXT, true), ml.margins(0, 0, 0, 6));
        List<int[]> pts = new ArrayList<>();
        for (int i = 0; i < h.length(); i++) {
            JSONObject x = h.optJSONObject(i);
            if (x != null) pts.add(new int[]{x.optInt("season"), x.optInt("rank"), x.optInt("teams", 20), repo.hasTrophy(x, "league") ? 1 : 0});
        }
        if (pts.isEmpty()) trend.addView(label("Belum ada musim yang selesai.", 12.5f, KxMasterLeague.MUT, false));
        else trend.addView(new GameScreens.TrendView(a, pts, KxMasterLeague.YEL, KxMasterLeague.LINE, KxMasterLeague.MUT),
                new LinearLayout.LayoutParams(-1, ui.dp(220)));

        android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
        boolean landscape = dm.widthPixels > dm.heightPixels;
        if (landscape) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.addView(room, new LinearLayout.LayoutParams(0, -2, 1.5f));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            tl.leftMargin = ui.dp(10);
            row.addView(trend, tl);
            p.addView(row);
        } else {
            // Portrait: trophy shelf needs its natural width; stack the trend card below it.
            p.addView(room, new LinearLayout.LayoutParams(-1, -2));
            p.addView(trend, ml.margins(0, 10, 0, 0));
            View chart = trend.getChildCount() > 1 ? trend.getChildAt(1) : null;
            if (chart instanceof GameScreens.TrendView) {
                chart.setLayoutParams(new LinearLayout.LayoutParams(-1, ui.dp(180)));
            }
        }
        if (showPast) p.addView(pastSeasons(h), ml.margins(0, 10, 0, 0));
        return ml.scroll(p);
    }

    private LinearLayout panel() {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.9f), 6, KxMasterLeague.LINE));
        box.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(12));
        return box;
    }

    private TextView label(String s, float sp, int color, boolean bold) {
        return KxMasterLeague.label(a, s, sp, color, bold);
    }

    private View shelf(int[] counts, String[][] types) {
        LinearLayout row = new LinearLayout(a);
        row.setPadding(ui.dp(6), ui.dp(14), ui.dp(6), ui.dp(10));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF2A1A12, 0xFF120C09});
        g.setCornerRadius(ui.dp(4));
        row.setBackground(g);
        for (int k = 0; k < types.length; k++) {
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.addView(new KxIconView(a, "trophy", counts[k] > 0 ? CUP[k % CUP.length] : 0xFF4A4036),
                    new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52)));
            TextView n = label("×" + counts[k],22, counts[k] > 0 ? KxMasterLeague.TXT : KxMasterLeague.MUT, true);
            n.setPadding(0, ui.dp(6), 0, ui.dp(2));
            cell.addView(n);
            TextView l = label(types[k][1], 10.5f, KxMasterLeague.MUT, true);
            l.setGravity(Gravity.CENTER);
            l.setSingleLine(false);
            l.setMaxLines(2);
            cell.addView(l);
            row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(row);
        View ledge = new View(a);
        ledge.setBackgroundColor(0xFF5A3A22);
        box.addView(ledge, new LinearLayout.LayoutParams(-1, ui.dp(5)));
        return box;
    }

    /** Baris ringkasan karier di bawah rak: Karier | Juara liga N | UCL N | ... */
    private View summary(int[] counts, String[][] types) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, ui.dp(2), 0, ui.dp(2));
        TextView tag = label("Karier", 12, KxMasterLeague.TXT, true);
        tag.setGravity(Gravity.CENTER);
        tag.setPadding(ui.dp(10), 0, ui.dp(10), 0);
        tag.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.RED, 4, 0));
        row.addView(tag, new LinearLayout.LayoutParams(-2, ui.dp(26)));
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout items = new LinearLayout(a);
        for (int k = 0; k < types.length; k++) {
            TextView t = label(types[k][1] + " " + counts[k], 12, counts[k] > 0 ? KxMasterLeague.TXT : KxMasterLeague.MUT, false);
            t.setPadding(ui.dp(10), 0, ui.dp(2), 0);
            items.addView(t);
        }
        hs.addView(items);
        row.addView(hs, new LinearLayout.LayoutParams(0, -2, 1f));
        return row;
    }

    private View pastSeasons(JSONArray h) throws JSONException {
        LinearLayout box = panel();
        box.addView(label("Musim-musim lalu", 15, KxMasterLeague.TXT, true), ml.margins(0, 0, 0, 4));
        String[][] types = NativeCareerRepository.TROPHY_TYPES;
        for (int i = h.length() - 1; i >= 0; i--) {
            JSONObject x = h.optJSONObject(i);
            if (x == null) continue;
            View line = new View(a);
            line.setBackgroundColor(KxMasterLeague.LINE);
            box.addView(line, new LinearLayout.LayoutParams(-1, 1));
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, ui.dp(8), 0, ui.dp(8));
            TextView s = label("S" + x.optInt("season"), 15, KxMasterLeague.MUT, true);
            r.addView(s, new LinearLayout.LayoutParams(ui.dp(38), -2));
            r.addView(ml.crest(x.optLong("team"), 26));
            LinearLayout mid = new LinearLayout(a);
            mid.setOrientation(LinearLayout.VERTICAL);
            mid.setPadding(ui.dp(10), 0, 0, 0);
            mid.addView(label("Peringkat " + x.optInt("rank") + " · " + x.optInt("points") + " poin · "
                    + x.optInt("won") + "-" + x.optInt("drawn") + "-" + x.optInt("lost"), 13, KxMasterLeague.TXT, true));
            JSONObject sc = x.optJSONObject("my_scorer");
            mid.addView(label("Gol " + x.optInt("gf") + ":" + x.optInt("ga")
                    + (sc == null ? "" : " · Top skor " + sc.optString("name") + " (" + sc.optInt("n") + ")"), 11.5f, KxMasterLeague.MUT, false));
            r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
            for (int k = 0; k < types.length; k++) {
                boolean on = repo.hasTrophy(x, types[k][0]);
                r.addView(new KxIconView(a, "trophy", on ? CUP[k % CUP.length] : 0xFF2E3036),
                        new LinearLayout.LayoutParams(ui.dp(18), ui.dp(18)));
            }
            box.addView(r);
        }
        if (h.length() == 0) box.addView(label("Belum ada musim yang selesai.", 12.5f, KxMasterLeague.MUT, false));
        return box;
    }
}
