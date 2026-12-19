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
import java.util.List;
import java.util.Locale;

/**
 * Ikhtisar klub bergaya Master League (kartu klub, peringkat, poin, gol, kebobolan, kekuatan,
 * komposisi skuad, hasil terbaru, laga berikutnya, pencetak gol, ringkasan keuangan).
 * Hanya membaca save; tidak mengubah data apa pun.
 */
final class KxMlClub {
    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final NativeCareerRepository repo;
    private final SeasonData sd;
    private boolean compact;

    KxMlClub(KxMasterLeague ml, Activity a, KxUi ui, NativeCareerRepository repo, SeasonData sd) {
        this.ml = ml;
        this.a = a;
        this.ui = ui;
        this.repo = repo;
        this.sd = sd;
    }

    View page() throws JSONException {
        compact = a.getResources().getConfiguration().orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        long me = sd.myTeam();
        LinearLayout p = ml.pageBox();
        p.addView(ml.title("Ikhtisar klub"));

        List<SeasonData.Row> table = new ArrayList<>();
        JSONObject st = sd.myState();
        if (st != null) {
            table.addAll(sd.standings(st, sd.competition()));
            Collections.sort(table, (x, y) -> y.pts != x.pts ? y.pts - x.pts : y.gd() != x.gd() ? y.gd() - x.gd() : y.gf - x.gf);
        }
        SeasonData.Row mine = null;
        int rank = 0;
        for (int i = 0; i < table.size(); i++) if (table.get(i).id == me) { mine = table.get(i); rank = i + 1; break; }
        List<SeasonData.Match> played = new ArrayList<>(), upcoming = new ArrayList<>();
        if (st != null) {
            for (SeasonData.Match m : sd.teamMatches(st, me)) (m.played() ? played : upcoming).add(m);
        }

        LinearLayout left = new LinearLayout(a);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(clubCard(me, played));

        LinearLayout mid = new LinearLayout(a);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.addView(statGrid(me, mine, rank, table, played));
        mid.addView(resultsAndNext(me, played, upcoming), ml.margins(0, 10, 0, 0));

        LinearLayout right = new LinearLayout(a);
        right.setOrientation(LinearLayout.VERTICAL);
        right.addView(financeCard());
        right.addView(scorersCard(), ml.margins(0, 10, 0, 0));

        if (compact) {
            // Layar potret: susun kartu ke bawah agar tidak terjepit dalam tiga kolom.
            p.addView(left, new LinearLayout.LayoutParams(-1, -2));
            p.addView(mid, ml.margins(0, 10, 0, 0));
            p.addView(right, ml.margins(0, 10, 0, 0));
        } else {
            LinearLayout row = new LinearLayout(a);
            row.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams ml1 = new LinearLayout.LayoutParams(0, -2, 2.3f);
            ml1.leftMargin = ui.dp(10);
            row.addView(mid, ml1);
            LinearLayout.LayoutParams ml2 = new LinearLayout.LayoutParams(0, -2, 1.3f);
            ml2.leftMargin = ui.dp(10);
            row.addView(right, ml2);
            p.addView(row);
        }
        return ml.scroll(p);
    }

    // ------------------------------------------------------------------ kartu klub

    private LinearLayout panel() {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.9f), 6, KxMasterLeague.LINE));
        box.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        return box;
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        return KxMasterLeague.label(a, s, sp, color, bold);
    }

    private View kv(String k, String v, int vColor) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, ui.dp(6), 0, ui.dp(6));
        r.addView(text(k, 12.5f, KxMasterLeague.MUT, false), new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(text(v, 13, vColor, true));
        return r;
    }

    private View divider() {
        View v = new View(a);
        v.setBackgroundColor(KxMasterLeague.LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, 1));
        return v;
    }

    private View clubCard(long me, List<SeasonData.Match> played) throws JSONException {
        LinearLayout box = panel();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(ml.crest(me, 72));
        TextView name = text(sd.clubName(me), 20, KxMasterLeague.TXT, true);
        name.setGravity(Gravity.CENTER);
        box.addView(name, ml.margins(0, 8, 0, 0));
        TextView sub = text(sd.myLeagueName() + " · Musim " + sd.season(), 12.5f, KxMasterLeague.MUT, false);
        sub.setGravity(Gravity.CENTER);
        box.addView(sub, ml.margins(0, 2, 0, 8));
        TextView changeClub = KxMasterLeague.whiteButton(a, ui, "Ganti klub");
        changeClub.setOnClickListener(v -> ml.showClubSwitch());
        box.addView(changeClub, ml.margins(0, 4, 0, 4));

        LinearLayout dots = new LinearLayout(a);
        dots.setGravity(Gravity.CENTER);
        int from = Math.max(0, played.size() - 5);
        for (int i = from; i < played.size(); i++) {
            char res = played.get(i).resultFor(me);
            TextView b = text(String.valueOf(res), 11, KxMasterLeague.TXT, true);
            b.setGravity(Gravity.CENTER);
            b.setBackground(KxMasterLeague.rect(ui, res == 'M' ? 0xFF13A35A : res == 'K' ? KxMasterLeague.RED : 0xFF7A8099, 3, 0));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24));
            lp.leftMargin = ui.dp(2);
            lp.rightMargin = ui.dp(2);
            dots.addView(b, lp);
        }
        box.addView(dots, ml.margins(0, 0, 0, 10));

        String coach = "Kamu";
        try { String n = repo.coach().optString("name", ""); if (!n.isEmpty()) coach = n; } catch (JSONException ignored) { }
        LinearLayout rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.addView(divider());
        rows.addView(kv("Pelatih", coach, KxMasterLeague.TXT));
        rows.addView(divider());
        int titles = 0;
        JSONArray honors = repo.metaArray("iml_honors_v1");
        for (int i = 0; honors != null && i < honors.length(); i++) {
            JSONObject h = honors.optJSONObject(i);
            if (h != null && h.optBoolean("is_champion", false) && h.optLong("team", -1) == me) titles++;
        }
        rows.addView(kv("Gelar liga", String.valueOf(titles), KxMasterLeague.YEL));
        rows.addView(divider());
        rows.addView(kv("Pemain di skuad", String.valueOf(repo.playerCount()), KxMasterLeague.TXT));
        box.addView(rows, new LinearLayout.LayoutParams(-1, -2));
        return box;
    }

    // ------------------------------------------------------------------ kartu statistik

    private View tile(String head, String big, String sub, int accent) {
        LinearLayout t = panel();
        t.addView(text(head, 11.5f, KxMasterLeague.MUT, true));
        TextView v = text(big, 24, KxMasterLeague.TXT, true);
        t.addView(v, ml.margins(0, 4, 0, 0));
        TextView s = text(sub, 11.5f, accent, false);
        s.setSingleLine(false);
        s.setMaxLines(2);
        t.addView(s, ml.margins(0, 3, 0, 0));
        return t;
    }

    private View statGrid(long me, SeasonData.Row mine, int rank, List<SeasonData.Row> table, List<SeasonData.Match> played) throws JSONException {
        int games = mine == null ? 0 : mine.p;
        int pts = mine == null ? 0 : mine.pts;
        String rankBig = rank > 0 ? rank + "/" + Math.max(table.size(), rank) : "-";
        String rankSub = "";
        if (rank == 1 && table.size() > 1) rankSub = "Unggul " + (pts - table.get(1).pts) + " poin dari peringkat 2";
        else if (rank > 1) rankSub = "Tertinggal " + (table.get(0).pts - pts) + " poin dari puncak";

        String ppm = games > 0 ? String.format(Locale.US, "%.2f/laga", pts / (double) games) : "-";
        String gf = mine == null ? "0" : String.valueOf(mine.gf);
        String gfSub = games > 0 ? String.format(Locale.US, "%.1f gol per laga", mine.gf / (double) games) : "Belum ada laga";
        int ga = mine == null ? 0 : mine.ga;
        int clean = 0;
        for (SeasonData.Match m : played) if ((m.home == me ? m.ag : m.hg) == 0) clean++;
        String gaSub = games > 0 ? String.format(Locale.US, "Rata-rata %.1f · clean sheet %d", ga / (double) games, clean) : "Belum ada laga";

        int[] grp = new int[4]; // GK, DF, MF, FW
        double ageSum = 0;
        int n = repo.playerCount();
        for (int i = 0; i < n; i++) {
            JSONObject pl = repo.playerView(i);
            String g = GameLabels.group(GameData.positionName(NativeCareerRepository.param(pl, 0)));
            grp[g.equals("GK") ? 0 : g.equals("DF") ? 1 : g.equals("MF") ? 2 : 3]++;
            ageSum += NativeCareerRepository.age(pl);
        }
        String comp = n == 0 ? "-" : String.format(Locale.US, "GK %d%% · DF %d%% · MF %d%% · FW %d%%",
                pct(grp[0], n), pct(grp[1], n), pct(grp[2], n), pct(grp[3], n));
        String ageSub = n == 0 ? "" : String.format(Locale.US, "%d pemain · usia rata-rata %.1f", n, ageSum / n);

        View[] tiles = {
                tile("Peringkat liga", rankBig, rankSub, KxMasterLeague.GRN),
                tile("Poin", String.valueOf(pts), ppm, KxMasterLeague.MUT),
                tile("Gol", gf, gfSub, KxMasterLeague.MUT),
                tile("Kebobolan", String.valueOf(ga), gaSub, KxMasterLeague.MUT),
                tile("Kekuatan tim", String.valueOf(ml.strength(me)), "Rata-rata OVR 11 terbaik", KxMasterLeague.MUT),
                tile("Komposisi skuad", n + " pemain", ageSub + "\n" + comp, KxMasterLeague.MUT)};
        int cols = compact ? 2 : 3;
        LinearLayout grid = new LinearLayout(a);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        for (int i = 0; i < tiles.length; i++) {
            if (i % cols == 0) {
                row = new LinearLayout(a);
                grid.addView(row, ml.margins(0, i == 0 ? 0 : 8, 0, 0));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
            if (i % cols > 0) lp.leftMargin = ui.dp(8);
            row.addView(tiles[i], lp);
        }
        return grid;
    }

    private static String shortDate(String d) {
        if (d == null) return "";
        return d.length() >= 10 ? d.substring(5, 10) : d;
    }

    private static int pct(int part, int total) {
        return total == 0 ? 0 : Math.round(part * 100f / total);
    }

    // ------------------------------------------------------------------ hasil & berikutnya

    private View matchRow(SeasonData.Match m, long me, boolean played) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, ui.dp(5), 0, ui.dp(5));
        TextView pk = text("P" + m.round, 11, KxMasterLeague.MUT, false);
        r.addView(pk, new LinearLayout.LayoutParams(ui.dp(34), -2));
        r.addView(text(m.home == me ? "K" : "T", 11, KxMasterLeague.MUT, true), new LinearLayout.LayoutParams(ui.dp(18), -2));
        long opp = m.home == me ? m.away : m.home;
        r.addView(ml.crest(opp, 22));
        TextView nm = text(sd.clubName(opp), 13, KxMasterLeague.TXT, true);
        nm.setPadding(ui.dp(8), 0, 0, 0);
        r.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
        if (played) {
            char res = m.resultFor(me);
            TextView b = text(m.hg + "-" + m.ag, 12.5f, KxMasterLeague.TXT, true);
            b.setGravity(Gravity.CENTER);
            b.setBackground(KxMasterLeague.rect(ui, res == 'M' ? 0xFF13A35A : res == 'K' ? KxMasterLeague.RED : 0xFF7A8099, 3, 0));
            r.addView(b, new LinearLayout.LayoutParams(ui.dp(46), ui.dp(24)));
        } else {
            r.addView(text(shortDate(m.date), 12, KxMasterLeague.MUT, false));
        }
        return r;
    }

    private View listPanel(String title, List<SeasonData.Match> list, long me, boolean played, String empty) {
        LinearLayout box = panel();
        box.addView(text(title, 14, KxMasterLeague.YEL, true), ml.margins(0, 0, 0, 4));
        if (list.isEmpty()) box.addView(text(empty, 12.5f, KxMasterLeague.MUT, false), ml.margins(0, 4, 0, 6));
        for (SeasonData.Match m : list) {
            box.addView(divider());
            box.addView(matchRow(m, me, played));
        }
        return box;
    }

    private View resultsAndNext(long me, List<SeasonData.Match> played, List<SeasonData.Match> upcoming) {
        List<SeasonData.Match> last = new ArrayList<>();
        for (int i = played.size() - 1; i >= 0 && last.size() < 5; i--) last.add(played.get(i));
        List<SeasonData.Match> next = new ArrayList<>(upcoming.subList(0, Math.min(5, upcoming.size())));
        View l = listPanel("Hasil terbaru", last, me, true, "Belum ada laga dimainkan musim ini.");
        View r = listPanel("Selanjutnya", next, me, false, "Tidak ada laga tersisa musim ini.");
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(compact ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        if (compact) {
            row.addView(l, new LinearLayout.LayoutParams(-1, -2));
            row.addView(r, ml.margins(0, 8, 0, 0));
        } else {
            row.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, -2, 1f);
            rl.leftMargin = ui.dp(8);
            row.addView(r, rl);
        }
        return row;
    }

    // ------------------------------------------------------------------ keuangan & pencetak gol

    private View financeCard() throws JSONException {
        LinearLayout box = panel();
        box.addView(text("Keuangan klub", 14, KxMasterLeague.YEL, true), ml.margins(0, 0, 0, 4));
        box.addView(divider());
        box.addView(kv("Anggaran transfer", KxUi.money(repo.budget()), KxMasterLeague.TXT));
        int total = 0;
        for (int i = 0; i < repo.playerCount(); i++) {
            JSONObject ct = repo.playerView(i).optJSONObject("_iml_contract");
            total += ct == null ? 0 : ct.optInt("wage", 0);
        }
        double cap = 0;
        JSONObject f = repo.metaObject("iml_finance_v1");
        JSONObject w = repo.metaObject("iml_world_v1");
        JSONObject clubs = w == null ? null : w.optJSONObject("clubs");
        JSONObject me = clubs == null ? null : clubs.optJSONObject(String.valueOf(sd.myTeam()));
        if (me != null) cap = me.optDouble("wage_cap", 0);
        box.addView(divider());
        box.addView(kv("Gaji / batas", KxUi.moneyK(total) + (cap > 0 ? " / " + KxUi.moneyK(cap) : ""),
                cap > 0 && total > cap ? KxMasterLeague.RED : KxMasterLeague.TXT));
        if (f != null) {
            box.addView(divider());
            box.addView(kv("Pendapatan per minggu", KxUi.moneyM(f.optDouble("rev_week", 0)), KxMasterLeague.GRN));
        }
        TextView go = KxMasterLeague.whiteButton(a, ui, "Buka Keuangan");
        go.setOnClickListener(v -> ml.open("ml", "Keuangan"));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, ui.dp(38));
        gl.topMargin = ui.dp(8);
        box.addView(go, gl);
        return box;
    }

    private View scorersCard() throws JSONException {
        LinearLayout box = panel();
        box.addView(text("Pencetak gol klub", 14, KxMasterLeague.YEL, true), ml.margins(0, 0, 0, 4));
        List<SeasonData.Scorer> list = sd.scorers(false, 30);
        int shown = 0;
        for (SeasonData.Scorer s : list) {
            if (!s.mine || shown >= 5) continue;
            shown++;
            box.addView(divider());
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, ui.dp(5), 0, ui.dp(5));
            PlayerPhotoView face = new PlayerPhotoView(a);
            face.setPlayer(s.name, "CF");
            face.setCard(s.key == null ? "" : s.key.replaceAll("\\D", ""));
            r.addView(face, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34)));
            TextView nm = text(s.name, 13, KxMasterLeague.TXT, true);
            nm.setPadding(ui.dp(8), 0, 0, 0);
            r.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
            r.addView(text(s.goals + " gol · " + s.assists + " assist", 12, KxMasterLeague.YEL, true));
            box.addView(r);
        }
        if (shown == 0) box.addView(text("Belum ada gol musim ini.", 12.5f, KxMasterLeague.MUT, false), ml.margins(0, 4, 0, 6));
        return box;
    }
}
