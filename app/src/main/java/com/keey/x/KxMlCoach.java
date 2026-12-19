package com.keey.x;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Iterator;
import java.util.Locale;

/** Layar Pelatih (Beranda) dan Dompet bergaya Master League. Hanya membaca save, tidak mengubahnya. */
final class KxMlCoach {
    private static final int MAX_LEDGER = 60;

    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final NativeCareerRepository repo;
    private final SeasonData sd;
    private final KxMasterLeague.Actions act;

    KxMlCoach(KxMasterLeague ml, Activity a, KxUi ui, NativeCareerRepository repo,
              SeasonData sd, KxMasterLeague.Actions act) {
        this.ml = ml;
        this.a = a;
        this.ui = ui;
        this.repo = repo;
        this.sd = sd;
        this.act = act;
    }

    // ------------------------------------------------------------------ Pelatih (Beranda)

    View profile() throws JSONException {
        LinearLayout p = ml.pageBox();
        p.addView(ml.title("Pelatih"));
        JSONObject c = repo.coach();
        JSONObject attrs = c.optJSONObject("attributes");
        JSONObject emp = c.optJSONObject("employment");

        int sum = 0, n = 0;
        if (attrs != null) {
            Iterator<String> it = attrs.keys();
            while (it.hasNext()) { sum += attrs.optInt(it.next()); n++; }
        }

        // Kartu pelatih + dompet
        LinearLayout left = card(null);
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout av = new FrameLayout(a);
        av.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.YEL, 40, 0));
        KxIconView ic = new KxIconView(a, "coach", KxUi.INK);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(ui.dp(26), ui.dp(26));
        il.gravity = Gravity.CENTER;
        av.addView(ic, il);
        top.addView(av, new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52)));
        LinearLayout names = new LinearLayout(a);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(ui.dp(12), 0, ui.dp(8), 0);
        names.addView(KxMasterLeague.label(a, c.optString("name", "-"), 18, KxMasterLeague.TXT, true));
        String since = emp == null ? c.optString("created_on", "-") : emp.optString("hired_on", c.optString("created_on", "-"));
        TextView sub = KxMasterLeague.label(a, "Manajer " + sd.clubName(sd.myTeam()) + " · sejak " + since, 11.5f, KxMasterLeague.MUT, false);
        sub.setPadding(0, ui.dp(3), 0, 0);
        names.addView(sub);
        top.addView(names, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout ov = new LinearLayout(a);
        ov.setOrientation(LinearLayout.VERTICAL);
        ov.setGravity(Gravity.END);
        ov.addView(KxMasterLeague.label(a, "Keseluruhan", 10.5f, KxMasterLeague.MUT, false));
        ov.addView(KxMasterLeague.label(a, n == 0 ? "-" : String.valueOf(Math.round(sum / (float) n)), 30, KxMasterLeague.YEL, true));
        top.addView(ov);
        left.addView(top);

        LinearLayout wallet = new LinearLayout(a);
        wallet.setOrientation(LinearLayout.VERTICAL);
        wallet.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        wallet.setBackground(KxMasterLeague.rect(ui, KxUi.alpha(0xFF000000, 0.28f), 4, KxMasterLeague.LINE));
        wallet.addView(KxMasterLeague.label(a, "Dompet pribadi", 11, KxMasterLeague.MUT, true));
        TextView bal = KxMasterLeague.label(a, KxUi.money(repo.walletBalance()), 26, KxMasterLeague.TXT, true);
        bal.setPadding(0, ui.dp(4), 0, ui.dp(6));
        wallet.addView(bal);
        if (emp != null) {
            wallet.addView(line("Gaji kontrak", KxUi.money(emp.optDouble("weekly_wage_eur", 0)) + " / minggu"));
            String next = nextPayday(emp.optString("paid_through", ""));
            if (!next.isEmpty()) wallet.addView(line("Gajian berikutnya", next));
        }
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, -2);
        wl.topMargin = ui.dp(12);
        left.addView(wallet, wl);

        JSONObject bs = c.optJSONObject("bet_stats");
        int bets = bs == null ? 0 : bs.optInt("count", 0);
        left.addView(note(bets == 0 ? "Belum ada taruhan" : bets + " taruhan tercatat"));

        // Kemampuan
        LinearLayout right = card("Kemampuan");
        if (attrs != null) {
            Iterator<String> it = attrs.keys();
            while (it.hasNext()) {
                String k = it.next();
                int v = attrs.optInt(k);
                LinearLayout row = new LinearLayout(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, ui.dp(6), 0, ui.dp(2));
                row.addView(KxMasterLeague.label(a, GameLabels.coachAttrLabel(k), 14, KxMasterLeague.TXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
                row.addView(KxMasterLeague.label(a, String.valueOf(v), 20, v >= 70 ? KxMasterLeague.YEL : KxMasterLeague.TXT, true));
                right.addView(row);
                right.addView(bar(v / 90.0, v >= 70 ? KxMasterLeague.YEL : KxMasterLeague.MUT));
            }
        }
        right.addView(note("Batas kemampuan 90."));
        right.addView(actionButton("Edit pelatih", v -> act.editCoach()));

        columns(p, left, right);
        return ml.scroll(p);
    }

    // ------------------------------------------------------------------ Dompet

    View wallet() throws JSONException {
        LinearLayout p = ml.pageBox();
        p.addView(ml.title("Dompet"));
        JSONObject c = repo.coach();
        JSONObject w = c.optJSONObject("wallet");
        JSONObject emp = c.optJSONObject("employment");

        LinearLayout left = card("Saldo tersedia");
        TextView bal = KxMasterLeague.label(a, KxUi.money(repo.walletBalance()), 28, KxMasterLeague.TXT, true);
        bal.setPadding(0, 0, 0, ui.dp(8));
        left.addView(bal);
        if (emp != null) {
            left.addView(line("Gaji kontrak", KxUi.money(emp.optDouble("weekly_wage_eur", 0))));
            String next = nextPayday(emp.optString("paid_through", ""));
            if (!next.isEmpty()) left.addView(line("Gajian berikutnya", next));
        }
        if (w != null) left.addView(line("Total gaji", KxUi.money(w.optDouble("salary_total_eur", 0))));
        if (emp != null && !emp.optString("paid_through", "").isEmpty()) left.addView(line("Diselesaikan sampai", emp.optString("paid_through")));
        left.addView(note("Uang virtual dalam game. Gaji dibayar setiap 7 hari permainan."));
        left.addView(actionButton("Ubah saldo", v -> act.editWallet()));

        LinearLayout right = card("Riwayat transaksi");
        JSONArray ledger = w == null ? null : w.optJSONArray("ledger");
        if (ledger == null || ledger.length() == 0) {
            right.addView(note("Belum ada transaksi."));
        } else {
            int shown = 0;
            for (int i = ledger.length() - 1; i >= 0 && shown < MAX_LEDGER; i--) {
                JSONObject e = ledger.optJSONObject(i);
                if (e == null) continue;
                right.addView(ledgerRow(e));
                shown++;
            }
            if (ledger.length() > shown) right.addView(note("Menampilkan " + shown + " dari " + ledger.length() + " transaksi terbaru."));
        }
        columns(p, left, right);
        return ml.scroll(p);
    }

    private View ledgerRow(JSONObject e) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(ui.dp(4), ui.dp(6), ui.dp(4), ui.dp(6));
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        String kind = e.optString("kind", "");
        l.addView(KxMasterLeague.label(a, "salary".equals(kind) ? "Gaji manajer" : kind, 13.5f, KxMasterLeague.TXT, true));
        l.addView(KxMasterLeague.label(a, e.optString("date", ""), 11, KxMasterLeague.MUT, false));
        r.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout rr = new LinearLayout(a);
        rr.setOrientation(LinearLayout.VERTICAL);
        rr.setGravity(Gravity.END);
        double amt = e.optDouble("amount_eur", 0);
        rr.addView(KxMasterLeague.label(a, (amt >= 0 ? "+" : "") + KxUi.money(amt), 13.5f, amt >= 0 ? KxMasterLeague.GRN : KxMasterLeague.RED, true));
        rr.addView(KxMasterLeague.label(a, "Saldo " + KxUi.money(e.optDouble("balance_eur", 0)), 11, KxMasterLeague.MUT, false));
        r.addView(rr);
        return r;
    }

    /** Hari gajian berikutnya = tanggal "dibayar sampai" + 7 hari; kosong bila tanggal tidak terbaca. */
    private static String nextPayday(String paidThrough) {
        if (paidThrough == null || paidThrough.length() < 10) return "";
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            f.setLenient(false);
            Date d = f.parse(paidThrough.substring(0, 10));
            if (d == null) return "";
            return f.format(new Date(d.getTime() + 7L * 24L * 3600L * 1000L));
        } catch (java.text.ParseException e) {
            return "";
        }
    }

    // ------------------------------------------------------------------ komponen

    private LinearLayout card(String name) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(12));
        c.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.92f), 4, KxMasterLeague.LINE));
        if (name != null) {
            TextView t = KxMasterLeague.label(a, name, 12, KxMasterLeague.MUT, true);
            t.setPadding(0, ui.dp(4), 0, ui.dp(6));
            c.addView(t);
        }
        return c;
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
        TextView l = KxMasterLeague.label(a, left, 13, KxMasterLeague.MUT, false);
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
        lp.bottomMargin = ui.dp(6);
        track.setLayoutParams(lp);
        return track;
    }

    private View actionButton(String text, View.OnClickListener l) {
        TextView b = KxMasterLeague.label(a, text, 13, KxMasterLeague.TXT, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(ui.dp(14), ui.dp(9), ui.dp(14), ui.dp(9));
        b.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.92f), 4, KxMasterLeague.LINE));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = ui.dp(12);
        b.setLayoutParams(lp);
        return b;
    }

    /** Lanskap: berdampingan; potret: bertumpuk. */
    private void columns(LinearLayout p, View... cards) {
        boolean compact = a.getResources().getConfiguration().screenWidthDp < 700;
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(compact ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        for (int i = 0; i < cards.length; i++) {
            if (compact) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                if (i > 0) lp.topMargin = ui.dp(10);
                row.addView(cards[i], lp);
            } else {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (i > 0) lp.leftMargin = ui.dp(10);
                row.addView(cards[i], lp);
            }
        }
        p.addView(row);
    }
}
