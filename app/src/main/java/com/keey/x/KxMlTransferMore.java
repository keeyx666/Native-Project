package com.keey.x;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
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
 * Dua tab Transfer Master League yang hanya membaca save:
 * - Tawaran: tawaran masuk (iml_market_v1.offers) dan riwayat tawaran saya (iml_market_v1.bids).
 * - Pemain liga: pemain klub di liga lain (iml_world_lg_*), hanya untuk dilihat. Transaksi tetap lewat Pasar
 *   karena commitTransfer hanya bekerja pada dunia liga sendiri (iml_world_v1).
 */
final class KxMlTransferMore {
    private static final int MAX_BIDS = 40;
    private static final int MAX_ROWS = 100;

    private static long lgSel = -1;
    private static String lgPos = "Semua", lgQuery = "";
    private static boolean lgByValue = false;

    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final NativeCareerRepository repo;
    private final SeasonData sd;
    private final KxMasterLeague.Actions act;

    KxMlTransferMore(KxMasterLeague ml, Activity a, KxUi ui, NativeCareerRepository repo, SeasonData sd,
                     KxMasterLeague.Actions act) {
        this.ml = ml;
        this.a = a;
        this.ui = ui;
        this.repo = repo;
        this.sd = sd;
        this.act = act;
    }

    // ================================================================== Tawaran

    void offers(LinearLayout p) throws JSONException {
        JSONObject mk = repo.metaObject("iml_market_v1");
        if (mk == null) { p.addView(ml.emptyPanel("Data tawaran transfer tidak ada di save")); return; }
        JSONArray incoming = mk.optJSONArray("offers");
        JSONArray bids = mk.optJSONArray("bids");

        LinearLayout left = card("Tawaran masuk");
        if (incoming == null || incoming.length() == 0) {
            left.addView(note("Belum ada tawaran masuk untuk pemain Anda."));
        } else {
            left.addView(note(incoming.length() + " tawaran masuk tercatat di save. Rincian tawaran masuk belum didukung di layar ini."));
        }
        int acc = 0, failed = 0, rej = 0, col = 0;
        if (bids != null) for (int i = 0; i < bids.length(); i++) {
            JSONObject b = bids.optJSONObject(i);
            if (b == null) continue;
            switch (b.optString("state", "")) {
                case "accepted": acc++; break;
                case "failed": failed++; break;
                case "rejected": rej++; break;
                case "collapsed": col++; break;
                default: break;
            }
        }
        left.addView(spacer());
        left.addView(subHead("Ringkasan tawaran saya"));
        left.addView(line("Total", String.valueOf(bids == null ? 0 : bids.length())));
        left.addView(line("Diterima", String.valueOf(acc)));
        left.addView(line("Ditolak (tidak dijual)", String.valueOf(rej)));
        left.addView(line("Gagal", String.valueOf(failed)));
        left.addView(line("Batal (pemain pilih klub lain)", String.valueOf(col)));

        LinearLayout right = card("Riwayat tawaran saya");
        if (bids == null || bids.length() == 0) {
            right.addView(note("Belum ada tawaran."));
        } else {
            int shown = 0;
            for (int i = bids.length() - 1; i >= 0 && shown < MAX_BIDS; i--) {
                JSONObject b = bids.optJSONObject(i);
                if (b == null) continue;
                right.addView(bidRow(b));
                shown++;
            }
            if (bids.length() > shown) right.addView(note("Menampilkan " + shown + " tawaran terbaru dari " + bids.length() + "."));
        }
        LinearLayout row = new LinearLayout(a);
        row.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, -2, 1.7f);
        rl.leftMargin = ui.dp(10);
        row.addView(right, rl);
        p.addView(row);
    }

    private View bidRow(JSONObject b) {
        String state = b.optString("state", "");
        int col;
        switch (state) {
            case "accepted": col = KxMasterLeague.GRN; break;
            case "rejected": case "failed": case "collapsed": col = KxMasterLeague.RED; break;
            default: col = KxMasterLeague.MUT;
        }
        long league = b.optLong("league", -1);
        String player = playerName(b.optString("source", ""), league);
        String pos = b.optString("position", "");
        String club = clubName(b.optLong("team", -1), league);

        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(ui.dp(4), ui.dp(7), ui.dp(4), ui.dp(7));

        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.addView(KxMasterLeague.label(a, (pos.isEmpty() ? "" : pos + " · ") + player, 13.5f, KxMasterLeague.TXT, true));
        String reason = reasonLabel(b.optString("reason", ""));
        l.addView(KxMasterLeague.label(a, "dari " + club + " · " + b.optString("date", "")
                + (reason.isEmpty() ? "" : " · " + reason), 11, KxMasterLeague.MUT, false));
        if ("accepted".equals(state) && b.has("wage")) {
            l.addView(KxMasterLeague.label(a, "Gaji " + KxUi.moneyK(b.optDouble("wage", 0)) + "/minggu · "
                    + b.optInt("years", 0) + " tahun · " + GameLabels.roleLabel(roleKey(b.optString("role", ""))),
                    11, KxMasterLeague.MUT, false));
        }
        r.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout rr = new LinearLayout(a);
        rr.setOrientation(LinearLayout.VERTICAL);
        rr.setGravity(Gravity.END);
        rr.addView(KxMasterLeague.label(a, stateLabel(state), 13, col, true));
        double fee = b.optDouble("fee", b.optDouble("bid", 0));
        rr.addView(KxMasterLeague.label(a, "Tawaran " + KxUi.moneyM(fee), 11, KxMasterLeague.MUT, false));
        r.addView(rr);
        return r;
    }

    static String stateLabel(String s) {
        switch (s) {
            case "accepted": return "Diterima";
            case "rejected": return "Ditolak";
            case "failed": return "Gagal";
            case "collapsed": return "Batal";
            default: return s.isEmpty() ? "Menunggu" : s;
        }
    }

    static String reasonLabel(String r) {
        switch (r == null ? "" : r) {
            case "": return "";
            case "nfs": return "tidak dijual";
            case "roster-full": return "skuad penuh";
            case "competition-lost": return "pemain memilih klub lain";
            default: return r;
        }
    }

    /** Peran dari save asli (mis. core) dipetakan ke kunci yang dikenal GameLabels; sisanya apa adanya. */
    static String roleKey(String role) {
        return "core".equals(role) ? "starter" : role == null ? "" : role;
    }

    String playerName(String source, long league) {
        try {
            JSONObject w = league > 0 ? repo.metaObject("iml_world_lg_" + league) : null;
            JSONObject pl = w == null ? null : w.optJSONObject("players");
            JSONObject o = pl == null ? null : pl.optJSONObject(source);
            if (o == null) {
                JSONObject own = repo.metaObject("iml_world_v1");
                pl = own == null ? null : own.optJSONObject("players");
                o = pl == null ? null : pl.optJSONObject(source);
            }
            String n = o == null ? "" : o.optString("name", "");
            if (!n.isEmpty() && !"null".equals(n)) return PlayerNames.formatDisplayName(n);
        } catch (JSONException ignored) { }
        return "Pemain #" + source;
    }

    String clubName(long team, long league) {
        if (team < 0) return "-";
        try {
            if (league > 0) {
                JSONObject w = repo.metaObject("iml_world_lg_" + league);
                JSONObject clubs = w == null ? null : w.optJSONObject("clubs");
                JSONObject c = clubs == null ? null : clubs.optJSONObject(String.valueOf(team));
                if (c != null && !c.optString("name", "").isEmpty()) return c.optString("name");
            }
        } catch (JSONException ignored) { }
        return sd.clubName(team);
    }

    // ================================================================== Pemain liga

    void leaguePlayers(LinearLayout p) throws JSONException {
        List<Long> leagues = new ArrayList<>();
        for (long id : sd.availableLeagues()) {
            if (id == sd.competition()) continue;
            JSONObject w = repo.metaObject("iml_world_lg_" + id);
            if (w != null && w.optJSONObject("players") != null) leagues.add(id);
        }
        if (leagues.isEmpty()) { p.addView(ml.emptyPanel("Data pemain liga lain belum ada di save")); return; }
        if (!leagues.contains(lgSel)) lgSel = leagues.get(0);

        String[] names = new String[leagues.size()];
        for (int i = 0; i < names.length; i++) names[i] = SeasonData.leagueName(leagues.get(i));
        p.addView(ml.subTabs(names, SeasonData.leagueName(lgSel), t -> {
            for (long id : leagues) if (SeasonData.leagueName(id).equals(t)) lgSel = id;
            act.refresh();
        }), ml.margins(0, 0, 0, 8));

        LinearLayout f = new LinearLayout(a);
        f.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.EditText q = new android.widget.EditText(a);
        q.setSingleLine(true);
        q.setHint(Lang.t("Cari nama"));
        q.setText(lgQuery);
        q.setTextSize(13);
        q.setTextColor(KxMasterLeague.TXT);
        q.setHintTextColor(KxMasterLeague.MUT);
        q.setPadding(ui.dp(10), 0, ui.dp(10), 0);
        q.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.9f), 3, KxMasterLeague.LINE));
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        q.setOnEditorActionListener((v, id, ev) -> { lgQuery = q.getText().toString().trim(); act.refresh(); return true; });
        f.addView(q, new LinearLayout.LayoutParams(0, ui.dp(36), 1f));
        TextView sort = KxMasterLeague.blueButton(a, ui, lgByValue ? "Urut: Nilai" : "Urut: OVR", false);
        sort.setOnClickListener(v -> { lgByValue = !lgByValue; act.refresh(); });
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ui.dp(104), ui.dp(36));
        sl.leftMargin = ui.dp(6);
        f.addView(sort, sl);
        p.addView(f, ml.margins(0, 0, 0, 6));

        LinearLayout chips = new LinearLayout(a);
        for (String g : new String[]{"Semua", "GK", "Belakang", "Tengah", "Depan"})
            chips.addView(chip(g, g.equals(lgPos), v -> { lgPos = g; act.refresh(); }));
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chips);
        p.addView(hs, ml.margins(0, 0, 0, 8));

        JSONObject w = repo.metaObject("iml_world_lg_" + lgSel);
        JSONObject players = w.optJSONObject("players");
        JSONObject clubs = w.optJSONObject("clubs");
        List<JSONObject> rows = new ArrayList<>();
        String qq = lgQuery.toLowerCase(Locale.ROOT);
        java.util.Iterator<String> it = players.keys();
        while (it.hasNext()) {
            JSONObject o = players.optJSONObject(it.next());
            if (o == null || o.optLong("club", 0) <= 0 || !"active".equalsIgnoreCase(o.optString("status", "active"))) continue;
            String pos = o.optString("pos", "");
            if (!"Semua".equals(lgPos) && !lgPos.equals(posGroup(pos))) continue;
            JSONObject c = clubs == null ? null : clubs.optJSONObject(String.valueOf(o.optLong("club")));
            String club = c == null ? "" : c.optString("name", "");
            String name = o.optString("name", "");
            if (!qq.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(qq)
                    && !pos.toLowerCase(Locale.ROOT).contains(qq) && !club.toLowerCase(Locale.ROOT).contains(qq)) continue;
            JSONObject item = new JSONObject();
            item.put("name", name.isEmpty() || "null".equals(name) ? "Pemain" : name);
            item.put("position", pos);
            item.put("overall", o.optInt("ovr", 0));
            item.put("value", o.optDouble("value", 0));
            item.put("born", o.optString("born", ""));
            item.put("ca", o.optInt("ca", 0));
            item.put("pa", o.optInt("pa", 0));
            item.put("club_name", club);
            rows.add(item);
        }
        if (lgByValue) Collections.sort(rows, (x, y) -> Double.compare(y.optDouble("value"), x.optDouble("value")));
        else Collections.sort(rows, (x, y) -> Integer.compare(y.optInt("overall"), x.optInt("overall")));

        p.addView(KxMasterLeague.label(a, rows.size() + " pemain · hanya untuk dilihat; transaksi lewat tab Pasar (liga sendiri)",
                11.5f, KxMasterLeague.MUT, false), ml.margins(0, 0, 0, 6));
        p.addView(table(rows));
    }

    private View table(List<JSONObject> rows) {
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.92f), 4, KxMasterLeague.LINE));
        LinearLayout h = new LinearLayout(a);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(6));
        h.addView(head("Posisi", 0.7f, Gravity.START));
        h.addView(head("Pemain", 1.9f, Gravity.START));
        h.addView(head("Klub", 1.6f, Gravity.START));
        h.addView(head("Usia", 0.55f, Gravity.CENTER));
        h.addView(head("Rating", 1.0f, Gravity.CENTER));
        h.addView(head("Potensi", 1.0f, Gravity.CENTER));
        h.addView(head("Nilai", 1.0f, Gravity.END));
        t.addView(h);
        int n = Math.min(rows.size(), MAX_ROWS);
        for (int i = 0; i < n; i++) t.addView(row(rows.get(i)));
        if (rows.size() > n) {
            TextView more = KxMasterLeague.label(a, "Tampil " + n + " teratas. Persempit dengan filter atau cari nama.",
                    11.5f, KxMasterLeague.MUT, false);
            more.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
            t.addView(more);
        }
        return t;
    }

    private View row(JSONObject o) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        String pos = o.optString("position", "");
        r.addView(posChip(pos), new LinearLayout.LayoutParams(0, -2, 0.7f));
        r.addView(KxMasterLeague.label(a, PlayerNames.formatDisplayName(o.optString("name", "Pemain")), 13, KxMasterLeague.TXT, true),
                new LinearLayout.LayoutParams(0, -2, 1.9f));
        r.addView(KxMasterLeague.label(a, o.optString("club_name", "-"), 12, KxMasterLeague.MUT, false),
                new LinearLayout.LayoutParams(0, -2, 1.6f));
        int age = ml.ageOf(o);
        TextView at = KxMasterLeague.label(a, age > 0 ? String.valueOf(age) : "-", 13, KxMasterLeague.TXT, false);
        at.setGravity(Gravity.CENTER);
        r.addView(at, new LinearLayout.LayoutParams(0, -2, 0.55f));
        int ovr = o.optInt("overall");
        r.addView(stars(KxMasterLeague.stars(ovr), KxMasterLeague.YEL), new LinearLayout.LayoutParams(0, -2, 1.0f));
        r.addView(stars(KxMasterLeague.stars(potentialOvr(o)), KxMasterLeague.GRN), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView v = KxMasterLeague.label(a, KxUi.moneyM(o.optDouble("value")), 12.5f, KxMasterLeague.YEL, true);
        v.setGravity(Gravity.END);
        r.addView(v, new LinearLayout.LayoutParams(0, -2, 1.0f));
        return r;
    }

    /** OVR potensi = OVR + (PA − CA) / 2, sama dengan layar Pasar. */
    static int potentialOvr(JSONObject o) {
        int ovr = o.optInt("overall"), pa = o.optInt("pa"), ca = o.optInt("ca");
        int growth = pa > 0 && ca > 0 ? Math.max(0, (pa - ca) / 2) : 0;
        return Math.min(99, ovr + growth);
    }

    static String posGroup(String pos) {
        if (pos == null) return "";
        switch (pos) {
            case "GK": return "GK";
            case "CB": case "LB": case "RB": return "Belakang";
            case "DMF": case "CMF": case "AMF": case "LMF": case "RMF": return "Tengah";
            default: return "Depan";
        }
    }

    // ------------------------------------------------------------------ komponen

    private TextView head(String s, float weight, int grav) {
        TextView t = KxMasterLeague.label(a, s, 11, KxMasterLeague.MUT, true);
        t.setGravity(grav);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, weight));
        return t;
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

    private View stars(int n, int color) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) sb.append(i < n ? '★' : '☆');
        TextView t = KxMasterLeague.label(a, sb.toString(), 11.5f, color, false);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private TextView chip(String s, boolean on, View.OnClickListener l) {
        TextView t = KxMasterLeague.label(a, s, 12, on ? KxMasterLeague.INK : KxMasterLeague.TXT, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(ui.dp(12), 0, ui.dp(12), 0);
        t.setBackground(ui.ripple(KxMasterLeague.rect(ui, on ? KxMasterLeague.YEL : KxMasterLeague.panelA(0.7f), 14,
                on ? 0 : KxMasterLeague.LINE), 14));
        if (on) t.setTextColor(ThemeManager.onColor(KxMasterLeague.YEL));
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, ui.dp(30));
        lp.rightMargin = ui.dp(6);
        t.setLayoutParams(lp);
        return t;
    }

    private LinearLayout card(String name) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(12));
        c.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.92f), 4, KxMasterLeague.LINE));
        TextView t = KxMasterLeague.label(a, name, 12, KxMasterLeague.MUT, true);
        t.setPadding(0, ui.dp(4), 0, ui.dp(6));
        c.addView(t);
        return c;
    }

    private TextView subHead(String s) {
        TextView t = KxMasterLeague.label(a, s, 12, KxMasterLeague.MUT, true);
        t.setPadding(0, ui.dp(4), 0, ui.dp(4));
        return t;
    }

    private View spacer() {
        View v = new View(a);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, ui.dp(10)));
        return v;
    }

    private TextView note(String s) {
        TextView t = KxMasterLeague.label(a, s, 12, KxMasterLeague.MUT, false);
        t.setSingleLine(false);
        t.setPadding(0, ui.dp(8), 0, 0);
        return t;
    }

    private LinearLayout line(String left, String right) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, ui.dp(5), 0, ui.dp(5));
        r.addView(KxMasterLeague.label(a, left, 13, KxMasterLeague.MUT, false), new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(KxMasterLeague.label(a, right, 13, KxMasterLeague.TXT, true));
        return r;
    }
}
