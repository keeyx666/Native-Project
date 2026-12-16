package com.keey.x;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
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
    private static final String[] FIN_TABS = {"Ikhtisar", "Gaji", "Riwayat"};
    private static final String[] SEASON_TABS = {"Ringkasan", "Statistik", "Liga lain", "Eropa", "Riwayat"};
    private static String finTab = "Ikhtisar", seasonTab = "Ringkasan", euroSel;
    private static long leagueSel = -1;

    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final boolean land;
    private final NativeCareerRepository repo;
    private final SeasonData sd;
    private final KxMasterLeague.Actions act;

    KxMlPages(KxMasterLeague ml, Activity a, KxUi ui, boolean land, NativeCareerRepository repo,
              SeasonData sd, KxMasterLeague.Actions act) {
        this.ml = ml;
        this.a = a;
        this.ui = ui;
        this.land = land;
        this.repo = repo;
        this.sd = sd;
        this.act = act;
    }

    // ------------------------------------------------------------------ Keuangan

    View finance() throws JSONException {
        LinearLayout p = ml.pageBox();
        p.addView(ml.title("Keuangan"));
        p.addView(ml.subTabs(FIN_TABS, finTab, t -> { finTab = t; act.refresh(); }), ml.margins(0, 0, 0, 10));
        JSONObject f = repo.metaObject("iml_finance_v1");
        if ("Gaji".equals(finTab)) wages(p);
        else if ("Riwayat".equals(finTab)) ledger(p, f);
        else overview(p, f);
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

    View season() throws JSONException {
        LinearLayout p = ml.pageBox();
        p.addView(ml.title("Musim " + sd.season()));
        p.addView(ml.subTabs(SEASON_TABS, seasonTab, t -> { seasonTab = t; act.refresh(); }), ml.margins(0, 0, 0, 10));
        switch (seasonTab) {
            case "Statistik": columns(p, scorers("Top skor", false), scorers("Assist terbanyak", true)); break;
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
        for (SeasonData.Match m : sd.teamMatches(st, me)) { all++; if (m.played()) done++; }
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
    }

    private LinearLayout scorers(String name, boolean assists) throws JSONException {
        LinearLayout box = card(name);
        List<SeasonData.Scorer> list = sd.scorers(assists, 15);
        int i = 0;
        for (SeasonData.Scorer s : list) {
            LinearLayout r = line(++i + ". " + s.name + "  ·  " + sd.clubName(s.team),
                    String.valueOf(assists ? s.assists : s.goals));
            if (s.mine) r.setBackground(KxMasterLeague.rect(ui, KxUi.alpha(KxMasterLeague.BLUE_HI, 0.3f), 3, 0));
            box.addView(r);
        }
        if (list.isEmpty()) box.addView(note("Belum ada data."));
        return box;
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
        table(p, SeasonData.europeName(euroSel), sd.europeTable(euroSel));
    }

    private void table(LinearLayout p, String name, List<SeasonData.Row> rows) {
        LinearLayout box = card(name);
        int i = 0;
        for (SeasonData.Row r : rows) {
            LinearLayout row = line(++i + ". " + sd.clubName(r.id),
                    r.p + " main  ·  " + KxUi.signed(r.gd()) + "  ·  " + r.pts + " poin");
            row.addView(ml.crest(r.id, 20), 0);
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
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(land ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        for (int i = 0; i < cards.length; i++) {
            LinearLayout.LayoutParams lp = land ? new LinearLayout.LayoutParams(0, -2, 1f)
                    : new LinearLayout.LayoutParams(-1, -2);
            if (i > 0) { if (land) lp.leftMargin = ui.dp(10); else lp.topMargin = ui.dp(10); }
            row.addView(cards[i], lp);
        }
        p.addView(row);
    }
}
