package com.keey.x;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Kaset + judul + lirik berjalan untuk lagu yang sedang diputar (offline maupun Audius). Memperbarui diri saat tampil. */
public final class NowPlayingPanel extends LinearLayout {
    private final KxUi ui;
    private final KxCassetteView cassette;
    private final TextView title, sub, status;
    private final LinearLayout outputRow, peripheralBattery;
    private final KxIconView outputIcon, peripheralBatteryIcon;
    private final TextView outputName, peripheralBatteryValue;
    private long lastOutputPollAt;
    private String lastOutputKey = "";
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

        // Active audio route: speaker, Bluetooth speaker, TWS, or headset.
        // The battery badge is shown only for the connected audio peripheral.
        outputRow = new LinearLayout(c);
        outputRow.setGravity(Gravity.CENTER_VERTICAL);
        outputRow.setPadding(0, ui.dp(3), 0, ui.dp(3));
        outputIcon = new KxIconView(c, "speaker", ui.ACCENT);
        outputRow.addView(outputIcon, new LayoutParams(ui.dp(18), ui.dp(18)));
        outputName = ui.text("Speaker HP", 10.5f, ui.MUTED, false);
        outputName.setSingleLine(true);
        outputName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LayoutParams outputNameLp = new LayoutParams(0, -2, 1f);
        outputNameLp.leftMargin = ui.dp(7);
        outputRow.addView(outputName, outputNameLp);

        peripheralBattery = new LinearLayout(c);
        peripheralBattery.setGravity(Gravity.CENTER_VERTICAL);
        peripheralBatteryIcon = new KxIconView(c, "battery", ui.MUTED);
        peripheralBattery.addView(peripheralBatteryIcon, new LayoutParams(ui.dp(17), ui.dp(17)));
        peripheralBatteryValue = ui.text("—", 10, ui.MUTED, true);
        LayoutParams peripheralBatteryValueLp = new LayoutParams(-2, -2);
        peripheralBatteryValueLp.leftMargin = ui.dp(3);
        peripheralBattery.addView(peripheralBatteryValue, peripheralBatteryValueLp);
        LayoutParams peripheralBatteryLp = new LayoutParams(-2, -2);
        peripheralBatteryLp.leftMargin = ui.dp(10);
        outputRow.addView(peripheralBattery, peripheralBatteryLp);
        peripheralBattery.setVisibility(GONE);

        LinearLayout info = new LinearLayout(c);
        info.setOrientation(VERTICAL);
        info.addView(title);
        info.addView(sub, ui.margins(0, 2, 0, 0));
        info.addView(status, ui.margins(0, 2, 0, 3));
        info.addView(outputRow, ui.margins(0, 0, 0, 8));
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
        updateOutputDevice();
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

    private void updateOutputDevice() {
        long now = SystemClock.elapsedRealtime();
        if (now - lastOutputPollAt < 1500L) return;
        lastOutputPollAt = now;
        KxAudioOut.Info route = KxAudioOut.current(getContext());
        if (route == null) return;

        String type = route.type == null ? "speaker" : route.type;
        String icon;
        switch (type) {
            case "bt_salon":
            case "bt_speaker": icon = "bt_speaker"; break;
            case "bt_tws": icon = "bt_tws"; break;
            case "bt_headset": icon = "bt_headset"; break;
            case "bt": icon = "bt"; break;
            case "headset": icon = "headset"; break;
            default: icon = "speaker"; break;
        }
        String name = route.name == null || route.name.trim().isEmpty()
                ? ("speaker".equals(type) ? "Speaker HP" : type) : route.name.trim();
        boolean bluetooth = AudioOutputDevicePolicy.isBluetoothType(type);
        int battery = bluetooth ? route.battery : -1;
        String key = type + "|" + name + "|" + battery;
        if (key.equals(lastOutputKey)) return;
        lastOutputKey = key;

        outputIcon.setIcon(icon);
        outputIcon.setColor(ui.ACCENT);
        outputName.setText(name);
        // Show the battery badge only when Android actually reports a peripheral level.
        // Unknown (-1) must remove both the icon and text; never render a dash placeholder.
        boolean hasBattery = bluetooth && AudioOutputDevicePolicy.hasBatteryLevel(battery);
        peripheralBattery.setVisibility(hasBattery ? VISIBLE : GONE);
        if (hasBattery) {
            peripheralBatteryValue.setText(battery + "%");
            int batteryColor = battery <= 20 ? KxUi.RED : ui.MUTED;
            peripheralBatteryIcon.setColor(batteryColor);
            peripheralBatteryValue.setTextColor(batteryColor);
        }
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
