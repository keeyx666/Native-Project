package com.keey.x;

import android.app.Activity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Berita Master League dari data save (hanya dibaca):
 * - iml_calendar_v1.log: keuangan bulanan, bursa transfer, tawaran/transfer, hari akademi.
 * - iml_europe_v1.cur.comps: hasil pertandingan klub sendiri di Eropa (dari data terstruktur, bukan teks).
 * Teks save berbahasa Mandarin diterjemahkan lewat pola. Nama klub Mandarin di log tawaran tidak
 * diterjemahkan dari kamus, tetapi dicocokkan ke data bid terstruktur (iml_market_v1.bids: tanggal,
 * biaya, nama pemain) lalu diambil nama aslinya dari ID klub. Bila tidak ada kecocokan pasti, nama klub
 * dihilangkan (tidak ditebak). Jenis log yang tidak dikenal dilewati dan jumlahnya ditampilkan.
 */
final class KxMlNews {
    static final String ALL = "Semua", TRANSFER = "Transfer", MONEY = "Keuangan", EUROPE = "Eropa", OTHER = "Lainnya";
    private static final int MAX_ITEMS = 80;
    private static String filter = ALL;

    static final class Item {
        final String date, group, text;
        Item(String date, String group, String text) { this.date = date; this.group = group; this.text = text; }
    }

    private static final String[] MONTH = {"Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli",
            "Agustus", "September", "Oktober", "November", "Desember"};
    private static final String FEE = "(\u20ac[\\d.,]+[MK]?)";
    private static final Pattern FIN = Pattern.compile("(\\d+) \u6708\u8d22\u52a1\uff1a\u8f6c\u64ad\u4e0e\u8d5e\u52a9 " + FEE
            + "\uff0c\u85aa\u8d44 " + FEE + "\uff0c\u8fd0\u8425 " + FEE + "\uff08(.+?)\uff09");
    private static final Pattern REJ = Pattern.compile("(.+) \u8868\u793a (.+) \u662f\u975e\u5356\u54c1\uff0c\u62d2\u7edd\u4e86\u62a5\u4ef7");
    private static final Pattern AGR = Pattern.compile("(.+) \u540c\u610f\u8f6c\u4f1a\u8d39 " + FEE + "\uff0c\u53bb\u548c (.+) \u8c08\u4e2a\u4eba\u6761\u6b3e");
    private static final Pattern FAIL = Pattern.compile("\u8f6c\u4f1a\u5931\u8d25\uff1a(.+?)\uff08(.+)\uff09");
    private static final Pattern TERMS = Pattern.compile("(.+) \u9009\u62e9\u52a0\u76df (.+)\uff0c\u6211\u4eec\u7684\u8f6c\u4f1a\u8d39\u5360\u7528\u5df2\u91ca\u653e");
    private static final Pattern YOUTH = Pattern.compile("([\u51ac\u590f])\u7a97\u9752\u8bad\u65e5\uff1a(\\d+) \u540d\u65b0\u4eba");
    private static final Pattern WAITING = Pattern.compile("(\\d+) \u4eba\u7b49\u5f85\u7b7e\u7ea6");
    private static final Pattern DIGITS = Pattern.compile("(\\d+)");

    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final NativeCareerRepository repo;
    private final SeasonData sd;
    private final KxMasterLeague.Actions act;

    KxMlNews(KxMasterLeague ml, Activity a, KxUi ui, NativeCareerRepository repo, SeasonData sd,
             KxMasterLeague.Actions act) {
        this.ml = ml;
        this.a = a;
        this.ui = ui;
        this.repo = repo;
        this.sd = sd;
        this.act = act;
    }

    // ------------------------------------------------------------------ terjemahan (statis, bisa dites)

    /** Grup berita untuk jenis log kalender; null bila jenis tidak ditampilkan. */
    static String groupOf(String kind) {
        switch (kind == null ? "" : kind) {
            case "finance-month": return MONEY;
            case "window": case "bid-rejected": case "bid-agreed": case "bid-failed": case "terms-competition":
                return TRANSFER;
            case "youth_day": return OTHER;
            default: return null;
        }
    }

    /** Mencari nama klub (nama asli) untuk satu baris log tawaran; null bila tidak ada kecocokan pasti. */
    interface ClubResolver {
        String find(String kind, String date, String player, double fee);
    }

    /** "\u20ac619.0M" -> 619.0 (juta); "\u20ac750K" -> 0.75; -1 bila tidak terbaca. */
    static double parseFee(String s) {
        if (s == null) return -1;
        String t = s.replace("\u20ac", "").replace(",", "").trim();
        double unit = 1;
        if (t.endsWith("M")) t = t.substring(0, t.length() - 1);
        else if (t.endsWith("K")) { t = t.substring(0, t.length() - 1); unit = 0.001; }
        try { return Double.parseDouble(t) * unit; } catch (NumberFormatException e) { return -1; }
    }

    static String translate(String kind, String raw) { return translate(kind, raw, "", null); }

    /** Terjemahan satu baris log kalender ke bahasa Indonesia; null bila jenis/polanya tidak dikenal. */
    static String translate(String kind, String raw, String date, ClubResolver res) {
        if (kind == null || raw == null) return null;
        Matcher m;
        switch (kind) {
            case "finance-month":
                m = FIN.matcher(raw);
                if (!m.find()) return null;
                return "Keuangan " + monthName(Integer.parseInt(m.group(1))) + ": pemasukan " + m.group(2)
                        + ", gaji " + m.group(3) + ", operasional " + m.group(4) + " (" + m.group(5) + ")";
            case "window":
                if (!raw.contains("\u8f6c\u4f1a\u7a97")) return null;
                String season = raw.contains("\u51ac") ? "musim dingin" : raw.contains("\u590f") ? "musim panas" : "";
                String state = raw.contains("\u5f00\u542f") ? "dibuka" : raw.contains("\u5173\u95ed") ? "ditutup" : "";
                if (season.isEmpty() || state.isEmpty()) return null;
                return "Bursa transfer " + season + " " + state;
            case "bid-rejected":
                m = REJ.matcher(raw);
                if (!m.find()) return null;
                String rc = res == null ? null : res.find(kind, date, m.group(2), -1);
                return rc == null ? "Tawaran untuk " + m.group(2) + " ditolak: pemain tidak dijual"
                        : rc + " menolak tawaran untuk " + m.group(2) + ": pemain tidak dijual";
            case "bid-agreed":
                m = AGR.matcher(raw);
                if (!m.find()) return null;
                String ac = res == null ? null : res.find(kind, date, m.group(3), parseFee(m.group(2)));
                return ac == null ? "Biaya transfer " + m.group(2) + " disepakati; lanjut negosiasi kontrak dengan " + m.group(3)
                        : ac + " menyetujui biaya transfer " + m.group(2) + "; lanjut negosiasi kontrak dengan " + m.group(3);
            case "bid-failed":
                m = FAIL.matcher(raw);
                if (!m.find()) return null;
                Matcher d = DIGITS.matcher(m.group(2));
                boolean full = m.group(2).contains("\u5df2\u6ee1") && d.find();
                return "Transfer gagal: " + m.group(1) + (full ? " (skuad sudah penuh " + d.group(1) + " pemain; jual sebagian dulu)" : "");
            case "terms-competition":
                m = TERMS.matcher(raw);
                return m.find() ? m.group(1) + " memilih bergabung ke " + m.group(2) + "; dana transfer dilepas" : null;
            case "youth_day":
                m = YOUTH.matcher(raw);
                if (!m.find()) return null;
                String out = "Hari akademi musim " + ("\u51ac".equals(m.group(1)) ? "dingin" : "panas") + ": " + m.group(2) + " pemain muda baru";
                Matcher w = WAITING.matcher(raw);
                if (w.find()) out += "; " + w.group(1) + " menunggu kontrak";
                return out;
            default:
                return null;
        }
    }

    static String monthName(int n) { return n >= 1 && n <= 12 ? MONTH[n - 1] : "bulan " + n; }

    // ------------------------------------------------------------------ data

    /** Semua berita yang bisa diterjemahkan, terbaru dulu. skipped[0] diisi jumlah baris log yang dilewati. */
    List<Item> items(int[] skipped) {
        List<Item> out = new ArrayList<>();
        int skip = 0;
        final ClubResolver resolver = bidResolver();
        try {
            JSONObject cal = repo.metaObject("iml_calendar_v1");
            JSONArray log = cal == null ? null : cal.optJSONArray("log");
            if (log != null) for (int i = 0; i < log.length(); i++) {
                JSONObject x = log.optJSONObject(i);
                if (x == null) continue;
                String kind = x.optString("kind", ""), group = groupOf(kind);
                if ("month".equals(kind) || "europe".equals(kind)) continue; // penanda saja / diganti data terstruktur
                String t = group == null ? null : translate(kind, x.optString("text", ""), x.optString("date", ""), resolver);
                if (t == null) { skip++; continue; }
                out.add(new Item(x.optString("date", ""), group, t));
            }
        } catch (JSONException ignored) { }
        long me = sd.myTeam();
        for (String key : sd.europeKeys()) {
            String comp = SeasonData.europeName(key);
            for (SeasonData.Match m : sd.europeMatches(key)) {
                if (!m.played() || (m.home != me && m.away != me)) continue;
                out.add(new Item(m.date, EUROPE, comp + " \u00b7 putaran " + m.round + ": " + score(m)));
            }
            for (SeasonData.Tie t : sd.europeKnockout(key)) {
                if (!t.involves(me)) continue;
                for (SeasonData.Match m : t.legs) {
                    if (!m.played()) continue;
                    out.add(new Item(m.date, EUROPE, comp + " \u00b7 " + SeasonData.koStageName(t.stage) + " leg " + m.round + ": " + score(m)));
                }
            }
        }
        Collections.sort(out, (x, y) -> y.date.compareTo(x.date));
        if (skipped != null && skipped.length > 0) skipped[0] = skip;
        return out;
    }

    /**
     * Mencocokkan log tawaran ke bid terstruktur. Agreed: tanggal = agreed_on dan biaya sama. Rejected: tanggal =
     * reply_date, state rejected, nama pemain sama. Bila lebih dari satu bid cocok dengan klub berbeda -> null.
     */
    private ClubResolver bidResolver() {
        JSONArray bids = null;
        try {
            JSONObject mk = repo.metaObject("iml_market_v1");
            bids = mk == null ? null : mk.optJSONArray("bids");
        } catch (JSONException ignored) { }
        if (bids == null) return null;
        final JSONArray all = bids;
        final KxMlTransferMore tm = new KxMlTransferMore(ml, a, ui, repo, sd, act);
        return (kind, date, player, fee) -> {
            String found = null;
            for (int i = 0; i < all.length(); i++) {
                JSONObject b = all.optJSONObject(i);
                if (b == null) continue;
                long league = b.optLong("league", -1);
                boolean ok;
                if ("bid-agreed".equals(kind)) {
                    ok = date.equals(b.optString("agreed_on", "")) && fee >= 0
                            && Math.abs(b.optDouble("fee", -1) - fee) < 0.05;
                } else if ("bid-rejected".equals(kind)) {
                    ok = "rejected".equals(b.optString("state", "")) && date.equals(b.optString("reply_date", ""))
                            && player.equalsIgnoreCase(tm.playerName(b.optString("source", ""), league));
                } else {
                    ok = false;
                }
                if (!ok) continue;
                String name = sd.clubName(b.optLong("team", -1)); // nama asli klub (bukan nama versi game)
                if (found != null && !found.equals(name)) return null;
                found = name;
            }
            return found;
        };
    }

    private String score(SeasonData.Match m) {
        return sd.clubName(m.home) + " " + m.hg + " - " + m.ag + " " + sd.clubName(m.away);
    }

    // ------------------------------------------------------------------ layar

    View page() {
        LinearLayout p = ml.pageBox();
        p.addView(ml.title("Berita"));
        int[] skipped = {0};
        List<Item> all = items(skipped);
        if (all.isEmpty()) {
            p.addView(ml.emptyPanel("Belum ada berita di save"));
            return ml.scroll(p);
        }
        String[] groups = {ALL, TRANSFER, MONEY, EUROPE, OTHER};
        p.addView(ml.subTabs(groups, filter, t -> { filter = t; act.refresh(); }), ml.margins(0, 0, 0, 10));
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(12));
        box.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.92f), 4, KxMasterLeague.LINE));
        int shown = 0;
        for (Item it : all) {
            if (!ALL.equals(filter) && !filter.equals(it.group)) continue;
            if (shown >= MAX_ITEMS) break;
            if (shown > 0) {
                View divider = new View(a);
                divider.setBackgroundColor(KxMasterLeague.LINE);
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, ui.dp(1));
                dl.topMargin = ui.dp(5);
                dl.bottomMargin = ui.dp(5);
                box.addView(divider, dl);
            }
            box.addView(row(it));
            shown++;
        }
        if (shown == 0) box.addView(label("Tidak ada berita di kategori ini.", KxMasterLeague.MUT, false));
        p.addView(box);
        if (skipped[0] > 0)
            p.addView(label(skipped[0] + " catatan di save tidak ditampilkan karena jenisnya belum dikenali.", KxMasterLeague.MUT, false));
        return ml.scroll(p);
    }

    private View row(Item it) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(0, ui.dp(6), 0, ui.dp(6));
        r.addView(label(it.date + " \u00b7 " + it.group, KxMasterLeague.MUT, false));
        r.addView(label(it.text, KxMasterLeague.TXT, false));
        return r;
    }

    private TextView label(String s, int color, boolean bold) {
        TextView t = KxMasterLeague.label(a, s, 12.5f, color, bold);
        t.setSingleLine(false);
        t.setPadding(0, ui.dp(2), 0, 0);
        return t;
    }
}
