package com.keey.x;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;

/** Detail pemain bergaya Master League: tab Ikhtisar / Rating / Posisi / Skill / Gaya. Hanya membaca save. */
final class KxMlPlayer {
    private static final String[] TABS = {"Ikhtisar", "Rating", "Posisi", "Skill", "Gaya"};
    private static String tab = "Ikhtisar";
    private static int lastIndex = -1;

    private static final String[] RADAR_NAMES = {"Kecepatan", "Tembakan", "Umpan", "Dribel", "Bertahan", "Fisik"};
    private static final int[][] RADAR = {{34, 38}, {20, 37, 14}, {21, 22}, {17, 18, 19}, {15, 24, 25, 26}, {35, 36, 39, 40}};
    private static final String[] GROUP_NAMES = {"Menyerang", "Umpan", "Bertahan", "Fisik", "Kiper"};
    private static final int[][] GROUPS = {
            {14, 18, 17, 19, 20, 23, 27, 28, 37}, {21, 22}, {15, 24, 25, 26}, {34, 38, 36, 35, 39, 40}, {16, 29, 30, 31, 32}};
    static final String[] FIELD = {"LWF", "SS", "CF", "RWF", "LMF", "AMF", "CMF", "RMF", "DMF", "LB", "CB", "RB", "GK"};
    static final float[][] FIELD_XY = {
            {0.78f, 0.15f}, {0.72f, 0.5f}, {0.88f, 0.5f}, {0.78f, 0.85f},
            {0.55f, 0.12f}, {0.58f, 0.5f}, {0.5f, 0.5f}, {0.55f, 0.88f}, {0.4f, 0.5f},
            {0.25f, 0.12f}, {0.25f, 0.5f}, {0.25f, 0.88f}, {0.08f, 0.5f}};

    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final NativeCareerRepository repo;
    private final SeasonData sd;
    private final KxMasterLeague.Actions act;

    KxMlPlayer(KxMasterLeague ml, Activity a, KxUi ui, NativeCareerRepository repo,
               SeasonData sd, KxMasterLeague.Actions act) {
        this.ml = ml; this.a = a; this.ui = ui; this.repo = repo; this.sd = sd; this.act = act;
    }

    private static int param(JSONObject p, int i) { return NativeCareerRepository.param(p, i); }

    private static int avg(JSONObject p, int[] idx) {
        int s = 0;
        for (int i : idx) s += param(p, i);
        return Math.max(0, Math.min(99, Math.round(s / (float) idx.length)));
    }

    private LinearLayout.LayoutParams lp(float w, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w < 0 ? -1 : 0, -2, w < 0 ? 0 : w);
        p.setMargins(ui.dp(l), ui.dp(t), ui.dp(r), ui.dp(b));
        return p;
    }

    private LinearLayout panel(String title, String right) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(12));
        box.setBackground(KxMasterLeague.cardSurface(ui));
        if (title != null) {
            LinearLayout h = new LinearLayout(a);
            h.setGravity(Gravity.CENTER_VERTICAL);
            h.addView(KxMasterLeague.label(a, title, 13, KxMasterLeague.TXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
            if (right != null) h.addView(KxMasterLeague.label(a, right, 11, KxMasterLeague.MUT, false));
            box.addView(h, lp(-1, 0, 0, 0, 8));
        }
        return box;
    }

    private View row2(String k, String v, int vColor) {
        LinearLayout r = new LinearLayout(a);
        r.setPadding(0, ui.dp(4), 0, ui.dp(4));
        r.addView(KxMasterLeague.label(a, k, 12, KxMasterLeague.MUT, false), new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(KxMasterLeague.label(a, v, 12.5f, vColor, true));
        return r;
    }

    /** Panel berdampingan di lanskap; bertumpuk penuh di layar potret agar tidak terjepit. */
    private View columns(float[] weights, View... v) {
        android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
        boolean landscape = dm.widthPixels > dm.heightPixels;
        LinearLayout layout = new LinearLayout(a);
        layout.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        for (int i = 0; i < v.length; i++) {
            LinearLayout.LayoutParams p = landscape
                    ? new LinearLayout.LayoutParams(0, -2, weights[i])
                    : new LinearLayout.LayoutParams(-1, -2);
            if (i > 0) {
                if (landscape) p.leftMargin = ui.dp(8);
                else p.topMargin = ui.dp(8);
            }
            layout.addView(v[i], p);
        }
        return layout;
    }

    View page(final int index) throws JSONException {
        if (index != lastIndex) { tab = "Ikhtisar"; lastIndex = index; }
        final LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(ui.dp(14), ui.dp(8), ui.dp(18), ui.dp(12));

        String name = repo.displayName(index);
        JSONObject p = repo.playerView(index);
        String pos = GameData.positionName(param(p, 0));
        int number = p.optInt("uniform_number", 0);
        try {
            NativeCareerRepository.SquadView sv = repo.squad();
            String card = repo.cardAt(index);
            for (int k = 0; k < sv.list.length(); k++)
                if (card.equals(sv.cardOf(k))) { number = sv.list.getJSONObject(k).optInt("uniform_number", number); break; }
        } catch (Exception ignored) { }

        boolean portrait = a.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
        LinearLayout head = new LinearLayout(a);
        head.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        head.setGravity(portrait ? Gravity.START : Gravity.CENTER_VERTICAL);
        LinearLayout titleLine = new LinearLayout(a);
        titleLine.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = KxMasterLeague.label(a, "‹  Kembali", 13, KxMasterLeague.MUT, true);
        back.setPadding(0, ui.dp(6), ui.dp(12), ui.dp(6));
        back.setOnClickListener(v -> act.refresh());
        titleLine.addView(back);
        titleLine.addView(KxMasterLeague.label(a, "Detail pemain", 20, KxMasterLeague.TXT, true),
                new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(titleLine, new LinearLayout.LayoutParams(-1, -2));
        TextView playerName = KxMasterLeague.label(a, name + (number > 0 ? " · " + number : ""),
                11.5f, KxMasterLeague.MUT, false);
        if (portrait) {
            playerName.setPadding(ui.dp(2), 0, 0, ui.dp(4));
            head.addView(playerName, new LinearLayout.LayoutParams(-1, -2));
        } else {
            titleLine.addView(playerName);
        }
        root.addView(head, lp(-1, 0, 0, 0, 6));

        final FrameLayout body = new FrameLayout(a);
        final View[] tabViews = new View[TABS.length];
        LinearLayout tabRow = new LinearLayout(a);
        for (int i = 0; i < TABS.length; i++) {
            final String t = TABS[i];
            boolean on = t.equals(tab);
            TextView b = KxMasterLeague.label(a, t, 13, on ? KxMasterLeague.TXT : KxMasterLeague.MUT, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(ui.dp(14), 0, ui.dp(14), 0);
            b.setBackground(on ? ui.ripple(KxMasterLeague.rect(ui, KxUi.alpha(KxMasterLeague.BLUE_HI, 0.16f), 3, 0), 3) : null);
            b.setOnClickListener(v -> { tab = t; act.showSub(safePage(index)); });
            tabRow.addView(b, new LinearLayout.LayoutParams(-2, ui.dp(36)));
            tabViews[i] = b;
        }
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(tabRow);
        root.addView(hs, lp(-1, 0, 0, 0, 8));

        View content;
        switch (tab) {
            case "Rating": content = ratingTab(p, pos); break;
            case "Posisi": content = positionTab(p, pos); break;
            case "Skill": content = skillsTab(p); break;
            case "Gaya": content = styleTab(p); break;
            default: content = overviewTab(index, p, name, pos, number);
        }
        root.addView(content);

        TextView edit = KxMasterLeague.whiteButton(a, ui, "Edit pemain");
        edit.setOnClickListener(v -> act.editPlayer(index));
        root.addView(edit, new LinearLayout.LayoutParams(-1, ui.dp(40)));
        ((LinearLayout.LayoutParams) edit.getLayoutParams()).topMargin = ui.dp(12);

        ScrollView s = new ScrollView(a);
        s.setFillViewport(true);
        s.addView(root);
        return s;
    }

    private View safePage(int index) {
        try { return page(index); } catch (Exception e) { act.toast(GameLabels.msg(e)); return new View(a); }
    }

    private int shownSeason;

    /** Baris rating laga pemain dari tabel iml_player_ratings, urut laga. Musim berjalan; bila belum ada laga, musim terakhir yang punya data. */
    private List<JSONArray> seasonRatings(String card) {
        List<JSONArray> all = new java.util.ArrayList<>();
        shownSeason = sd.season();
        try {
            JSONArray rows = repo.ratingRowsIncludingArchives();
            if (rows == null) return all;
            String key = "c" + card;
            int latest = -1;
            for (int i = 0; i < rows.length(); i++) {
                JSONArray r = rows.optJSONArray(i);
                if (r == null || r.optInt(1) > sd.season() || r.optDouble(7, 0) <= 0 || !key.equals(String.valueOf(r.opt(4)))) continue;
                all.add(r);
                latest = Math.max(latest, r.optInt(1));
            }
            if (latest < 0) return all;
            shownSeason = latest;
            List<JSONArray> out = new java.util.ArrayList<>();
            for (JSONArray r : all) if (r.optInt(1) == latest) out.add(r);
            java.util.Collections.sort(out, (x, y) -> x.optInt(2) - y.optInt(2));
            return out;
        } catch (Exception ignored) { }
        return all;
    }

    /** Form pemain (-1..1) dari iml_form_v1; null bila tidak ada. */
    private Double formOf(String card) {
        try {
            JSONObject fm = repo.metaObject("iml_form_v1");
            JSONObject x = fm == null ? null : fm.optJSONObject("x");
            return x != null && x.has(card) ? x.optDouble(card) : null;
        } catch (Exception e) { return null; }
    }

    private View recentRatings(List<JSONArray> rows) {
        int n = Math.min(8, rows.size());
        final double[] v = new double[n];
        final long[] opp = new long[n];
        for (int i = 0; i < n; i++) {
            JSONArray r = rows.get(rows.size() - n + i);
            v[i] = r.optDouble(6, 0);
            opp[i] = r.optLong(5, -1);
        }
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.BOTTOM);
        for (int i = 0; i < n; i++) {
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
            col.addView(KxMasterLeague.label(a, String.format(java.util.Locale.US, "%.1f", v[i]), 10.5f, KxMasterLeague.TXT, true));
            final int c = v[i] >= 7.5 ? KxMasterLeague.GRN : v[i] >= 6.5 ? 0xFFE4B43A : KxMasterLeague.RED;
            View bar = new View(a);
            bar.setBackground(KxMasterLeague.rect(ui, c, 2, 0));
            int h = (int) (ui.dp(70) * Math.max(0.15, Math.min(1.0, (v[i] - 4.0) / 6.0)));
            col.addView(bar, new LinearLayout.LayoutParams(ui.dp(16), h));
            if (opp[i] > 0) col.addView(ml.crest(opp[i], 16), lp(-1, 0, 4, 0, 0));
            row.addView(col, new LinearLayout.LayoutParams(0, ui.dp(120), 1f));
        }
        return row;
    }

    // ------------------------------------------------------------------ Ikhtisar

    private View overviewTab(int index, JSONObject p, String name, String pos, int number) throws JSONException {
        String card = repo.cardAt(index);
        int ovr = p.optInt("_overall", 0);

        LinearLayout prof = panel(null, null);
        prof.setGravity(Gravity.CENTER_HORIZONTAL);
        PlayerPhotoView ph = new PlayerPhotoView(a);
        ph.setPlayer(name, pos);
        // Provider identity first: setCard() starts asynchronous lookup immediately.
        ph.setPesdbCard(p.optString("_pesdb_card_id", ""));
        ph.setCard(card);
        FrameLayout pic = new FrameLayout(a);
        pic.setBackground(KxMasterLeague.rect(ui, KxUi.mix(KxMasterLeague.BLUE, KxMasterLeague.PANEL, 0.5f), 48, 0));
        pic.addView(ph, new FrameLayout.LayoutParams(ui.dp(96), ui.dp(96)));
        prof.addView(pic, new LinearLayout.LayoutParams(ui.dp(96), ui.dp(96)));
        TextView nm = KxMasterLeague.label(a, name, 16, KxMasterLeague.TXT, true);
        nm.setGravity(Gravity.CENTER);
        prof.addView(nm, lp(-1, 0, 8, 0, 4));
        TextView sub = KxMasterLeague.label(a, pos + "  ·  " + ovr + (number > 0 ? "  ·  #" + number : ""), 13, KxMasterLeague.YEL, true);
        sub.setGravity(Gravity.CENTER);
        prof.addView(sub, lp(-1, 0, 0, 0, 8));
        String foot = param(p, 43) == 1 ? "Kaki kiri" : "Kaki kanan";
        prof.addView(row2("Usia", NativeCareerRepository.age(p) + " th", KxMasterLeague.TXT));
        prof.addView(row2("Kaki dominan", foot, KxMasterLeague.TXT));
        prof.addView(row2("Tinggi / berat", param(p, 47) + " cm · " + param(p, 48) + " kg", KxMasterLeague.TXT));
        String nat = GameData.nationName(p.optInt("_nation_id", 0));
        if (nat != null && !nat.isEmpty() && !"-".equals(nat)) prof.addView(row2("Negara", nat, KxMasterLeague.TXT));
        prof.addView(row2("Status skuad", squadStatus(card), KxMasterLeague.TXT));

        LinearLayout rad = panel("Radar rating", "Enam atribut · maks 99");
        rad.addView(radarView(p), new LinearLayout.LayoutParams(-1, ui.dp(210)));
        StringBuilder best = new StringBuilder();
        int[] order = bestOrder(p);
        for (int k = 0; k < 3; k++) best.append(k > 0 ? "  ·  " : "").append(RADAR_NAMES[order[k]]).append(' ').append(avg(p, RADAR[order[k]]));
        rad.addView(KxMasterLeague.label(a, "Terbaik: " + best, 11.5f, KxMasterLeague.MUT, false), lp(-1, 0, 6, 0, 0));

        LinearLayout right = new LinearLayout(a);
        right.setOrientation(LinearLayout.VERTICAL);
        boolean inj = repo.isInjured(card);
        int fatigue = repo.fatigue(card);
        LinearLayout cond = panel("Kondisi", null);
        cond.addView(row2("Cedera", inj ? "Cedera" : "Tidak ada", inj ? KxMasterLeague.RED : KxMasterLeague.GRN));
        cond.addView(row2("Kebugaran", Math.max(0, 100 - fatigue) + "%", fatigue > 60 ? KxMasterLeague.RED : KxMasterLeague.TXT));
        Double form = formOf(card);
        if (form != null) cond.addView(row2("Form", form >= 0.3 ? "Positif" : form <= -0.3 ? "Negatif" : "Netral",
                form >= 0.3 ? KxMasterLeague.GRN : form <= -0.3 ? KxMasterLeague.RED : KxMasterLeague.TXT));
        List<JSONArray> rr = seasonRatings(card);
        int apps = rr.size(), goals = 0, assists = 0, motm = 0;
        double sum = 0;
        for (JSONArray r : rr) {
            goals += r.optInt(9); assists += r.optInt(10); sum += r.optDouble(6, 0);
            if (r.optInt(14) == 1) motm++;
        }
        LinearLayout seas = panel(shownSeason == sd.season() ? "Musim ini" : "Musim " + shownSeason, apps + " laga");
        seas.addView(row2("Gol", String.valueOf(goals), KxMasterLeague.TXT));
        seas.addView(row2("Assist", String.valueOf(assists), KxMasterLeague.TXT));
        seas.addView(row2("Gol per laga", apps == 0 ? "-" : String.format(java.util.Locale.US, "%.2f", goals / (double) apps), KxMasterLeague.TXT));
        seas.addView(row2("Rating rata-rata", apps == 0 ? "-" : String.format(java.util.Locale.US, "%.1f", sum / apps), KxMasterLeague.YEL));
        if (motm > 0) seas.addView(row2("Pemain terbaik laga", motm + "x", KxMasterLeague.TXT));
        LinearLayout recent = panel("Rating terbaru", rr.isEmpty() ? null : apps + " laga");
        if (rr.isEmpty()) recent.addView(KxMasterLeague.label(a, "Belum ada rating laga musim ini.", 12, KxMasterLeague.MUT, false));
        else recent.addView(recentRatings(rr));
        LinearLayout con = panel("Kontrak", null);
        JSONObject ct = p.optJSONObject("_iml_contract");
        JSONObject rec = repo.worldRecord(card);
        con.addView(row2("Nilai pasar", rec != null && rec.has("value") ? KxUi.moneyM(rec.optDouble("value")) : "-", KxMasterLeague.YEL));
        con.addView(row2("Gaji", ct == null ? "-" : KxUi.moneyK(ct.optInt("wage")) + "/mg", KxMasterLeague.TXT));
        int until = ct == null ? 0 : ct.optInt("until");
        con.addView(row2("Kontrak sampai", until > 0 ? sd.seasonEndYear(until) + ".06" : "-", KxMasterLeague.TXT));
        right.addView(cond, lp(-1, 0, 0, 0, 8));
        right.addView(seas, lp(-1, 0, 0, 0, 8));
        right.addView(con, lp(-1, 0, 0, 0, 0));
        LinearLayout mid = new LinearLayout(a);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.addView(rad, lp(-1, 0, 0, 0, 8));
        mid.addView(recent, lp(-1, 0, 0, 0, 0));
        return columns(new float[]{1f, 1.5f, 1.2f}, prof, mid, right);
    }

    private String squadStatus(String card) {
        try {
            NativeCareerRepository.SquadView sv = repo.squad();
            for (int k = 0; k < sv.list.length(); k++) {
                if (!card.equals(sv.cardOf(k))) continue;
                int slot = sv.slotOf(k);
                return slot < 11 ? "Starter" : slot < 24 ? "Cadangan" : "Reserve";
            }
        } catch (Exception ignored) { }
        return "Reserve";
    }

    private int[] bestOrder(JSONObject p) {
        Integer[] o = {0, 1, 2, 3, 4, 5};
        final int[] v = new int[6];
        for (int i = 0; i < 6; i++) v[i] = avg(p, RADAR[i]);
        java.util.Arrays.sort(o, (x, y) -> v[y] - v[x]);
        return new int[]{o[0], o[1], o[2]};
    }

    private View radarView(JSONObject p) {
        final int[] vals = new int[6];
        for (int i = 0; i < 6; i++) vals[i] = avg(p, RADAR[i]);
        return new View(a) {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                super.onDraw(c);
                float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(getWidth(), getHeight()) * 0.33f;
                for (int ring = 1; ring <= 4; ring++) {
                    Path path = new Path();
                    for (int i = 0; i < 6; i++) {
                        double ang = -Math.PI / 2 + i * Math.PI / 3;
                        float x = cx + (float) Math.cos(ang) * r * ring / 4, y = cy + (float) Math.sin(ang) * r * ring / 4;
                        if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                    }
                    path.close();
                    paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(ui.dp(1)); paint.setColor(KxMasterLeague.LINE);
                    c.drawPath(path, paint);
                }
                Path poly = new Path();
                for (int i = 0; i < 6; i++) {
                    double ang = -Math.PI / 2 + i * Math.PI / 3;
                    float f = Math.max(0, Math.min(99, vals[i])) / 99f;
                    float x = cx + (float) Math.cos(ang) * r * f, y = cy + (float) Math.sin(ang) * r * f;
                    if (i == 0) poly.moveTo(x, y); else poly.lineTo(x, y);
                }
                poly.close();
                paint.setStyle(Paint.Style.FILL); paint.setColor(KxUi.alpha(KxMasterLeague.RED, 0.28f)); c.drawPath(poly, paint);
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(ui.dp(2)); paint.setColor(KxMasterLeague.RED); c.drawPath(poly, paint);
                paint.setStyle(Paint.Style.FILL); paint.setTextSize(ui.dp(10.5f)); paint.setTextAlign(Paint.Align.CENTER);
                for (int i = 0; i < 6; i++) {
                    double ang = -Math.PI / 2 + i * Math.PI / 3;
                    float x = cx + (float) Math.cos(ang) * (r + ui.dp(22)), y = cy + (float) Math.sin(ang) * (r + ui.dp(18)) + ui.dp(4);
                    paint.setColor(KxMasterLeague.MUT);
                    c.drawText(RADAR_NAMES[i], x, y, paint);
                    paint.setColor(KxMasterLeague.valueColor(vals[i]));
                    c.drawText(String.valueOf(vals[i]), x, y + ui.dp(12), paint);
                }
            }
        };
    }

    // ------------------------------------------------------------------ Rating

    private View ratingTab(JSONObject p, String pos) {
        LinearLayout rad = panel("Radar rating", "Enam atribut · maks 99");
        rad.addView(radarView(p), new LinearLayout.LayoutParams(-1, ui.dp(240)));
        LinearLayout groups = new LinearLayout(a);
        groups.setOrientation(LinearLayout.VERTICAL);
        boolean gk = "GK".equals(pos);
        android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
        boolean landscape = dm.widthPixels > dm.heightPixels;
        int perRow = landscape ? 2 : 1;
        int shown = 0;
        LinearLayout pair = null;
        for (int gi = 0; gi < GROUPS.length; gi++) {
            if (gi == 4 && !gk) continue;
            if (gi < 4 && gk && gi != 3) continue;
            LinearLayout g = panel(GROUP_NAMES[gi], String.valueOf(avg(p, GROUPS[gi])));
            for (int idx : GROUPS[gi]) g.addView(attrBar(KxMasterLeague.attrLabel(idx), param(p, idx)));
            if (shown % perRow == 0) { pair = new LinearLayout(a); pair.setOrientation(LinearLayout.HORIZONTAL); groups.addView(pair, lp(-1, 0, 0, 0, 8)); }
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1f);
            if (shown % perRow > 0) l.leftMargin = ui.dp(8);
            pair.addView(g, l);
            shown++;
        }
        if (!landscape && pair != null && shown % 2 == 1) {
            pair.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        }
        return columns(new float[]{1f, 2.2f}, rad, groups);
    }

    private View attrBar(String label, int v) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, ui.dp(3), 0, ui.dp(3));
        TextView l = KxMasterLeague.label(a, label, 11.5f, KxUi.mix(KxMasterLeague.TXT, KxMasterLeague.MUT, 0.4f), false);
        l.setSingleLine(true);
        r.addView(l, new LinearLayout.LayoutParams(0, -2, 1.3f));
        final int val = Math.max(0, Math.min(99, v));
        final int col = KxMasterLeague.valueColor(val);
        View bar = new View(a) {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float h = ui.dp(5), y = getHeight() / 2f - h / 2;
                paint.setColor(KxUi.alpha(KxMasterLeague.TXT, 0.10f));
                c.drawRoundRect(new RectF(0, y, getWidth(), y + h), h / 2, h / 2, paint);
                paint.setColor(col);
                c.drawRoundRect(new RectF(0, y, getWidth() * val / 99f, y + h), h / 2, h / 2, paint);
            }
        };
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, ui.dp(14), 1.4f);
        bp.leftMargin = ui.dp(6);
        r.addView(bar, bp);
        TextView t = KxMasterLeague.label(a, String.valueOf(v), 12, col, true);
        t.setGravity(Gravity.END);
        r.addView(t, new LinearLayout.LayoutParams(ui.dp(30), -2));
        return r;
    }

    // ------------------------------------------------------------------ Posisi

    private View positionTab(final JSONObject p, final String registered) {
        LinearLayout fit = panel("Kecocokan posisi", "Posisi terdaftar " + registered);
        final int[] fits = new int[FIELD.length];
        for (int i = 0; i < FIELD.length; i++) {
            Integer idx = GameData.POS_FIT_INDEX.get(FIELD[i]);
            fits[i] = idx == null ? 0 : param(p, idx);
        }
        View pitch = new View(a) {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight();
                RectF b = new RectF(ui.dp(4), ui.dp(4), w - ui.dp(4), h - ui.dp(4));
                paint.setStyle(Paint.Style.FILL); paint.setColor(KxUi.alpha(KxMasterLeague.GRN, 0.10f));
                c.drawRoundRect(b, ui.dp(6), ui.dp(6), paint);
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(ui.dp(1)); paint.setColor(KxUi.alpha(KxMasterLeague.TXT, 0.35f));
                c.drawRect(b, paint);
                c.drawLine(b.centerX(), b.top, b.centerX(), b.bottom, paint);
                c.drawCircle(b.centerX(), b.centerY(), ui.dp(24), paint);
                c.drawRect(b.left, b.centerY() - ui.dp(36), b.left + ui.dp(28), b.centerY() + ui.dp(36), paint);
                c.drawRect(b.right - ui.dp(28), b.centerY() - ui.dp(36), b.right, b.centerY() + ui.dp(36), paint);
                paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(ui.dp(10));
                for (int i = 0; i < FIELD.length; i++) {
                    float x = b.left + b.width() * FIELD_XY[i][0], y = b.top + b.height() * FIELD_XY[i][1];
                    boolean reg = FIELD[i].equals(registered);
                    int col = reg ? KxMasterLeague.RED : fits[i] >= 2 ? KxMasterLeague.GRN : fits[i] == 1 ? KxUi.alpha(KxMasterLeague.GRN, 0.45f) : KxUi.alpha(KxMasterLeague.TXT, 0.12f);
                    RectF chip = new RectF(x - ui.dp(17), y - ui.dp(10), x + ui.dp(17), y + ui.dp(10));
                    paint.setStyle(Paint.Style.FILL); paint.setColor(col);
                    c.drawRoundRect(chip, ui.dp(4), ui.dp(4), paint);
                    paint.setColor(reg || fits[i] >= 2 ? 0xFFFFFFFF : KxMasterLeague.MUT);
                    c.drawText(FIELD[i], x, y + ui.dp(3.5f), paint);
                }
            }
        };
        fit.addView(pitch, new LinearLayout.LayoutParams(-1, ui.dp(230)));
        fit.addView(KxMasterLeague.label(a, "Merah: posisi terdaftar · hijau: alami · hijau pudar: bisa dimainkan · abu: kurang cocok", 10.5f, KxMasterLeague.MUT, false), lp(-1, 0, 8, 0, 0));

        LinearLayout list = panel("Posisi yang bisa dimainkan", null);
        list.addView(row2("Posisi terdaftar", registered, KxMasterLeague.RED));
        StringBuilder nat = new StringBuilder(), play = new StringBuilder();
        for (int i = 0; i < FIELD.length; i++) {
            if (FIELD[i].equals(registered)) continue;
            if (fits[i] >= 2) nat.append(nat.length() > 0 ? ", " : "").append(FIELD[i]);
            else if (fits[i] == 1) play.append(play.length() > 0 ? ", " : "").append(FIELD[i]);
        }
        list.addView(row2("Alami", nat.length() == 0 ? "-" : nat.toString(), KxMasterLeague.GRN));
        list.addView(row2("Bisa dimainkan", play.length() == 0 ? "-" : play.toString(), KxMasterLeague.TXT));
        list.addView(KxMasterLeague.label(a, "Atribut berfungsi penuh di posisi alami; di posisi lain nilainya turun sedikit, dan di posisi yang kurang cocok turun jauh.", 11, KxMasterLeague.MUT, false), lp(-1, 0, 8, 0, 0));
        return columns(new float[]{2.2f, 1f}, fit, list);
    }

    // ------------------------------------------------------------------ Skill

    private View skillsTab(JSONObject p) {
        List<Integer> additionalIds = AdditionalSkillIds.read(p);
        List<String> nativeSkills = NativeCareerRepository.skills(p);
        int filled = additionalIds.size();
        LinearLayout box = panel("5 slot additional_skill_id", filled + "/5 terisi");

        android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
        int per = dm.widthPixels > dm.heightPixels ? 5 : 2;
        LinearLayout row = null;
        for (int slot = 0; slot < AdditionalSkillIds.SLOT_COUNT; slot++) {
            if (slot % per == 0) {
                row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                box.addView(row, lp(-1, 0, 0, 0, 8));
            }
            boolean filledSlot = slot < additionalIds.size();
            int id = filledSlot ? additionalIds.get(slot) : 0;
            String name = filledSlot ? AdditionalSkillIds.displayName(id) : "Kosong";

            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_VERTICAL);
            cell.setPadding(ui.dp(10), ui.dp(9), ui.dp(10), ui.dp(9));
            cell.setBackground(KxMasterLeague.rect(ui,
                    KxMasterLeague.panel2A(filledSlot ? 0.94f : 0.52f), 3,
                    filledSlot ? KxMasterLeague.BLUE_HI : KxMasterLeague.LINE));

            TextView index = KxMasterLeague.label(a, "SLOT " + (slot + 1),
                    9.5f, filledSlot ? KxMasterLeague.BLUE_HI : KxMasterLeague.MUT, true);
            cell.addView(index);
            TextView skill = KxMasterLeague.label(a, name, 12,
                    filledSlot ? KxMasterLeague.TXT : KxMasterLeague.MUT, filledSlot);
            skill.setMaxLines(2);
            skill.setPadding(0, ui.dp(4), 0, 0);
            cell.addView(skill);
            if (filledSlot) {
                String status = AdditionalSkillIds.hasGameplayMapping(id)
                        ? "Tersinkron ke mesin" : "Disimpan · efek belum dipetakan";
                cell.addView(KxMasterLeague.label(a, status, 9.5f,
                        AdditionalSkillIds.hasGameplayMapping(id)
                                ? KxMasterLeague.GRN : KxMasterLeague.MUT, false),
                        lp(-1, 0, 4, 0, 0));
            }

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
            if (slot % per > 0) params.leftMargin = ui.dp(7);
            row.addView(cell, params);
        }
        if (AdditionalSkillIds.SLOT_COUNT % per != 0 && row != null) {
            for (int i = AdditionalSkillIds.SLOT_COUNT % per; i < per; i++) {
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, 1, 1f);
                if (i > 0) params.leftMargin = ui.dp(7);
                row.addView(new View(a), params);
            }
        }

        int unmapped = AdditionalSkillIds.unmappedCount(p);
        if (unmapped > 0) {
            box.addView(KxMasterLeague.label(a,
                    unmapped + " ID tersimpan belum memiliki pemetaan gameplay yang terverifikasi. Data tidak dihapus.",
                    10.5f, KxMasterLeague.MUT, false), lp(-1, 0, 6, 0, 0));
        }

        if (!nativeSkills.isEmpty()) {
            LinearLayout nativeBox = panel("Skill pemain tersinkron", nativeSkills.size() + " skill");
            LinearLayout nativeRow = null;
            for (int i = 0; i < nativeSkills.size(); i++) {
                if (i % per == 0) {
                    nativeRow = new LinearLayout(a);
                    nativeRow.setOrientation(LinearLayout.HORIZONTAL);
                    nativeBox.addView(nativeRow, lp(-1, 0, 0, 0, 6));
                }
                TextView chip = KxMasterLeague.label(a, GameData.skillName(nativeSkills.get(i)),
                        11.5f, KxMasterLeague.TXT, true);
                chip.setPadding(ui.dp(9), ui.dp(7), ui.dp(9), ui.dp(7));
                chip.setBackground(KxMasterLeague.rect(ui,
                        KxMasterLeague.panel2A(0.9f), 3, KxMasterLeague.LINE));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
                if (i % per > 0) params.leftMargin = ui.dp(7);
                nativeRow.addView(chip, params);
            }
            if (nativeSkills.size() % per != 0 && nativeRow != null) {
                for (int i = nativeSkills.size() % per; i < per; i++) {
                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, 1, 1f);
                    if (i > 0) params.leftMargin = ui.dp(7);
                    nativeRow.addView(new View(a), params);
                }
            }
            box.addView(nativeBox, lp(-1, 0, 8, 0, 0));
        }
        return box;
    }

    // ------------------------------------------------------------------ Gaya

    private View styleTab(JSONObject p) {
        JSONArray styles = p.optJSONArray("play_style");
        int attackId = styles == null ? 0 : styles.optInt(0, 0);
        int defenceId = styles == null ? 0 : styles.optInt(1, 0);
        String attackName = GameData.PLAY_STYLE_ATTACK.get(attackId);
        String defenceName = GameData.PLAY_STYLE_DEFENCE.get(defenceId);

        LinearLayout box = panel("Gaya bermain", null);
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        addStyleCard(row, "MENYERANG", attackId,
                attackName == null ? "Tidak tersedia" : Lang.t(attackName), false);
        addStyleCard(row, "BERTAHAN", defenceId,
                defenceName == null ? "Tidak tersedia" : Lang.t(defenceName), true);
        box.addView(row);
        return box;
    }

    private void addStyleCard(LinearLayout row, String heading, int id,
            String value, boolean second) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(ui.dp(11), ui.dp(10), ui.dp(11), ui.dp(11));
        card.setBackground(KxMasterLeague.rect(ui,
                KxMasterLeague.panel2A(0.92f), 3, KxMasterLeague.LINE));
        TextView title = KxMasterLeague.label(a, heading, 9.5f,
                KxMasterLeague.MUT, true);
        card.addView(title);
        TextView name = KxMasterLeague.label(a, value, 14,
                KxMasterLeague.TXT, true);
        name.setMaxLines(2);
        name.setPadding(0, ui.dp(5), 0, 0);
        card.addView(name);
        card.addView(KxMasterLeague.label(a, "ID " + id, 10,
                KxMasterLeague.BLUE_HI, true), lp(-1, 0, 6, 0, 0));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
        if (second) params.leftMargin = ui.dp(8);
        row.addView(card, params);
    }
}
