package com.x.keeyx;

import android.app.Activity;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * Footer kredit native (tahap 13): pil versi + tagline di #keeyx-credit digambar View Android.
 * Footer web tetap jadi pengambil ruang (anak-anaknya disembunyikan). Lapisan native hanya seluas area terlihat
 * (di bawah header, di atas menu bawah) supaya ikut terpotong saat digulir. Tidak menangkap sentuhan.
 */
public final class NativeFooter {

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final ArrayList<TextView> views = new ArrayList<TextView>();

  private FrameLayout box;
  private boolean dead = false;
  private float sc = 1f;

  NativeFooter(Activity a, WebView w) {
    act = a;
    web = w;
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

  private int px(double css) { return Math.max(0, Math.round((float) (css * sc))); }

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
      sc = (float) (web.getWidth() / iw);
      int[] a = new int[2], b = new int[2];
      web.getLocationOnScreen(a);
      ((ViewGroup) act.findViewById(android.R.id.content)).getLocationOnScreen(b);
      int ox = a[0] - b[0], oy = a[1] - b[1];

      double cx = o.optDouble("cx", 0), cy = o.optDouble("cy", 0);
      int bx = ox + Math.round((float) cx * sc), by = oy + Math.round((float) cy * sc);
      int bw = Math.round((float) o.optDouble("cw", iw) * sc), bh = Math.round((float) o.optDouble("ch", 0) * sc);
      FrameLayout.LayoutParams blp = (FrameLayout.LayoutParams) box.getLayoutParams();
      if (blp.width != bw || blp.height != bh || blp.leftMargin != bx || blp.topMargin != by) {
        blp.width = bw;
        blp.height = bh;
        blp.leftMargin = bx;
        blp.topMargin = by;
        blp.gravity = Gravity.TOP | Gravity.LEFT;
        box.setLayoutParams(blp);
      }

      JSONArray items = o.optJSONArray("items");
      int n = items == null ? 0 : items.length();
      while (views.size() < n) {
        TextView tv = new TextView(act);
        tv.setIncludeFontPadding(false);
        tv.setGravity(Gravity.CENTER);
        tv.setClickable(false);
        views.add(tv);
        box.addView(tv, new FrameLayout.LayoutParams(0, 0));
      }
      for (int i = 0; i < views.size(); i++) {
        TextView tv = views.get(i);
        if (i >= n) {
          tv.setVisibility(View.GONE);
          continue;
        }
        tv.setVisibility(View.VISIBLE);
        paint(tv, items.getJSONObject(i), cx, cy);
      }
      box.setVisibility(View.VISIBLE);
    } catch (Throwable t) {
      fail();
    }
  }

  private void paint(TextView tv, JSONObject it, double cx, double cy) {
    int w = Math.round((float) it.optDouble("w") * sc), h = Math.round((float) it.optDouble("h") * sc);
    int x = Math.round((float) (it.optDouble("x") - cx) * sc), y = Math.round((float) (it.optDouble("y") - cy) * sc);
    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) tv.getLayoutParams();
    if (lp.width != w || lp.height != h || lp.leftMargin != x || lp.topMargin != y) {
      lp.width = w;
      lp.height = h;
      lp.leftMargin = x;
      lp.topMargin = y;
      lp.gravity = Gravity.TOP | Gravity.LEFT;
      tv.setLayoutParams(lp);
    }
    tv.setAlpha((float) it.optDouble("op", 1));

    String t = it.optString("t", "");
    JSONArray g = it.optJSONArray("g");
    String g0 = g != null && g.length() >= 2 ? g.optString(0) : "";
    String g1 = g != null && g.length() >= 2 ? g.optString(g.length() - 1) : "";
    String sig = t + "|" + it.optDouble("fs") + "|" + it.optInt("fw") + "|" + it.optDouble("ls") + "|" + it.optString("c") + "|"
        + g0 + "|" + g1 + "|" + it.optString("bg") + "|" + it.optString("bc") + "|" + it.optDouble("bw") + "|" + it.optDouble("r") + "|" + sc;
    if (sig.equals(tv.getTag())) return;
    tv.setTag(sig);

    tv.setText(t);
    tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(8f, (float) it.optDouble("fs", 12) * sc));
    tv.setTypeface(it.optInt("fw", 400) >= 600 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    tv.setLetterSpacing((float) it.optDouble("ls", 0));
    tv.setTextColor(NativePanel.color(it.optString("c"), 0xFF93A4C6));
    tv.getPaint().setShader(null);
    if (g0.length() > 0 && g1.length() > 0) {
      float tw = tv.getPaint().measureText(t);
      if (tw > 0) {
        tv.getPaint().setShader(new LinearGradient(0f, 0f, tw, 0f,
            NativePanel.color(g0, 0xFF5AA2FF), NativePanel.color(g1, 0xFF3ECF8E), Shader.TileMode.CLAMP));
      }
    }

    float bw = (float) it.optDouble("bw", 0) * sc;
    String bg = it.optString("bg");
    if (bg.length() > 0 || bw > 0) {
      GradientDrawable d = new GradientDrawable();
      d.setColor(NativePanel.color(bg, 0x00000000));
      d.setCornerRadius(Math.max(0f, (float) it.optDouble("r", 0) * sc));
      if (bw > 0) d.setStroke(Math.max(1, Math.round(bw)), NativePanel.color(it.optString("bc"), 0x24FFFFFF));
      tv.setBackground(d);
    } else {
      tv.setBackground(null);
    }
  }

  private void ensure() {
    if (box != null) return;
    box = new FrameLayout(act);
    box.setVisibility(View.GONE);
    box.setClickable(false);
    // tidak clickable: seluruh sentuhan diteruskan ke WebView
    ((ViewGroup) act.findViewById(android.R.id.content)).addView(box, new FrameLayout.LayoutParams(0, 0));
  }

  private void hide() {
    if (box != null) box.setVisibility(View.GONE);
  }

  private void fail() {
    dead = true;
    try { hide(); } catch (Throwable t) {}
    js("window.__nfOff&&window.__nfOff()");
  }
}
