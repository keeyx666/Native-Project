package com.x.keeyx;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * Bar tab bawah (#tabs) native, tahap D: Ringkasan, Pemain, Keuangan, Pelatih, Sejarah digambar View Android.
 * Logika tab tetap di web: native-tabs.js mengirim posisi, gaya, dan isi tiap tombol lewat AndroidTabs.sync(),
 * ketukan native memanggil tombol asli (window.__ntbTab). Gagal -> window.__ntbOff() mengembalikan bar web.
 */
public final class NativeTabBar {

  private static final class Cell {
    final LinearLayout root;
    final TextView ic, lb;
    final GradientDrawable bg = new GradientDrawable();
    String key = "";

    Cell(Activity a) {
      root = new LinearLayout(a);
      root.setOrientation(LinearLayout.VERTICAL);
      root.setGravity(Gravity.CENTER);
      root.setBackground(bg);
      root.setClickable(true);
      ic = label(a);
      lb = label(a);
      root.addView(ic, new LinearLayout.LayoutParams(
          LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
      root.addView(lb, new LinearLayout.LayoutParams(
          LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private static TextView label(Activity a) {
      TextView t = new TextView(a);
      t.setSingleLine(true);
      t.setIncludeFontPadding(false);
      t.setGravity(Gravity.CENTER);
      t.setClickable(false);
      return t;
    }
  }

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final float dp;
  private final ArrayList<Cell> cells = new ArrayList<>();

  private FrameLayout box;
  private GradientDrawable bgBox;
  private boolean dead = false;
  private boolean wantShow = false;

  NativeTabBar(Activity a, WebView w) {
    act = a;
    web = w;
    dp = a.getResources().getDisplayMetrics().density;
  }

  private int d(float v) { return (int) (v * dp + .5f); }

  private long ms(long v) {
    try {
      float k = Settings.Global.getFloat(act.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
      return (long) (v * k);
    } catch (Throwable t) {
      return v;
    }
  }

  private void js(String code) {
    try { web.evaluateJavascript("(function(){try{" + code + "}catch(e){}})()", null); } catch (Throwable t) {}
  }

  @JavascriptInterface
  public void sync(final String json) {
    main.post(new Runnable() {
      @Override public void run() { apply(json); }
    });
  }

  private void apply(String json) {
    if (dead) return;
    try {
      JSONObject o = new JSONObject(json);
      if (o.optInt("v", 0) == 0) {
        hide();
        return;
      }
      double iw = o.optDouble("iw", 0);
      if (iw <= 0 || web.getWidth() <= 0) return;
      ensure();
      float sc = (float) (web.getWidth() / iw);
      int[] a = new int[2], b = new int[2];
      web.getLocationOnScreen(a);
      ((ViewGroup) act.findViewById(android.R.id.content)).getLocationOnScreen(b);
      int ox = a[0] - b[0], oy = a[1] - b[1];

      int w = Math.round((float) o.optDouble("w") * sc), h = Math.round((float) o.optDouble("h") * sc);
      int x = ox + Math.round((float) o.optDouble("x") * sc), y = oy + Math.round((float) o.optDouble("y") * sc);
      FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) box.getLayoutParams();
      if (lp.width != w || lp.height != h || lp.leftMargin != x || lp.topMargin != y) {
        lp.width = w;
        lp.height = h;
        lp.leftMargin = x;
        lp.topMargin = y;
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        box.setLayoutParams(lp);
      }

      paintBar(o.getJSONObject("bar"), sc);
      JSONArray items = o.optJSONArray("items");
      int n = items == null ? 0 : items.length();
      for (int i = 0; i < n; i++) {
        Cell c = cell(i);
        c.root.setVisibility(View.VISIBLE);
        paintItem(c, items.getJSONObject(i), sc);
      }
      for (int i = n; i < cells.size(); i++) cells.get(i).root.setVisibility(View.GONE);

      wantShow = true;
      if (box.getVisibility() != View.VISIBLE || box.getAlpha() < 1f) {
        box.animate().cancel();
        box.setAlpha(0f);
        box.setVisibility(View.VISIBLE);
        box.animate().alpha(1f).setDuration(ms(120)).start();
      }
    } catch (Throwable t) {
      fail();
    }
  }

  /** Latar bar: gradasi vertikal (0deg dari web: warna bar di bawah, warna solid di atas) atau warna datar. */
  private void paintBar(JSONObject s, float sc) {
    String f2 = s.optString("f2"), g = s.optString("g");
    if (f2.length() > 0 && g.length() > 0) {
      bgBox.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
      bgBox.setColors(new int[] { NativePanel.color(g, 0xFF121A2E), NativePanel.color(f2, 0xFF193465) });
    } else {
      bgBox.setColors(null);
      bgBox.setColor(NativePanel.color(s.optString("f"), 0x00000000));
    }
    bgBox.setCornerRadius(Math.max(0f, (float) s.optDouble("r", 0) * sc));
  }

  private void paintItem(Cell c, JSONObject it, float sc) {
    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) c.root.getLayoutParams();
    int w = Math.round((float) it.optDouble("w") * sc), h = Math.round((float) it.optDouble("h") * sc);
    int x = Math.round((float) it.optDouble("x") * sc), y = Math.round((float) it.optDouble("y") * sc);
    if (lp.width != w || lp.height != h || lp.leftMargin != x || lp.topMargin != y) {
      lp.width = w;
      lp.height = h;
      lp.leftMargin = x;
      lp.topMargin = y;
      lp.gravity = Gravity.TOP | Gravity.LEFT;
      c.root.setLayoutParams(lp);
    }

    boolean on = it.optInt("on", 0) == 1;
    c.key = it.optString("k", "");
    c.bg.setColor(NativePanel.color(it.optString("f"), 0x00000000));
    c.bg.setCornerRadius(Math.max(0f, (float) it.optDouble("r", 0) * sc));

    String icon = it.optString("i", "");
    c.ic.setText(icon);
    c.ic.setVisibility(icon.length() == 0 ? View.GONE : View.VISIBLE);
    c.ic.setTextColor(NativePanel.color(it.optString("ic"), 0xFFFFFFFF));
    c.ic.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(8f, (float) it.optDouble("ifs", 14) * sc));
    c.ic.setPadding(0, 0, 0, d(2));

    c.lb.setText(it.optString("l", ""));
    c.lb.setTextColor(NativePanel.color(it.optString("c"), 0xFFFFFFFF));
    c.lb.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(8f, (float) it.optDouble("fs", 11) * sc));
    c.lb.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
  }

  private Cell cell(int i) {
    while (cells.size() <= i) {
      final Cell c = new Cell(act);
      c.root.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View v) {
          if (c.key.length() > 0) js("window.__ntbTab&&window.__ntbTab(" + JSONObject.quote(c.key) + ")");
        }
      });
      box.addView(c.root, new FrameLayout.LayoutParams(0, 0));
      cells.add(c);
    }
    return cells.get(i);
  }

  private void ensure() {
    if (box != null) return;
    bgBox = new GradientDrawable();
    box = new FrameLayout(act);
    box.setBackground(bgBox);
    box.setClickable(true); // ketukan di latar bar tidak tembus ke isi halaman
    box.setVisibility(View.GONE);
    ((ViewGroup) act.findViewById(android.R.id.content)).addView(box, new FrameLayout.LayoutParams(0, 0));
  }

  private void hide() {
    wantShow = false;
    if (box == null || box.getVisibility() != View.VISIBLE) return;
    box.animate().cancel();
    box.animate().alpha(0f).setDuration(ms(120)).withEndAction(new Runnable() {
      @Override public void run() {
        if (!wantShow) box.setVisibility(View.GONE);
      }
    }).start();
  }

  private void fail() {
    dead = true;
    try { hide(); } catch (Throwable t) {}
    js("window.__ntbOff&&window.__ntbOff()");
  }
}
