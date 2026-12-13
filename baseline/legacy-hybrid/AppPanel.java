package com.x.keeyx;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import org.json.JSONArray;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebView;
import android.widget.FrameLayout;

import org.json.JSONObject;

/**
 * Panel musik DI DALAM aplikasi, 100% native: NativePanel (View Android) ditempel di atas WebView.
 * Panel DOM #muPanel di halaman tetap hidup sebagai sumber status & geometri (posisi, lebar, sisi piringan),
 * tetapi disembunyikan. Halaman mengirim JSON lewat AndroidMusic.appPanel(); perintah dikirim balik lewat
 * MainActivity.command() (antrean yang sama dengan popup melayang), jadi logikanya tidak ditulis ulang.
 */
final class AppPanel {

  private static final Interpolator IN = new PathInterpolator(0.2f, 0.8f, 0.2f, 1f);
  private static final Interpolator OUT = new PathInterpolator(0.4f, 0f, 1f, 1f);

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final float dp;

  private NativePanel panel;
  private boolean shown = false, typing = false;
  private int savedMode = -1;
  private int want = 0;             // tinggi isi yang diminta NativePanel (px)
  private int lastC = 0, lastD = 0; // posisi lagu terakhir

  // geometri panel DOM (px CSS) + sisi tempel
  private double gl, gt, gw, gh, gmh, giw, gst;
  private boolean gBottom = true, gRight = false;

  AppPanel(Activity a, WebView w) {
    act = a;
    web = w;
    dp = a.getResources().getDisplayMetrics().density;
  }

  private int d(int v) { return (int) (v * dp + .5f); }

  private long ms(long v) {
    try {
      float k = Settings.Global.getFloat(act.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
      return (long) (v * k); // ikut skala animasi HP (0 = mati)
    } catch (Throwable t) {
      return v;
    }
  }

  private ViewGroup root() { return (ViewGroup) act.findViewById(android.R.id.content); }

  private void js(String code) {
    try { web.evaluateJavascript("(function(){try{" + code + "}catch(e){}})()", null); } catch (Throwable t) {}
  }

  // ---------- dari halaman ----------

  /** json: {en, dlc, dlogo?, pm:{...}, ap:{v,l,t,w,h,b,r,mh,iw,st,c,d}} (dipanggil di main thread). */
  void sync(String json) {
    try {
      JSONObject o = new JSONObject(json);
      JSONObject tb = o.optJSONObject("tabs");
      if (tb != null) { tabs(tb); return; }
      JSONObject hd = o.optJSONObject("hdr");
      if (hd != null) { header(hd); return; }
      JSONObject a = o.optJSONObject("ap");
      if (a == null) return;
      if (a.optInt("v", a.optBoolean("v") ? 1 : 0) == 0) { // web mengirim angka 1/0; optBoolean pada angka selalu false
        hide();
        return;
      }
      gl = a.optDouble("l", 0);
      gt = a.optDouble("t", 0);
      gw = a.optDouble("w", 0);
      gh = a.optDouble("h", 0);
      gmh = a.optDouble("mh", 0);
      giw = a.optDouble("iw", 0);
      gst = a.optDouble("st", 0);
      gBottom = a.optInt("b", 1) != 0;
      gRight = a.optInt("r", 0) != 0;
      lastC = a.optInt("c", lastC);
      lastD = a.optInt("d", lastD);
      if (giw <= 0 || gw <= 0) return;
      ensure();
      panel.update(json);
      panel.setTime(lastC, lastD);
      boolean first = !shown;
      if (first) panel.setVisibility(View.INVISIBLE); // diukur dulu, baru dimunculkan
      place();
      if (first) showNow();
      panel.report();
    } catch (Throwable t) {}
  }

  // ---------- tab bawah native ----------
  private NativeTabs tabsView;

  private void tabs(JSONObject t) {
    if (t.optInt("v", 0) == 0) {
      if (tabsView != null) tabsView.setVisibility(View.GONE);
      return;
    }
    double iw = t.optDouble("iw", 0);
    if (iw <= 0 || web.getWidth() <= 0) return;
    if (tabsView == null) {
      tabsView = new NativeTabs(act);
      root().addView(tabsView, new FrameLayout.LayoutParams(1, 1, Gravity.TOP | Gravity.LEFT));
      if (panel != null) panel.bringToFront(); // panel musik tetap di atas tab
    }
    float sc = web.getWidth() / (float) iw;
    int[] a = new int[2], b = new int[2];
    web.getLocationOnScreen(a);
    root().getLocationOnScreen(b);
    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) tabsView.getLayoutParams();
    lp.leftMargin = a[0] - b[0] + Math.round((float) t.optDouble("x") * sc);
    lp.topMargin = a[1] - b[1] + Math.round((float) t.optDouble("y") * sc);
    lp.width = Math.round((float) t.optDouble("w") * sc);
    lp.height = Math.round((float) t.optDouble("h") * sc);
    tabsView.setLayoutParams(lp);
    tabsView.set(t, sc);
    tabsView.setVisibility(View.VISIBLE);
  }

  // ---------- header native ----------
  private NativeMirror hdrView;

  private void header(JSONObject t) {
    if (t.optInt("v", 0) == 0) {
      if (hdrView != null) hdrView.setVisibility(View.GONE);
      return;
    }
    double iw = t.optDouble("iw", 0);
    if (iw <= 0 || web.getWidth() <= 0) return;
    if (hdrView == null) {
      hdrView = new NativeMirror(act);
      root().addView(hdrView, new FrameLayout.LayoutParams(1, 1, Gravity.TOP | Gravity.LEFT));
      if (panel != null) panel.bringToFront();
    }
    float sc = web.getWidth() / (float) iw;
    int[] a = new int[2], b = new int[2];
    web.getLocationOnScreen(a);
    root().getLocationOnScreen(b);
    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) hdrView.getLayoutParams();
    lp.leftMargin = a[0] - b[0] + Math.round((float) t.optDouble("x") * sc);
    lp.topMargin = a[1] - b[1] + Math.round((float) t.optDouble("y") * sc);
    lp.width = Math.round((float) t.optDouble("w") * sc);
    lp.height = Math.round((float) t.optDouble("h") * sc);
    hdrView.setLayoutParams(lp);
    hdrView.set(t.optJSONArray("ops"), sc);
    hdrView.setVisibility(View.VISIBLE);
  }

  /** Detik lagu berjalan (AndroidMusic.time). */
  void time(int c, int dur) {
    lastC = c;
    lastD = dur;
    if (panel != null && shown) panel.setTime(c, dur);
  }

  void destroy() {
    try {
      if (tabsView != null) root().removeView(tabsView);
      tabsView = null;
      if (hdrView != null) root().removeView(hdrView);
      hdrView = null;
    } catch (Throwable t) {}
    try {
      if (panel != null) {
        panel.animate().cancel();
        hideIme();
        root().removeView(panel);
      }
    } catch (Throwable t) {}
    restoreMode();
    panel = null;
    shown = false;
  }

  // ---------- tampilan ----------

  private void ensure() {
    if (panel != null) return;
    panel = new NativePanel(act, host);
    panel.setInApp(true);
    panel.setClickable(true); // sentuhan di dalam panel tidak tembus ke halaman di bawahnya
    panel.setVisibility(View.GONE);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(d(320), d(300), Gravity.TOP | Gravity.LEFT);
    root().addView(panel, lp);
  }

  private void place() {
    if (panel == null || web.getWidth() <= 0 || giw <= 0) return;
    int[] a = new int[2], b = new int[2];
    web.getLocationOnScreen(a);
    root().getLocationOnScreen(b);
    float sc = web.getWidth() / (float) giw;
    int ox = a[0] - b[0], oy = a[1] - b[1];
    int wpx = Math.max(d(220), Math.round((float) gw * sc));
    int x = ox + Math.round((float) gl * sc);
    int maxH = Math.max(d(120), Math.min(gmh > 0 ? Math.round((float) gmh * sc) : web.getHeight(), web.getHeight() - d(16)));
    int desired = want > 0 ? want : panel.desiredHeight(wpx);
    int hpx = Math.min(desired, maxH);
    int y;
    if (typing) y = oy + Math.round((float) gst * sc) + d(8); // mode cari: menempel di atas, jauh dari keyboard
    else if (gBottom) y = oy + Math.round((float) (gt + gh) * sc) - hpx;
    else y = oy + Math.round((float) gt * sc);
    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) panel.getLayoutParams();
    if (lp.width != wpx || lp.height != hpx || lp.leftMargin != x || lp.topMargin != y) {
      lp.width = wpx;
      lp.height = hpx;
      lp.gravity = Gravity.TOP | Gravity.LEFT;
      lp.leftMargin = x;
      lp.topMargin = y;
      panel.setLayoutParams(lp);
    }
    panel.setPivotX(gRight ? wpx : 0);
    panel.setPivotY(gBottom && !typing ? hpx : 0);
  }

  private void showNow() {
    shown = true;
    typing = false;
    panel.animate().cancel();
    panel.typeReset();
    panel.setAlpha(0f);
    panel.setScaleX(.9f);
    panel.setScaleY(.9f);
    panel.setVisibility(View.VISIBLE);
    panel.bringToFront();
    holdMode();
    final View v = panel;
    // tunggu 2 frame supaya gambar pertama tidak memakan frame animasi
    v.post(new Runnable() {
      public void run() {
        v.postOnAnimation(new Runnable() {
          public void run() {
            if (!shown || v != panel) return;
            long t = ms(260);
            if (t <= 0) { v.setAlpha(1f); v.setScaleX(1f); v.setScaleY(1f); return; }
            v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(t).setInterpolator(IN).start();
          }
        });
      }
    });
  }

  private void hide() {
    if (panel == null || !shown) return;
    shown = false;
    typing = false;
    final View v = panel;
    v.animate().cancel();
    hideIme();
    restoreMode();
    final Runnable end = new Runnable() {
      public void run() {
        if (shown || v != panel) return;
        v.setVisibility(View.GONE);
        ((NativePanel) v).typeReset();
      }
    };
    long t = ms(200);
    if (t <= 0) { end.run(); return; }
    v.animate().alpha(0f).scaleX(.9f).scaleY(.9f).setDuration(t).setInterpolator(OUT).withEndAction(end).start();
    main.postDelayed(end, t + 100); // cadangan
  }

  // Keyboard tidak boleh menggeser isi halaman saat panel terbuka
  private void holdMode() {
    try {
      if (savedMode != -1) return;
      WindowManager.LayoutParams lp = act.getWindow().getAttributes();
      savedMode = lp.softInputMode;
      act.getWindow().setSoftInputMode((savedMode & ~WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST)
          | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
    } catch (Throwable t) {}
  }

  private void restoreMode() {
    try {
      if (savedMode == -1) return;
      act.getWindow().setSoftInputMode(savedMode);
    } catch (Throwable t) {}
    savedMode = -1;
  }

  private void hideIme() {
    try {
      if (panel == null) return;
      ((InputMethodManager) act.getSystemService(Activity.INPUT_METHOD_SERVICE))
          .hideSoftInputFromWindow(panel.getWindowToken(), 0);
    } catch (Throwable t) {}
  }

  // ---------- perintah dari panel ----------

  private final NativePanel.Host host = new NativePanel.Host() {
    public void cmd(String c) { MainActivity.command(c); }

    public void close() {
      js("var m=document.getElementById('muPanel');if(m)m.hidden=true");
      hide();
    }

    public void openApp() { close(); } // sudah di dalam aplikasi

    public void add() {
      try {
        // PickActivity: file manager audio; hasilnya masuk lewat MainActivity.command("add:...")
        act.startActivity(new Intent(act, MusicService.PickActivity.class).putExtra("inapp", true));
      } catch (Throwable t) {}
    }

    public void power() {
      hide();
      MainActivity.shutdown();
    }

    public void typing(boolean on) {
      typing = on;
      place();
      if (on) {
        main.postDelayed(new Runnable() {
          public void run() { if (shown && typing && panel != null) panel.showKeyboard(); }
        }, 60);
      } else {
        hideIme();
      }
    }

    public void swap(final Runnable fn, int outMs, final int inMs) {
      final View v = panel;
      long o = ms(outMs);
      if (v == null || !shown || o <= 0) {
        fn.run();
        return;
      }
      v.animate().cancel();
      v.animate().alpha(0f).scaleX(.97f).scaleY(.97f).setDuration(o)
          .setInterpolator(new AccelerateInterpolator(1.4f))
          .withEndAction(new Runnable() {
            public void run() {
              fn.run();
              if (!shown || v != panel) return;
              main.postDelayed(new Runnable() {
                public void run() {
                  if (!shown || v != panel) return;
                  v.setScaleX(.97f);
                  v.setScaleY(.97f);
                  v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(ms(inMs)).setInterpolator(IN).start();
                }
              }, ms(70));
            }
          }).start();
    }

    public void size(int px) {
      want = px;
      place();
    }
  };
}

/** Tab bawah native: posisi, teks, dan warna dikirim halaman; ketukan diteruskan ke tombol aslinya. */
final class NativeTabs extends View {
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Path path = new Path();
  private final RectF rf = new RectF();
  private JSONArray items = new JSONArray();
  private float sc = 1f;
  private int bg = 0xFF121A2E, ac = 0xFF5AA2FF, mut = 0xB3FFFFFF;

  NativeTabs(Activity a) {
    super(a);
    p.setTextAlign(Paint.Align.CENTER);
  }

  void set(JSONObject t, float scale) {
    sc = scale;
    JSONArray n = t.optJSONArray("items");
    if (n != null) items = n;
    bg = NativePanel.color(t.optString("bg"), bg) | 0xFF000000; // pekat: konten tidak tembus / numpuk
    ac = NativePanel.color(t.optString("ac"), ac);
    mut = NativePanel.color(t.optString("mut"), mut);
    invalidate();
  }

  @Override
  protected void onDraw(Canvas c) {
    float w = getWidth(), h = getHeight(), r = 22 * sc;
    p.setStyle(Paint.Style.FILL);
    p.setColor(0x24FFFFFF);
    rf.set(0, 0, w, h + r);
    c.drawRoundRect(rf, r, r, p);
    p.setColor(bg);
    rf.set(0, Math.max(1f, sc), w, h + r);
    c.drawRoundRect(rf, r, r, p);
    for (int i = 0; i < items.length(); i++) {
      JSONObject o = items.optJSONObject(i);
      if (o == null) continue;
      float x = (float) o.optDouble("x") * sc, y = (float) o.optDouble("y") * sc, bw = (float) o.optDouble("w") * sc;
      boolean on = o.optInt("on") == 1;
      int col = on ? ac : mut;
      float cx = x + bw / 2f;
      p.setColor(col);
      if (on) {
        rf.set(cx - 13 * sc, y, cx + 13 * sc, y + 3 * sc);
        c.drawRoundRect(rf, 2 * sc, 2 * sc, p);
      }
      float iy = y + 22 * sc; // tengah ikon
      if ("players".equals(o.optString("k"))) { // ikon orang (di halaman berupa SVG)
        c.drawCircle(cx, iy - 4 * sc, 3.7f * sc, p);
        path.reset();
        path.moveTo(cx - 7.3f * sc, iy + 8 * sc);
        path.cubicTo(cx - 7.3f * sc, iy - 2 * sc, cx + 7.3f * sc, iy - 2 * sc, cx + 7.3f * sc, iy + 8 * sc);
        path.close();
        c.drawPath(path, p);
      } else {
        p.setTextSize(18 * sc);
        c.drawText(o.optString("i"), cx, iy + 6 * sc, p);
      }
      p.setTextSize(12 * sc);
      c.drawText(o.optString("l"), cx, y + 49 * sc, p);
    }
  }

  // hanya menggambar: sentuhan diteruskan ke halaman di bawahnya (perilaku tombol tetap asli)
  @Override
  public boolean onTouchEvent(MotionEvent e) { return false; }
}

/** Menggambar kotak, teks, dan gambar sesuai daftar dari halaman. Sentuhan diteruskan ke halaman. */
final class NativeMirror extends View {
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private final RectF rf = new RectF();
  private final java.util.HashMap<String, android.graphics.Bitmap> cache = new java.util.HashMap<String, android.graphics.Bitmap>();
  private JSONArray ops = new JSONArray();
  private float sc = 1f;

  NativeMirror(Activity a) { super(a); }

  void set(JSONArray o, float scale) {
    if (o != null) ops = o;
    sc = scale;
    invalidate();
  }

  @Override
  public boolean onTouchEvent(MotionEvent e) { return false; }

  private android.graphics.Bitmap bitmap(String d) {
    android.graphics.Bitmap b = cache.get(d);
    if (b == null) {
      try {
        byte[] raw = android.util.Base64.decode(d.substring(d.indexOf(',') + 1), android.util.Base64.DEFAULT);
        b = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.length);
        if (cache.size() > 24) cache.clear();
        if (b != null) cache.put(d, b);
      } catch (Throwable t) {}
    }
    return b;
  }

  @Override
  protected void onDraw(Canvas c) {
    for (int i = 0; i < ops.length(); i++) {
      JSONObject o = ops.optJSONObject(i);
      if (o == null) continue;
      float x = (float) o.optDouble("x") * sc, y = (float) o.optDouble("y") * sc;
      float w = (float) o.optDouble("w") * sc, h = (float) o.optDouble("h") * sc;
      float alpha = (float) o.optDouble("a", 1);
      int type = o.optInt("t");
      p.setShader(null);
      rf.set(x, y, x + w, y + h);
      if (type == 0) {
        float r = Math.min((float) o.optDouble("r") * sc, Math.min(w, h) / 2f);
        int f = NativePanel.color(o.optString("f"), 0), f2 = NativePanel.color(o.optString("f2"), 0);
        int st = NativePanel.color(o.optString("s"), 0);
        p.setStyle(Paint.Style.FILL);
        if ((f >>> 24) != 0) { p.setColor(fade(f, alpha)); c.drawRoundRect(rf, r, r, p); }
        if ((f2 >>> 24) != 0) { // gradasi di atas warna dasar
          int g = NativePanel.color(o.optString("g"), f2);
          p.setColor(fade(0xFF000000, alpha));
          p.setShader(new android.graphics.LinearGradient(x, y, x + w, y + h, f2, g, android.graphics.Shader.TileMode.CLAMP));
          c.drawRoundRect(rf, r, r, p);
          p.setShader(null);
        }
        if ((st >>> 24) != 0) {
          p.setStyle(Paint.Style.STROKE);
          p.setStrokeWidth(Math.max(1f, sc));
          p.setColor(fade(st, alpha));
          rf.inset(sc / 2f, sc / 2f);
          c.drawRoundRect(rf, r, r, p);
        }
      } else if (type == 1) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(fade(NativePanel.color(o.optString("c"), 0xFFFFFFFF), alpha));
        p.setTextSize((float) o.optDouble("ts") * sc);
        p.setTypeface(o.optInt("b") == 1 ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        String text = o.optString("tx");
        float tw = p.measureText(text);
        if (tw > w + 2 * sc) { // terpotong: beri elipsis
          int n = p.breakText(text, true, Math.max(0, w - p.measureText("\u2026")), null);
          text = text.substring(0, n) + "\u2026";
        }
        Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText(text, x, y + h / 2f - (fm.ascent + fm.descent) / 2f, p);
      } else {
        android.graphics.Bitmap b = bitmap(o.optString("d"));
        if (b == null) continue;
        p.setColor(fade(0xFF000000, alpha));
        float k = Math.min(w / b.getWidth(), h / b.getHeight());
        float bw = b.getWidth() * k, bh = b.getHeight() * k;
        rf.set(x + (w - bw) / 2f, y + (h - bh) / 2f, x + (w + bw) / 2f, y + (h + bh) / 2f);
        c.drawBitmap(b, null, rf, p);
      }
    }
  }

  private static int fade(int color, float a) {
    return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, Math.round((color >>> 24) * a))) << 24);
  }
}
