package com.keey.x;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/**
 * Dua layar Master League yang datanya sudah ada di save asli (hanya dibaca, save tidak diubah):
 * - Dewan direksi: iml_coach_v1.employment.reviews (evaluasi per musim) + kontrak saat ini.
 * - Taruhan: iml_coach_v1.bets + bet_stats (riwayat dan ringkasan). Memasang taruhan baru BELUM tersedia.
 */
final class KxMlMe {
    private static final int MAX_BETS = 60;

    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final NativeCareerRepository repo;
    private final SeasonData sd;

    KxMlMe(KxMasterLeague ml, Activity a, KxUi ui, NativeCareerRepository repo, SeasonData sd) {
        this.ml = ml;
        this.a = a;
        this.ui = ui;
        this.repo = repo;
        this.sd = sd;
    }

    // ------------------------------------------------------------------ Dewan direksi

    View board() throws JSONException {
        LinearLayout p = ml.pageBox();
        p.addView(ml.title("Dewan direksi"));
        JSONObject c = repo.coach();
        JSONObject emp = c.optJSONObject("employment");
        JSONArray reviews = emp == null ? null : emp.optJSONArray("reviews");

        LinearLayout left = card("Kontrak saat ini");
        if (emp == null) {
            left.addView(note("Data kontrak pelatih tidak ada di save."));
        } else {
            left.addView(line("Klub", sd.clubName(sd.myTeam())));
            left.addView(line("Gaji mingguan", KxUi.money(emp.optDouble("weekly_wage_eur", 0))));
            String hired = emp.optString("hired_on", "");
            if (!hired.isEmpty()) left.addView(line("Menjabat sejak", hired));
            String paid = emp.optString("paid_through", "");
            if (!paid.isEmpty()) left.addView(line("Gaji dibayar sampai", paid));
            int n = reviews == null ? 0 : reviews.length();
            left.addView(line("Evaluasi tercatat", n + " musim"));
        }

        LinearLayout right = card("Evaluasi per musim");
        if (reviews == null || reviews.length() == 0) {
            right.addView(note("Belum ada evaluasi dewan direksi."));
        } else {
            for (int i = reviews.length() - 1; i >= 0; i--) {
                JSONObject r = reviews.optJSONObject(i);
                if (r != null) right.addView(reviewRow(r));
            }
        }
        columns(p, left, right);
        return ml.scroll(p);
    }

    private View reviewRow(JSONObject r) {
        int rank = r.optInt("rank", 0), expected = r.optInt("expected", 0);
        boolean known = rank > 0 && expected > 0;
        String verdict = !known ? "" : rank < expected ? "Melampaui target" : rank == expected ? "Target tercapai" : "Di bawah target";
        int vcol = !known ? KxMasterLeague.MUT : rank <= expected ? KxMasterLeague.GRN : KxMasterLeague.RED;

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(8));

        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(KxMasterLeague.label(a, "Musim " + r.optInt("season", 0), 14, KxMasterLeague.TXT, true),
                new LinearLayout.LayoutParams(0, -2, 1f));
        if (!verdict.isEmpty()) top.addView(KxMasterLeague.label(a, verdict, 12.5f, vcol, true));
        box.addView(top);

        box.addView(KxMasterLeague.label(a, "Peringkat " + (rank > 0 ? rank : "-")
                + " · target " + (expected > 0 ? expected : "-"), 12, KxMasterLeague.MUT, false));
        box.addView(KxMasterLeague.label(a, trophies(r.optString("trophy", "")), 12, KxMasterLeague.TXT, false));
        double from = r.optDouble("from", 0), to = r.optDouble("to", 0);
        if (from > 0 || to > 0) {
            String wage = "Gaji " + KxUi.money(from) + " → " + KxUi.money(to)
                    + (to > from ? "  (naik)" : to == from ? "  (tetap)" : "  (turun)");
            box.addView(KxMasterLeague.label(a, wage, 12, to > from ? KxMasterLeague.GRN : KxMasterLeague.MUT, false));
        }
        View sep = new View(a);
        sep.setBackgroundColor(KxMasterLeague.LINE);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, 1);
        sl.topMargin = ui.dp(8);
        box.addView(sep, sl);
        return box;
    }

    /** Save asli menulis nama trofi dalam bahasa Mandarin; dipetakan ke Indonesia, sisanya apa adanya. */
    static String trophies(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "Tanpa trofi";
        StringBuilder sb = new StringBuilder();
        for (String part : raw.split("[、,，;；]")) {
            String t = part.trim();
            if (t.isEmpty()) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(trophyName(t));
        }
        return sb.length() == 0 ? "Tanpa trofi" : sb.toString();
    }

    private static String trophyName(String t) {
        switch (t) {
            case "联赛冠军": return "Juara liga";
            case "联赛射手王": return "Top skor liga";
            case "联赛助攻王": return "Assist terbanyak liga";
            case "欧冠冠军": return "Juara Liga Champions";
            case "欧联冠军": return "Juara Liga Europa";
            case "杯赛冠军": return "Juara piala";
            default: return t;
        }
    }

    // ------------------------------------------------------------------ Taruhan

    View bets() throws JSONException {
        LinearLayout p = ml.pageBox();
        p.addView(ml.title("Riwayat lama"));
        JSONObject c = repo.coach();
        JSONObject bs = c.optJSONObject("bet_stats");
        JSONArray list = c.optJSONArray("bets");
        int count = bs == null ? (list == null ? 0 : list.length()) : bs.optInt("count", 0);

        LinearLayout left = card("Ringkasan");
        if (bs == null || count == 0) {
            left.addView(note("Tidak ada catatan lama."));
        } else {
            long staked = bs.optLong("settled_staked", bs.optLong("staked", 0));
            long returned = bs.optLong("returned", 0);
            long net = returned - staked;
            int won = bs.optInt("won", 0), lost = bs.optInt("lost", 0), voided = bs.optInt("void", 0);
            left.addView(line("Catatan tersimpan", String.valueOf(count)));
            left.addView(line("Nilai historis", KxUi.money(bs.optDouble("staked", staked))));
            left.addView(line("Dikembalikan", KxUi.money(returned)));
            LinearLayout nl = line("Laba / rugi", (net >= 0 ? "+" : "") + KxUi.money(net));
            ((TextView) nl.getChildAt(1)).setTextColor(net >= 0 ? KxMasterLeague.GRN : KxMasterLeague.RED);
            left.addView(nl);
            if (staked > 0) left.addView(line("Imbal hasil",
                    String.format(Locale.US, "%+.1f%%", net * 100.0 / staked)));
            left.addView(line("Menang / kalah", won + " / " + lost + (voided > 0 ? " (batal " + voided + ")" : "")));
            if (won + lost > 0) left.addView(line("Tingkat menang",
                    String.format(Locale.US, "%.0f%%", won * 100.0 / (won + lost))));
        }
        left.addView(note("Arsip historis yang terbawa dari save lama. Tidak ada aktivitas baru yang dapat dibuat di sini."));

        LinearLayout right = card("Arsip dari save lama");
        if (list == null || list.length() == 0) {
            right.addView(note("Belum ada catatan arsip."));
        } else {
            int shown = 0;
            for (int i = list.length() - 1; i >= 0 && shown < MAX_BETS; i--) {
                JSONObject b = list.optJSONObject(i);
                if (b == null) continue;
                right.addView(betRow(b));
                shown++;
            }
            if (count > shown) right.addView(note("Menampilkan " + shown + " catatan terbaru dari " + count + "."));
        }
        columns(p, left, right);
        return ml.scroll(p);
    }

    private View betRow(JSONObject b) {
        String status = b.optString("status", "");
        boolean won = "won".equals(status), lost = "lost".equals(status);
        String pick = b.optString("pick", "");
        String pickLabel = "H".equals(pick) ? "Kandang" : "A".equals(pick) ? "Tandang" : "D".equals(pick) ? "Seri" : pick;
        String statusLabel = won ? "Menang" : lost ? "Kalah" : "void".equals(status) || "cancelled".equals(status) ? "Batal" : "Menunggu";
        int scol = won ? KxMasterLeague.GRN : lost ? KxMasterLeague.RED : KxMasterLeague.MUT;

        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(ui.dp(4), ui.dp(6), ui.dp(4), ui.dp(6));

        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        long home = b.optLong("home", -1), away = b.optLong("away", -1);
        String match = (home < 0 ? "?" : sd.clubName(home)) + " vs " + (away < 0 ? "?" : sd.clubName(away));
        l.addView(KxMasterLeague.label(a, match, 13.5f, KxMasterLeague.TXT, true));
        JSONArray sc = b.optJSONArray("score");
        String when = b.optString("date", b.optString("placed_on", ""));
        l.addView(KxMasterLeague.label(a, when + (sc != null && sc.length() == 2 ? " · skor " + sc.optInt(0) + "-" + sc.optInt(1) : "")
                + " · " + pickLabel + " @" + String.format(Locale.US, "%.2f", b.optDouble("odds", 0)), 11, KxMasterLeague.MUT, false));
        r.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout rr = new LinearLayout(a);
        rr.setOrientation(LinearLayout.VERTICAL);
        rr.setGravity(Gravity.END);
        rr.addView(KxMasterLeague.label(a, statusLabel + (won ? " +" + KxUi.money(b.optDouble("return_eur", 0)) : ""), 13, scol, true));
        rr.addView(KxMasterLeague.label(a, "Catatan historis · " + KxUi.money(b.optDouble("stake_eur", 0)), 11, KxMasterLeague.MUT, false));
        r.addView(rr);
        return r;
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
        r.addView(KxMasterLeague.label(a, left, 13, KxMasterLeague.MUT, false), new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(KxMasterLeague.label(a, right, 13, KxMasterLeague.TXT, true));
        return r;
    }

    /** Lanskap: berdampingan (ringkasan 1 : daftar 1,6). */
    private void columns(LinearLayout p, View left, View right) {
        boolean compact = a.getResources().getConfiguration().screenWidthDp < 700;
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(compact ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        if (compact) {
            row.addView(left, new LinearLayout.LayoutParams(-1, -2));
            row.addView(right, ml.margins(0, 10, 0, 0));
        } else {
            row.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, -2, 1.6f);
            rl.leftMargin = ui.dp(10);
            row.addView(right, rl);
        }
        p.addView(row);
    }
}
