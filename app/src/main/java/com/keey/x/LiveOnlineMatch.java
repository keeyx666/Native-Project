package com.keey.x;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Layar laga online realtime. Jam laga dari server; kamu bisa ganti formasi, gaya main, dan pemain kapan saja.
 * Aksi dikirim ke server, diberi menit berlaku (beberapa menit ke depan), lalu dibagikan ke kedua HP. Skor dihitung
 * ulang tiap 250 ms dari LiveEngine memakai log aksi yang sama, jadi kedua HP selalu melihat laga yang sama.
 */
final class LiveOnlineMatch {
    private final Activity a;
    private final KxUi ui;
    private final NativeOnlineApiClient api;
    private final String token;
    private final NativeOnlineApiClient.Match match;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final int mySide;
    private final Map<String, String> names = new HashMap<>();
    private final List<MatchEngine.Player>[] xi = newLists(), bench = newLists();
    private final Tactics[] base = new Tactics[2];
    private final List<LiveEngine.Event> events = new ArrayList<>();
    private final List<JSONObject> eventJson = new ArrayList<>();
    private final String[] clubs = new String[2];

    private volatile boolean stopped, finishedServer;
    private long lastId, offset, startedMs;
    private double secPerMin = 1.5;
    private boolean reported;
    private String reportNote = "";

    private AlertDialog dialog;
    private TextView score, clock, feed, tacticLine, note, resultNote;
    private LinearLayout tacPanel;
    private LinearLayout formRow, styleRow;
    private Button subButton;

    @SuppressWarnings("unchecked")
    private static List<MatchEngine.Player>[] newLists() { return new List[]{new ArrayList<MatchEngine.Player>(), new ArrayList<MatchEngine.Player>()}; }

    LiveOnlineMatch(Activity a, KxUi ui, String apiBase, String token, NativeOnlineApiClient.Match match) {
        this.a = a; this.ui = ui; this.token = token; this.match = match;
        this.api = new NativeOnlineApiClient(apiBase);
        this.mySide = match.iAmHome ? 0 : 1;
        JSONObject[] teams = {match.home, match.away};
        for (int s = 0; s < 2; s++) {
            String pre = s == 0 ? "h:" : "a:";
            clubs[s] = teams[s].optString("club", s == 0 ? "Tuan rumah" : "Tamu");
            xi[s].addAll(LocalMatch.players(teams[s], pre, names));
            JSONArray b = teams[s].optJSONArray("bench");
            for (int i = 0; b != null && i < b.length() && bench[s].size() < 13; i++) {
                JSONObject p = b.optJSONObject(i);
                if (p == null) continue;
                String g = p.optString("g", "MF");
                if (!"GK".equals(g) && !"DF".equals(g) && !"MF".equals(g) && !"FW".equals(g)) g = "MF";
                bench[s].add(new MatchEngine.Player(pre + p.optString("k", "b" + i), g, p.optDouble("ca", 100)));
                names.put(pre + p.optString("k", "b" + i), p.optString("n", "?"));
            }
            JSONObject t = teams[s].optJSONObject("t");
            base[s] = t == null ? Tactics.neutral() : new Tactics(t.optString("f"), t.optString("s"), t.optDouble("c", 0));
        }
        startedMs = match.startedMs;
        secPerMin = match.secPerMin > 0 ? match.secPerMin : 1.5;
        offset = match.serverMs - System.currentTimeMillis();
    }

    void start() {
        LinearLayout root = ui.vbox();
        root.setPadding(ui.dp(14), ui.dp(2), ui.dp(14), ui.dp(6));

        // papan skor
        LinearLayout board = ui.panel();
        LinearLayout names = ui.hbox();
        TextView hn = ui.text(clubs[0], 13, LiveMatchView.HOME, true);
        hn.setGravity(Gravity.START);
        TextView an = ui.text(clubs[1], 13, LiveMatchView.AWAY, true);
        an.setGravity(Gravity.END);
        names.addView(hn, ui.weight(1, 0));
        names.addView(an, ui.weight(1, 8));
        board.addView(names);
        score = ui.text("0 - 0", 34, ui.TEXT, true);
        score.setGravity(Gravity.CENTER);
        board.addView(score, ui.margins(0, 4, 0, 4));
        clock = ui.chip("Menyiapkan…", ui.ON_ACCENT, ui.ACCENT);
        LinearLayout clockRow = ui.hbox();
        clockRow.setGravity(Gravity.CENTER);
        clockRow.addView(clock);
        board.addView(clockRow);
        root.addView(board);
        resultNote = ui.text("", 12, ui.TEXT, true);
        resultNote.setGravity(Gravity.CENTER);
        resultNote.setVisibility(android.view.View.GONE);
        root.addView(resultNote, ui.margins(0, 8, 0, 0));

        // gol
        LinearLayout goals = ui.section("GOL", null);
        feed = ui.text("", 12, ui.TEXT, false);
        feed.setMinHeight(ui.dp(40));
        goals.addView(feed);
        root.addView(goals, ui.margins(0, 10, 0, 0));

        // taktik
        LinearLayout tac = ui.section("TAKTIK KAMU", null);
        tacticLine = ui.text("", 12, ui.MUTED, false);
        tac.addView(tacticLine, ui.margins(0, 0, 0, 8));
        tac.addView(ui.text("Formasi", 11, ui.MUTED, true), ui.margins(0, 0, 0, 4));
        formRow = ui.vbox();
        tac.addView(formRow);
        tac.addView(ui.text("Gaya main", 11, ui.MUTED, true), ui.margins(0, 10, 0, 4));
        styleRow = ui.vbox();
        tac.addView(styleRow);
        tac.addView(ui.divider(), ui.margins(0, 12, 0, 12));
        subButton = ui.button("Ganti pemain", false);
        subButton.setOnClickListener(v -> pickOut());
        tac.addView(subButton);
        note = ui.text("Aksi berlaku beberapa menit setelah dikirim.", 11, ui.MUTED, false);
        tac.addView(note, ui.margins(2, 6, 2, 0));
        tacPanel = tac;
        root.addView(tac, ui.margins(0, 10, 0, 0));

        ScrollView sv = new ScrollView(a);
        sv.addView(root);
        dialog = new KxDialog(a).setTitle("Laga realtime").setView(sv).setCancelable(false)
                .setNegativeButton("Keluar", (d, w) -> stop()).show();
        dialog.setOnDismissListener(d -> stop());
        refreshTactics();
        tick();
        new Thread(this::pollLoop, "keeyx-live-poll").start();
    }

    private void stop() { stopped = true; main.removeCallbacksAndMessages(null); }

    private void pollLoop() {
        while (!stopped) {
            try {
                NativeOnlineApiClient.LiveState st = api.liveState(token, match.id, lastId);
                offset = st.serverMs - System.currentTimeMillis();
                startedMs = st.startedMs;
                if (st.secPerMin > 0) secPerMin = st.secPerMin;
                final List<JSONObject> got = st.events;
                final boolean fin = st.finished;
                a.runOnUiThread(() -> { addEvents(got); if (fin) finishedServer = true; });
            } catch (Exception ignored) { }
            try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
        }
    }

    private void addEvents(List<JSONObject> got) {
        boolean tacticChanged = false;
        for (JSONObject e : got) {
            long id = e.optLong("id");
            if (id <= lastId) continue;
            lastId = id;
            int side = e.optInt("side"), minute = e.optInt("minute");
            String pre = side == 0 ? "h:" : "a:";
            if ("T".equals(e.optString("kind"))) {
                events.add(LiveEngine.Event.tactic(minute, side, e.optString("formation"), e.optString("style")));
                tacticChanged = true;
            } else {
                String g = e.optString("g", "MF");
                MatchEngine.Player in = new MatchEngine.Player(pre + e.optString("in"), g, e.optDouble("ca", 100));
                names.put(in.key, e.optString("n", "?"));
                events.add(LiveEngine.Event.sub(minute, side, pre + e.optString("out"), in));
            }
            eventJson.add(e);
        }
        if (tacticChanged || !got.isEmpty()) refreshTactics();
    }

    private int minuteNow() {
        long now = System.currentTimeMillis() + offset;
        if (startedMs <= 0 || now < startedMs) return 0;
        return (int) Math.min(90, Math.floor((now - startedMs) / (secPerMin * 1000.0)) + 1);
    }

    private MatchEngine.Result compute(int upto) {
        return LiveEngine.play(xi[0], bench[0], base[0], xi[1], bench[1], base[1], seed(), events, upto);
    }

    private long seed() { return LocalMatch.seedOf(match.home.optLong("nonce"), match.away.optLong("nonce")); }

    private void tick() {
        if (stopped) return;
        int m = minuteNow();
        MatchEngine.Result r = compute(m);
        score.setText(r.home + " - " + r.away);
        if (m == 0) {
            long ms = startedMs - (System.currentTimeMillis() + offset);
            clock.setText(startedMs <= 0 ? "Menyiapkan laga…" : "Kickoff dalam " + Math.max(0, (ms + 999) / 1000) + " dtk");
        } else clock.setText(m >= 90 ? "Selesai" : m + "'");
        StringBuilder f = new StringBuilder();
        for (MatchEngine.Goal g : r.goals) {
            f.append(g.minute).append("'  ").append(nm(g.scorer));
            if (g.assist != null) f.append(" (").append(nm(g.assist)).append(")");
            f.append("  · ").append(clubs[g.side]).append('\n');
        }
        feed.setText(f.length() == 0 ? "Belum ada gol." : f.toString().trim());
        if (m >= 90 && finishedServer && !reported) finish();
        else main.postDelayed(this::tick, 250);
    }

    private String nm(String key) { String n = key == null ? null : names.get(key); return n == null ? "-" : n; }

    private void finish() {
        reported = true;
        stopped = true; // hentikan polling; layar tetap tampil
        final MatchEngine.Result localResult = compute(90);
        tacPanel.setVisibility(android.view.View.GONE);
        android.widget.Button close = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (close != null) close.setText("Tutup");
        int localMine = mySide == 0 ? localResult.home : localResult.away;
        int localTheirs = mySide == 0 ? localResult.away : localResult.home;
        String localOutcome = localMine > localTheirs ? "Menang" : localMine == localTheirs ? "Seri" : "Kalah";
        clock.setText("Selesai · " + localOutcome);
        resultNote.setVisibility(android.view.View.VISIBLE);
        resultNote.setText("Memverifikasi hasil di server…");
        new Thread(() -> {
            String message;
            String clockMessage = "Selesai · Verifikasi server";
            try {
                JSONObject receipt = api.reportLive(token, match.id);
                JSONObject verified = receipt.optJSONObject("live_result");
                if (!"done".equals(receipt.optString("status")) || verified == null ||
                        !verified.optBoolean("verified")) {
                    message = "Hasil belum disahkan server. Jangan gunakan skor lokal sebagai hasil rank.";
                } else {
                    int serverHome = verified.optInt("home_score", -1);
                    int serverAway = verified.optInt("away_score", -1);
                    boolean localMatches = serverHome == localResult.home && serverAway == localResult.away;
                    int serverMine = mySide == 0 ? serverHome : serverAway;
                    int serverTheirs = mySide == 0 ? serverAway : serverHome;
                    String serverOutcome = serverMine > serverTheirs ? "Menang" : serverMine == serverTheirs ? "Seri" : "Kalah";
                    message = localMatches
                            ? "✓ Hasil server terverifikasi: " + serverHome + "-" + serverAway + " · " + serverOutcome + "."
                            : "✓ Skor server " + serverHome + "-" + serverAway + " · " + serverOutcome +
                              ". Tampilan lokal berbeda; hasil server yang digunakan.";
                    clockMessage = "Server · " + serverHome + "-" + serverAway + " · " + serverOutcome;
                }
            } catch (Exception e) {
                message = "Verifikasi hasil gagal. Hasil tidak boleh dianggap masuk rank.";
                clockMessage = "Verifikasi gagal";
            }
            final String displayedMessage = message;
            final String displayedClock = clockMessage;
            a.runOnUiThread(() -> {
                clock.setText(displayedClock);
                resultNote.setText(displayedMessage);
            });
        }, "keeyx-live-result-verify").start();
    }

    private static String strip(String key) {
        return key != null && (key.startsWith("h:") || key.startsWith("a:")) ? key.substring(2) : key;
    }

    // ------------------------------------------------------------------ aksi pelatih
    private String[] currentTactic(boolean includePending) {
        int m = includePending ? 91 : minuteNow();
        String f = base[mySide].formation, s = base[mySide].style;
        for (LiveEngine.Event e : events) if (e.side == mySide && !e.isSub && e.minute <= m) { f = e.formation; s = e.style; }
        return new String[]{f, s};
    }

    private void refreshTactics() {
        if (formRow == null) return;
        final String[] shown = currentTactic(true);
        final String[] now = currentTactic(false);
        tacticLine.setText(shown[0].equals(now[0]) && shown[1].equals(now[1])
                ? "Sekarang: " + now[0] + " · " + now[1]
                : "Sekarang: " + now[0] + " · " + now[1] + "  →  berikutnya: " + shown[0] + " · " + shown[1]);
        grid(formRow, Tactics.FORMATIONS, shown[0], f -> sendTactic(f, currentTactic(true)[1]));
        grid(styleRow, Tactics.STYLES, shown[1], st -> sendTactic(currentTactic(true)[0], st));
        int used = 0;
        for (LiveEngine.Event e : events) if (e.side == mySide && e.isSub) used++;
        subButton.setText("Ganti pemain  ·  " + used + "/" + Stamina.MAX_SUBS);
        subButton.setEnabled(used < Stamina.MAX_SUBS && !bench[mySide].isEmpty());
        subButton.setAlpha(subButton.isEnabled() ? 1f : 0.5f);
    }

    private interface Pick { void pick(String value); }

    /** Tombol pilihan 3 kolom per baris; yang aktif berwarna klub. */
    private void grid(LinearLayout into, String[] values, String selected, final Pick pick) {
        into.removeAllViews();
        LinearLayout row = null;
        for (int i = 0; i < values.length; i++) {
            if (i % 3 == 0) {
                row = ui.hbox();
                into.addView(row, ui.margins(0, i == 0 ? 0 : 6, 0, 0));
            }
            final String v = values[i];
            Button b = ui.button(v, v.equals(selected));
            b.setTextSize(12);
            b.setSingleLine(true);
            b.setMinHeight(ui.dp(40));
            b.setMinimumHeight(ui.dp(40));
            b.setPadding(ui.dp(4), ui.dp(6), ui.dp(4), ui.dp(6));
            b.setOnClickListener(x -> pick.pick(v));
            row.addView(b, ui.weight(1, i % 3 == 0 ? 0 : 6));
        }
        // isi sisa kolom agar lebar tombol baris terakhir sama
        int rest = (3 - values.length % 3) % 3;
        for (int k = 0; k < rest && row != null; k++) row.addView(ui.space(1), ui.weight(1, 6));
    }

    private void sendTactic(String formation, String style) {
        send(safe(() -> new JSONObject().put("kind", "T").put("formation", formation).put("style", style)));
    }

    private interface Make { JSONObject make() throws Exception; }

    private JSONObject safe(Make m) { try { return m.make(); } catch (Exception e) { return null; } }

    private void send(final JSONObject action) {
        if (action == null) return;
        new Thread(() -> {
            try {
                JSONObject r = api.action(token, match.id, action);
                final int at = r.optInt("minute");
                a.runOnUiThread(() -> note.setText("Aksi dikirim · berlaku menit " + at + "'"));
            } catch (Exception e) {
                final String msg = e.getMessage() == null ? "Gagal mengirim aksi" : e.getMessage();
                a.runOnUiThread(() -> KxToast.make(a, msg, Toast.LENGTH_SHORT).show());
            }
        }, "keeyx-live-action").start();
    }

    private void pickOut() {
        final List<MatchEngine.Player> field = LiveEngine.onField(xi[mySide], bench[mySide], events, mySide, 90);
        String[] items = new String[field.size()];
        for (int i = 0; i < items.length; i++) items[i] = nm(field.get(i).key) + "  ·  " + field.get(i).group + " " + Math.round(field.get(i).ca);
        new KxDialog(a).setTitle("Pemain keluar").setItems(items, (d, which) -> pickIn(field.get(which))).setNegativeButton("Batal", null).show();
    }

    private void pickIn(final MatchEngine.Player out) {
        final List<MatchEngine.Player> field = LiveEngine.onField(xi[mySide], bench[mySide], events, mySide, 90);
        final List<MatchEngine.Player> avail = new ArrayList<>();
        for (MatchEngine.Player p : bench[mySide]) {
            boolean on = false;
            for (MatchEngine.Player f : field) if (f.key.equals(p.key)) on = true;
            if (!on) avail.add(p);
        }
        if (avail.isEmpty()) { KxToast.make(a, "Bangku cadangan kosong.", Toast.LENGTH_SHORT).show(); return; }
        String[] items = new String[avail.size()];
        for (int i = 0; i < items.length; i++) items[i] = nm(avail.get(i).key) + "  ·  " + avail.get(i).group + " " + Math.round(avail.get(i).ca);
        new KxDialog(a).setTitle("Masuk menggantikan " + nm(out.key)).setItems(items, (d, which) ->
                send(safe(() -> new JSONObject().put("kind", "S").put("out", strip(out.key)).put("in", strip(avail.get(which).key)))))
                .setNegativeButton("Batal", null).show();
    }
}
