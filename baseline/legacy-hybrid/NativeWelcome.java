package com.x.keeyx;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Layar awal full native: daftar gulir View Android berisi kotak "Buka file save", "Save di folder", ubin fitur, "Cara pakai",
 * pemutar mini, "Folder simpan", dan kredit. Gulir dan sentuhan ditangani native. Data berasal dari halaman (native-welcome.js);
 * aksi dikembalikan ke halaman lewat window.__nhAct(), kecuali "Pilih file" yang diteruskan sebagai sentuhan asli ke tombol Buka.
 */
public final class NativeWelcome {

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());

  private ScrollView scroll;
  private LinearLayout col;
  private boolean dead = false;
  private float sc = 1f, openX = -1f, openY = -1f;
  private String sig = "";
  private int card, tx, mut, ac, ac2, line, bad, inp;

  // bagian pemutar mini yang diperbarui tanpa membangun ulang
  private TextView mpNow, mpCur, mpDur;
  private SeekBar mpSeek;
  private boolean dragging = false;

  NativeWelcome(Activity a, WebView w) {
    act = a;
    web = w;
  }

  private void js(String code) {
    try { web.evaluateJavascript("(function(){try{" + code + "}catch(e){}})()", null); } catch (Throwable t) {}
  }

  private void action(String name, String arg) {
    js("window.__nhAct&&window.__nhAct(" + JSONObject.quote(name) + "," + JSONObject.quote(arg) + ")");
  }

  @JavascriptInterface
  public void sync(final String json) {
    main.post(new Runnable() {
      @Override public void run() { apply(json); }
    });
  }

  private int px(double css) { return Math.round((float) (css * sc)); }

  private void apply(String json) {
    if (dead) return;
    try {
      JSONObject o = new JSONObject(json);
      if (o.optInt("v", 0) == 0) {
        if (scroll != null) scroll.setVisibility(View.GONE);
        return;
      }
      double iw = o.optDouble("iw", 0);
      if (iw <= 0 || web.getWidth() <= 0) return;
      ensure();
      sc = (float) (web.getWidth() / iw);
      place(o);

      JSONObject open = o.optJSONObject("open");
      if (open != null) {
        openX = (float) open.optDouble("x") * sc;
        openY = (float) open.optDouble("y") * sc;
      }

      // tanda struktur: semua data kecuali bagian pemutar yang berubah tiap detik
      JSONObject copy = new JSONObject(json);
      JSONObject mpc = copy.optJSONObject("mp");
      if (mpc != null) {
        mpc.remove("now");
        mpc.remove("cur");
        mpc.remove("dur");
        mpc.remove("val");
        mpc.remove("max");
      }
      String s = copy.toString() + sc;
      JSONObject mp = o.optJSONObject("mp");
      if (!s.equals(sig)) {
        sig = s;
        build(o);
      }
      if (mp != null) updateMp(mp);
      scroll.setVisibility(View.VISIBLE);
    } catch (Throwable t) {
      fail();
    }
  }

  private void place(JSONObject o) {
    int[] a = new int[2], b = new int[2];
    web.getLocationOnScreen(a);
    ((ViewGroup) act.findViewById(android.R.id.content)).getLocationOnScreen(b);
    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) scroll.getLayoutParams();
    int w = web.getWidth(), h = px(o.optDouble("h")), x = a[0] - b[0], y = a[1] - b[1] + px(o.optDouble("top"));
    if (lp.width != w || lp.height != h || lp.leftMargin != x || lp.topMargin != y) {
      lp.width = w;
      lp.height = h;
      lp.leftMargin = x;
      lp.topMargin = y;
      lp.gravity = Gravity.TOP | Gravity.LEFT;
      scroll.setLayoutParams(lp);
    }
  }

  private void ensure() {
    if (scroll != null) return;
    scroll = new ScrollView(act);
    scroll.setVisibility(View.GONE);
    scroll.setVerticalScrollBarEnabled(false);
    col = new LinearLayout(act);
    col.setOrientation(LinearLayout.VERTICAL);
    scroll.addView(col, new ScrollView.LayoutParams(-1, -2));
    // tepat di atas WebView, di bawah lapisan native lain (dialog, toast, piringan musik)
    ViewGroup root = (ViewGroup) act.findViewById(android.R.id.content);
    root.addView(scroll, Math.min(1, root.getChildCount()), new FrameLayout.LayoutParams(0, 0));
  }

  // ---------- pembangun tampilan ----------
  private GradientDrawable shape(int fill, int stroke, double r) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(fill);
    g.setCornerRadius(px(r));
    if (stroke != 0) g.setStroke(Math.max(1, px(1)), stroke);
    return g;
  }

  private Drawable press(GradientDrawable g) {
    return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), g, null);
  }

  private static int alpha(int c, int a) { return Color.argb(a, Color.red(c), Color.green(c), Color.blue(c)); }

  private TextView text(String s, double size, int color, boolean bold) {
    TextView t = new TextView(act);
    t.setText(s);
    t.setTextColor(color);
    t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size));
    if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
    return t;
  }

  private LinearLayout box(boolean vertical) {
    LinearLayout l = new LinearLayout(act);
    l.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
    if (!vertical) l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  private LinearLayout cardBox() {
    LinearLayout l = box(true);
    l.setBackground(shape(card, line, 16));
    l.setPadding(px(16), px(16), px(16), px(16));
    add(col, l, -1, -2, 14);
    return l;
  }

  private void add(LinearLayout parent, View v, int w, int h, double top) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
    p.topMargin = px(top);
    if (parent.getOrientation() == LinearLayout.VERTICAL) p.gravity = Gravity.CENTER_HORIZONTAL;
    parent.addView(v, p);
  }

  private void weighted(LinearLayout row, View v, double left) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
    p.leftMargin = px(left);
    row.addView(v, p);
  }

  private TextView button(String label, int fill, int stroke, int color, boolean enabled, final Runnable run) {
    TextView t = text(label, 14, color, true);
    t.setGravity(Gravity.CENTER);
    t.setPadding(px(14), px(12), px(14), px(12));
    t.setBackground(press(shape(fill, stroke, 12)));
    t.setEnabled(enabled);
    t.setAlpha(enabled ? 1f : 0.4f);
    t.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) { run.run(); }
    });
    return t;
  }

  private Runnable act_(final String name, final String arg) {
    return new Runnable() {
      @Override public void run() { action(name, arg); }
    };
  }

  private void build(JSONObject o) throws Exception {
    JSONObject th = o.getJSONObject("th");
    card = NativePanel.color(th.optString("card"), 0xFF1A2238);
    tx = NativePanel.color(th.optString("tx"), 0xFFEEF3FF);
    mut = NativePanel.color(th.optString("mut"), 0xFF93A4C6);
    ac = NativePanel.color(th.optString("ac"), 0xFF5AA2FF);
    ac2 = NativePanel.color(th.optString("ac2"), 0xFF2F6FD6);
    line = NativePanel.color(th.optString("line"), 0xFF2B3A5E);
    bad = NativePanel.color(th.optString("bad"), 0xFFE5606B);
    inp = NativePanel.color(th.optString("inp"), 0xFF121A2E);

    col.removeAllViews();
    mpNow = mpCur = mpDur = null;
    mpSeek = null;
    dragging = false;
    col.setPadding(px(14), 0, px(14), px(24));

    buildDrop(o.getJSONObject("drop"));
    if (o.has("files")) buildFiles(o.getJSONObject("files"));
    buildTiles(o.getJSONArray("tiles"));
    if (o.has("guide")) buildGuide(o.getJSONObject("guide"));
    if (o.has("mp")) buildMp(o.getJSONObject("mp"));
    if (o.has("dir")) buildDir(o.getJSONObject("dir"));

    TextView cr = text(o.optString("credit"), 12, mut, false);
    cr.setGravity(Gravity.CENTER);
    add(col, cr, -1, -2, 18);
  }

  private void buildDrop(JSONObject d) {
    LinearLayout c = cardBox();
    android.graphics.Bitmap crest = null; // logo klub terakhir (dikirim sebagai data URL)
    String lg = d.optString("logo");
    if (lg.startsWith("data:image")) {
      try {
        byte[] raw = android.util.Base64.decode(lg.substring(lg.indexOf(',') + 1), android.util.Base64.DEFAULT);
        crest = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.length);
      } catch (Throwable t) {}
    }
    if (crest != null) {
      android.widget.ImageView img = new android.widget.ImageView(act);
      img.setImageBitmap(crest);
      add(c, img, px(84), px(84), 4);
    } else {
      TextView ico = text(d.optString("ico"), 30, tx, false);
      ico.setGravity(Gravity.CENTER);
      ico.setBackground(shape(inp, alpha(ac, 110), 18));
      add(c, ico, px(64), px(64), 4);
    }
    TextView h = text(d.optString("title"), 20, tx, true);
    h.setGravity(Gravity.CENTER);
    add(c, h, -1, -2, 10);
    TextView hint = text(d.optString("hint"), 13, mut, false);
    hint.setGravity(Gravity.CENTER);
    add(c, hint, -1, -2, 6);
    TextView b = button(d.optString("btn"), ac2, 0, Color.WHITE, true, new Runnable() {
      @Override public void run() { openPicker(); }
    });
    add(c, b, -1, -2, 16);
    TextView priv = text("\uD83D\uDD12 " + d.optString("priv"), 11.5, mut, false);
    priv.setGravity(Gravity.CENTER);
    add(c, priv, -1, -2, 12);
  }

  private void buildFiles(JSONObject f) throws Exception {
    LinearLayout c = cardBox();
    final boolean mode = f.optInt("mode") == 1;
    JSONArray rows = f.getJSONArray("rows");
    // judul di kiri, jumlah file sebagai lencana kecil di kanan
    LinearLayout head = box(false);
    weighted(head, text(f.optString("title"), 17, tx, true), 0);
    TextView cnt = text(String.valueOf(rows.length()), 12, mut, true);
    cnt.setGravity(Gravity.CENTER);
    cnt.setPadding(px(10), px(3), px(10), px(3));
    cnt.setBackground(shape(inp, line, 99));
    head.addView(cnt);
    add(c, head, -1, -2, 0);
    for (int i = 0; i < rows.length(); i++) {
      JSONObject r = rows.getJSONObject(i);
      final String id = r.optString("id");
      boolean on = r.optInt("on") == 1;
      LinearLayout row = box(false);
      LinearLayout file = box(true);
      file.setGravity(Gravity.CENTER_VERTICAL);
      file.setPadding(px(14), px(10), px(14), px(10));
      file.setBackground(press(shape(inp, on ? ac : line, 12)));
      // ekstensi .imlsave sama di semua baris, jadi dibuang dari judul supaya nama lebih terbaca
      String nm = r.optString("name");
      if (nm.toLowerCase().endsWith(".imlsave") && nm.length() > 8) nm = nm.substring(0, nm.length() - 8);
      TextView name = text(nm, 14, tx, true);
      name.setSingleLine(true);
      name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
      file.addView(name);
      TextView meta = text(r.optString("meta"), 12, mut, false);
      meta.setPadding(0, px(2), 0, 0);
      file.addView(meta);
      file.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View v) { action(mode ? "sel" : "file", id); }
      });
      file.setOnLongClickListener(new View.OnLongClickListener() {
        @Override public boolean onLongClick(View v) {
          action("hold", id);
          return true;
        }
      });
      weighted(row, file, 0);
      TextView side = mode
          ? button(on ? "\u2713" : " ", on ? ac2 : 0, line, Color.WHITE, true, act_("sel", id))
          : button("\uD83D\uDDD1", 0, alpha(bad, 140), bad, true, act_("del", id));
      side.setContentDescription(mode ? "Pilih" : "Hapus");
      side.setPadding(0, 0, 0, 0);
      // tombol samping setinggi baris file supaya sejajar
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(px(46), -1);
      p.leftMargin = px(8);
      row.addView(side, p);
      add(c, row, -1, -2, 10);
    }
    JSONArray bar = f.getJSONArray("bar");
    if (bar.length() > 0) {
      LinearLayout row = box(false);
      for (int i = 0; i < bar.length(); i++) {
        JSONObject b = bar.getJSONObject(i);
        boolean del = "del".equals(b.optString("a"));
        weighted(row, button(b.optString("t"), del ? alpha(bad, 45) : inp, del ? alpha(bad, 140) : line, del ? bad : tx,
            b.optInt("dis") == 0, act_("bar", b.optString("a"))), i == 0 ? 0 : 8);
      }
      add(c, row, -1, -2, 10);
    }
    JSONObject all = f.optJSONObject("delall");
    if (all != null) {
      TextView da = button(all.optString("t"), 0, alpha(bad, 140), bad, true, act_("bar", "delall"));
      da.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(13));
      da.setPadding(px(14), px(10), px(14), px(10));
      add(c, da, -1, -2, 14);
    }
    JSONObject tr = f.optJSONObject("trash");
    if (tr != null) add(c, button(tr.optString("t"), inp, line, tx, true, act_("trash", "")), -1, -2, 10);
    if (f.optString("note").length() > 0) add(c, text(f.optString("note"), 12, mut, false), -1, -2, 8);
  }

  private void buildTiles(JSONArray tiles) throws Exception {
    LinearLayout row = null;
    for (int i = 0; i < tiles.length(); i++) {
      JSONObject t = tiles.getJSONObject(i);
      if (i % 2 == 0) {
        row = box(false);
        row.setBaselineAligned(false);
        add(col, row, -1, -2, i == 0 ? 14 : 10);
      }
      LinearLayout tile = box(false);
      tile.setPadding(px(10), px(10), px(10), px(10));
      tile.setMinimumHeight(px(76));
      tile.setBackground(press(shape(card, line, 14)));
      TextView ico = text(t.optString("ico"), 18, ac, false);
      ico.setGravity(Gravity.CENTER);
      ico.setBackground(shape(inp, line, 10));
      add(tile, ico, px(36), px(36), 0);
      LinearLayout words = box(true);
      words.addView(text(t.optString("t"), 14, tx, true));
      words.addView(text(t.optString("s"), 11.5, mut, false));
      weighted(tile, words, 9);
      final String key = t.optString("k");
      tile.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View v) { action("tile", key); }
      });
      weighted(row, tile, i % 2 == 0 ? 0 : 10);
    }
  }

  private void buildGuide(JSONObject g) throws Exception {
    LinearLayout c = cardBox();
    add(c, text(g.optString("title"), 17, tx, true), -1, -2, 0);
    JSONArray s = g.getJSONArray("steps");
    for (int i = 0; i < s.length(); i++) {
      LinearLayout row = box(false);
      row.setGravity(Gravity.TOP);
      add(row, text((i + 1) + ".", 13, mut, false), px(22), -2, 0);
      weighted(row, text(s.getString(i), 13, mut, false), 0);
      add(c, row, -1, -2, 8);
    }
  }

  private void buildMp(JSONObject m) throws Exception {
    LinearLayout c = cardBox();
    add(c, text("\u266A " + m.optString("title"), 12, mut, false), -1, -2, 0);
    mpNow = text("", 14, tx, true);
    mpNow.setSingleLine(true);
    mpNow.setEllipsize(TextUtils.TruncateAt.END);
    add(c, mpNow, -1, -2, 2);

    LinearLayout time = box(false);
    mpCur = text("", 11.5, mut, false);
    time.addView(mpCur);
    mpSeek = new SeekBar(act);
    mpSeek.setProgressTintList(ColorStateList.valueOf(ac));
    mpSeek.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
    mpSeek.setEnabled(m.optInt("seek") == 1);
    mpSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      @Override public void onProgressChanged(SeekBar s, int p, boolean user) {}
      @Override public void onStartTrackingTouch(SeekBar s) { dragging = true; }
      @Override public void onStopTrackingTouch(SeekBar s) {
        dragging = false;
        action("seek", String.valueOf(s.getProgress() / 1000.0));
      }
    });
    weighted(time, mpSeek, 4);
    mpDur = text("", 11.5, mut, false);
    time.addView(mpDur);
    add(c, time, -1, -2, 8);

    String[] ic = { "\u23EE\uFE0E", m.optInt("playing") == 1 ? "\u23F8\uFE0E" : "\u25B6\uFE0E", "\u23ED\uFE0E", "\u23F9\uFE0E" };
    String[] label = { "Sebelumnya", "Putar/Jeda", "Berikutnya", "Stop" };
    JSONArray dis = m.getJSONArray("dis");
    LinearLayout row = box(false);
    for (int i = 0; i < 4; i++) {
      TextView b = button(ic[i], i == 1 ? ac2 : inp, line, i == 1 ? Color.WHITE : tx, dis.optInt(i) == 0, act_("mp", String.valueOf(i)));
      b.setContentDescription(label[i]);
      weighted(row, b, i == 0 ? 0 : 8);
    }
    add(c, row, -1, -2, 8);
    add(c, button(m.optString("list"), 0, line, ac, true, act_("mp", "4")), -1, -2, 10);
  }

  private void updateMp(JSONObject m) {
    if (mpNow == null) return;
    mpNow.setText(m.optString("now"));
    mpCur.setText(m.optString("cur"));
    mpDur.setText(m.optString("dur"));
    if (!dragging) {
      mpSeek.setMax((int) Math.round(m.optDouble("max", 1) * 1000));
      mpSeek.setProgress((int) Math.round(m.optDouble("val", 0) * 1000));
    }
  }

  private void buildDir(JSONObject d) {
    LinearLayout c = cardBox();
    LinearLayout top = box(false);
    add(top, text("\uD83D\uDCC1", 20, tx, false), -2, -2, 0);
    LinearLayout words = box(true);
    words.addView(text(d.optString("label"), 11.5, mut, false));
    words.addView(text(d.optString("name"), 14, tx, true));
    weighted(top, words, 10);
    add(top, button(d.optString("pick"), inp, line, tx, true, act_("dir", "")), -2, -2, 0);
    add(c, top, -1, -2, 0);
    String game = d.optString("game");
    if (game.length() > 0) add(c, button("\u25B6\uFE0E  " + game.trim(), inp, line, ac, true, act_("game", "")), -1, -2, 10);
  }

  /** Pemilih file hanya terbuka dari sentuhan asli, jadi sentuhan diteruskan ke tombol Buka di header web. */
  private void openPicker() {
    if (openX < 0) return;
    final long t0 = SystemClock.uptimeMillis();
    final MotionEvent down = MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, openX, openY, 0);
    final MotionEvent up = MotionEvent.obtain(t0, t0 + 60, MotionEvent.ACTION_UP, openX, openY, 0);
    web.dispatchTouchEvent(down);
    main.postDelayed(new Runnable() {
      @Override public void run() {
        try { web.dispatchTouchEvent(up); } catch (Throwable t) {}
        down.recycle();
        up.recycle();
      }
    }, 60);
  }

  private void fail() {
    dead = true;
    try { if (scroll != null) scroll.setVisibility(View.GONE); } catch (Throwable t) {}
    js("window.__nwOff&&window.__nwOff()");
  }
}
