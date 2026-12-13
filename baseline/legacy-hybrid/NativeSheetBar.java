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
import android.widget.TextView;

import org.json.JSONObject;

/**
 * Bar atas lembar (#sheet > .bar) native, tahap C: editor pemain & Tambah pemain.
 * Isi form lembar tetap web. Bar di halaman tetap hidup sebagai sumber logika (tombol asli ditekan lewat
 * window.__nsbAct); native-sheetbar.js mengirim posisi + gaya + teks lewat AndroidSheetBar.sync().
 * Gagal -> window.__nsbOff() mengembalikan bar web. View ditaruh tepat di atas WebView.
 */
public final class NativeSheetBar {

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final float dp;

  private FrameLayout box;
  private TextView back, title, save;
  private GradientDrawable bgBox, bgBack, bgSave;
  private boolean dead = false;
  private String actBack = "closeP", actSave = "saveP";
  private boolean saveOff = false;

  NativeSheetBar(Activity a, WebView w) {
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

      FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) box.getLayoutParams();
      int w = Math.round((float) o.optDouble("w") * sc), h = Math.round((float) o.optDouble("h") * sc);
      int x = ox + Math.round((float) o.optDouble("x") * sc), y = oy + Math.round((float) o.optDouble("y") * sc);
      if (lp.width != w || lp.height != h || lp.leftMargin != x || lp.topMargin != y) {
        lp.width = w;
        lp.height = h;
        lp.leftMargin = x;
        lp.topMargin = y;
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        box.setLayoutParams(lp);
      }

      JSONObject bar = o.getJSONObject("bar"), bk = o.getJSONObject("back"), ti = o.getJSONObject("title"), sv = o.getJSONObject("save");
      paint(bgBox, bar, sc, true, true);
      paint(bgBack, bk, sc, false, false);
      paint(bgSave, sv, sc, false, false);
      place(back, bk, sc, Gravity.CENTER, true);
      place(title, ti, sc, Gravity.CENTER, true);
      place(save, sv, sc, Gravity.CENTER, true);
      title.setTextColor(NativePanel.color(ti.optString("c"), 0xFFFFFFFF));
      title.setTypeface(Typeface.DEFAULT_BOLD);
      back.setText(bk.optString("t", ""));
      title.setText(ti.optString("t", ""));
      save.setText(sv.optString("t", ""));
      back.setTypeface(Typeface.DEFAULT_BOLD);
      save.setTypeface(Typeface.DEFAULT_BOLD);
      actBack = bk.optString("a", actBack);
      actSave = sv.optString("a", actSave);
      saveOff = sv.optInt("dis", 0) == 1;
      save.setAlpha(saveOff ? .5f : 1f);
      box.setElevation(d(8));

      if (box.getVisibility() != View.VISIBLE) {
        box.animate().cancel();
        box.setAlpha(0f);
        box.setVisibility(View.VISIBLE);
        box.animate().alpha(1f).setDuration(ms(120)).start();
      }
    } catch (Throwable t) {
      fail();
    }
  }

  /** Latar: warna dasar + gradasi vertikal (bar) atau diagonal (tombol), sudut, garis tepi. */
  private void paint(GradientDrawable g, JSONObject s, float sc, boolean vertical, boolean bottomRound) {
    String f2 = s.optString("f2"), gg = s.optString("g");
    if (f2.length() > 0 && gg.length() > 0) {
      g.setOrientation(vertical ? GradientDrawable.Orientation.TOP_BOTTOM : GradientDrawable.Orientation.TL_BR);
      g.setColors(new int[] { NativePanel.color(f2, 0xFF193465), NativePanel.color(gg, 0xFF121A2E) });
    } else {
      g.setColor(NativePanel.color(s.optString("f"), 0x00000000));
    }
    float r = Math.max(0f, (float) s.optDouble("r", 0) * sc);
    if (bottomRound) g.setCornerRadii(new float[] { 0, 0, 0, 0, r, r, r, r });
    else g.setCornerRadius(r);
    float bw = (float) s.optDouble("bw", 0) * sc;
    String bc = s.optString("bc");
    if (bw > 0 && bc.length() > 0) g.setStroke(Math.max(1, Math.round(bw)), NativePanel.color(bc, 0x24FFFFFF));
    else g.setStroke(0, 0);
  }

  private void place(TextView v, JSONObject s, float sc, int gravity, boolean text) {
    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
    int w = Math.round((float) s.optDouble("w") * sc), h = Math.round((float) s.optDouble("h") * sc);
    int x = Math.round((float) s.optDouble("x") * sc), y = Math.round((float) s.optDouble("y") * sc);
    if (lp.width != w || lp.height != h || lp.leftMargin != x || lp.topMargin != y) {
      lp.width = w;
      lp.height = h;
      lp.leftMargin = x;
      lp.topMargin = y;
      lp.gravity = Gravity.TOP | Gravity.LEFT;
      v.setLayoutParams(lp);
    }
    if (text) {
      if (v != title) v.setTextColor(NativePanel.color(s.optString("c"), 0xFFFFFFFF));
      v.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(8f, (float) s.optDouble("fs", 14) * sc));
      int pl = Math.round((float) s.optDouble("pl", 0) * sc);
      v.setPadding(pl, 0, pl, 0);
      v.setGravity(gravity);
    }
  }

  private TextView tv(GradientDrawable g, boolean clickable) {
    TextView t = new TextView(act);
    if (g != null) t.setBackground(g);
    t.setSingleLine(true);
    t.setIncludeFontPadding(false);
    t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    t.setClickable(clickable);
    return t;
  }

  private void ensure() {
    if (box != null) return;
    bgBox = new GradientDrawable();
    bgBack = new GradientDrawable();
    bgSave = new GradientDrawable();
    box = new FrameLayout(act);
    box.setBackground(bgBox);
    box.setClickable(true); // ketukan di latar bar tidak tembus ke isi lembar di bawahnya
    box.setVisibility(View.GONE);
    back = tv(bgBack, true);
    title = tv(null, false);
    save = tv(bgSave, true);
    back.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) {
        js("window.__nsbAct&&window.__nsbAct(" + JSONObject.quote(actBack) + ")");
      }
    });
    save.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) {
        if (saveOff) return;
        js("window.__nsbAct&&window.__nsbAct(" + JSONObject.quote(actSave) + ")");
      }
    });
    box.addView(back, new FrameLayout.LayoutParams(10, 10));
    box.addView(title, new FrameLayout.LayoutParams(10, 10));
    box.addView(save, new FrameLayout.LayoutParams(10, 10));
    ViewGroup root = (ViewGroup) act.findViewById(android.R.id.content);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(10, 10, Gravity.TOP | Gravity.LEFT);
    if (root.getChildCount() >= 1) root.addView(box, 1, lp);
    else root.addView(box, lp);
  }

  private void hide() {
    if (box == null || box.getVisibility() != View.VISIBLE) return;
    box.animate().cancel();
    box.setVisibility(View.GONE);
  }

  /** Gagal: kembalikan bar web seperti semula. */
  private void fail() {
    dead = true;
    try { if (box != null) box.setVisibility(View.GONE); } catch (Throwable t) {}
    try { web.evaluateJavascript("window.__nsbOff&&window.__nsbOff()", null); } catch (Throwable t) {}
  }
}
