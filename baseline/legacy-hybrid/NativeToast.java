package com.x.keeyx;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.json.JSONObject;

/**
 * Toast 100% native (tahap A menuju toolbar native). Fungsi toast() di halaman tetap dipakai sebagai
 * sumber pesan; native-toast.js mengirim teks + warna ke sini lewat AndroidToast.show(), lalu elemen
 * #toast di halaman disembunyikan. Bila ada yang gagal, halaman memanggil window.__ntOff() dan
 * toast web tampil seperti semula. View tidak menangkap sentuhan.
 */
public final class NativeToast {

  private static final PathInterpolator IN = new PathInterpolator(0.34f, 1.35f, 0.64f, 1f);
  private static final PathInterpolator OUT = new PathInterpolator(0.4f, 0f, 1f, 1f);

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final float dp;
  private TextView tv;
  private GradientDrawable bgd;
  private boolean dead = false;
  private final Runnable hideRun = new Runnable() {
    @Override public void run() { hideNow(); }
  };

  NativeToast(Activity a, WebView w) {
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

  /** json: {m:pesan, err:0/1, ms:lama, bot:jarak bawah (px CSS), iw:lebar halaman (px CSS), bg, ac, bad, tx} */
  @JavascriptInterface
  public void show(final String json) {
    main.post(new Runnable() {
      @Override public void run() { apply(json); }
    });
  }

  @JavascriptInterface
  public void hide() {
    main.post(new Runnable() {
      @Override public void run() { main.removeCallbacks(hideRun); hideNow(); }
    });
  }

  private void apply(String json) {
    if (dead) return;
    try {
      JSONObject o = new JSONObject(json);
      String m = o.optString("m", "");
      if (m.length() == 0) { hideNow(); return; }
      boolean err = o.optInt("err", 0) == 1;
      int bg = NativePanel.color(o.optString("bg"), 0xFF18233B) | 0xFF000000;
      int ac = NativePanel.color(o.optString("ac"), 0xFF5AA2FF) | 0xFF000000;
      int bad = NativePanel.color(o.optString("bad"), 0xFFE5484D) | 0xFF000000;
      int tx = NativePanel.color(o.optString("tx"), 0xFFFFFFFF) | 0xFF000000;
      double iw = o.optDouble("iw", 0), bot = o.optDouble("bot", 86);
      long dur = Math.max(1200, Math.min(8000, o.optLong("ms", 2600)));
      float scale = (iw > 0 && web.getWidth() > 0) ? (float) (web.getWidth() / iw) : dp;

      ensure();
      int line = err ? bad : ac;
      bgd.setColor(bg);
      bgd.setStroke(Math.max(1, d(1)), (line & 0x00FFFFFF) | 0xB0000000);
      bgd.setCornerRadius(d(16));
      tv.setTextColor(tx);
      tv.setText(m);
      FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) tv.getLayoutParams();
      lp.bottomMargin = Math.round((float) bot * scale);
      lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
      tv.setMaxWidth((int) (act.getResources().getDisplayMetrics().widthPixels * 0.9f));
      tv.setLayoutParams(lp);

      main.removeCallbacks(hideRun);
      tv.animate().cancel();
      boolean wasOn = tv.getVisibility() == android.view.View.VISIBLE && tv.getAlpha() > 0.5f;
      tv.setVisibility(android.view.View.VISIBLE);
      if (!wasOn) {
        tv.setAlpha(0f);
        tv.setScaleX(.92f);
        tv.setScaleY(.92f);
        tv.setTranslationY(d(14));
      }
      tv.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
          .setDuration(ms(wasOn ? 120 : 380)).setInterpolator(IN).start();
      if (err) { // getar kiri-kanan singkat
        tv.animate().cancel();
        tv.setTranslationX(0f);
        tv.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(ms(120)).withEndAction(new Runnable() {
          @Override public void run() { shake(0); }
        }).start();
      }
      main.postDelayed(hideRun, dur);
    } catch (Throwable t) {
      fail();
    }
  }

  private void shake(final int i) {
    if (tv == null || ms(1) == 0) return;
    final float[] x = { -d(6), d(6), -d(4), d(4), 0 };
    if (i >= x.length) return;
    tv.animate().translationX(x[i]).setDuration(ms(60)).withEndAction(new Runnable() {
      @Override public void run() { shake(i + 1); }
    }).start();
  }

  private void ensure() {
    if (tv != null) return;
    tv = new TextView(act);
    tv.setTextSize(14f);
    tv.setTypeface(Typeface.DEFAULT_BOLD);
    tv.setGravity(Gravity.CENTER);
    tv.setPadding(d(16), d(10), d(16), d(10));
    tv.setClickable(false);
    tv.setFocusable(false);
    tv.setElevation(d(8));
    bgd = new GradientDrawable();
    tv.setBackground(bgd);
    tv.setVisibility(android.view.View.GONE);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
    ((ViewGroup) act.findViewById(android.R.id.content)).addView(tv, lp);
  }

  private void hideNow() {
    if (tv == null || tv.getVisibility() != android.view.View.VISIBLE) return;
    tv.animate().cancel();
    tv.animate().alpha(0f).scaleX(.92f).scaleY(.92f).translationY(d(14))
        .setDuration(ms(220)).setInterpolator(OUT).withEndAction(new Runnable() {
          @Override public void run() { if (tv != null) tv.setVisibility(android.view.View.GONE); }
        }).start();
  }

  /** Gagal: kembalikan toast web seperti semula. */
  private void fail() {
    dead = true;
    try { if (tv != null) tv.setVisibility(android.view.View.GONE); } catch (Throwable t) {}
    try {
      web.evaluateJavascript("window.__ntOff&&window.__ntOff()", null);
    } catch (Throwable t) {}
  }
}
