package com.keey.x;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Kaset + judul + lirik berjalan untuk lagu yang sedang diputar (offline maupun Audius). Memperbarui diri saat tampil. */
public final class NowPlayingPanel extends LinearLayout {
    private final KxUi ui;
    private final KxCassetteView cassette;
    private final TextView title, sub, status;
    private final TextView[] lines = new TextView[5];
    private final TextView plain;
    private final ScrollView plainScroll;
    private final LinearLayout syncBox;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean running;
    private String lastKey = "", lastLyr = "", lastStatus = "";
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            update();
            h.postDelayed(this, 350);
        }
    };

    public NowPlayingPanel(Context c, KxUi ui, boolean land) {
        super(c);
        this.ui = ui;
        setOrientation(land ? HORIZONTAL : VERTICAL);
        cassette = new KxCassetteView(c, ui.ACCENT);
        title = ui.text("", land ? 18 : 16, ui.TEXT, true);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sub = ui.text("", 12, ui.MUTED, false);
        status = ui.text("", 11, ui.MUTED, false);

        LinearLayout info = new LinearLayout(c);
        info.setOrientation(VERTICAL);
        info.addView(title);
        info.addView(sub, ui.margins(0, 2, 0, 0));
        info.addView(status, ui.margins(0, 2, 0, 10));
        android.widget.Switch lyr = new android.widget.Switch(c);
        lyr.setText(Lang.t("Cari lirik online"));
        lyr.setTextSize(12);
        lyr.setTextColor(ui.TEXT);
        lyr.setChecked(MusicNow.lyricsOn(c));
        lyr.setOnCheckedChangeListener((b, on) -> { MusicNow.setLyricsOn(c, on); lastLyr = ""; });
        info.addView(lyr, ui.margins(0, 0, 0, 8));
        info.addView(ui.text("LIRIK", 10, ui.ACCENT, true), ui.margins(0, 0, 0, 4));

        syncBox = new LinearLayout(c);
        syncBox.setOrientation(VERTICAL);
        syncBox.setGravity(Gravity.CENTER_HORIZONTAL);
        for (int i = 0; i < lines.length; i++) {
            TextView t = ui.text("", i == 2 ? 16 : 13, i == 2 ? ui.ACCENT : ui.MUTED, i == 2);
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(2);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if (i != 2) t.setAlpha(i == 1 || i == 3 ? 0.75f : 0.45f);
            lines[i] = t;
            syncBox.addView(t, ui.margins(0, 3, 0, 3));
        }
        plain = ui.text("", 13, ui.TEXT, false);
        plainScroll = new ScrollView(c);
        plainScroll.addView(plain);

        if (land) {
            addView(cassette, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
            LayoutParams lp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = ui.dp(14);
            addView(info, lp);
        } else {
            addView(cassette, new LayoutParams(-1, LayoutParams.WRAP_CONTENT));
            LayoutParams lp = new LayoutParams(-1, -2);
            lp.topMargin = ui.dp(12);
            addView(info, lp);
        }
        info.addView(syncBox, new LayoutParams(-1, -2));
        info.addView(plainScroll, new LayoutParams(-1, ui.dp(150)));
        plainScroll.setVisibility(GONE);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
        h.removeCallbacks(tick);
        h.post(tick);
    }

    @Override protected void onDetachedFromWindow() {
        running = false;
        h.removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    private void setLines(String[] v) {
        for (int i = 0; i < lines.length; i++) if (!v[i].contentEquals(lines[i].getText())) lines[i].setText(v[i]);
    }

    private void update() {
        Context c = getContext();
        MusicNow.Snap s = MusicNow.poll(c, true);
        SharedPreferences sp = c.getSharedPreferences("keeyx_native_music", 0);
        String st = sp.getString("ui_state", "");
        // State berjalan mengikuti MediaPlayer aktif, bukan cache ui_state yang dapat tertinggal.
        boolean playing = MusicPlaybackService.isPlaying();
        int size = sp.getInt("ui_queue_size", 0);
        int idx = sp.getInt("queue_index", 0);
        boolean has = size > 0 && s.uri.length() > 0;

        String key = s.uri + "|" + s.title + "|" + s.artist + "|" + (s.art != null);
        if (!key.equals(lastKey)) {
            lastKey = key;
            cassette.setArt(s.art);
            cassette.setInfo(has ? s.title : "", s.artist);
            title.setText(has ? s.title : "Belum ada lagu");
            title.setTextColor(has ? ui.TEXT : ui.MUTED);
            sub.setText(s.artist.length() > 0 ? s.artist : (has ? (s.uri.startsWith("https") ? "Online" : "Musik offline") : ""));
        }
        cassette.setPlaying(playing);
        String stLabel = playing ? "Memutar" : "Paused".equals(st) ? "Dijeda" : "Preparing".equals(st) ? "Menyiapkan" : "";
        String statusText = has
                ? ((stLabel.length() > 0 ? stLabel + " · " : "") + "Lagu " + (Math.min(idx, size - 1) + 1) + " dari " + size)
                : "Pilih file musik atau cari musik Online.";
        if (!statusText.equals(lastStatus)) {
            lastStatus = statusText;
            status.setText(statusText);
        }

        Lrc l = s.lrc;
        if (!has) { showMsg(""); return; }
        if (!MusicNow.lyricsOn(c)) { showMsg(Lang.t("Pencarian lirik dimatikan")); return; }
        if (l == null) { showMsg(s.lyricsLoading ? "Mencari lirik…" : "Lirik tidak ditemukan"); return; }
        if (!l.synced) {
            syncBox.setVisibility(GONE);
            plainScroll.setVisibility(VISIBLE);
            String t = join(l.lines);
            if (!t.equals(lastLyr)) { lastLyr = t; plain.setText(t); }
            return;
        }
        plainScroll.setVisibility(GONE);
        syncBox.setVisibility(VISIBLE);
        int pos = MusicPlaybackService.positionMs();
        int cur = pos < 0 ? -1 : l.indexAt(pos);
        String[] v = new String[5];
        for (int i = 0; i < 5; i++) v[i] = l.line(cur - 2 + i);
        if (cur < 0) { v[2] = pos < 0 ? "♪" : "♪ ♪ ♪"; }
        setLines(v);
    }

    private void showMsg(String m) {
        plainScroll.setVisibility(GONE);
        syncBox.setVisibility(VISIBLE);
        setLines(new String[]{"", "", m, "", ""});
    }

    private static String join(String[] a) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < a.length; i++) { if (i > 0) b.append('\n'); b.append(a[i]); }
        return b.toString();
    }
}
