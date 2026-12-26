package com.keey.x;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Halaman Keuangan dan Musim bergaya Master League. Hanya membaca save, tidak mengubahnya. */
final class KxMlPages {
    static final String[] FIN_TABS = {"Ikhtisar", "Gaji", "Sponsor", "Riwayat"};
    private static final String[] SEASON_TABS = {"Ringkasan", "Statistik", "Liga lain", "Eropa", "Riwayat"};
    static String finTab = "Ikhtisar";
    private static final int MIN_RATED_APPS = 5;
    private static String seasonTab = "Ringkasan", euroSel;
    private static long leagueSel = -1;

    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final NativeCareerRepository repo;
    private final SeasonData sd;
    private final KxMasterLeague.Actions act;

    KxMlPages(KxMasterLeague ml, Activity a, KxUi ui, NativeCareerRepository repo,
              SeasonData sd, KxMasterLeague.Actions act) {
        this.ml = ml;
        this.a = a;
        this.ui = ui;
        this.repo = repo;
        this.sd = sd;
        this.act = act;
    }

    // ------------------------------------------------------------------ Keuangan

    View finance() throws JSONException {
        LinearLayout p = ml.pageBox();
        p.addView(ml.title("Keuangan"));
        JSONObject f = repo.metaObject("iml_finance_v1");
        if ("Gaji".equals(finTab)) wages(p);
        else if ("Sponsor".equals(finTab)) sponsors(p, f);
        else if ("Riwayat".equals(finTab)) ledger(p, f);
        else overview(p, f);
        return ml.scroll(p);
    }

    // ------------------------------------------------------------------ Pemain & Kontrak

    private static String plTab = "Daftar", plFilter = "Semua", plSort = "Rating", ctSort = "Usia";

    private static final class Col {
        final String head; final float w; final int grav; final boolean landOnly;
        Col(String head, float w, int grav, boolean landOnly) { this.head = head; this.w = w; this.grav = grav; this.landOnly = landOnly; }
    }

    private LinearLayout tableRow(Col[] cols, View[] cells, boolean header) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(ui.dp(8), ui.dp(header ? 4 : 6), ui.dp(8), ui.dp(header ? 4 : 6));
        // Treat narrow landscape phones like compact layouts too; tables keep a stable
        // minimum width and scroll horizontally instead of squeezing/overlapping columns.
        float density = a.getResources().getDisplayMetrics().density;
        boolean portrait = a.getResources().getDisplayMetrics().widthPixels / Math.max(0.1f, density) < 620f;
        if (portrait) r.setMinimumWidth(ui.dp(560));
        for (int i = 0; i < cols.length; i++) {
            View v = cells[i];
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, cols[i].w);
            if (v instanceof TextView) ((TextView) v).setGravity(cols[i].grav | Gravity.CENTER_VERTICAL);
            r.addView(v, lp);
        }
        return r;
    }

    private View table(Col[] cols, List<View[]> rows, List<View.OnClickListener> clicks) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.9f), 4, KxMasterLeague.LINE));
        // Column visibility follows the actual usable width, not only orientation.
        float density = a.getResources().getDisplayMetrics().density;
        boolean portrait = a.getResources().getDisplayMetrics().widthPixels / Math.max(0.1f, density) < 620f;
        List<Integer> visible = new ArrayList<>();
        for (int i = 0; i < cols.length; i++) if (!portrait || !cols[i].landOnly) visible.add(i);
        Col[] shownCols = new Col[visible.size()];
        for (int i = 0; i < visible.size(); i++) shownCols[i] = cols[visible.get(i)];
        View[] hs = new View[shownCols.length];
        for (int i = 0; i < shownCols.length; i++) hs[i] = KxMasterLeague.label(a, shownCols[i].head, 11, KxMasterLeague.MUT, true);
        box.addView(tableRow(shownCols, hs, true));
        for (int k = 0; k < rows.size(); k++) {
            View line = new View(a);
            line.setBackgroundColor(KxMasterLeague.LINE);
            box.addView(line, new LinearLayout.LayoutParams(-1, 1));
            View[] source = rows.get(k), shown = new View[visible.size()];
            for (int i = 0; i < visible.size(); i++) shown[i] = source[visible.get(i)];
            LinearLayout r = tableRow(shownCols, shown, false);
            if (clicks.get(k) != null) {
                r.setBackground(ui.ripple(new android.graphics.drawable.ColorDrawable(0x00000000), 0));
                r.setOnClickListener(clicks.get(k));
            }
            box.addView(r);
        }
        if (portrait) {
            HorizontalScrollView horizontal = new HorizontalScrollView(a);
            horizontal.setHorizontalScrollBarEnabled(false);
            horizontal.setFillViewport(false);
            horizontal.addView(box, new FrameLayout.LayoutParams(-2, -2));
            return horizontal;
        }
        return box;
    }

    private TextView cellText(String s, int color, boolean bold) {
        TextView t = KxMasterLeague.label(a, s, 13, color, bold);
        t.setSingleLine(true);
        return t;
    }

    private View ratingTile(int ovr) {
        TextView t = KxMasterLeague.label(a, String.valueOf(ovr), 15, 0xFF2A2108, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(KxMasterLeague.rect(ui, 0xFFE2BE55, 2, 0));
        LinearLayout box = new LinearLayout(a);
        box.setGravity(Gravity.CENTER);
        box.addView(t, new LinearLayout.LayoutParams(ui.dp(42), ui.dp(30)));
        return box;
    }

    private View posChip(String pos) {
        int c;
        switch (KxMasterLeague.groupOf(pos)) {
            case "GK": c = 0xFFE4B43A; break;
            case "DF": c = 0xFF4FA3FF; break;
            case "FW": c = 0xFFFF6B7A; break;
            default: c = 0xFF39D98A;
        }
        TextView t = KxMasterLeague.label(a, pos, 11.5f, c, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(KxMasterLeague.rect(ui, KxUi.alpha(c, 0.18f), 2, 0));
        LinearLayout box = new LinearLayout(a);
        box.setGravity(Gravity.CENTER);
        box.addView(t, new LinearLayout.LayoutParams(ui.dp(46), ui.dp(24)));
        return box;
    }

    private View nameCell(int i, String name, String pos, boolean injured) throws JSONException {
        LinearLayout c = new LinearLayout(a);
        c.setGravity(Gravity.CENTER_VERTICAL);
        PlayerPhotoView ph = new PlayerPhotoView(a);
        ph.setPlayer(name, pos);
        ph.setCard(repo.cardAt(i));
        FrameLayout pic = new FrameLayout(a);
        pic.setBackground(KxMasterLeague.rect(ui, KxUi.mix(KxMasterLeague.BLUE, KxMasterLeague.PANEL, 0.5f), 18, 0));
        pic.addView(ph, new FrameLayout.LayoutParams(ui.dp(34), ui.dp(34)));
        c.addView(pic, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34)));
        TextView t = KxMasterLeague.label(a, name + (injured ? "  ✚" : ""), 13.5f, KxMasterLeague.TXT, true);
        t.setSingleLine(true);
        t.setPadding(ui.dp(8), 0, 0, 0);
        c.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        return c;
    }

    private View chipBar(String[] items, String cur, java.util.function.Consumer<String> pick) {
        LinearLayout row = new LinearLayout(a);
        for (String t : items) {
            boolean on = t.equals(cur);
            TextView b = KxMasterLeague.label(a, t, 12, on ? KxMasterLeague.INK : KxMasterLeague.TXT, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(ui.dp(12), 0, ui.dp(12), 0);
            b.setBackground(ui.ripple(KxMasterLeague.rect(ui, on ? KxMasterLeague.CARD_HI : KxMasterLeague.panelA(0.6f), 4, on ? 0 : KxMasterLeague.LINE), 4));
            b.setOnClickListener(v -> pick.accept(t));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, ui.dp(30));
            lp.rightMargin = ui.dp(6);
            row.addView(b, lp);
        }
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(row);
        return hs;
    }

    private int numberOf(NativeCareerRepository.SquadView sv, String card) {
        if (sv == null) return -1;
        try {
            for (int k = 0; k < sv.list.length(); k++)
                if (card.equals(sv.cardOf(k))) return sv.list.optJSONObject(k).optInt("uniform_number", -1);
        } catch (Exception ignored) { }
        return -1;
    }

    private String statusOf(NativeCareerRepository.SquadView sv, String card) {
        if (sv == null) return "Reserve";
        try {
            for (int k = 0; k < sv.list.length(); k++) {
                if (!card.equals(sv.cardOf(k))) continue;
                int slot = sv.slotOf(k);
                return slot < 11 ? "Starter" : slot < 24 ? "Cadangan" : "Reserve";
            }
        } catch (Exception ignored) { }
        return "Reserve";
    }

    View players() throws JSONException {
        LinearLayout p = ml.pageBox();
        int injuredCount = 0;
        for (int i = 0; i < repo.playerCount(); i++) if (repo.isInjured(repo.cardAt(i))) injuredCount++;
        String[] tabs = {"Daftar", injuredCount > 0 ? "Cedera (" + injuredCount + ")" : "Cedera"};
        String cur = "Daftar".equals(plTab) ? tabs[0] : tabs[1];
        p.addView(ml.subTabs(tabs, cur, t -> { plTab = t.startsWith("Cedera") ? "Cedera" : "Daftar"; act.refresh(); }), ml.margins(0, 0, 0, 10));
        boolean inj = "Cedera".equals(plTab);
        NativeCareerRepository.SquadView sv = null;
        try { sv = repo.squad(); } catch (JSONException ignored) { }

        List<Object[]> items = new ArrayList<>();
        for (int i = 0; i < repo.playerCount(); i++) {
            JSONObject pl = repo.playerView(i);
            String card = repo.cardAt(i);
            boolean hurt = repo.isInjured(card);
            if (inj != hurt && inj) continue;
            String pos = GameData.positionName(NativeCareerRepository.param(pl, 0));
            if (!inj && !"Semua".equals(plFilter) && !GameLabels.group(pos).equals(plFilter)) continue;
            JSONObject ct = pl.optJSONObject("_iml_contract");
            items.add(new Object[]{i, pl, pos, ct == null ? 0 : ct.optInt("wage"), ct == null ? 9999 : ct.optInt("until", 9999), repo.fatigue(card), hurt});
        }
        final String sort = plSort;
        Collections.sort(items, (x, y) -> {
            JSONObject px = (JSONObject) x[1], py = (JSONObject) y[1];
            switch (sort) {
                case "Usia": return NativeCareerRepository.age(px) - NativeCareerRepository.age(py);
                case "Posisi": return GameData.positionId((String) x[2]) - GameData.positionId((String) y[2]);
                case "Gaji": return (Integer) y[3] - (Integer) x[3];
                case "Habis": return (Integer) x[4] - (Integer) y[4];
                case "Kelelahan": return (Integer) y[5] - (Integer) x[5];
                default: return py.optInt("_overall") - px.optInt("_overall");
            }
        });

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(KxMasterLeague.label(a, inj ? "Pemain cedera" : "Semua pemain", 14, KxMasterLeague.TXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(KxMasterLeague.label(a, items.size() + " pemain", 12, KxMasterLeague.MUT, false));
        p.addView(head, ml.margins(0, 0, 0, 8));
        if (!inj) p.addView(chipBar(new String[]{"Semua", "GK", "DF", "MF", "FW"}, plFilter, t -> { plFilter = t; act.refresh(); }), ml.margins(0, 0, 0, 6));
        p.addView(chipBar(new String[]{"Rating", "Usia", "Posisi", "Gaji", "Habis", "Kelelahan"}, plSort, t -> { plSort = t; act.refresh(); }), ml.margins(0, 0, 0, 10));

        if (items.isEmpty()) {
            p.addView(ml.emptyPanel(inj ? "Tidak ada pemain cedera" : "Tidak ada pemain"));
            return ml.scroll(p);
        }
        Col[] cols = {
                new Col("No.", 0.7f, Gravity.CENTER, false), new Col("Posisi", 0.9f, Gravity.CENTER, false),
                new Col("Pemain", 3.2f, Gravity.START, false), new Col("Rating", 1f, Gravity.CENTER, false),
                new Col("Level", 1f, Gravity.CENTER, true), new Col("Main", 0.8f, Gravity.CENTER, true),
                new Col("Gol", 0.7f, Gravity.CENTER, true), new Col("Assist", 0.8f, Gravity.CENTER, true),
                new Col("Status", 1.1f, Gravity.CENTER, true), new Col("", 1.2f, Gravity.CENTER, false)};
        List<View[]> rows = new ArrayList<>();
        List<View.OnClickListener> clicks = new ArrayList<>();
        for (Object[] r : items) {
            final int i = (Integer) r[0];
            JSONObject pl = (JSONObject) r[1];
            String pos = (String) r[2];
            String card = repo.cardAt(i);
            int num = numberOf(sv, card);
            JSONObject lv = pl.optJSONObject("level_info");
            String status = (Boolean) r[6] ? "Cedera" : statusOf(sv, card);
            int stColor = "Starter".equals(status) ? KxMasterLeague.TXT : "Cedera".equals(status) ? KxMasterLeague.RED : KxMasterLeague.MUT;
            TextView sell = KxMasterLeague.blueButton(a, ui, "Jual", false);
            sell.setOnClickListener(v -> sellPlayer(card, repo_name(i)));
            rows.add(new View[]{
                    cellText(num > 0 ? String.valueOf(num) : "–", KxMasterLeague.TXT, true), posChip(pos),
                    nameCell(i, repo.displayName(i), pos, (Boolean) r[6]), ratingTile(pl.optInt("_overall")),
                    cellText(lv == null ? "-" : lv.optInt("level") + "/" + lv.optInt("level_limit"), KxMasterLeague.MUT, false),
                    cellText(String.valueOf(pl.optInt("games")), KxMasterLeague.TXT, false),
                    cellText(String.valueOf(pl.optInt("goal")), KxMasterLeague.TXT, false),
                    cellText(String.valueOf(pl.optInt("assist")), KxMasterLeague.TXT, false),
                    cellText(status, stColor, "Starter".equals(status)), sell});
            clicks.add(v -> ml.showDetail(i));
        }
        p.addView(table(cols, rows, clicks));
        return ml.scroll(p);
    }

    private String repo_name(int i) {
        try { return repo.displayName(i); } catch (Exception e) { return "Pemain"; }
    }

    private void sellPlayer(String card, String name) {
        try {
            NativeTransferRepository tr = new NativeTransferRepository(act.doc());
            JSONArray own = tr.listClubPlayers(sd.myTeam());
            for (int k = 0; k < own.length(); k++) {
                JSONObject o = own.optJSONObject(k);
                if (o == null || !card.equals(String.valueOf(o.opt("card")))) continue;
                act.sell(o.optString("world_player_id"), name, o.optLong("club_id", sd.myTeam()), o.optDouble("value"));
                return;
            }
            act.toast("Pemain belum terdaftar di data dunia");
        } catch (Exception e) { act.toast(GameLabels.msg(e)); }
    }

    View contracts() throws JSONException {
        LinearLayout p = ml.pageBox();
        int season = sd.season();
        int expiring = 0, total = 0;
        List<Object[]> items = new ArrayList<>();
        for (int i = 0; i < repo.playerCount(); i++) {
            JSONObject pl = repo.playerView(i);
            JSONObject ct = pl.optJSONObject("_iml_contract");
            int wage = ct == null ? 0 : ct.optInt("wage");
            int until = ct == null ? 0 : ct.optInt("until");
            total += wage;
            if (ct != null && until <= season) expiring++;
            JSONObject rec = repo.worldRecord(repo.cardAt(i));
            double val = rec != null && rec.has("value") ? rec.optDouble("value") : -1;
            items.add(new Object[]{i, pl, wage, until, val});
        }
        JSONObject club = myClub();
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(KxMasterLeague.label(a, "Kontrak", 14, KxMasterLeague.TXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView sum = KxMasterLeague.label(a, "Habis musim ini " + expiring + " · gaji " + KxUi.moneyK(total) + "/mgg"
                + (club == null || club.optDouble("wage_cap", 0) <= 0 ? "" : " / batas " + KxUi.moneyK(club.optDouble("wage_cap"))), 11.5f, KxMasterLeague.MUT, false);
        sum.setGravity(Gravity.END);
        head.addView(sum, new LinearLayout.LayoutParams(0, -2,2f));
        p.addView(head, ml.margins(0, 0, 0, 8));
        p.addView(chipBar(new String[]{"Rating", "Usia", "Posisi", "Gaji", "Habis", "Kelelahan"}, ctSort, t -> { ctSort = t; act.refresh(); }), ml.margins(0, 0, 0, 10));

        final String sort = ctSort;
        Collections.sort(items, (x, y) -> {
            JSONObject px = (JSONObject) x[1], py = (JSONObject) y[1];
            switch (sort) {
                case "Rating": return py.optInt("_overall") - px.optInt("_overall");
                case "Posisi": return NativeCareerRepository.param(px, 0) - NativeCareerRepository.param(py, 0);
                case "Gaji": return (Integer) y[2] - (Integer) x[2];
                case "Habis": return (Integer) x[3] - (Integer) y[3];
                case "Kelelahan":
                    try { return repo.fatigue(repo.cardAt((Integer) y[0])) - repo.fatigue(repo.cardAt((Integer) x[0])); }
                    catch (Exception e) { return 0; }
                default: return NativeCareerRepository.age(py) - NativeCareerRepository.age(px);
            }
        });
        if (items.isEmpty()) {
            p.addView(ml.emptyPanel("Tidak ada kontrak"));
            return ml.scroll(p);
        }
        Col[] cols = {
                new Col("Posisi", 0.9f, Gravity.CENTER, false), new Col("Pemain", 3f, Gravity.START, false),
                new Col("Usia", 0.7f, Gravity.CENTER, false), new Col("Rating", 1f, Gravity.CENTER, true),
                new Col("Gaji", 1.1f, Gravity.END, false), new Col("Nilai pasar", 1.2f, Gravity.END, true),
                new Col("Peran", 2.2f, Gravity.START, true), new Col("Habis", 1.1f, Gravity.END, false),
                new Col("Aksi", 1.4f, Gravity.CENTER, false)};
        List<View[]> rows = new ArrayList<>();
        List<View.OnClickListener> clicks = new ArrayList<>();
        for (Object[] r : items) {
            final int i = (Integer) r[0];
            JSONObject pl = (JSONObject) r[1];
            int wage = (Integer) r[2], until = (Integer) r[3];
            double val = (Double) r[4];
            String pos = GameData.positionName(NativeCareerRepository.param(pl, 0));
            boolean exp = until > 0 && until <= season;
            JSONObject role = pl.optJSONObject("_iml_role");
            String roleTxt = (role == null ? "-" : GameLabels.roleLabel(role.optString("role"))) + " · Main " + pl.optInt("games");
            TextView adj = KxMasterLeague.blueButton(a, ui, "Sesuaikan", false);
            adj.setOnClickListener(v -> act.editContract(i));
            rows.add(new View[]{
                    posChip(pos), nameCell(i, repo.displayName(i), pos, false),
                    cellText(String.valueOf(NativeCareerRepository.age(pl)), KxMasterLeague.TXT, false), ratingTile(pl.optInt("_overall")),
                    cellText(KxUi.moneyK(wage), KxMasterLeague.YEL, true),
                    cellText(val < 0 ? "-" : KxUi.moneyM(val), KxMasterLeague.TXT, true),
                    cellText(roleTxt, KxMasterLeague.MUT, false),
                    cellText(until > 0 ? sd.seasonEndYear(until) + ".06" : "-", exp ? KxMasterLeague.YEL : KxMasterLeague.TXT, exp), adj});
            clicks.add(v -> act.editContract(i));
        }
        p.addView(table(cols, rows, clicks));
        return ml.scroll(p);
    }

    private JSONObject myClub() throws JSONException {
        JSONObject w = repo.metaObject("iml_world_v1");
        JSONObject clubs = w == null ? null : w.optJSONObject("clubs");
        return clubs == null ? null : clubs.optJSONObject(String.valueOf(sd.myTeam()));
    }

    private int wageOf(int i) throws JSONException {
        JSONObject ct = repo.playerView(i).optJSONObject("_iml_contract");
        return ct == null ? 0 : ct.optInt("wage", 0);
    }

    private void overview(LinearLayout p, JSONObject f) throws JSONException {
        LinearLayout funds = card("Dana transfer");
        funds.addView(big(KxUi.money(repo.budget()), KxMasterLeague.YEL));
        if (f != null) {
            funds.addView(line("Dana awal karier", KxUi.money(f.optDouble("start", 0))));
            funds.addView(line("Pendapatan per minggu", KxUi.moneyM(f.optDouble("rev_week", 0))));
            funds.addView(line("Dipindahkan ke gaji", KxUi.moneyK(f.optDouble("wage_alloc", 0))));
        }
        TextView edit = KxMasterLeague.blueButton(a, ui, "Ubah dana", true);
        edit.setOnClickListener(v -> ml.open("finance", "Dana"));
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1, ui.dp(40));
        el.topMargin = ui.dp(10);
        funds.addView(edit, el);

        int total = 0;
        for (int i = 0; i < repo.playerCount(); i++) total += wageOf(i);
        JSONObject club = myClub();
        double cap = club == null ? 0 : club.optDouble("wage_cap", 0);
        LinearLayout wage = card("Gaji mingguan");
        wage.addView(big(KxUi.moneyK(total), total > cap && cap > 0 ? KxMasterLeague.RED : KxMasterLeague.TXT));
        if (cap > 0) {
            wage.addView(bar(total / cap, total > cap ? KxMasterLeague.RED : KxMasterLeague.GRN));
            wage.addView(line("Batas gaji", KxUi.moneyK(cap)));
            wage.addView(line("Ruang gaji", KxUi.moneyK(Math.max(0, cap - total))));
        }

        LinearLayout ops = card("Operasional musim " + sd.season());
        Map<String, Double> sums = new LinkedHashMap<>();
        JSONArray l = f == null ? null : f.optJSONArray("ledger");
        double net = 0, max = 0;
        for (int i = 0; l != null && i < l.length(); i++) {
            JSONObject e = l.optJSONObject(i);
            if (e == null || e.optInt("season") != sd.season()) continue;
            String k = e.optString("kind");
            // alokasi dewan & hadiah bukan operasional
            if ("board".equals(k) || "prize".equals(k)) continue;
            double amt = e.optDouble("amount", 0);
            sums.put(k, (sums.containsKey(k) ? sums.get(k) : 0) + amt);
            net += amt;
        }
        for (double v : sums.values()) max = Math.max(max, Math.abs(v));
        ops.addView(big((net >= 0 ? "+" : "") + KxUi.moneyM(net), net >= 0 ? KxMasterLeague.GRN : KxMasterLeague.RED));
        for (Map.Entry<String, Double> e : sums.entrySet()) {
            double v = e.getValue();
            ops.addView(line(GameLabels.financeLabel(e.getKey()), (v >= 0 ? "+" : "") + KxUi.moneyM(v)));
            ops.addView(bar(max == 0 ? 0 : Math.abs(v) / max, v >= 0 ? KxMasterLeague.GRN : KxMasterLeague.RED));
        }
        if (sums.isEmpty()) ops.addView(note("Belum ada transaksi musim ini."));
        columns(p, funds, wage, ops);
    }

    private void wages(LinearLayout p) throws JSONException {
        List<int[]> rows = new ArrayList<>();
        int total = 0, max = 0;
        for (int i = 0; i < repo.playerCount(); i++) {
            JSONObject ct = repo.playerView(i).optJSONObject("_iml_contract");
            int w = ct == null ? 0 : ct.optInt("wage", 0);
            total += w;
            max = Math.max(max, w);
            rows.add(new int[]{i, w, ct == null ? 0 : ct.optInt("until", 0)});
        }
        Collections.sort(rows, (x, y) -> Integer.compare(y[1], x[1]));
        LinearLayout box = card("Gaji pemain · " + rows.size() + " orang · " + KxUi.moneyK(total) + " / pekan");
        for (int[] r : rows) {
            final int i = r[0];
            String until = r[2] > 0 ? "s/d " + sd.seasonEndYear(r[2]) : "-";
            LinearLayout row = line(repo.displayName(i) + "  ·  " + until, KxUi.moneyK(r[1]));
            row.setMinimumHeight(ui.dp(34));
            row.setOnClickListener(v -> ml.showDetail(i));
            box.addView(row);
            box.addView(bar(max == 0 ? 0 : r[1] / (double) max, KxMasterLeague.BLUE_HI));
        }
        p.addView(box);
    }

    /**
     * Tab Sponsor. Kontrak dibaca dari club.sponsors bila save menyimpannya (nama field dibaca
     * longgar: type/slot, name, amount/value, until, bonus). Pendapatan sponsor per musim diambil
     * dari buku kas (kind "sponsor"), yang sudah pasti ada di save.
     */
    private void sponsors(LinearLayout p, JSONObject f) throws JSONException {
        JSONObject club = myClub();
        JSONArray arr = club == null ? null : club.optJSONArray("sponsors");
        if (arr == null || arr.length() == 0) arr = derivedSponsors(f);
        List<View> cards = new ArrayList<>();
        double total = 0;
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject s = arr.optJSONObject(i);
            if (s == null) continue;
            String type = s.optString("type", s.optString("slot", "Sponsor"));
            String name = s.optString("name", type);
            double amt = s.optDouble("amount", s.optDouble("value", 0));
            total += amt;
            LinearLayout c = card(type);
            c.addView(head(name));
            c.addView(big(KxUi.moneyM(amt), KxMasterLeague.YEL));
            c.addView(note("/ musim"));
            int until = s.optInt("until", 0);
            if (until > 0) c.addView(line("Sampai", String.valueOf(sd.seasonEndYear(until))));
            String bonus = s.optString("bonus", "");
            c.addView(note("Klausul bonus: " + (bonus.isEmpty() ? "—" : bonus)));
            cards.add(c);
        }
        if (!cards.isEmpty()) {
            LinearLayout head = card("Kontrak sponsor · total per musim " + KxUi.moneyM(total));
            p.addView(head);
            columns(p, cards.toArray(new View[0]));
        }
        Map<Integer, Double> bySeason = new LinkedHashMap<>();
        JSONArray l = f == null ? null : f.optJSONArray("ledger");
        for (int i = 0; l != null && i < l.length(); i++) {
            JSONObject e = l.optJSONObject(i);
            if (e == null || !"sponsor".equals(e.optString("kind"))) continue;
            int se = e.optInt("season");
            bySeason.put(se, (bySeason.containsKey(se) ? bySeason.get(se) : 0) + e.optDouble("amount", 0));
        }
        if (bySeason.isEmpty() && cards.isEmpty()) {
            p.addView(ml.emptyPanel("Belum ada data sponsor di save ini"));
            return;
        }
        if (!bySeason.isEmpty()) {
            LinearLayout box = card("Pendapatan sponsor per musim");
            List<Integer> seasons = new ArrayList<>(bySeason.keySet());
            Collections.sort(seasons, Collections.reverseOrder());
            for (int se : seasons) box.addView(line("Musim " + se, "+" + KxUi.moneyM(bySeason.get(se))));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = ui.dp(10);
            p.addView(box, lp);
        }
    }

    /**
     * Save HTML tidak menyimpan kontrak sponsor. Di referensi total per musim = 12 x pendapatan
     * sponsor bulanan di buku kas, dibagi 50% dada jersey, 30% produsen jersey, 20% hak nama stadion.
     */
    private JSONArray derivedSponsors(JSONObject f) {
        JSONArray l = f == null ? null : f.optJSONArray("ledger");
        double monthly = 0;
        for (int i = l == null ? -1 : l.length() - 1; i >= 0; i--) {
            JSONObject e = l.optJSONObject(i);
            if (e != null && "sponsor".equals(e.optString("kind")) && e.optDouble("amount", 0) > 0) {
                monthly = e.optDouble("amount", 0);
                break;
            }
        }
        if (monthly <= 0) return null;
        double year = monthly * 12;
        String[][] slots = {{"Jersey", "Sponsor utama (dada jersey)", "0.5"},
                {"Perlengkapan", "Produsen jersey", "0.3"}, {"Stadion", "Hak penamaan stadion", "0.2"}};
        JSONArray out = new JSONArray();
        try {
            for (String[] s : slots)
                out.put(new JSONObject().put("type", s[0]).put("name", s[1]).put("amount", year * Double.parseDouble(s[2])));
        } catch (JSONException ignored) { }
        return out;
    }

    // ------------------------------------------------------------------ Kursus (hanya baca)

    private static final String[] COURSE_KEYS = {"coaching", "negotiation", "youth", "management"};

    /** Kursus pelatih: tampilan status dari iml_coach_v1 (course, attributes). Belum bisa mendaftar. */
    View courses() throws JSONException {
        LinearLayout p = ml.pageBox();
        p.addView(ml.title("Kursus"));
        JSONObject coach = repo.coach();
        JSONObject attrs = coach.optJSONObject("attributes");
        JSONObject cur = coach.optJSONObject("course");
        LinearLayout now = card("Kursus saat ini");
        if (cur == null) {
            TextView t = KxMasterLeague.label(a, "Tidak ada kursus yang berjalan", 14, KxMasterLeague.TXT, true);
            now.addView(t);
            now.addView(note("Pilih satu kemampuan untuk didaftarkan: +2 setelah 21 hari permainan"));
        } else {
            String k = cur.optString("attr", cur.optString("key", cur.optString("skill", "")));
            now.addView(KxMasterLeague.label(a, "Sedang berjalan: " + GameLabels.coachAttrLabel(k), 14, KxMasterLeague.YEL, true));
            String end = cur.optString("ends", cur.optString("end", cur.optString("until", cur.optString("finish_on", ""))));
            if (!end.isEmpty()) now.addView(note("Selesai " + end));
        }
        now.addView(note("Biaya kursus dibayar dari dompet pribadi dan tidak dikembalikan. Satu kursus setiap saat: +2 setelah 21 hari permainan, batas kursus 90."));
        LinearLayout list = card("Kursus");
        for (String k : COURSE_KEYS) {
            int v = attrs == null ? 0 : attrs.optInt(k, 0);
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, ui.dp(6), 0, ui.dp(6));
            LinearLayout names = new LinearLayout(a);
            names.setOrientation(LinearLayout.VERTICAL);
            names.addView(KxMasterLeague.label(a, GameLabels.coachAttrLabel(k) + "  " + v, 14, KxMasterLeague.TXT, true));
            names.addView(KxMasterLeague.label(a, v >= 90 ? "Sudah di batas 90" : "Batas 90", 11.5f, KxMasterLeague.MUT, false));
            row.addView(names, new LinearLayout.LayoutParams(0, -2, 1f));
            row.addView(KxMasterLeague.label(a, "€40,000", 12.5f, KxMasterLeague.MUT, true));
            list.addView(row);
        }
        columns(p, now, list);
        return ml.scroll(p);
    }

    private void ledger(LinearLayout p, JSONObject f) {
        JSONArray l = f == null ? null : f.optJSONArray("ledger");
        if (l == null || l.length() == 0) { p.addView(ml.emptyPanel("Belum ada transaksi di save ini")); return; }
        double in = 0, out = 0;
        for (int i = 0; i < l.length(); i++) {
            JSONObject e = l.optJSONObject(i);
            if (e == null) continue;
            double v = e.optDouble("amount", 0);
            if (v >= 0) in += v; else out += v;
        }
        LinearLayout sum = card("Ringkasan · " + l.length() + " transaksi");
        sum.addView(line("Pemasukan", "+" + KxUi.moneyM(in)));
        sum.addView(line("Pengeluaran", KxUi.moneyM(out)));
        sum.addView(line("Selisih", (in + out >= 0 ? "+" : "") + KxUi.moneyM(in + out)));
        LinearLayout list = card("Terbaru (maks. 100)");
        int shown = 0, last = Integer.MIN_VALUE;
        for (int i = l.length() - 1; i >= 0 && shown < 100; i--) {
            JSONObject e = l.optJSONObject(i);
            if (e == null) continue;
            if (e.optInt("season") != last) {
                last = e.optInt("season");
                list.addView(head("Musim " + last));
            }
            double v = e.optDouble("amount", 0);
            list.addView(line(GameLabels.financeLabel(e.optString("kind", "")), (v >= 0 ? "+" : "") + KxUi.moneyM(v)));
            shown++;
        }
        columns(p, sum, list);
    }

    // ------------------------------------------------------------------ Musim

    View season() throws JSONException { return season(null); }

    /** Tab langsung dari bilah atas (Papan statistik / Liga / Europe): tanpa sub-tab ganda. */
    View seasonSection(String tab) throws JSONException {
        return season("Statistik".equals(tab) ? "Statistik" : "Liga".equals(tab) ? "Liga lain" : "Eropa");
    }

    private View season(String forced) throws JSONException {
        LinearLayout p = ml.pageBox();
        if (forced != null) seasonTab = forced;
        else if ("Statistik".equals(seasonTab) || "Liga lain".equals(seasonTab) || "Eropa".equals(seasonTab)) seasonTab = "Ringkasan";
        p.addView(ml.title("Musim " + sd.season()));
        if (forced == null)
            p.addView(ml.subTabs(SEASON_TABS, seasonTab, t -> { seasonTab = t; act.refresh(); }), ml.margins(0, 0, 0, 10));
        switch (seasonTab) {
            case "Statistik": columns(p, scorers("Top skor", false), scorers("Assist terbanyak", true), ratings()); break;
            case "Liga lain": otherLeague(p); break;
            case "Eropa": europe(p); break;
            case "Riwayat": history(p); break;
            default: summary(p);
        }
        return ml.scroll(p);
    }

    private void summary(LinearLayout p) throws JSONException {
        JSONObject st = sd.myState();
        if (st == null) { p.addView(ml.emptyPanel("Data liga belum ada di save")); return; }
        long me = sd.myTeam();
        List<SeasonData.Row> rows = sd.standings(st, sd.competition());
        SeasonData.Row mine = null;
        int rank = 0;
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).id == me) { mine = rows.get(i); rank = i + 1; }
        LinearLayout pos = card(sd.myLeagueName());
        pos.addView(big(rank > 0 ? "Peringkat " + rank : "-", KxMasterLeague.YEL));
        if (mine != null) {
            pos.addView(line("Poin", String.valueOf(mine.pts)));
            pos.addView(line("Menang / Seri / Kalah", mine.w + " / " + mine.d + " / " + mine.l));
            pos.addView(line("Gol", mine.gf + " : " + mine.ga));
        }
        int done = 0, all = 0;
        int cleanSheets = 0, biggestMargin = -1, biggestFor = 0, biggestAgainst = 0;
        List<SeasonData.Match> teamMatches = sd.teamMatches(st, me);
        for (SeasonData.Match m : teamMatches) {
            all++;
            if (!m.played()) continue;
            done++;
            int scored = me == m.home ? m.hg : m.ag;
            int conceded = me == m.home ? m.ag : m.hg;
            if (conceded == 0) cleanSheets++;
            if (scored - conceded > biggestMargin) {
                biggestMargin = scored - conceded;
                biggestFor = scored;
                biggestAgainst = conceded;
            }
        }
        LinearLayout clubPerf = card("Performa klub musim ini");
        if (mine != null && done > 0) {
            clubPerf.addView(line("Poin per pertandingan", String.format(Locale.US, "%.2f", mine.pts / (double) done)));
            clubPerf.addView(line("Gol per pertandingan", String.format(Locale.US, "%.2f", mine.gf / (double) done)));
            clubPerf.addView(line("Kebobolan per pertandingan", String.format(Locale.US, "%.2f", mine.ga / (double) done)));
            clubPerf.addView(line("Clean sheet", cleanSheets + " laga"));
            clubPerf.addView(line("Selisih gol", KxUi.signed(mine.gd())));
            clubPerf.addView(line("Kemenangan terbesar", biggestMargin < 0 ? "-" : biggestFor + " - " + biggestAgainst));
        } else {
            clubPerf.addView(note("Statistik performa akan muncul setelah pertandingan dimainkan."));
        }
        LinearLayout prog = card("Perjalanan musim");
        prog.addView(big(done + " / " + all + " laga", KxMasterLeague.TXT));
        prog.addView(bar(all == 0 ? 0 : done / (double) all, KxMasterLeague.BLUE_HI));
        if (all > 0 && done >= all) {
            prog.addView(note("Musim liga selesai."));
            JSONObject batch = ClubCareerOffers.generateIfDue(repo, sd);
            if (batch != null) {
                LinearLayout jobs = card("Peluang karier manajer");
                JSONArray offers = batch.optJSONArray("offers");
                if (offers == null || offers.length() == 0) {
                    jobs.addView(note("Belum ada klub yang mengajukan tawaran musim ini. Anda dapat tetap di klub sekarang."));
                } else {
                    jobs.addView(note("Reputasi manajer: " + batch.optInt("reputation") + " / 100"));
                    for (int i = 0; i < offers.length(); i++) {
                        JSONObject offer = offers.optJSONObject(i);
                        if (offer == null) continue;
                        LinearLayout row = line(offer.optString("club_name", "Klub"), "Tawaran masuk");
                        row.addView(ml.crest(offer.optLong("club_id"), 24), 0);
                        jobs.addView(row);
                    }
                    jobs.addView(note("Tawaran sudah disimpan untuk musim ini dan tidak akan diacak ulang saat halaman dibuka."));
                }
                p.addView(jobs, ml.margins(0, 8, 0, 0));
            }
        }
        columns(p, pos, prog);
        p.addView(clubPerf, ml.margins(0, 8, 0, 0));

        // Grafik tren poin kumulatif berdasarkan hasil laga yang benar-benar tersimpan.
        List<Integer> pointTrail = new ArrayList<>();
        int runningPoints = 0, bestWin = 0, bestScored = 0, worstLoss = 0, bestUnbeaten = 0, unbeaten = 0;
        String bestWinOpponent = "-", worstLossOpponent = "-";
        for (SeasonData.Match m : teamMatches) {
            if (!m.played()) continue;
            int gf = me == m.home ? m.hg : m.ag;
            int ga = me == m.home ? m.ag : m.hg;
            char result = m.resultFor(me);
            runningPoints += result == 'M' ? 3 : result == 'S' ? 1 : 0;
            pointTrail.add(runningPoints);
            if (gf > bestScored) bestScored = gf;
            if (gf - ga > bestWin) { bestWin = gf - ga; bestWinOpponent = sd.clubName(me == m.home ? m.away : m.home); }
            if (ga - gf > worstLoss) { worstLoss = ga - gf; worstLossOpponent = sd.clubName(me == m.home ? m.away : m.home); }
            if (result == 'K') unbeaten = 0; else { unbeaten++; bestUnbeaten = Math.max(bestUnbeaten, unbeaten); }
        }
        LinearLayout trend = card("Tren poin kumulatif");
        if (pointTrail.isEmpty()) trend.addView(note("Grafik tersedia setelah pertandingan dimainkan."));
        else {
            trend.addView(new PointsTrendView(pointTrail), new LinearLayout.LayoutParams(-1, ui.dp(142)));
            trend.addView(note("Poin setelah " + pointTrail.size() + " pertandingan · berdasarkan hasil tersimpan."));
        }
        p.addView(trend, ml.margins(0, 8, 0, 0));

        LinearLayout records = card("Rekor musim klub");
        records.addView(line("Gol terbanyak dalam satu laga", bestScored + " gol"));
        records.addView(line("Kemenangan terbesar", bestWin == 0 ? "Belum ada" : "+" + bestWin + " vs " + bestWinOpponent));
        records.addView(line("Kekalahan terbesar", worstLoss == 0 ? "Belum ada" : "-" + worstLoss + " vs " + worstLossOpponent));
        records.addView(line("Rentetan laga tanpa kalah", bestUnbeaten + " pertandingan"));
        p.addView(records, ml.margins(0, 8, 0, 0));
    }

    /** Grafik native sederhana; tidak memakai WebView atau pustaka eksternal. */
    private final class PointsTrendView extends View {
        private final List<Integer> values;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        PointsTrendView(List<Integer> values) { super(a); this.values = new ArrayList<>(values); setLayerType(View.LAYER_TYPE_SOFTWARE, null); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float left = ui.dp(8), right = getWidth() - ui.dp(8), top = ui.dp(12), bottom = getHeight() - ui.dp(22);
            if (values.isEmpty() || right <= left || bottom <= top) return;
            int max = 1; for (int v : values) max = Math.max(max, v);
            paint.setColor(KxMasterLeague.MUT); paint.setStrokeWidth(ui.dp(1)); paint.setStyle(Paint.Style.STROKE);
            for (int i = 0; i < 4; i++) { float y = top + (bottom-top) * i / 3f; canvas.drawLine(left, y, right, y, paint); }
            Path line = new Path();
            for (int i = 0; i < values.size(); i++) {
                float x = values.size() == 1 ? (left+right)/2f : left + (right-left)*i/(values.size()-1f);
                float y = bottom - (bottom-top)*values.get(i)/(float)max;
                if (i == 0) line.moveTo(x,y); else line.lineTo(x,y);
            }
            paint.setColor(KxMasterLeague.BLUE_HI); paint.setStrokeWidth(ui.dp(2.5f)); paint.setStyle(Paint.Style.STROKE);
            canvas.drawPath(line, paint);
            float x = values.size() == 1 ? (left+right)/2f : right;
            float y = bottom - (bottom-top)*values.get(values.size()-1)/(float)max;
            paint.setStyle(Paint.Style.FILL); paint.setColor(KxMasterLeague.YEL); canvas.drawCircle(x,y,ui.dp(4),paint);
            paint.setColor(KxMasterLeague.MUT); paint.setTextSize(ui.dp(10));
            canvas.drawText("0", left, getHeight()-ui.dp(4), paint);
            canvas.drawText(String.valueOf(values.size())+" laga", Math.max(left,right-ui.dp(44)), getHeight()-ui.dp(4), paint);
        }
    }

    private LinearLayout scorers(String name, boolean assists) throws JSONException {
        LinearLayout box = card(name);
        List<SeasonData.Scorer> list = sd.scorers(assists, 15);
        int max = 0;
        for (SeasonData.Scorer s : list) max = Math.max(max, assists ? s.assists : s.goals);
        int i = 0;
        for (SeasonData.Scorer s : list) {
            int v = assists ? s.assists : s.goals;
            box.addView(statRow(++i, s.name, s.team, cardOf(s.key), String.valueOf(v),
                    StatBars.count(v, max), assists ? STAT_BLUE : STAT_YELLOW, s.mine));
        }
        if (list.isEmpty()) box.addView(note("Belum ada data."));
        return box;
    }

    /** Rating rata-rata pemain liga musim ini (minimal 5 laga), seperti kolom Rating di Papan statistik referensi. */
    private LinearLayout ratings() {
        LinearLayout box = card("Rating");
        List<SeasonData.Rated> list = sd.ratingLeaders(15, MIN_RATED_APPS);
        double max = 0;
        for (SeasonData.Rated r : list) max = Math.max(max, r.avg);
        int i = 0;
        for (SeasonData.Rated r : list) {
            box.addView(statRow(++i, r.name, r.team, cardOf(r.key),
                    String.format(java.util.Locale.US, "%.1f", r.avg),
                    StatBars.rating(r.avg, max), STAT_GREEN, r.mine));
        }
        if (list.isEmpty()) box.addView(note("Belum ada data."));
        else box.addView(note("Rata-rata rating musim ini, minimal " + MIN_RATED_APPS + " laga."));
        return box;
    }

    private static final int STAT_YELLOW = 0xFFE4B43A, STAT_BLUE = 0xFF4FA3FF, STAT_GREEN = 0xFF39D98A;

    /** Id kartu dari kunci pemain: "c<kartu>", "n<id>" atau "p<id>"; kunci lain tidak punya foto. */
    static String cardOf(String key) {
        if (key == null || key.length() < 2) return null;
        char k = key.charAt(0);
        return (k == 'c' || k == 'n' || k == 'p') ? key.substring(1) : null;
    }

    /** Satu baris papan statistik: peringkat, logo klub, foto, nama, bilah warna, nilai. */
    private LinearLayout statRow(int rank, String name, long team, String card, String value,
                                 double ratio, int color, boolean mine) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(ui.dp(2), ui.dp(3), ui.dp(2), ui.dp(3));
        if (mine) r.setBackground(KxMasterLeague.rect(ui, KxUi.alpha(KxMasterLeague.BLUE_HI, 0.3f), 3, 0));
        TextView rk = KxMasterLeague.label(a, String.valueOf(rank), 11.5f, KxMasterLeague.MUT, true);
        rk.setGravity(Gravity.CENTER);
        r.addView(rk, new LinearLayout.LayoutParams(ui.dp(18), -2));
        if (team > 0) {
            r.addView(ml.crest(team, 18), new LinearLayout.LayoutParams(ui.dp(18), ui.dp(18)));
        } else {
            r.addView(new View(a), new LinearLayout.LayoutParams(ui.dp(18), ui.dp(18)));
        }
        PlayerPhotoView ph = new PlayerPhotoView(a);
        ph.setPlayer(name, "");
        if (card != null) ph.setCard(card);
        FrameLayout pic = new FrameLayout(a);
        pic.setBackground(KxMasterLeague.rect(ui, KxUi.mix(KxMasterLeague.BLUE, KxMasterLeague.PANEL, 0.5f), 16, 0));
        pic.addView(ph, new FrameLayout.LayoutParams(ui.dp(30), ui.dp(30)));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ui.dp(30), ui.dp(30));
        pl.leftMargin = ui.dp(4);
        r.addView(pic, pl);
        TextView nm = KxMasterLeague.label(a, name, 12.5f, KxMasterLeague.TXT, true);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nm.setPadding(ui.dp(6), 0, ui.dp(6), 0);
        r.addView(nm, new LinearLayout.LayoutParams(0, -2, 1.1f));
        View b = bar(ratio, color);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, ui.dp(6), 0.9f);
        b.setLayoutParams(bl);
        r.addView(b);
        TextView val = KxMasterLeague.label(a, value, 13, KxMasterLeague.TXT, true);
        val.setGravity(Gravity.END);
        val.setPadding(ui.dp(6), 0, 0, 0);
        r.addView(val, new LinearLayout.LayoutParams(ui.dp(34), -2));
        return r;
    }

    private void otherLeague(LinearLayout p) {
        List<Long> leagues = sd.availableLeagues();
        if (leagues.isEmpty()) { p.addView(ml.emptyPanel("Data liga lain belum ada di save")); return; }
        if (!leagues.contains(leagueSel)) leagueSel = leagues.get(0);
        String[] names = new String[leagues.size()];
        for (int i = 0; i < names.length; i++) names[i] = SeasonData.leagueName(leagues.get(i));
        p.addView(ml.subTabs(names, SeasonData.leagueName(leagueSel), t -> {
            for (long id : leagues) if (SeasonData.leagueName(id).equals(t)) leagueSel = id;
            act.refresh();
        }), ml.margins(0, 0, 0, 10));
        table(p, SeasonData.leagueName(leagueSel), sd.standings(sd.otherState(leagueSel), leagueSel));
    }

    private void europe(LinearLayout p) {
        List<String> keys = sd.europeKeys();
        if (keys.isEmpty()) { p.addView(ml.emptyPanel("Data kompetisi Eropa belum ada di save")); return; }
        if (!keys.contains(euroSel)) euroSel = keys.get(0);
        String[] names = new String[keys.size()];
        for (int i = 0; i < names.length; i++) names[i] = SeasonData.europeName(keys.get(i));
        p.addView(ml.subTabs(names, SeasonData.europeName(euroSel), t -> {
            for (String k : keys) if (SeasonData.europeName(k).equals(t)) euroSel = k;
            act.refresh();
        }), ml.margins(0, 0, 0, 10));
        List<SeasonData.Row> rows = sd.europeTable(euroSel);
        table(p, SeasonData.europeName(euroSel), rows, true);
        if (rows.size() == EuropePhase.FORMAT_TEAMS) p.addView(note("Hijau: langsung ke 16 besar · Kuning: play-off · Merah: tersingkir"), ml.margins(0, 4, 0, 8));
        matchdayPanel(p, euroSel);
        knockout(p, euroSel);
    }

    private static int euroMd = -1;
    private static String euroMdKey;

    /** Pemilih matchday fase liga + hasil laga pada matchday itu (klub sendiri disorot). */
    private void matchdayPanel(LinearLayout p, String key) {
        List<SeasonData.Match> all = new ArrayList<>();
        for (SeasonData.Match m : sd.europeMatches(key)) if (m.label.contains("-L")) all.add(m);
        if (all.isEmpty()) return;
        java.util.TreeSet<Integer> set = new java.util.TreeSet<>();
        for (SeasonData.Match m : all) set.add(m.round);
        final Integer[] mds = set.toArray(new Integer[0]);
        int[] mi = new int[mds.length];
        boolean[] pl = new boolean[mds.length];
        for (int i = 0; i < mds.length; i++) {
            mi[i] = mds[i];
            for (SeasonData.Match m : all) if (m.round == mds[i] && m.played()) pl[i] = true;
        }
        if (!key.equals(euroMdKey) || !set.contains(euroMd)) { euroMdKey = key; euroMd = EuropePhase.defaultMatchday(mi, pl); }
        String[] labels = new String[mds.length];
        for (int i = 0; i < labels.length; i++) labels[i] = String.valueOf(mds[i]);
        LinearLayout box = card("Matchday " + euroMd);
        box.addView(ml.subTabs(labels, String.valueOf(euroMd), t -> { euroMd = Integer.parseInt(t); act.refresh(); }), ml.margins(0, 0, 0, 8));
        long me = sd.myTeam();
        boolean anyGoals = false;
        for (SeasonData.Match m : all) {
            if (m.round != euroMd) continue;
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ui.dp(4), ui.dp(5), ui.dp(4), ui.dp(5));
            boolean mine = m.home == me || m.away == me;
            if (mine) row.setBackground(KxMasterLeague.rect(ui, KxUi.alpha(KxMasterLeague.BLUE_HI, 0.3f), 3, 0));
            TextView h = KxMasterLeague.label(a, sd.clubName(m.home), 13, KxMasterLeague.TXT, mine);
            h.setGravity(Gravity.END);
            h.setSingleLine(true);
            row.addView(h, new LinearLayout.LayoutParams(0, -2, 1f));
            row.addView(ml.crest(m.home, 20), new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20)));
            TextView sc = KxMasterLeague.label(a, m.played() ? m.hg + " - " + m.ag : "vs", 13, KxMasterLeague.TXT, true);
            sc.setGravity(Gravity.CENTER);
            row.addView(sc, new LinearLayout.LayoutParams(ui.dp(56), -2));
            row.addView(ml.crest(m.away, 20), new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20)));
            TextView aw = KxMasterLeague.label(a, sd.clubName(m.away), 13, KxMasterLeague.TXT, mine);
            aw.setSingleLine(true);
            row.addView(aw, new LinearLayout.LayoutParams(0, -2, 1f));
            box.addView(row);
            View gl = goalLines(m, me);
            if (gl != null) { box.addView(gl); anyGoals = true; }
        }
        if (anyGoals) box.addView(note("Pencetak gol hanya tercatat untuk klub sendiri; gol lawan tidak ada di save."));
        if (!set.isEmpty() && mds.length > 0) box.addView(note("Tanggal: " + dateOf(all, euroMd)));
        p.addView(box, ml.margins(0, 0, 0, 8));
    }

    /** Baris pencetak gol klub sendiri untuk satu laga; null bila tidak ada data. */
    private View goalLines(SeasonData.Match m, long me) {
        if (m.goals.isEmpty() || (m.home != me && m.away != me)) return null;
        List<String> ls = GoalSummary.lines(m.goals);
        if (ls.isEmpty()) return null;
        int own = m.played() ? (m.home == me ? m.hg : m.ag) : -1;
        StringBuilder sb = new StringBuilder();
        for (String l : ls) sb.append(sb.length() == 0 ? "" : "\n").append(l);
        if (own >= 0 && GoalSummary.namedGoals(m.goals) != own) sb.append("\n(jumlah gol tercatat tidak cocok dengan skor)");
        TextView t = KxMasterLeague.label(a, sb.toString(), 11.5f, KxMasterLeague.MUT, false);
        t.setSingleLine(false);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(ui.dp(4), 0, ui.dp(4), ui.dp(4));
        return t;
    }

    private static String dateOf(List<SeasonData.Match> all, int md) {
        for (SeasonData.Match m : all) if (m.round == md && m.date != null && !m.date.isEmpty()) return m.date;
        return "-";
    }

    /** Babak gugur: play-off, 16 besar, perempat final, semifinal, final. Hanya membaca save. */
    private void knockout(LinearLayout p, String key) {
        List<SeasonData.Tie> ties = sd.europeKnockout(key);
        if (ties.isEmpty()) return;
        long champ = sd.europeChampion(key);
        if (champ >= 0) {
            LinearLayout box = card("Juara " + SeasonData.europeName(key));
            LinearLayout row = line(sd.clubName(champ), "Juara");
            row.addView(ml.crest(champ, 22), 0);
            box.addView(row);
            long ru = sd.europeRunnerUp(key);
            if (ru >= 0) box.addView(line("Runner-up: " + sd.clubName(ru), ""));
            p.addView(box, ml.margins(0, 10, 0, 0));
        }
        p.addView(chipBar(new String[]{"Kartu", "Bagan"}, koView, t -> { koView = t; act.refresh(); }), ml.margins(0, 10, 0, 0));
        if ("Bagan".equals(koView)) {
            p.addView(bracket(ties), ml.margins(0, 10, 0, 0));
            p.addView(note("Pemenang diambil dari data save; pertemuan tanpa pemenang tersimpan ditampilkan netral. Skor babak tambahan/penalti ada di tampilan Kartu."));
            return;
        }
        String stage = null;
        LinearLayout box = null;
        for (SeasonData.Tie t : ties) {
            if (!t.stage.equals(stage)) {
                if (box != null) p.addView(box, ml.margins(0, 10, 0, 0));
                stage = t.stage;
                box = card(SeasonData.koStageName(stage));
            }
            box.addView(tieRow(t));
        }
        if (box != null) p.addView(box, ml.margins(0, 10, 0, 0));
        p.addView(note("Skor babak tambahan dan penalti ditampilkan apa adanya dari save."));
    }

    private static String koView = "Kartu";

    /** Bagan: satu kolom per babak (play-off ... final), digeser mendatar. Tata letak rancangan KeeyX. */
    private View bracket(List<SeasonData.Tie> ties) {
        Map<String, List<SeasonData.Tie>> cols = new LinkedHashMap<>();
        for (SeasonData.Tie t : ties) {
            String k = KoBracket.stageKey(t.stage);
            List<SeasonData.Tie> l = cols.get(k);
            if (l == null) { l = new ArrayList<>(); cols.put(k, l); }
            l.add(t);
        }
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (Map.Entry<String, List<SeasonData.Tie>> e : cols.entrySet()) {
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_VERTICAL);
            col.addView(head(SeasonData.koStageName(e.getKey())));
            for (SeasonData.Tie t : e.getValue()) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.bottomMargin = ui.dp(8);
                col.addView(bracketTie(t), lp);
            }
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ui.dp(190), -2);
            cp.rightMargin = ui.dp(10);
            row.addView(col, cp);
        }
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(row);
        return hs;
    }

    private View bracketTie(SeasonData.Tie t) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6));
        boolean mine = t.involves(sd.myTeam());
        box.setBackground(KxMasterLeague.rect(ui, mine ? KxUi.alpha(KxMasterLeague.BLUE_HI, 0.3f) : KxMasterLeague.panelA(0.92f), 4, KxMasterLeague.LINE));
        box.addView(bracketSide(t, t.a));
        box.addView(bracketSide(t, t.b));
        return box;
    }

    private View bracketSide(SeasonData.Tie t, long team) {
        int st = KoBracket.sideState(t.winner, team);
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, ui.dp(3), 0, ui.dp(3));
        r.addView(ml.crest(team, 18), new LinearLayout.LayoutParams(ui.dp(18), ui.dp(18)));
        int color = st == KoBracket.LOST ? KxMasterLeague.MUT : KxMasterLeague.TXT;
        TextView nm = KxMasterLeague.label(a, sd.clubName(team), 12, color, st == KoBracket.WON);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nm.setPadding(ui.dp(6), 0, ui.dp(4), 0);
        r.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
        String agg = t.anyPlayed() ? String.valueOf(t.aggregate(team)) : "-";
        r.addView(KxMasterLeague.label(a, agg, 12.5f, color, true));
        return r;
    }

    private View tieRow(SeasonData.Tie t) {
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        String right = t.anyPlayed() ? t.aggregate(t.a) + " - " + t.aggregate(t.b) : "belum main";
        LinearLayout head = line(sd.clubName(t.a) + " vs " + sd.clubName(t.b), right);
        if (t.involves(sd.myTeam())) head.setBackground(KxMasterLeague.rect(ui, KxUi.alpha(KxMasterLeague.BLUE_HI, 0.3f), 3, 0));
        wrap.addView(head);
        for (SeasonData.Match m : t.legs) {
            String score = m.played() ? m.hg + " - " + m.ag : "belum main";
            wrap.addView(note("Leg " + m.round + " · " + m.date + " · " + sd.clubName(m.home) + " " + score + " " + sd.clubName(m.away)));
            View gl = goalLines(m, sd.myTeam());
            if (gl != null) wrap.addView(gl);
        }
        if (!t.extraTime.isEmpty()) wrap.addView(note("Babak tambahan: " + t.extraTime));
        if (!t.penalties.isEmpty()) wrap.addView(note("Adu penalti: " + t.penalties));
        if (t.winner >= 0) wrap.addView(note("Lolos: " + sd.clubName(t.winner)));
        return wrap;
    }

    private void table(LinearLayout p, String name, List<SeasonData.Row> rows) { table(p, name, rows, false); }

    private void table(LinearLayout p, String name, List<SeasonData.Row> rows, boolean zones) {
        LinearLayout box = card(name);
        int i = 0;
        for (SeasonData.Row r : rows) {
            LinearLayout row = line(++i + ". " + sd.clubName(r.id),
                    r.p + " main  ·  " + KxUi.signed(r.gd()) + "  ·  " + r.pts + " poin");
            row.addView(ml.crest(r.id, 20), 0);
            if (zones) {
                int z = EuropePhase.zone(i, rows.size());
                if (z != EuropePhase.NONE) {
                    View zb = new View(a);
                    zb.setBackgroundColor(z == EuropePhase.DIRECT ? KxMasterLeague.GRN : z == EuropePhase.PLAYOFF ? KxMasterLeague.YEL : KxMasterLeague.RED);
                    row.addView(zb, 0, new LinearLayout.LayoutParams(ui.dp(3), ui.dp(22)));
                }
            }
            if (r.id == sd.myTeam()) row.setBackground(KxMasterLeague.rect(ui, KxUi.alpha(KxMasterLeague.BLUE_HI, 0.3f), 3, 0));
            box.addView(row);
        }
        p.addView(box);
    }

    private void history(LinearLayout p) throws JSONException {
        JSONArray h = repo.honors();
        if (h.length() == 0) { p.addView(ml.emptyPanel("Belum ada musim yang selesai")); return; }
        for (int i = h.length() - 1; i >= 0; i--) {
            JSONObject x = h.optJSONObject(i);
            if (x == null) continue;
            LinearLayout box = card("Musim " + x.optInt("season") + " · " + sd.clubName(x.optLong("team")));
            box.addView(line("Peringkat " + x.optInt("rank"), x.optInt("points") + " poin"));
            box.addView(line("Menang / Seri / Kalah", x.optInt("won") + " / " + x.optInt("drawn") + " / " + x.optInt("lost")));
            StringBuilder cups = new StringBuilder();
            for (String[] t : NativeCareerRepository.TROPHY_TYPES) {
                if (!repo.hasTrophy(x, t[0])) continue;
                if (cups.length() > 0) cups.append(", ");
                cups.append(t[1]);
            }
            if (cups.length() > 0) box.addView(note("Trofi: " + cups));
            p.addView(box, ml.margins(0, 0, 0, 8));
        }
    }

    // ------------------------------------------------------------------ komponen

    private LinearLayout card(String name) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(12));
        c.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.92f), 4, KxMasterLeague.LINE));
        c.addView(head(name));
        return c;
    }

    private TextView head(String s) {
        TextView t = KxMasterLeague.label(a, s, 12, KxMasterLeague.MUT, true);
        t.setPadding(0, ui.dp(4), 0, ui.dp(6));
        return t;
    }

    private TextView big(String s, int color) {
        TextView t = KxMasterLeague.label(a, s, 26, color, true);
        t.setPadding(0, 0, 0, ui.dp(8));
        return t;
    }

    private TextView note(String s) {
        TextView t = KxMasterLeague.label(a, s, 12, KxMasterLeague.MUT, false);
        t.setSingleLine(false);
        t.setPadding(0, ui.dp(6), 0, 0);
        return t;
    }

    private LinearLayout line(String left, String right) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, ui.dp(5), 0, ui.dp(5));
        TextView l = KxMasterLeague.label(a, left, 13, KxMasterLeague.TXT, false);
        l.setPadding(ui.dp(4), 0, ui.dp(8), 0);
        r.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(KxMasterLeague.label(a, right, 13, KxMasterLeague.TXT, true));
        return r;
    }

    private View bar(double ratio, int color) {
        float v = (float) Math.max(0, Math.min(1, ratio));
        LinearLayout track = new LinearLayout(a);
        track.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.LINE, 2, 0));
        View fill = new View(a);
        fill.setBackground(KxMasterLeague.rect(ui, color, 2, 0));
        track.addView(fill, new LinearLayout.LayoutParams(0, -1, v));
        track.addView(new View(a), new LinearLayout.LayoutParams(0, -1, 1f - v));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.dp(4));
        lp.bottomMargin = ui.dp(4);
        track.setLayoutParams(lp);
        return track;
    }

    /** Lanskap: berdampingan; potret: bertumpuk. */
    private void columns(LinearLayout p, View... cards) {
        int width = a.getResources().getDisplayMetrics().widthPixels;
        float density = a.getResources().getDisplayMetrics().density;
        boolean sideBySide = UiLayoutPolicy.useColumns(width, density, cards.length);
        if (!sideBySide) {
            // Stack on portrait and compact landscape phones; never squeeze finance/stat cards.
            for (int i = 0; i < cards.length; i++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                if (i > 0) lp.topMargin = ui.dp(10);
                p.addView(cards[i], lp);
            }
            return;
        }
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < cards.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) lp.leftMargin = ui.dp(10);
            row.addView(cards[i], lp);
        }
        p.addView(row);
    }
}
