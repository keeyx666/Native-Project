package com.keey.x;

import android.app.Activity;
import android.content.res.Configuration;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Penggemar & hadiah fans Master League (gaya Fan Rewards).
 *
 * - Jumlah penggemar disimpan di save (meta "iml_fans_v1") dan dihitung bertahap dari laga yang sudah
 *   dimainkan musim ini: menang menambah, seri sedikit, kalah mengurangi; kandang lebih besar.
 * - Tangga hadiah: tiap kelipatan target penggemar memberi dana klub. Hadiah yang sudah siap diklaim sekaligus.
 * - Mengubah save (laga baru dihitung, klaim hadiah) menandai save seperti perubahan KeeyX lain (SaveIntegrity).
 */
final class KxMlFans {
    static final String KEY = "iml_fans_v1";
    private static final int ROWS = 10;

    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final NativeCareerRepository repo;
    private final SeasonData sd;
    private final KxMasterLeague.Actions act;
    private JSONObject st;
    private boolean inSub;

    KxMlFans(KxMasterLeague ml, Activity a, KxUi ui, NativeCareerRepository repo,
             SeasonData sd, KxMasterLeague.Actions act) {
        this.ml = ml; this.a = a; this.ui = ui; this.repo = repo; this.sd = sd; this.act = act;
    }

    // ------------------------------------------------------------------ data

    /** Penggemar awal dari kekuatan klub: klub kecil ~100 rb, klub besar 500–700 rb. */
    static long baseFans(int strength) {
        double over = Math.max(0, strength - 55);
        return Math.round((100000 + over * over * 600) / 1000.0) * 1000L;
    }

    private static long unit(long start) { return Math.max(4000L, Math.round(start * 0.012 / 100.0) * 100L); }
    private static long step(long start) { return Math.max(20000L, Math.round(start * 0.06 / 1000.0) * 1000L); }
    private static long target(long start, int i) { return i <= 0 ? start : start + i * step(start); }
    private static double reward(long start, int i) {
        return Math.round(step(start) * 50.0 * (1 + 0.25 * i) / 100000.0) * 100000.0;
    }

    private static int gain(SeasonData.Match m, long me, long unit) {
        char r = m.resultFor(me);
        if (r == 0) return 0;
        double base = r == 'M' ? 1.0 : r == 'S' ? 0.35 : -0.2;
        double venue = m.home == me ? 1.15 : 0.9;
        double margin = r == 'M' ? Math.min(3, Math.abs(m.hg - m.ag)) * 0.08 : 0;
        return (int) Math.round(unit * (base * venue + margin));
    }

    /** Muat (atau buat) data penggemar lalu hitung laga baru. Tidak pernah melempar; st null bila gagal. */
    private void sync() {
        if (st != null) return;
        try {
            long me = sd.myTeam();
            int season = sd.season();
            JSONObject o = null;
            try { o = repo.metaObject(KEY); } catch (Exception ignored) { }
            boolean fresh = o == null, changed = fresh;
            if (fresh) {
                long start = baseFans(ml.strength(me));
                o = new JSONObject();
                o.put("start", start).put("fans", start).put("season", season)
                        .put("applied", 0).put("claimed", 0).put("last", 0);
            }
            if (o.optInt("season", season) != season) {
                o.put("season", season).put("applied", 0).put("last", 0);
                changed = true;
            }
            List<SeasonData.Match> played = new ArrayList<>();
            JSONObject state = sd.myState();
            if (state != null) for (SeasonData.Match m : sd.teamMatches(state, me)) if (m.played()) played.add(m);
            int applied = o.optInt("applied", 0);
            if (applied > played.size()) { applied = played.size(); changed = true; }
            long fans = o.optLong("fans"), unit = unit(o.optLong("start"));
            int last = o.optInt("last", 0);
            for (int i = applied; i < played.size(); i++) {
                int g = gain(played.get(i), me, unit);
                fans = Math.max(1000L, fans + g);
                last = g;
                changed = true;
            }
            o.put("applied", played.size()).put("fans", fans).put("last", last);
            if (changed) {
                try { persist(o, fresh); } catch (Exception readOnly) { /* mode lihat saja: tampilkan saja */ }
            }
            st = o;
        } catch (Exception e) {
            st = null;
        }
    }

    private void persist(JSONObject o, boolean fresh) throws JSONException {
        if (fresh || !repo.hasMeta(KEY)) repo.putMeta(KEY, o);
        else repo.commitMeta(KEY);
    }

    // ------------------------------------------------------------------ kartu Beranda

    View card() {
        sync();
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.9f), 6, KxMasterLeague.LINE));
        box.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(12));
        if (st == null) {
            box.addView(KxMasterLeague.label(a, "Penggemar", 14, KxMasterLeague.YEL, true));
            box.addView(KxMasterLeague.label(a, "Data penggemar belum bisa dimuat.", 12.5f, KxMasterLeague.MUT, false));
            return box;
        }
        final long start = st.optLong("start"), fans = st.optLong("fans");
        final int claimed = st.optInt("claimed", 0), last = st.optInt("last", 0);

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(KxMasterLeague.label(a, "Penggemar", 14, KxMasterLeague.YEL, true), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView all = KxMasterLeague.label(a, "Lihat hadiah  ›", 12, KxMasterLeague.TXT, true);
        all.setPadding(ui.dp(10), ui.dp(4), ui.dp(2), ui.dp(4));
        all.setOnClickListener(v -> act.showSub(rewardsPage()));
        head.addView(all);
        box.addView(head);

        LinearLayout num = new LinearLayout(a);
        num.setGravity(Gravity.BOTTOM);
        TextView big = KxMasterLeague.label(a, KxUi.plain(fans), 30, KxMasterLeague.TXT, true);
        num.addView(big);
        if (last != 0) {
            TextView d = KxMasterLeague.label(a, (last > 0 ? "+" : "−") + KxUi.plain(Math.abs(last)) + "  laga terakhir",
                    11.5f, last > 0 ? KxMasterLeague.GRN : KxMasterLeague.RED, true);
            d.setPadding(ui.dp(10), 0, 0, ui.dp(4));
            num.addView(d);
        }
        box.addView(num, ml.margins(0, 2, 0, 8));

        long lo = target(start, claimed), hi = target(start, claimed + 1);
        float frac = hi > lo ? Math.max(0f, Math.min(1f, (fans - lo) / (float) (hi - lo))) : 0f;
        box.addView(progress(frac), new LinearLayout.LayoutParams(-1, ui.dp(8)));

        boolean portrait = a.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
        LinearLayout nx = new LinearLayout(a);
        nx.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        nx.setGravity(portrait ? Gravity.START : Gravity.CENTER_VERTICAL);
        nx.setPadding(0, ui.dp(8), 0, 0);
        nx.addView(KxMasterLeague.label(a, "Hadiah berikutnya: " + KxUi.plain(hi) + " penggemar", 11.5f, KxMasterLeague.MUT, false),
                portrait ? new LinearLayout.LayoutParams(-1, -2)
                        : new LinearLayout.LayoutParams(0, -2, 1f));
        TextView rewardValue = KxMasterLeague.label(a, KxUi.money(reward(start, claimed + 1)),
                12.5f, KxMasterLeague.YEL, true);
        if (portrait) {
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, -2);
            rp.topMargin = ui.dp(3);
            rp.gravity = Gravity.END;
            nx.addView(rewardValue, rp);
        } else {
            nx.addView(rewardValue);
        }
        box.addView(nx);

        int ready = readyCount(start, fans, claimed);
        if (ready > 0) {
            TextView b = KxMasterLeague.blueButton(a, ui, "Klaim hadiah (" + ready + ")", true);
            b.setOnClickListener(v -> claim());
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, ui.dp(42));
            bl.topMargin = ui.dp(10);
            box.addView(b, bl);
        }
        return box;
    }

    private View progress(float frac) {
        LinearLayout track = new LinearLayout(a);
        track.setBackground(KxMasterLeague.rect(ui, KxUi.alpha(KxMasterLeague.TXT, 0.12f), 4, 0));
        View fill = new View(a);
        fill.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.YEL, 4, 0));
        track.addView(fill, new LinearLayout.LayoutParams(0, -1, Math.max(0.001f, frac)));
        track.addView(new View(a), new LinearLayout.LayoutParams(0, -1, Math.max(0.001f, 1f - frac)));
        return track;
    }

    private static int readyCount(long start, long fans, int claimed) {
        int n = 0;
        while (n < 50 && fans >= target(start, claimed + n + 1)) n++;
        return n;
    }

    // ------------------------------------------------------------------ klaim

    private void claim() {
        sync();
        if (st == null) return;
        long start = st.optLong("start"), fans = st.optLong("fans");
        int claimed = st.optInt("claimed", 0), ready = readyCount(start, fans, claimed);
        if (ready <= 0) return;
        double total = 0;
        for (int i = 1; i <= ready; i++) total += reward(start, claimed + i);
        try {
            st.put("claimed", claimed + ready);
            persist(st, false);          // lebih dulu: gagal (mode lihat saja) = dana tidak berubah
            repo.addBudget(total);
            act.toast("Hadiah penggemar " + KxUi.money(total) + " masuk ke dana klub");
        } catch (Exception e) {
            try { st.put("claimed", claimed); } catch (JSONException ignored) { }
            act.toast(GameLabels.msg(e));
        }
        if (inSub) { st = null; act.showSub(rewardsPage()); } else act.refresh();
    }

    // ------------------------------------------------------------------ halaman hadiah

    private View rewardsPage() {
        inSub = true;
        st = null;
        sync();
        LinearLayout p = ml.pageBox();
        p.addView(ml.title("Hadiah Penggemar"));
        if (st == null) {
            p.addView(KxMasterLeague.label(a, "Data penggemar belum bisa dimuat.", 13, KxMasterLeague.MUT, false));
            return ml.scroll(p);
        }
        final long start = st.optLong("start"), fans = st.optLong("fans");
        final int claimed = st.optInt("claimed", 0);
        int ready = readyCount(start, fans, claimed);
        boolean portrait = a.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;

        LinearLayout top = new LinearLayout(a);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.9f), 6, KxMasterLeague.LINE));
        top.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(12));
        top.addView(KxMasterLeague.label(a, "Penggemar saat ini", 12, KxMasterLeague.MUT, false));
        top.addView(KxMasterLeague.label(a, KxUi.plain(fans), 28, KxMasterLeague.TXT, true));
        if (ready > 0) {
            TextView b = KxMasterLeague.blueButton(a, ui, "Klaim hadiah (" + ready + ")", true);
            b.setOnClickListener(v -> claim());
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, ui.dp(42));
            bl.topMargin = ui.dp(10);
            top.addView(b, bl);
        }
        p.addView(top, ml.margins(0, 0, 0, 10));

        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.9f), 6, KxMasterLeague.LINE));
        list.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
        for (int i = 1; i <= ROWS; i++) {
            int idx = claimed + i;
            boolean ok = fans >= target(start, idx);
            LinearLayout r = new LinearLayout(a);
            r.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            r.setGravity(portrait ? Gravity.START : Gravity.CENTER_VERTICAL);
            r.setPadding(0, ui.dp(9), 0, ui.dp(9));
            TextView targetLabel = KxMasterLeague.label(a, KxUi.plain(target(start, idx)) + " penggemar",
                    13, KxMasterLeague.TXT, true);
            r.addView(targetLabel, portrait ? new LinearLayout.LayoutParams(-1, -2)
                    : new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout meta = new LinearLayout(a);
            meta.setGravity(Gravity.CENTER_VERTICAL);
            if (portrait) {
                LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, -2);
                mp.topMargin = ui.dp(4);
                r.addView(meta, mp);
            } else {
                r.addView(meta);
            }
            meta.addView(KxMasterLeague.label(a, KxUi.money(reward(start, idx)), 13, KxMasterLeague.YEL, true),
                    new LinearLayout.LayoutParams(0, -2, 1f));
            TextView badge = KxMasterLeague.label(a, ok ? "Siap" : "Terkunci", 10.5f,
                    ok ? KxMasterLeague.GRN : KxMasterLeague.MUT, true);
            badge.setGravity(Gravity.END);
            meta.addView(badge, new LinearLayout.LayoutParams(ui.dp(70), -2));
            list.addView(r);
        }
        p.addView(list, ml.margins(0, 0, 0, 10));

        LinearLayout how = new LinearLayout(a);
        how.setOrientation(LinearLayout.VERTICAL);
        how.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.9f), 6, KxMasterLeague.LINE));
        how.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        how.addView(KxMasterLeague.label(a, "Cara menambah penggemar", 13, KxMasterLeague.YEL, true), ml.margins(0, 0, 0, 4));
        TextView t = KxMasterLeague.label(a, "Setiap laga selesai: menang menambah, seri sedikit, kalah mengurangi. "
                + "Laga kandang bernilai lebih besar, dan menang dengan selisih gol besar memberi bonus.", 12, KxMasterLeague.MUT, false);
        t.setSingleLine(false);
        how.addView(t);
        p.addView(how);
        return ml.scroll(p);
    }
}
