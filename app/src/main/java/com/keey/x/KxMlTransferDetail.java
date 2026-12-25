package com.keey.x;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

/**
 * Detail pemain transfer/scouting satu halaman (tiga panel), mengikuti screenshot referensi:
 * kartu pemain, Laporan scouting + peta posisi, Musim ini + Nilai &amp; transfer.
 * Hanya memakai data pasar yang ada: tinggi, kaki dominan, jenis kartu dan kecocokan posisi lain tidak ada
 * untuk pemain dunia, jadi tidak ditampilkan.
 */
final class KxMlTransferDetail {
    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final SeasonData sd;
    private final KxMasterLeague.Actions act;

    KxMlTransferDetail(KxMasterLeague ml, Activity a, KxUi ui, SeasonData sd, KxMasterLeague.Actions act) {
        this.ml = ml;
        this.a = a;
        this.ui = ui;
        this.sd = sd;
        this.act = act;
    }

    View view(JSONObject o, boolean mine) {
        String name = o.optString("name", "Pemain"), pos = o.optString("position", "");
        long club = o.optLong("club_id", -1);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(12));

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = KxMasterLeague.label(a, "\u2039  Kembali", 13, KxMasterLeague.MUT, true);
        back.setPadding(0, ui.dp(6), ui.dp(12), ui.dp(6));
        back.setOnClickListener(v -> act.refresh());
        head.addView(back);
        head.addView(KxMasterLeague.label(a, name, 22, KxMasterLeague.TXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(KxMasterLeague.label(a, (club > 0 ? sd.clubName(club) : "Bebas kontrak") + " \u00b7 " + pos, 12.5f, KxMasterLeague.MUT, false));
        root.addView(head, new LinearLayout.LayoutParams(-1, -2));

        boolean landscape = a.getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        int usableWidthDp = Math.round(ml.availableContentWidthPx() / ui.density);
        boolean wideWorkspace = landscape && usableWidthDp >= 880;
        LinearLayout cols = new LinearLayout(a);
        cols.setOrientation(wideWorkspace ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        if (wideWorkspace) {
            cols.addView(cardPanel(o, name, pos, club), col(1.0f, false));
            cols.addView(scoutPanel(o, pos), col(1.7f, true));
            cols.addView(sidePanel(o, name, club, mine), col(1.15f, true));
        } else {
            cols.addView(cardPanel(o, name, pos, club),
                    new LinearLayout.LayoutParams(-1, -2));
            cols.addView(scoutPanel(o, pos), stackedPanelParams());
            cols.addView(sidePanel(o, name, club, mine), stackedPanelParams());
        }
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = ui.dp(8);
        root.addView(cols, cl);

        ScrollView sv = new ScrollView(a);
        sv.setFillViewport(true);
        sv.addView(root, new FrameLayout.LayoutParams(-1, -2));
        return sv;
    }

    private LinearLayout.LayoutParams stackedPanelParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = ui.dp(10);
        return p;
    }

    private LinearLayout.LayoutParams col(float w, boolean gap) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -1, w);
        if (gap) l.leftMargin = ui.dp(10);
        return l;
    }

    private LinearLayout panel(String title, String right) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(12));
        c.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.92f), 4, KxMasterLeague.LINE));
        LinearLayout h = new LinearLayout(a);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(KxMasterLeague.label(a, title, 12.5f, KxMasterLeague.TXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
        if (right != null) h.addView(KxMasterLeague.label(a, right, 11, KxMasterLeague.MUT, false));
        h.setPadding(0, 0, 0, ui.dp(8));
        c.addView(h);
        return c;
    }

    private View cardPanel(JSONObject o, String name, String pos, long club) {
        LinearLayout c = panel("Pemain", null);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        PlayerPhotoView ph = new PlayerPhotoView(a);
        ph.setPlayer(name, pos);
        ph.setCard(String.valueOf(o.opt("card")));
        FrameLayout pic = new FrameLayout(a);
        pic.setBackground(KxMasterLeague.rect(ui, KxUi.mix(KxMasterLeague.BLUE, KxMasterLeague.PANEL, 0.5f), 56, 0));
        pic.addView(ph, new FrameLayout.LayoutParams(ui.dp(104), ui.dp(104)));
        c.addView(pic, new LinearLayout.LayoutParams(ui.dp(104), ui.dp(104)));
        TextView nm = KxMasterLeague.label(a, name, 17, KxMasterLeague.TXT, true);
        nm.setGravity(Gravity.CENTER);
        nm.setPadding(0, ui.dp(8), 0, ui.dp(6));
        c.addView(nm);
        LinearLayout chips = new LinearLayout(a);
        chips.setGravity(Gravity.CENTER);
        TextView pc = KxMasterLeague.label(a, pos, 12, KxMasterLeague.RED, true);
        pc.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
        pc.setBackground(KxMasterLeague.rect(ui, KxUi.alpha(KxMasterLeague.RED, 0.18f), 3, 0));
        chips.addView(pc);
        if (club > 0) {
            LinearLayout cc = new LinearLayout(a);
            cc.setGravity(Gravity.CENTER_VERTICAL);
            cc.setPadding(ui.dp(8), ui.dp(3), ui.dp(8), ui.dp(3));
            cc.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panel2A(0.9f), 3, KxMasterLeague.LINE));
            cc.addView(ml.crest(club, 18), new LinearLayout.LayoutParams(ui.dp(18), ui.dp(18)));
            TextView cn = KxMasterLeague.label(a, sd.clubName(club), 12, KxMasterLeague.TXT, true);
            cn.setPadding(ui.dp(6), 0, 0, 0);
            cc.addView(cn);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
            cp.leftMargin = ui.dp(6);
            chips.addView(cc, cp);
        }
        c.addView(chips);
        View sp = new View(a);
        c.addView(sp, new LinearLayout.LayoutParams(-1, ui.dp(16)));
        int age = ml.ageOf(o);
        c.addView(kv("Usia", age > 0 ? age + " thn" : "-"));
        Object until = o.opt("contract_until");
        c.addView(kv("Kontrak s/d", until == null || until == JSONObject.NULL ? "-" : "Musim " + until));
        c.addView(kv("OVR", String.valueOf(o.optInt("overall"))));
        return c;
    }

    private View scoutPanel(JSONObject o, String pos) {
        LinearLayout c = panel("Laporan scouting", "Penilaian dari OVR dan CA/PA");
        int ovr = o.optInt("overall"), ca = o.optInt("ca"), pa = o.optInt("pa");
        int growth = ScoutText.growth(ca, pa);
        c.addView(starRow("Kemampuan saat ini", ScoutText.stars(ovr), KxMasterLeague.YEL, ScoutText.currentLabel(ovr)));
        c.addView(starRow("Potensi", ScoutText.stars(ScoutText.potentialOvr(ovr, ca, pa)), KxMasterLeague.GRN,
                ScoutText.potentialLabel(growth) + (growth > 0 ? " (\u00b1" + growth + " OVR)" : "")));
        String an = ScoutText.ageNote(ml.ageOf(o));
        if (!an.isEmpty()) c.addView(KxMasterLeague.label(a, an, 12, KxMasterLeague.MUT, false), lp(0, 6, 0, 0));

        LinearLayout mid = new LinearLayout(a);
        mid.setGravity(Gravity.CENTER_VERTICAL);
        mid.addView(pitch(pos), new LinearLayout.LayoutParams(ui.dp(250), ui.dp(220)));
        LinearLayout side = new LinearLayout(a);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setPadding(ui.dp(14), 0, 0, 0);
        side.addView(KxMasterLeague.label(a, "Posisi terdaftar", 12, KxMasterLeague.MUT, false));
        TextView pc = KxMasterLeague.label(a, pos, 13, KxMasterLeague.RED, true);
        pc.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
        pc.setBackground(KxMasterLeague.rect(ui, KxUi.alpha(KxMasterLeague.RED, 0.18f), 3, 0));
        side.addView(pc, lp(-2, 4, 0, 0));
        mid.addView(side, new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(mid, lp(-1, 14, 0, 0));
        c.addView(KxMasterLeague.label(a, "Data pasar hanya memuat posisi terdaftar; posisi alami/bisa dimainkan, skill, dan gaya main tidak ada untuk pemain ini.", 11.5f, KxMasterLeague.MUT, false), lp(-1, 12, 0, 0));
        return c;
    }

    private View sidePanel(JSONObject o, String name, long club, boolean mine) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        String wid = o.optString("world_player_id", "");
        LinearLayout season = panel("Liga musim ini", club > 0 ? sd.clubName(club) : null);
        LinearLayout stats = new LinearLayout(a);
        SeasonData.PlayerSeason ps = wid.isEmpty() ? new SeasonData.PlayerSeason() : sd.playerSeason(wid);
        stats.addView(stat("Gol", ps.apps > 0 ? String.valueOf(ps.goals) : "\u2013"), new LinearLayout.LayoutParams(0, -2, 1f));
        stats.addView(stat("Assist", ps.apps > 0 ? String.valueOf(ps.assists) : "\u2013"), new LinearLayout.LayoutParams(0, -2, 1f));
        stats.addView(stat("Laga", ps.apps > 0 ? String.valueOf(ps.apps) : "\u2013"), new LinearLayout.LayoutParams(0, -2, 1f));
        season.addView(stats);
        c.addView(season);

        LinearLayout money = panel("Nilai & transfer", null);
        boolean free = club == 0;
        LinearLayout row = new LinearLayout(a);
        row.addView(bigStat("Nilai pasar \u00b7 perkiraan", free ? "Bebas" : KxUi.moneyM(o.optDouble("value"))), new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(bigStat("Gaji \u00b7 perkiraan", KxUi.moneyK(o.optDouble("wage")) + "/mg"), new LinearLayout.LayoutParams(0, -2, 1f));
        money.addView(row);
        TextView main;
        if (mine) {
            main = KxMasterLeague.blueButton(a, ui, "Jual / daftarkan", true);
            main.setOnClickListener(v -> act.sell(wid, name, club, o.optDouble("value")));
        } else {
            main = KxMasterLeague.blueButton(a, ui, free ? "Rekrut gratis" : "Ajukan tawaran", true);
            main.setOnClickListener(v -> act.buy(wid, name, free));
        }
        money.addView(main, new LinearLayout.LayoutParams(-1, ui.dp(42)));
        ((LinearLayout.LayoutParams) main.getLayoutParams()).topMargin = ui.dp(16);
        LinearLayout.LayoutParams ml2 = new LinearLayout.LayoutParams(-1, -2);
        ml2.topMargin = ui.dp(10);
        c.addView(money, ml2);
        return c;
    }

    // ------------------------------------------------------------------ bagian kecil

    private View starRow(String label, int stars, int color, String text) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, ui.dp(5), 0, ui.dp(5));
        r.addView(KxMasterLeague.label(a, label, 12, KxMasterLeague.MUT, false), new LinearLayout.LayoutParams(ui.dp(120), -2));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) sb.append(i < stars ? '\u2605' : '\u2606');
        r.addView(KxMasterLeague.label(a, sb.toString(), 15, color, false));
        TextView t = KxMasterLeague.label(a, text, 12.5f, KxMasterLeague.TXT, true);
        t.setGravity(Gravity.END);
        t.setSingleLine(false);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        return r;
    }

    private View kv(String k, String v) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, ui.dp(7), 0, ui.dp(7));
        r.addView(KxMasterLeague.label(a, k, 12.5f, KxMasterLeague.MUT, false), new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(KxMasterLeague.label(a, v, 13, KxMasterLeague.TXT, true));
        return r;
    }

    private View stat(String k, String v) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(0, ui.dp(6), 0, ui.dp(6));
        TextView t = KxMasterLeague.label(a, v, 20, KxMasterLeague.TXT, true);
        t.setGravity(Gravity.CENTER);
        c.addView(t);
        TextView l = KxMasterLeague.label(a, k, 11.5f, KxMasterLeague.MUT, false);
        l.setGravity(Gravity.CENTER);
        c.addView(l);
        return c;
    }

    private View bigStat(String k, String v) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(KxMasterLeague.label(a, k, 11.5f, KxMasterLeague.MUT, false));
        c.addView(KxMasterLeague.label(a, v, 20, KxMasterLeague.YEL, true), lp(-2, 4, 0, 0));
        return c;
    }

    private LinearLayout.LayoutParams lp(int w, int t, int l, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, -2);
        p.topMargin = ui.dp(t);
        p.leftMargin = ui.dp(l);
        p.bottomMargin = ui.dp(b);
        return p;
    }

    /** Peta lapangan: hanya posisi terdaftar yang disorot (biru); sisanya redup, tanpa tebakan kecocokan. */
    private View pitch(final String registered) {
        return new View(a) {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight();
                RectF b = new RectF(ui.dp(4), ui.dp(4), w - ui.dp(4), h - ui.dp(4));
                paint.setStyle(Paint.Style.FILL); paint.setColor(KxUi.alpha(KxMasterLeague.GRN, 0.10f));
                c.drawRoundRect(b, ui.dp(6), ui.dp(6), paint);
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(ui.dp(1)); paint.setColor(KxUi.alpha(KxMasterLeague.TXT, 0.35f));
                c.drawRect(b, paint);
                c.drawLine(b.centerX(), b.top, b.centerX(), b.bottom, paint);
                c.drawCircle(b.centerX(), b.centerY(), ui.dp(22), paint);
                paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(ui.dp(10));
                for (int i = 0; i < KxMlPlayer.FIELD.length; i++) {
                    float x = b.left + b.width() * KxMlPlayer.FIELD_XY[i][0], y = b.top + b.height() * KxMlPlayer.FIELD_XY[i][1];
                    boolean reg = KxMlPlayer.FIELD[i].equals(registered);
                    RectF chip = new RectF(x - ui.dp(17), y - ui.dp(10), x + ui.dp(17), y + ui.dp(10));
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(reg ? KxMasterLeague.BLUE_HI : KxUi.alpha(KxMasterLeague.TXT, 0.10f));
                    c.drawRoundRect(chip, ui.dp(4), ui.dp(4), paint);
                    paint.setColor(reg ? 0xFFFFFFFF : KxMasterLeague.MUT);
                    c.drawText(KxMlPlayer.FIELD[i], x, y + ui.dp(3.5f), paint);
                }
            }
        };
    }
}
