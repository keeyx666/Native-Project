package com.keey.x;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Perkembangan Master League bergaya screenshot. Saat ini: tabel Latihan individu
 * (Posisi / Pemain / Usia / Rating / Potensi / Target / Pengembangan / Akumulasi / Musim ini).
 * Hanya membaca iml_training_v1 dan iml_growth_v1; memilih target tetap lewat dialog lama (KxMasterLeague.pickTraining).
 */
final class KxMlDev {
    private static final int MAX_ROWS = 60;

    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final NativeCareerRepository repo;
    private final KxMasterLeague.Actions act;

    KxMlDev(KxMasterLeague ml, Activity a, KxUi ui, NativeCareerRepository repo, KxMasterLeague.Actions act) {
        this.ml = ml;
        this.a = a;
        this.ui = ui;
        this.repo = repo;
        this.act = act;
    }

    void individual(LinearLayout p) throws JSONException {
        final JSONObject t;
        try { t = KxTraining.root(repo); }
        catch (JSONException e) { p.addView(ml.emptyPanel("Data latihan tidak ada di save")); return; }
        final JSONObject plan = t.getJSONObject("plan");
        final JSONObject ind = plan.getJSONObject("individual");
        final JSONObject pts = t.getJSONObject("points");
        final int load = KxTraining.weekLoad(plan);
        final String focus = plan.optString("focus", "attack");

        // Kenaikan atribut musim terakhir per kartu, dari iml_growth_v1.
        Map<String, Integer> gain = new HashMap<>();
        JSONObject g = repo.metaObject("iml_growth_v1");
        JSONArray ev = g == null ? null : g.optJSONArray("events");
        int lastSeason = -1;
        for (int i = 0; ev != null && i < ev.length(); i++) {
            JSONObject e = ev.optJSONObject(i);
            if (e != null && "training".equals(e.optString("reason"))) lastSeason = Math.max(lastSeason, e.optInt("season"));
        }
        for (int i = 0; ev != null && i < ev.length(); i++) {
            JSONObject e = ev.optJSONObject(i);
            if (e == null || !"training".equals(e.optString("reason")) || e.optInt("season") != lastSeason) continue;
            String c = String.valueOf(e.opt("card"));
            Integer old = gain.get(c);
            gain.put(c, (old == null ? 0 : old) + e.optInt("delta"));
        }

        // Pemain yang berlatih lebih dulu, lalu rating tertinggi.
        List<Integer> order = new ArrayList<>();
        final Map<Integer, Integer> ov = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) { order.add(i); ov.put(i, repo.playerView(i).optInt("_overall", 0)); }
        Collections.sort(order, (x, y) -> {
            try {
                boolean bx = ind.has(repo.cardAt(x)), by = ind.has(repo.cardAt(y));
                if (bx != by) return bx ? -1 : 1;
            } catch (JSONException ignored) { }
            return ov.get(y) - ov.get(x);
        });

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.92f), 4, KxMasterLeague.LINE));
        TextView info = KxMasterLeague.label(a, "Berlatih " + ind.length() + " pemain · ketuk baris untuk memilih atribut · "
                + "kemajuan dihitung tiap pekan dimainkan", 11.5f, KxMasterLeague.MUT, false);
        info.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(4));
        box.addView(info);
        box.addView(headerRow());

        int n = Math.min(order.size(), MAX_ROWS);
        for (int k = 0; k < n; k++) {
            int i = order.get(k);
            String card = repo.cardAt(i);
            box.addView(row(i, card, ind, pts, load, focus, ov.get(i), gain.get(card)));
        }
        if (order.size() > n) {
            TextView more = KxMasterLeague.label(a, "Tampil " + n + " pemain teratas.", 11.5f, KxMasterLeague.MUT, false);
            more.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
            box.addView(more);
        }
        box.setMinimumWidth(ui.dp(760));
        HorizontalScrollView tableScroll = new HorizontalScrollView(a);
        tableScroll.setHorizontalScrollBarEnabled(true);
        tableScroll.setFillViewport(false);
        tableScroll.addView(box, new FrameLayout.LayoutParams(-2, -2));
        p.addView(tableScroll);
    }

    // ------------------------------------------------------------------ tabel

    private View headerRow() {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        r.addView(head("Posisi", 0.7f, Gravity.START));
        r.addView(head("Pemain", 2.0f, Gravity.START));
        r.addView(head("Usia", 0.5f, Gravity.CENTER));
        r.addView(head("Rating", 0.8f, Gravity.CENTER));
        r.addView(head("Potensi", 0.9f, Gravity.CENTER));
        r.addView(head("Target", 1.5f, Gravity.START));
        r.addView(head("Akumulasi periode ini", 1.8f, Gravity.START));
        r.addView(head("Musim ini", 0.8f, Gravity.END));
        return r;
    }

    private TextView head(String s, float weight, int grav) {
        TextView t = KxMasterLeague.label(a, s, 11, KxMasterLeague.MUT, true);
        t.setGravity(grav);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, weight));
        return t;
    }

    private View row(int i, String card, JSONObject ind, JSONObject pts, int load, String focus, int ovr, Integer seasonGain) throws JSONException {
        JSONObject pl = repo.playerView(i);
        String name = repo.displayName(i);
        String pos = GameData.positionName(NativeCareerRepository.param(pl, 0));
        int age = NativeCareerRepository.age(pl);
        JSONObject cc = pl.optJSONObject("_iml_ca");
        int ca = cc == null ? 0 : cc.optInt("ca"), pa = cc == null ? 0 : cc.optInt("pa");
        int attr = ind.optInt(card, -1);
        int pot = pa > 0 && ca > 0 ? Math.min(99, ovr + Math.max(0, (pa - ca) / 2)) : ovr;

        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        r.setBackground(ui.ripple(KxMasterLeague.rect(ui, 0x00000000, 0, 0), 0));
        r.addView(posChip(pos), new LinearLayout.LayoutParams(0, -2, 0.7f));

        LinearLayout who = new LinearLayout(a);
        who.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(photo(card, name, pos, 32));
        TextView nm = KxMasterLeague.label(a, name, 13, KxMasterLeague.TXT, true);
        nm.setPadding(ui.dp(8), 0, ui.dp(4), 0);
        top.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
        who.addView(top);
        
        TextView status = KxMasterLeague.label(a, phase(age, ca, pa), 10.5f, phaseColor(age, ca, pa), false);
        status.setSingleLine(false);
        who.addView(status);
        r.addView(who, new LinearLayout.LayoutParams(0, -2, 2.0f));

        TextView at = KxMasterLeague.label(a, String.valueOf(age), 13, KxMasterLeague.TXT, false);
        at.setGravity(Gravity.CENTER);
        r.addView(at, new LinearLayout.LayoutParams(0, -2, 0.5f));
        TextView ro = KxMasterLeague.label(a, String.valueOf(ovr), 13, KxMasterLeague.YEL, true);
        ro.setGravity(Gravity.CENTER);
        r.addView(ro, new LinearLayout.LayoutParams(0, -2, 0.8f));
        TextView po = KxMasterLeague.label(a, pot > ovr ? ovr + "–" + pot : String.valueOf(pot), 13,
                pot > ovr ? KxMasterLeague.GRN : KxMasterLeague.MUT, pot > ovr);
        po.setGravity(Gravity.CENTER);
        r.addView(po, new LinearLayout.LayoutParams(0, -2, 0.9f));

        TextView tg = KxMasterLeague.label(a, attr >= 0 ? KxMasterLeague.attrLabel(attr) + " " + NativeCareerRepository.param(pl, attr) : "Tidak berlatih",
                11.5f, attr >= 0 ? KxMasterLeague.YEL : KxMasterLeague.MUT, attr >= 0);
        tg.setPadding(ui.dp(8), ui.dp(5), ui.dp(8), ui.dp(5));
        tg.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.6f), 12, KxMasterLeague.LINE));
        LinearLayout tgBox = new LinearLayout(a);
        tgBox.addView(tg);
        r.addView(tgBox, new LinearLayout.LayoutParams(0, -2, 1.5f));

        LinearLayout acc = new LinearLayout(a);
        acc.setOrientation(LinearLayout.VERTICAL);
        if (attr >= 0) {
            double cur = pts.optDouble(card, 0);
            ProgressBar pb = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(100);
            pb.setProgress((int) Math.min(100, cur));
            pb.setProgressTintList(android.content.res.ColorStateList.valueOf(KxMasterLeague.GRN));
            pb.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(KxMasterLeague.LINE));
            acc.addView(pb, new LinearLayout.LayoutParams(-1, ui.dp(6)));
            double wk = KxTraining.weeklyPoints(load, age, ca, pa, KxTraining.inFocus(focus, attr));
            String eta = wk <= 0 ? "Muatan pekan 0" : "+1 dalam ±" + (int) Math.ceil(Math.max(0, 100 - cur) / wk) + " pekan";
            acc.addView(KxMasterLeague.label(a, String.format(java.util.Locale.US, "%.1f/100 · ", cur) + eta, 10.5f, KxMasterLeague.MUT, false));
        } else {
            acc.addView(KxMasterLeague.label(a, "–", 12, KxMasterLeague.MUT, false));
        }
        r.addView(acc, new LinearLayout.LayoutParams(0, -2, 1.8f));
        int sg = seasonGain == null ? 0 : seasonGain;
        TextView ms = KxMasterLeague.label(a, sg > 0 ? "+" + sg : "–", 12.5f, sg > 0 ? KxMasterLeague.GRN : KxMasterLeague.MUT, sg > 0);
        ms.setGravity(Gravity.END);
        r.addView(ms, new LinearLayout.LayoutParams(0, -2, 0.8f));

        r.setOnClickListener(v -> ml.pickTraining(card, name, pl, ind));
        return r;
    }

    /** Fase perkembangan dari usia dan CA/PA yang tersimpan; tidak memakai data menit bermain. */
    private static String phase(int age, int ca, int pa) {
        if (pa > 0 && ca >= pa) return "Mendekati puncak, ruang berkembang tidak banyak";
        if (age <= 24) return "Fase berkembang";
        if (age <= 29) return "Fase puncak";
        return "Fase menurun";
    }

    private static int phaseColor(int age, int ca, int pa) {
        if (pa > 0 && ca >= pa) return 0xFF3FB8FF;
        if (age <= 24) return KxMasterLeague.GRN;
        if (age <= 29) return KxMasterLeague.MUT;
        return 0xFFE4B43A;
    }

    private View posChip(String pos) {
        int c;
        switch (KxMasterLeague.groupOf(pos)) {
            case "GK": c = 0xFFE4B43A; break;
            case "DF": c = 0xFF4FA3FF; break;
            case "FW": c = 0xFFFF6B7A; break;
            default: c = 0xFF39D98A;
        }
        TextView t = KxMasterLeague.label(a, pos, 11, c, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(KxMasterLeague.rect(ui, KxUi.alpha(c, 0.18f), 2, 0));
        LinearLayout box = new LinearLayout(a);
        box.addView(t, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(22)));
        return box;
    }

    private View photo(String card, String name, String pos, int sizeDp) {
        PlayerPhotoView ph = new PlayerPhotoView(a);
        ph.setPlayer(name, pos);
        ph.setCard(card);
        FrameLayout pic = new FrameLayout(a);
        pic.setBackground(KxMasterLeague.rect(ui, KxUi.mix(KxMasterLeague.BLUE, KxMasterLeague.PANEL, 0.5f), sizeDp / 2f, 0));
        pic.addView(ph, new FrameLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp)));
        pic.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp)));
        return pic;
    }

    // ------------------------------------------------------------------ Catatan perkembangan

    void notes(LinearLayout p) throws JSONException {
        JSONObject g = repo.metaObject("iml_growth_v1");
        JSONArray ev = g == null ? null : g.optJSONArray("events");
        if (ev == null || ev.length() == 0) { p.addView(ml.emptyPanel("Belum ada catatan perkembangan")); return; }
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) idx.put(repo.cardAt(i), i);
        LinkedHashMap<String, List<JSONObject>> groups = new LinkedHashMap<>();
        for (int i = ev.length() - 1; i >= 0 && groups.size() < 80; i--) {
            JSONObject e = ev.optJSONObject(i);
            if (e == null) continue;
            String key = e.opt("card") + "|" + e.optInt("season") + "|" + e.optInt("fixture");
            List<JSONObject> l = groups.get(key);
            if (l == null) groups.put(key, l = new ArrayList<>());
            l.add(e);
        }
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.92f), 4, KxMasterLeague.LINE));
        box.addView(panelHead("Catatan perkembangan", groups.size() + " item"));
        for (List<JSONObject> l : groups.values()) {
            JSONObject e0 = l.get(0);
            String card = String.valueOf(e0.opt("card"));
            Integer pi = idx.get(card);
            String name = pi == null ? "#" + card : repo.displayName(pi);
            String pos = pi == null ? "?" : GameData.positionName(NativeCareerRepository.param(repo.playerView(pi), 0));

            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
            r.setBackground(ui.ripple(KxMasterLeague.rect(ui, 0x00000000, 0, 0), 0));
            r.addView(posChip(pos), new LinearLayout.LayoutParams(0, -2, 0.7f));

            LinearLayout who = new LinearLayout(a);
            who.setGravity(Gravity.CENTER_VERTICAL);
            who.addView(photo(card, name, pos, 30));
            TextView nm = KxMasterLeague.label(a, name, 13, KxMasterLeague.TXT, true);
            nm.setSingleLine(true);
            nm.setPadding(ui.dp(8), 0, ui.dp(4), 0);
            who.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
            r.addView(who, new LinearLayout.LayoutParams(0, -2, 2.4f));

            TextView when = KxMasterLeague.label(a, "Musim " + e0.optInt("season") + " · Pekan " + e0.optInt("fixture"), 12, KxMasterLeague.MUT, false);
            r.addView(when, new LinearLayout.LayoutParams(0, -2, 1.6f));

            LinearLayout chips = new LinearLayout(a);
            chips.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            int shown = 0;
            for (JSONObject e : l) {
                if (shown == 4) { chips.addView(chip("+" + (l.size() - 4), KxMasterLeague.MUT)); break; }
                double dlt = e.optDouble("delta");
                int col = dlt < 0 ? 0xFFFF5A5A : KxMasterLeague.GRN;
                String txt;
                if ("potential".equals(e.optString("kind"))) txt = "Potensi " + (dlt >= 0 ? "+" : "") + String.format(java.util.Locale.US, "%.1f", dlt);
                else txt = KxMasterLeague.attrLabel(e.optInt("index")) + " " + KxUi.signed(e.optInt("delta"));
                chips.addView(chip(txt, col));
                shown++;
            }
            r.addView(chips, new LinearLayout.LayoutParams(0, -2, 3.0f));
            if (pi != null) { final int ii = pi; r.setOnClickListener(v -> ml.showDetail(ii)); }
            box.addView(r);
        }
        p.addView(box);
    }

    private View panelHead(String title, String right) {
        LinearLayout h = new LinearLayout(a);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(8));
        h.addView(KxMasterLeague.label(a, title, 12.5f, KxMasterLeague.TXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
        if (right != null) h.addView(KxMasterLeague.label(a, right, 11, KxMasterLeague.MUT, false));
        return h;
    }

    private TextView chip(String s, int color) {
        TextView t = KxMasterLeague.label(a, s, 11, color, true);
        t.setPadding(ui.dp(6), ui.dp(2), ui.dp(6), ui.dp(2));
        t.setBackground(KxMasterLeague.rect(ui, KxUi.alpha(color, 0.16f), 2, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = ui.dp(4);
        t.setLayoutParams(lp);
        return t;
    }

    // ------------------------------------------------------------------ Akademi

    void academy(LinearLayout p, SeasonData sd) throws JSONException {
        JSONObject y = repo.metaObject("iml_youth_v1");
        JSONObject seasons = y == null ? null : y.optJSONObject("seasons");
        if (seasons == null) { p.addView(ml.emptyPanel("Data akademi belum ada di save")); return; }
        String latest = null;
        int ls = -1, total = 0;
        java.util.Iterator<String> it = seasons.keys();
        while (it.hasNext()) {
            String k = it.next();
            JSONObject s = seasons.optJSONObject(k);
            JSONArray dr = s == null ? null : s.optJSONArray("drawn");
            if (dr != null) total += dr.length();
            try {
                int n = Integer.parseInt(k.replaceAll("[^0-9].*$", ""));
                if (n > ls || (n == ls && k.length() > (latest == null ? 0 : latest.length()))) { ls = n; latest = k; }
            } catch (NumberFormatException ignored) { }
        }
        JSONObject cur = latest == null ? null : seasons.optJSONObject(latest);
        JSONArray drawn = cur == null ? null : cur.optJSONArray("drawn");
        if (drawn == null) drawn = new JSONArray();
        int joined = 0;
        for (int i = 0; i < drawn.length(); i++) {
            JSONObject d = drawn.optJSONObject(i);
            if (d != null && "joined".equals(d.optString("state"))) joined++;
        }
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) idx.put(repo.cardAt(i), i);

        boolean landscape = a.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout both = new LinearLayout(a);
        both.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        both.setBaselineAligned(false);

        // panel kiri: ringkasan akademi
        LinearLayout left = new LinearLayout(a);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(14));
        left.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.92f), 4, KxMasterLeague.LINE));
        LinearLayout hd = new LinearLayout(a);
        hd.setGravity(Gravity.CENTER_VERTICAL);
        long me = sd.myTeam();
        hd.addView(ml.crest(me, 44));
        LinearLayout tt = new LinearLayout(a);
        tt.setOrientation(LinearLayout.VERTICAL);
        tt.setPadding(ui.dp(10), 0, 0, 0);
        tt.addView(KxMasterLeague.label(a, "Akademi pemuda", 17, KxMasterLeague.TXT, true));
        tt.addView(KxMasterLeague.label(a, sd.clubName(me), 11.5f, KxMasterLeague.MUT, false));
        hd.addView(tt);
        left.addView(hd);
        LinearLayout stats = new LinearLayout(a);
        String[][] kv = {{String.valueOf(drawn.length()), "Angkatan terbaru"}, {String.valueOf(joined), "Bergabung"}, {String.valueOf(total), "Total lulusan"}};
        for (String[] k : kv) {
            LinearLayout c = new LinearLayout(a);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView v = KxMasterLeague.label(a, k[0], 20, KxMasterLeague.TXT, true);
            v.setGravity(Gravity.CENTER);
            c.addView(v);
            TextView l = KxMasterLeague.label(a, k[1], 10.5f, KxMasterLeague.MUT, false);
            l.setGravity(Gravity.CENTER);
            c.addView(l);
            stats.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = ui.dp(14);
        left.addView(stats, sl);
        if (cur != null && !cur.optString("date").isEmpty()) {
            TextView dt = KxMasterLeague.label(a, "Angkatan " + cur.optString("date"), 11.5f, KxMasterLeague.MUT, false);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
            dl.topMargin = ui.dp(12);
            left.addView(dt, dl);
        }
        if (landscape) both.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));
        else both.addView(left, new LinearLayout.LayoutParams(-1, -2));

        // panel kanan: kartu pemain akademi
        LinearLayout right = new LinearLayout(a);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.92f), 4, KxMasterLeague.LINE));
        right.addView(panelHead("Pemain akademi", "Potensi dari data angkatan; rating hanya bila pemain ada di skuad"));
        if (drawn.length() == 0) {
            TextView e = KxMasterLeague.label(a, "Belum ada pemain akademi", 12, KxMasterLeague.MUT, false);
            e.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(14));
            right.addView(e);
        }
        LinearLayout row = null;
        for (int i = 0; i < drawn.length(); i++) {
            JSONObject d = drawn.optJSONObject(i);
            if (d == null) continue;
            if (i % 2 == 0) {
                row = new LinearLayout(a);
                row.setPadding(ui.dp(10), 0, ui.dp(10), ui.dp(10));
                right.addView(row);
            }
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i % 2 == 1) cl.leftMargin = ui.dp(10);
            row.addView(youthCard(d, idx), cl);
        }
        if (drawn.length() % 2 == 1 && row != null) row.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));

        // Kandidat waiting dapat direkrut melalui transaksi atomik repository Akademi.
        NativeAcademyRepository academy = new NativeAcademyRepository(repo.document());
        JSONArray waitingCandidates = academy.listWaitingCandidates();
        if (waitingCandidates.length() > 0) {
            right.addView(panelHead("Kandidat menunggu", "Rekrut ke skuad klub aktif"));
            for (int wi = 0; wi < waitingCandidates.length(); wi++) {
                final JSONObject candidate = waitingCandidates.getJSONObject(wi);
                LinearLayout candidateRow = new LinearLayout(a);
                candidateRow.setGravity(Gravity.CENTER_VERTICAL);
                candidateRow.setPadding(ui.dp(12), ui.dp(9), ui.dp(12), ui.dp(9));
                TextView detail = KxMasterLeague.label(a,
                        candidate.optString("name", "Pemain Akademi") + "  ·  "
                                + candidate.optString("position", "?") + "  ·  PA "
                                + candidate.optInt("pa"),
                        12, KxMasterLeague.TXT, true);
                candidateRow.addView(detail, new LinearLayout.LayoutParams(0, -2, 1f));
                TextView recruit = KxMasterLeague.label(a, "REKRUT", 10.5f, KxMasterLeague.GRN, true);
                recruit.setGravity(Gravity.CENTER);
                recruit.setPadding(ui.dp(12), ui.dp(9), ui.dp(12), ui.dp(9));
                recruit.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panel2A(0.95f), 4, KxMasterLeague.LINE));
                candidateRow.addView(recruit);
                if (candidate.optBoolean("recruitable", false)) {
                    recruit.setOnClickListener(v -> {
                        try {
                            JSONObject result = academy.recruit(candidate.optString("season_key"),
                                    candidate.optString("candidate_id"), me);
                            recruit.setText("BERGABUNG");
                            recruit.setEnabled(false);
                            android.widget.Toast.makeText(a,
                                    "Berhasil merekrut " + candidate.optString("name")
                                            + " · nomor " + result.optInt("shirt_number"),
                                    android.widget.Toast.LENGTH_SHORT).show();
                        } catch (Exception error) {
                            android.widget.Toast.makeText(a,
                                    error.getMessage() == null ? "Rekrutmen gagal" : error.getMessage(),
                                    android.widget.Toast.LENGTH_LONG).show();
                        }
                    });
                } else {
                    recruit.setText("DATA KURANG");
                    recruit.setEnabled(false);
                    recruit.setAlpha(0.55f);
                    recruit.setOnClickListener(null);
                }
                right.addView(candidateRow);
            }
        }

        if (landscape) {
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, -2, 2.2f);
            rl.leftMargin = ui.dp(10);
            both.addView(right, rl);
        } else {
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
            rl.topMargin = ui.dp(10);
            both.addView(right, rl);
        }
        p.addView(both);
    }

    private View youthCard(JSONObject d, Map<String, Integer> idx) throws JSONException {
        String card = String.valueOf(d.opt("card"));
        String pos = d.optString("position", "?"), name = d.optString("name");
        int pa = d.optInt("pa");
        Integer pi = idx.get(card);
        int ovr = pi == null ? 0 : repo.playerView(pi).optInt("_overall", 0);
        String state = d.optString("state");

        LinearLayout c = new LinearLayout(a);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
        c.setBackground(ui.ripple(KxMasterLeague.rect(ui, KxMasterLeague.panel2A(0.9f), 4, KxMasterLeague.LINE), 4));
        c.addView(photo(card, name, pos, 54));
        LinearLayout mid = new LinearLayout(a);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setPadding(ui.dp(10), 0, 0, 0);
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(posChip(pos));
        TextView st = KxMasterLeague.label(a, "joined".equals(state) ? "Bergabung" : "released".equals(state) ? "Dilepas" : state, 10.5f,
                "joined".equals(state) ? KxMasterLeague.GRN : KxMasterLeague.MUT, true);
        st.setGravity(Gravity.END);
        top.addView(st, new LinearLayout.LayoutParams(0, -2, 1f));
        mid.addView(top);
        TextView nm = KxMasterLeague.label(a, name, 14, KxMasterLeague.TXT, true);
        nm.setSingleLine(true);
        mid.addView(nm);
        JSONObject club = d.optJSONObject("club");
        if (club != null) mid.addView(KxMasterLeague.label(a, "dari " + club.optString("name"), 10.5f, KxMasterLeague.MUT, false));
        TextView rp = KxMasterLeague.label(a, (ovr > 0 ? "Rating " + ovr + "  →  " : "") + "Potensi " + pa, 12, KxMasterLeague.YEL, true);
        mid.addView(rp);
        if (ovr > 0 && pa > 0) {
            ProgressBar pb = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(100);
            pb.setProgress(Math.min(100, ovr * 100 / pa));
            pb.setProgressTintList(android.content.res.ColorStateList.valueOf(KxMasterLeague.GRN));
            pb.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(KxMasterLeague.LINE));
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, ui.dp(5));
            pl.topMargin = ui.dp(4);
            mid.addView(pb, pl);
        }
        c.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
        if (pi != null) { final int ii = pi; c.setOnClickListener(v -> ml.showDetail(ii)); }
        return c;
    }
}
