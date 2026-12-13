package com.x.keeyx;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.FrameLayout;

import org.json.JSONObject;

/**
 * Tombol kaset musik di dalam aplikasi, native (tahap 13): memakai ulang MusicService.CassetteView (yang sama dengan
 * piringan melayang). Tombol web #btnMusic tetap hidup untuk geser / ketuk (hanya dibuat tak terlihat), posisinya
 * dikirim tiap frame; lapisan native tidak menangkap sentuhan.
 */
public final class NativeCassette {

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());

  private MusicService.CassetteView cv;
  private boolean dead = false;

  NativeCassette(Activity a, WebView w) {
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

  private void apply(String json) {
    if (dead) return;
    try {
      JSONObject o = new JSONObject(json);
      if (o.optInt("v", 0) == 0) {
        if (cv != null) cv.setVisibility(View.GONE);
        return;
      }
      double iw = o.optDouble("iw", 0);
      if (iw <= 0 || web.getWidth() <= 0) return;
      boolean fresh = cv == null;
      ensure();
      float sc = (float) (web.getWidth() / iw);
      int[] a = new int[2], b = new int[2];
      web.getLocationOnScreen(a);
      ((ViewGroup) act.findViewById(android.R.id.content)).getLocationOnScreen(b);
      int x = a[0] - b[0] + Math.round((float) o.optDouble("x") * sc);
      int y = a[1] - b[1] + Math.round((float) o.optDouble("y") * sc);
      int w = Math.round((float) o.optDouble("w") * sc), h = Math.round((float) o.optDouble("h") * sc);
      FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) cv.getLayoutParams();
      if (lp.width != w || lp.height != h || lp.leftMargin != x || lp.topMargin != y) {
        lp.width = w;
        lp.height = h;
        lp.leftMargin = x;
        lp.topMargin = y;
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        cv.setLayoutParams(lp);
      }
      if (o.has("cj")) cv.update(o.optString("cj"));
      cv.setVisibility(View.VISIBLE);
    } catch (Throwable t) {
      fail();
    }
  }

  private void ensure() {
    if (cv != null) return;
    cv = new MusicService.CassetteView(act);
    cv.setClickable(false);
    cv.setFocusable(false);
    // tidak menangkap sentuhan: geser / ketuk ditangani tombol web di bawahnya
    ((ViewGroup) act.findViewById(android.R.id.content)).addView(cv, new FrameLayout.LayoutParams(0, 0));
  }

  private void fail() {
    dead = true;
    try { if (cv != null) cv.setVisibility(View.GONE); } catch (Throwable t) {}
    js("window.__ncOff&&window.__ncOff()");
  }
}
