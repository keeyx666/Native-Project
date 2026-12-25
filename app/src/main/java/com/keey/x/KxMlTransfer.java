package com.keey.x;

import android.app.Activity;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.List;

/**
 * Daftar pemain transfer bergaya Master League: tabel Posisi / Pemain / Klub / Usia / Rating / Potensi / Harga,
 * dan di lanskap panel "Detail pemain" di kanan. Dipakai Pasar, Scouting, Daftar jual dan Pemain bebas.
 * Hanya menampilkan data pasar yang sudah ada; aksi beli/jual memakai alur yang sama seperti sebelumnya.
 */
final class KxMlTransfer {
    private static final int MAX_ROWS = 80;
    private static String selId = "";

    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final SeasonData sd;
    private final KxMasterLeague.Actions act;

    KxMlTransfer(KxMasterLeague ml, Activity a, KxUi ui, SeasonData sd, KxMasterLeague.Actions act) {
        this.ml = ml;
        this.a = a;
        this.ui = ui;
        this.sd = sd;
        this.act = act;
    }

    /** Menambahkan tabel (dan panel detail di lanskap) ke p. */
    void list(LinearLayout p, List<JSONObject> rows, boolean mine) {
        int n = Math.min(rows.size(), MAX_ROWS);
        JSONObject sel = null;
        for (int i = 0; i < n; i++) if (selId.equals(idOf(rows.get(i)))) sel = rows.get(i);
        if (sel == null && n > 0) sel = rows.get(0);

        LinearLayout table = new LinearLayout(a);
        table.setOrientation(LinearLayout.VERTICAL);
        table.setBackground(KxMasterLeague.cardSurface(ui));
        table.addView(headerRow());
        for (int i = 0; i < n; i++) table.addView(row(rows.get(i), mine, rows.get(i) == sel));
        if (rows.size() > n) {
            TextView more = KxMasterLeague.label(a, "Tampil " + n + " teratas. Persempit dengan filter atau cari nama.", 11.5f, KxMasterLeague.MUT, false);
            more.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
            table.addView(more);
        }
        if (sel == null) { p.addView(table); return; }
        DisplayMetrics dm = a.getResources().getDisplayMetrics();
        boolean landscape = dm.widthPixels >= dm.heightPixels;
        int usableWidthDp = Math.round(ml.availableContentWidthPx() / ui.density);
        // Keep the detail panel beside the list only on genuinely wide workspaces.
        // Phones in landscape stack it below the horizontally scrollable player list.
        boolean sideDetail = landscape && usableWidthDp >= 880;

        table.setMinimumWidth(ui.dp(landscape ? 620 : 760));
        HorizontalScrollView tableScroll = new HorizontalScrollView(a);
        tableScroll.setHorizontalScrollBarEnabled(true);
        tableScroll.setFillViewport(false);
        tableScroll.addView(table, new FrameLayout.LayoutParams(-2, -2));

        LinearLayout both = new LinearLayout(a);
        both.setOrientation(sideDetail ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        if (sideDetail) {
            both.addView(tableScroll, new LinearLayout.LayoutParams(0, -2, 1.7f));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, -2, 1f);
            dl.leftMargin = ui.dp(10);
            both.addView(detail(sel, mine), dl);
        } else {
            both.addView(tableScroll, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2);
            dl.topMargin = ui.dp(12);
            both.addView(detail(sel, mine), dl);
        }
        p.addView(both);
    }

    // ------------------------------------------------------------------ tabel

    private View headerRow() {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(6));
        r.addView(head("Posisi", 0, 0.7f, Gravity.START));
        r.addView(head("Pemain", 0, 1.9f, Gravity.START));
        r.addView(head("Klub", 0, 1.5f, Gravity.START));
        r.addView(head("Usia", 0, 0.55f, Gravity.CENTER));
        r.addView(head("Rating", 0, 1.0f, Gravity.CENTER));
        r.addView(head("Potensi", 0, 1.0f, Gravity.CENTER));
        r.addView(head("Harga", 0, 1.1f, Gravity.END));
        return r;
    }

    private TextView head(String s, int w, float weight, int grav) {
        TextView t = KxMasterLeague.label(a, s, 11, KxMasterLeague.MUT, true);
        t.setGravity(grav);
        t.setLayoutParams(new LinearLayout.LayoutParams(w, -2, weight));
        return t;
    }

    private View row(JSONObject o, boolean mine, boolean on) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(ui.dp(12), ui.dp(9), ui.dp(12), ui.dp(9));
        r.setBackground(ui.ripple(KxMasterLeague.rect(ui, on ? KxUi.alpha(KxMasterLeague.BLUE, 0.18f) : 0, 12, on ? KxMasterLeague.BLUE : 0), 12));
        String pos = o.optString("position", "");
        String name = o.optString("name", "Pemain");
        int ovr = o.optInt("overall");
        long club = o.optLong("club_id", -1);

        r.addView(posChip(pos), new LinearLayout.LayoutParams(0, -2, 0.7f));

        LinearLayout who = new LinearLayout(a);
        who.setGravity(Gravity.CENTER_VERTICAL);
        who.addView(photo(o, 32));
        TextView nm = KxMasterLeague.label(a, name, 13, KxMasterLeague.TXT, true);
        nm.setPadding(ui.dp(8), 0, ui.dp(4), 0);
        who.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(who, new LinearLayout.LayoutParams(0, -2, 1.9f));

        LinearLayout cl = new LinearLayout(a);
        cl.setGravity(Gravity.CENTER_VERTICAL);
        if (club > 0) cl.addView(ml.crest(club, 20));
        TextView cn = KxMasterLeague.label(a, club > 0 ? sd.clubName(club) : "Bebas kontrak", 12, KxMasterLeague.MUT, false);
        cn.setPadding(ui.dp(6), 0, 0, 0);
        cl.addView(cn, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(cl, new LinearLayout.LayoutParams(0, -2, 1.5f));

        int age = ml.ageOf(o);
        TextView at = KxMasterLeague.label(a, age > 0 ? String.valueOf(age) : "-", 13, KxMasterLeague.TXT, false);
        at.setGravity(Gravity.CENTER);
        r.addView(at, new LinearLayout.LayoutParams(0, -2, 0.55f));

        r.addView(stars(KxMasterLeague.stars(ovr), KxMasterLeague.YEL), new LinearLayout.LayoutParams(0, -2, 1.0f));
        r.addView(stars(KxMasterLeague.stars(potentialOvr(o)), KxMasterLeague.GRN), new LinearLayout.LayoutParams(0, -2, 1.0f));

        TextView price = KxMasterLeague.label(a, priceOf(o, club), 12.5f, KxMasterLeague.YEL, true);
        price.setGravity(Gravity.END);
        r.addView(price, new LinearLayout.LayoutParams(0, -2, 1.1f));

        r.setOnClickListener(v -> {
            selId = idOf(o); act.refresh();
        });
        return r;
    }

    private String priceOf(JSONObject o, long club) {
        if (club == 0) return "Bebas";
        return KxUi.moneyM(o.optDouble("value"));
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
        t.setBackground(KxMasterLeague.rect(ui, KxUi.alpha(c, 0.18f), 10, 0));
        LinearLayout box = new LinearLayout(a);
        box.addView(t, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(22)));
        return box;
    }

    private View photo(JSONObject o, int sizeDp) {
        PlayerPhotoView ph = new PlayerPhotoView(a);
        ph.setPlayer(o.optString("name", "Pemain"), o.optString("position", ""));
        ph.setCard(String.valueOf(o.opt("card")));
        FrameLayout pic = new FrameLayout(a);
        pic.setBackground(KxMasterLeague.rect(ui, KxUi.mix(KxMasterLeague.BLUE, KxMasterLeague.PANEL, 0.5f), sizeDp / 2f, 0));
        pic.addView(ph, new FrameLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp)));
        pic.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp)));
        return pic;
    }

    private View stars(int n, int color) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) sb.append(i < n ? '★' : '☆');
        TextView t = KxMasterLeague.label(a, sb.toString(), 11.5f, color, false);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    /** OVR potensi = OVR + (PA − CA) / 2, sama dengan laporan scout; tanpa CA/PA dipakai OVR saat ini. */
    private static int potentialOvr(JSONObject o) {
        int ovr = o.optInt("overall"), pa = o.optInt("pa"), ca = o.optInt("ca");
        int growth = pa > 0 && ca > 0 ? Math.max(0, (pa - ca) / 2) : 0;
        return Math.min(99, ovr + growth);
    }

    private static String idOf(JSONObject o) {
        String id = o.optString("world_player_id", "");
        return id.isEmpty() ? String.valueOf(o.opt("card")) : id;
    }

    // ------------------------------------------------------------------ detail (lanskap)

    private View detail(JSONObject o, boolean mine) {
        String id = o.optString("world_player_id"), name = o.optString("name", "Pemain"), pos = o.optString("position", "");
        long club = o.optLong("club_id", -1);
        boolean free = club == 0;
        int ovr = o.optInt("overall");
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(12));
        c.setBackground(KxMasterLeague.cardSurface(ui));
        TextView hd = KxMasterLeague.label(a, "Detail pemain", 12, KxMasterLeague.MUT, true);
        hd.setPadding(0, ui.dp(4), 0, ui.dp(8));
        c.addView(hd);

        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(photo(o, 56));
        LinearLayout info = new LinearLayout(a);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(ui.dp(10), 0, 0, 0);
        info.addView(KxMasterLeague.label(a, name, 16, KxMasterLeague.TXT, true));
        int age = ml.ageOf(o);
        TextView sub = KxMasterLeague.label(a, pos + (age > 0 ? " · " + age + " th" : ""), 12, KxMasterLeague.MUT, false);
        sub.setPadding(0, ui.dp(3), 0, 0);
        info.addView(sub);
        LinearLayout cl = new LinearLayout(a);
        cl.setGravity(Gravity.CENTER_VERTICAL);
        if (club > 0) cl.addView(ml.crest(club, 18));
        TextView cn = KxMasterLeague.label(a, club > 0 ? sd.clubName(club) : "Bebas kontrak", 12, KxMasterLeague.TXT, false);
        cn.setPadding(ui.dp(6), 0, 0, 0);
        cl.addView(cn);
        LinearLayout.LayoutParams cll = new LinearLayout.LayoutParams(-2, -2);
        cll.topMargin = ui.dp(3);
        info.addView(cl, cll);
        top.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(top);

        c.addView(kv("Rating", stars(KxMasterLeague.stars(ovr), KxMasterLeague.YEL)));
        c.addView(kv("Potensi", stars(KxMasterLeague.stars(potentialOvr(o)), KxMasterLeague.GRN)));
        c.addView(kv("Harga klub", KxMasterLeague.label(a, free ? "Bebas" : KxUi.moneyM(o.optDouble("value")), 13, KxMasterLeague.YEL, true)));
        c.addView(kv("Gaji diharapkan", KxMasterLeague.label(a, KxUi.moneyK(o.optDouble("wage")) + "/mg", 13, KxMasterLeague.TXT, true)));

        LinearLayout btns = new LinearLayout(a);
        TextView main;
        if (mine) {
            main = KxMasterLeague.blueButton(a, ui, "Jual / daftarkan", true);
            main.setOnClickListener(v -> act.sell(id, name, club, o.optDouble("value")));
        } else {
            main = KxMasterLeague.blueButton(a, ui, free ? "Rekrut gratis" : "Ajukan tawaran", true);
            main.setOnClickListener(v -> act.buy(id, name, free));
        }
        btns.addView(main, new LinearLayout.LayoutParams(0, ui.dp(40), 1f));
        TextView more = KxMasterLeague.whiteButton(a, ui, "Laporan scout");
        more.setOnClickListener(v -> act.showSub(ml.scoutView(o, mine)));
        LinearLayout.LayoutParams ml2 = new LinearLayout.LayoutParams(0, ui.dp(40), 1f);
        ml2.leftMargin = ui.dp(8);
        btns.addView(more, ml2);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.topMargin = ui.dp(14);
        c.addView(btns, bl);
        return c;
    }

    private View kv(String k, View v) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, ui.dp(7), 0, ui.dp(7));
        r.addView(KxMasterLeague.label(a, k, 12.5f, KxMasterLeague.MUT, false), new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(v);
        return r;
    }
}
