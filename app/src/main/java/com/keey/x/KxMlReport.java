package com.keey.x;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Laporan pertandingan (Jadwal > Laporan) bergaya Master League: skor, hasil, pencetak gol dan
 * rating pemain kedua tim. Hanya membaca save (tabel iml_player_ratings), tidak mengubahnya.
 * Statistik laga (penguasaan bola, tembakan, xG) tidak ada sebagai data terbaca di save, jadi tidak ditampilkan.
 */
final class KxMlReport {
    private static int repRound = -1;
    private static long repTeam = Long.MIN_VALUE;
    private static long repCompetition = Long.MIN_VALUE;
    private static int repSeason = Integer.MIN_VALUE;

    /** Satu baris rating pemain dari iml_player_ratings. */
    private static final class Row {
        String player;
        double rating, minutes;
        boolean started;
        int goals, assists;
        boolean best;
    }

    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final NativeCareerRepository repo;
    private final SeasonData sd;
    private final KxMasterLeague.Actions act;

    KxMlReport(KxMasterLeague ml, Activity a, KxUi ui, NativeCareerRepository repo,
               SeasonData sd, KxMasterLeague.Actions act) {
        this.ml = ml;
        this.a = a;
        this.ui = ui;
        this.repo = repo;
        this.sd = sd;
        this.act = act;
    }

    /** Menambahkan isi Laporan ke p (judul dan pemilih segmen sudah ada) dan mengembalikan layar. */
    View page(LinearLayout p, long me, List<SeasonData.Match> mine) {
        List<SeasonData.Match> played = new ArrayList<>();
        for (SeasonData.Match m : mine) if (m.played()) played.add(m);
        if (played.isEmpty()) {
            repRound = -1;
            repTeam = me;
            repCompetition = sd.competition();
            repSeason = sd.season();
            p.addView(ml.emptyPanel("Belum ada pertandingan yang dimainkan"));
            return ml.scroll(p);
        }
        Collections.sort(played, (x, y) -> y.round - x.round);
        long competition = sd.competition();
        int season = sd.season();
        // Pilihan pekan hanya dipertahankan untuk klub, kompetisi, dan musim yang sama.
        if (repTeam != me || repCompetition != competition || repSeason != season) repRound = -1;
        SeasonData.Match sel = played.get(0);
        for (SeasonData.Match m : played) if (m.round == repRound) { sel = m; break; }
        repRound = sel.round;
        repTeam = me;
        repCompetition = competition;
        repSeason = season;

        View list = roundList(played, me);
        View detail = detail(sel, me);
        if (isLandscape()) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            ScrollView listScroll = new ScrollView(a);
            listScroll.setVerticalScrollBarEnabled(false);
            listScroll.addView(list);
            row.addView(listScroll, new LinearLayout.LayoutParams(ui.dp(150), -1));
            ScrollView detailScroll = new ScrollView(a);
            detailScroll.addView(detail);
            LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(0, -1, 1f);
            detailParams.leftMargin = ui.dp(12);
            row.addView(detailScroll, detailParams);
            p.addView(row, new LinearLayout.LayoutParams(-1, 0, 1f));
            return p;
        }
        // Portrait: daftar pekan dan laporan disusun vertikal agar detail tidak terjepit.
        p.addView(list, new LinearLayout.LayoutParams(-1, -2));
        // Biarkan satu ScrollView halaman menangani seluruh konten portrait; hindari nested vertical scroll.
        p.addView(detail, new LinearLayout.LayoutParams(-1, -2));
        return ml.scroll(p);
    }

    private boolean isLandscape() {
        android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
        if (dm.widthPixels > 0 && dm.heightPixels > 0 && dm.widthPixels != dm.heightPixels)
            return dm.widthPixels > dm.heightPixels;
        return a.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    }

    // ------------------------------------------------------------------ daftar pekan

    private View roundList(List<SeasonData.Match> played, long me) {
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        for (SeasonData.Match m : played) {
            boolean on = m.round == repRound;
            long opp = m.home == me ? m.away : m.home;
            int f = m.home == me ? m.hg : m.ag, g = m.home == me ? m.ag : m.hg;
            int col = f > g ? KxMasterLeague.GRN : f < g ? KxMasterLeague.RED : 0xFFE4B43A;
            LinearLayout it = new LinearLayout(a);
            it.setGravity(Gravity.CENTER_VERTICAL);
            it.setPadding(ui.dp(10), 0, ui.dp(10), 0);
            it.setBackground(ui.ripple(KxMasterLeague.rect(ui, on ? KxUi.alpha(KxMasterLeague.RED, 0.22f) : 0x00000000, 4, 0), 4));
            it.addView(ml.crest(opp, 22));
            TextView t = KxMasterLeague.label(a, "Pekan " + m.round, 12, on ? KxMasterLeague.TXT : KxMasterLeague.MUT, on);
            t.setPadding(ui.dp(8), 0, ui.dp(6), 0);
            it.addView(t, new LinearLayout.LayoutParams(0, -2,1f));
            it.addView(KxMasterLeague.label(a, f + ":" + g, 12.5f, col, true));
            final int round = m.round;
            it.setOnClickListener(v -> { repRound = round; act.refresh(); });
            list.addView(it, new LinearLayout.LayoutParams(-1, ui.dp(40)));
        }
        return list;
    }

    // ------------------------------------------------------------------ laporan satu laga

    private View detail(SeasonData.Match m, long me) {
        long opp = m.home == me ? m.away : m.home;
        List<Row> mineRows = new ArrayList<>(), oppRows = new ArrayList<>();
        boolean haveRatings = loadRatings(m, me, opp, mineRows, oppRows);

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(header(m, me));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-1, -2);
        gap.topMargin = ui.dp(10);
        // Sorotan tidak bergantung pada tabel rating: gol/assist tetap tampil dari ledger pertandingan.
        box.addView(highlights(m, me, mineRows, oppRows), gap);
        if (!haveRatings) {
            LinearLayout card = card("Rating pemain");
            card.addView(note("Rating pemain untuk laga ini belum tercatat di save."));
            box.addView(card, gap);
            return box;
        }
        LinearLayout.LayoutParams gap2 = new LinearLayout.LayoutParams(-1, -2);
        gap2.topMargin = ui.dp(10);
        box.addView(ratingTables(m, me, opp, mineRows, oppRows), gap2);
        return box;
    }

    private View header(SeasonData.Match m, long me) {
        LinearLayout c = card(null);
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER);
        row.addView(teamBlock(m.home), new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout mid = new LinearLayout(a);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setGravity(Gravity.CENTER_HORIZONTAL);
        mid.addView(KxMasterLeague.label(a, m.hg + " : " + m.ag, 30, KxMasterLeague.TXT, true));
        char r = m.resultFor(me);
        TextView bd = KxMasterLeague.label(a, String.valueOf(r), 11, 0xFF0B0F18, true);
        bd.setGravity(Gravity.CENTER);
        bd.setBackground(KxMasterLeague.rect(ui, r == 'M' ? 0xFF3DDC97 : r == 'K' ? 0xFFFF5A6E : 0xFFE4B43A, 3, 0));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(18));
        bl.topMargin = ui.dp(4);
        mid.addView(bd, bl);
        row.addView(mid, new LinearLayout.LayoutParams(ui.dp(96), -2));
        row.addView(teamBlock(m.away), new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(row);
        TextView sub = KxMasterLeague.label(a, "Pekan " + m.round + (m.date == null || m.date.isEmpty() ? "" : " · " + m.date), 12, KxMasterLeague.MUT, false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, ui.dp(8), 0, 0);
        c.addView(sub);
        // Penanda ringkas diturunkan dari skor (bukan dari data statistik laga).
        List<String> tags = new ArrayList<>();
        int f = m.home == me ? m.hg : m.ag, g = m.home == me ? m.ag : m.hg;
        if (g == 0) tags.add("Clean sheet");
        if (f == 0) tags.add("Tak mencetak gol");
        if (f - g >= 3) tags.add("Menang telak");
        if (g - f >= 3) tags.add("Kalah telak");
        if (m.hg + m.ag >= 6) tags.add("Pesta gol");
        if (!tags.isEmpty()) {
            LinearLayout tr = new LinearLayout(a);
            tr.setGravity(Gravity.CENTER);
            for (String t : tags) {
                TextView chip = KxMasterLeague.label(a, t, 11.5f, KxMasterLeague.GRN, true);
                chip.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
                chip.setBackground(KxMasterLeague.rect(ui, KxUi.alpha(KxMasterLeague.GRN, 0.12f), 12, KxUi.alpha(KxMasterLeague.GRN, 0.6f)));
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
                cl.leftMargin = ui.dp(3);
                cl.rightMargin = ui.dp(3);
                tr.addView(chip, cl);
            }
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
            tl.topMargin = ui.dp(8);
            c.addView(tr, tl);
        }
        return c;
    }

    private View teamBlock(long team) {
        LinearLayout b = new LinearLayout(a);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER_HORIZONTAL);
        b.addView(ml.crest(team, 44));
        TextView n = KxMasterLeague.label(a, sd.clubName(team), 12.5f, KxMasterLeague.TXT, true);
        n.setGravity(Gravity.CENTER);
        n.setPadding(0, ui.dp(4), 0, 0);
        b.addView(n);
        return b;
    }

    /** Pemain terbaik dan pencetak gol/assist laga, dari baris rating kedua tim. */
    private View highlights(SeasonData.Match m, long me, List<Row> mineRows, List<Row> oppRows) {
        LinearLayout c = card("Sorotan laga");
        Row best = null;
        for (Row r : mineRows) if (best == null || r.rating > best.rating) best = r;
        for (Row r : oppRows) if (best == null || r.rating > best.rating) best = r;
        if (best != null) c.addView(line("Pemain terbaik laga", name(best.player) + "  " + fmt(best.rating)));
        List<String> goals = new ArrayList<>(), assists = new ArrayList<>();
        collectSide(sd.clubName(me), mineRows, goals, assists);
        collectSide(sd.clubName(m.home == me ? m.away : m.home), oppRows, goals, assists);
        // Gabungkan ledger pertandingan agar pencetak gol dari kedua tim tidak hilang saat tabel rating parsial.
        loadStoredEvents(m, me, goals, assists);
        // Rating table dan event ledger dapat mencatat kejadian yang sama; tampilkan sekali saja.
        deduplicateEvents(goals);
        deduplicateEvents(assists);
        c.addView(head("Gol"));
        if (goals.isEmpty()) c.addView(note("Tidak ada pencetak gol tercatat"));
        for (String s : goals) c.addView(line(s, ""));
        if (!assists.isEmpty()) {
            c.addView(head("Assist"));
            for (String s : assists) c.addView(line(s, ""));
        }
        return c;
    }

    private void deduplicateEvents(List<String> events) {
        java.util.LinkedHashMap<String, String> unique = new java.util.LinkedHashMap<>();
        for (String event : events) {
            if (event == null || event.trim().isEmpty()) continue;
            String key = event.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (!unique.containsKey(key)) unique.put(key, event.trim());
        }
        events.clear();
        events.addAll(unique.values());
    }

    private void collectSide(String club, List<Row> rows, List<String> goals, List<String> assists) {
        for (Row r : rows) {
            if (r.goals > 0) goals.add(club + " · " + (r.goals > 1 ? "×" + r.goals + "  " : "") + name(r.player));
            if (r.assists > 0) assists.add(club + " · " + (r.assists > 1 ? "×" + r.assists + "  " : "") + name(r.player));
        }
    }

    /** Cadangan data kejadian dari ledger liga, termasuk pencetak gol CPU/lawan. */
    private void loadStoredEvents(SeasonData.Match m, long me, List<String> goals, List<String> assists) {
        try {
            JSONObject st = repo.metaObject("my_league_state_v1");
            JSONObject played = st == null ? null : st.optJSONObject("played");
            JSONObject entry = played == null ? null : played.optJSONObject(String.valueOf(m.round));
            // Pastikan ledger pekan ini benar-benar milik fixture yang sedang dibuka.
            // Nomor pekan saja tidak cukup bila metadata save lama/kompetisi berganti.
            JSONArray fixtures = entry == null ? null : entry.optJSONArray("matches");
            boolean fixtureMatches = false;
            if (fixtures != null) for (int i = 0; i < fixtures.length(); i++) {
                JSONObject fixture = fixtures.optJSONObject(i);
                if (fixture == null) continue;
                long home = fixture.optLong("home_team_id", -1);
                long away = fixture.optLong("away_team_id", -1);
                if (home == m.home && away == m.away
                        && fixture.optInt("home_goals", -1) == m.hg
                        && fixture.optInt("away_goals", -1) == m.ag) {
                    fixtureMatches = true;
                    break;
                }
            }
            if (!fixtureMatches) return;
            JSONObject um = entry.optJSONObject("user_match");
            JSONArray ownGoals = um == null ? null : um.optJSONArray("goals");
            JSONArray ownAssists = um == null ? null : um.optJSONArray("assists");
            appendOwnEvents(ownGoals, me, goals, true);
            appendOwnEvents(ownAssists, me, assists, false);
            JSONArray cpu = entry == null ? null : entry.optJSONArray("cpu_player_stats");
            if (cpu != null) for (int i = 0; i < cpu.length(); i++) {
                JSONObject x = cpu.optJSONObject(i);
                if (x == null) continue;
                long team = x.optLong("team_id", -1);
                if (team != m.home && team != m.away) continue;
                String club = sd.clubName(team), pid = String.valueOf(x.opt("player_id"));
                String player = sd.playerName(pid);
                if (player == null || player.isEmpty()) player = "Pemain #" + pid;
                int g = x.optInt("goal"), as = x.optInt("assist");
                if (g > 0) goals.add(club + " · " + (g > 1 ? "×" + g + "  " : "") + player);
                if (as > 0) assists.add(club + " · " + (as > 1 ? "×" + as + "  " : "") + player);
            }
        } catch (Exception ignored) { }
    }

    private void appendOwnEvents(JSONArray events, long team, List<String> out, boolean goal) {
        if (events == null) return;
        // Ledger menyimpan satu entri per kejadian; agregasikan per kartu agar dua gol
        // pemain yang sama tampil sebagai ×2, bukan satu nama yang terduplikasi.
        java.util.LinkedHashMap<String, Integer> counts = new java.util.LinkedHashMap<>();
        java.util.LinkedHashMap<String, String> labels = new java.util.LinkedHashMap<>();
        for (int i = 0; i < events.length(); i++) {
            JSONArray pair = events.optJSONArray(i);
            String card = pair != null && pair.length() > 0 ? pair.optString(0, "?") : String.valueOf(events.opt(i));
            String player = null;
            if (pair != null) {
                long serial = pair.optLong(1, -1);
                try {
                    for (int p = 0; p < repo.playerCount(); p++) {
                        if (repo.serialAt(p) == serial) { player = repo.displayName(p); break; }
                    }
                } catch (Exception ignored) { }
            }
            if (player == null || player.trim().isEmpty()) player = "Pemain #" + card;
            counts.put(card, counts.containsKey(card) ? counts.get(card) + 1 : 1);
            labels.put(card, player);
        }
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            int count = entry.getValue();
            out.add(sd.clubName(team) + " · " + (count > 1 ? "×" + count + "  " : "") + labels.get(entry.getKey()));
        }
    }

    private void collect(Row r, List<String> goals, List<String> assists) {
        if (r.goals > 0) goals.add((r.goals > 1 ? "×" + r.goals + "  " : "") + name(r.player));
        if (r.assists > 0) assists.add((r.assists > 1 ? "×" + r.assists + "  " : "") + name(r.player));
    }

    private View ratingTables(SeasonData.Match m, long me, long opp, List<Row> mineRows, List<Row> oppRows) {
        LinearLayout mine = ratingCard(me, sd.clubName(me), mineRows);
        LinearLayout other = ratingCard(opp, sd.clubName(opp), oppRows);
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(isLandscape() ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        View first = m.home == me ? mine : other, second = m.home == me ? other : mine;
        if (isLandscape()) {
            LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, -2, 1f);
            LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, -2, 1f);
            l2.leftMargin = ui.dp(10);
            wrap.addView(first, l1);
            wrap.addView(second, l2);
        } else {
            wrap.addView(first, new LinearLayout.LayoutParams(-1, -2));
            wrap.addView(second, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams secondParams = (LinearLayout.LayoutParams) second.getLayoutParams();
            secondParams.topMargin = ui.dp(10);
            second.setLayoutParams(secondParams);
        }
        return wrap;
    }

    /** Ambil warna dominan dari logo klub yang sudah berada di cache; tidak memicu unduhan baru. */
    private int crestAccent(long team, int fallback) {
        try {
            android.graphics.Bitmap b = ClubCrests.get(a).peek(team);
            if (b == null || b.isRecycled()) return fallback;
            int w = b.getWidth(), h = b.getHeight();
            if (w <= 0 || h <= 0) return fallback;
            java.util.HashMap<Integer, Integer> counts = new java.util.HashMap<>();
            int sx = Math.max(1, w / 36), sy = Math.max(1, h / 36);
            for (int y = sy / 2; y < h; y += sy) for (int x = sx / 2; x < w; x += sx) {
                int px = b.getPixel(x, y), alpha = android.graphics.Color.alpha(px);
                if (alpha < 150) continue;
                int red = android.graphics.Color.red(px), green = android.graphics.Color.green(px), blue = android.graphics.Color.blue(px);
                int max = Math.max(red, Math.max(green, blue)), min = Math.min(red, Math.min(green, blue));
                if (max < 65 || min > 232 || max - min < 38) continue;
                int key = ((red >> 3) << 10) | ((green >> 3) << 5) | (blue >> 3);
                counts.put(key, counts.containsKey(key) ? counts.get(key) + 1 : 1);
            }
            int best = 0, count = 0;
            for (Map.Entry<Integer, Integer> e : counts.entrySet()) if (e.getValue() > count) { best = e.getKey(); count = e.getValue(); }
            if (count == 0) return fallback;
            int red = ((best >> 10) & 31) * 255 / 31;
            int green = ((best >> 5) & 31) * 255 / 31;
            int blue = (best & 31) * 255 / 31;
            return android.graphics.Color.rgb(red, green, blue);
        } catch (Exception ignored) { return fallback; }
    }

    private LinearLayout ratingCard(long team, String club, List<Row> rows) {
        int accent = crestAccent(team, 0xFF4B91E8);
        LinearLayout c = card(null);
        c.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.94f), 4, KxUi.alpha(accent, 0.78f)));
        TextView title = head("Rating pemain · " + club);
        title.setTextColor(accent);
        c.addView(title);
        List<Row> sorted = new ArrayList<>(rows);
        Collections.sort(sorted, (x, y) -> {
            if (x.started != y.started) return x.started ? -1 : 1;
            return Double.compare(y.rating, x.rating);
        });
        for (Row r : sorted) c.addView(playerRow(r));
        c.addView(note("Rating simulasi"));
        return c;
    }

    private View playerRow(Row r) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, ui.dp(5), 0, ui.dp(5));
        TextView n = KxMasterLeague.label(a, name(r.player), 12.5f, r.started ? KxMasterLeague.TXT : KxMasterLeague.MUT, r.started);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
        if (!r.started) {
            TextView sub = KxMasterLeague.label(a, "Cadangan", 10.5f, KxMasterLeague.GRN, true);
            sub.setPadding(ui.dp(6), ui.dp(2), ui.dp(6), ui.dp(2));
            sub.setBackground(KxMasterLeague.rect(ui, 0x00000000, 8, KxUi.alpha(KxMasterLeague.GRN, 0.7f)));
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
            sl.rightMargin = ui.dp(6);
            row.addView(sub, sl);
        }
        if (r.goals > 0 || r.assists > 0) {
            String ev = (r.goals > 0 ? "Gol" + (r.goals > 1 ? " ×" + r.goals : "") : "")
                    + (r.goals > 0 && r.assists > 0 ? " · " : "")
                    + (r.assists > 0 ? "Ast" + (r.assists > 1 ? " ×" + r.assists : "") : "");
            TextView e = KxMasterLeague.label(a, ev, 10.5f, KxMasterLeague.MUT, false);
            LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-2, -2);
            el.rightMargin = ui.dp(6);
            row.addView(e, el);
        }
        int col = r.rating >= 7.5 ? 0xFF3DDC97 : r.rating >= 6.5 ? 0xFFE4B43A : 0xFFF08A5D;
        TextView pill = KxMasterLeague.label(a, fmt(r.rating), 12.5f, 0xFF0B0F18, true);
        pill.setGravity(Gravity.CENTER);
        pill.setBackground(KxMasterLeague.rect(ui, col, 3, 0));
        row.addView(pill, new LinearLayout.LayoutParams(ui.dp(38), ui.dp(22)));
        return row;
    }

    // ------------------------------------------------------------------ data

    /**
     * Baris rating satu laga: musim berjalan, fixture = pekan. Dianggap valid hanya bila skor di baris rating
     * tim sendiri sama dengan skor laga; bila tidak, penomoran fixture tidak cocok dan data tidak ditampilkan.
     */
    private boolean loadRatings(SeasonData.Match m, long me, long opp, List<Row> mineRows, List<Row> oppRows) {
        try {
            JSONObject tables = act.doc().getData().optJSONObject("tables");
            JSONObject rt = tables == null ? null : tables.optJSONObject("iml_player_ratings");
            JSONArray rows = rt == null ? null : rt.optJSONArray("rows");
            if (rows == null) return false;
            int season = sd.season();
            int myGoals = m.home == me ? m.hg : m.ag, oppGoals = m.home == me ? m.ag : m.hg;
            boolean scoreOk = false;
            for (int i = 0; i < rows.length(); i++) {
                JSONArray r = rows.optJSONArray(i);
                if (r == null || r.optInt(1) != season || r.optInt(2) != m.round) continue;
                long team = r.optLong(3);
                if (team != me && team != opp) continue;
                String playerId = r.optString(4, "");
                double rating = r.optDouble(6, 0), minutes = r.optDouble(7, 0);
                // Abaikan baris rusak/tidak lengkap agar tidak muncul rating nol, di luar skala, atau tanpa pemain.
                if (playerId.isEmpty() || (Double.isNaN(rating) || Double.isInfinite(rating)) || rating <= 0 || rating > 10
                        || (Double.isNaN(minutes) || Double.isInfinite(minutes)) || minutes <= 0) continue;
                int expectedFor = team == me ? myGoals : oppGoals;
                int expectedAgainst = team == me ? oppGoals : myGoals;
                if (r.optInt(12, -1) != expectedFor || r.optInt(13, -1) != expectedAgainst) continue;
                Row x = new Row();
                x.player = playerId;
                x.rating = rating;
                x.minutes = minutes;
                x.started = r.optInt(8) == 1;
                x.goals = r.optInt(9);
                x.assists = r.optInt(10);
                x.best = r.optInt(14) == 1;
                if (team == me) {
                    mineRows.add(x);
                    scoreOk = true;
                } else {
                    oppRows.add(x);
                }
            }
            if (!scoreOk) { mineRows.clear(); oppRows.clear(); return false; }
            return !mineRows.isEmpty() || !oppRows.isEmpty();
        } catch (Exception e) {
            mineRows.clear();
            oppRows.clear();
            return false;
        }
    }

    private Map<String, String> ownNames;

    /** Nama pemain dari id baris rating: c&lt;kartu&gt; = pemain sendiri, selain itu id dunia (n/w + angka). */
    private String name(String id) {
        if (id == null || id.isEmpty()) return "-";
        try {
            if (id.charAt(0) == 'c') {
                if (ownNames == null) {
                    ownNames = new HashMap<>();
                    for (int i = 0; i < repo.playerCount(); i++) ownNames.put(repo.cardAt(i), repo.displayName(i));
                }
                String n = ownNames.get(id.substring(1));
                return n == null ? "Pemain #" + id.substring(1) : n;
            }
        } catch (JSONException e) { /* jatuh ke nama cadangan */ }
        // Format ID dunia yang dikenal memakai prefiks n/w; ID numerik mentah jangan dipotong.
        String raw = (id.charAt(0) == 'n' || id.charAt(0) == 'w') ? id.substring(1) : id;
        String n = sd.playerName(raw);
        return n == null || n.trim().isEmpty() ? "Pemain #" + raw : n;
    }

    private static String fmt(double v) { return String.format(Locale.US, "%.1f", v); }

    // ------------------------------------------------------------------ komponen

    private LinearLayout card(String name) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(12));
        c.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.92f), 4, KxMasterLeague.LINE));
        if (name != null) c.addView(head(name));
        return c;
    }

    private TextView head(String s) {
        TextView t = KxMasterLeague.label(a, s, 12, KxMasterLeague.MUT, true);
        t.setPadding(0, ui.dp(4), 0, ui.dp(6));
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
        r.setPadding(0, ui.dp(4), 0, ui.dp(4));
        r.addView(KxMasterLeague.label(a, left, 13, KxMasterLeague.TXT, false), new LinearLayout.LayoutParams(0, -2, 1f));
        if (!right.isEmpty()) r.addView(KxMasterLeague.label(a, right, 13, KxMasterLeague.TXT, true));
        return r;
    }
}
