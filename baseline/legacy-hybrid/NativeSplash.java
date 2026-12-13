package com.x.keeyx;

import android.app.Activity;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.FrameLayout;

import java.io.InputStream;

/**
 * Splash native (tahap 14): latar foto stadium + logo + judul + bilah proses digambar View Android, tampil sejak
 * aplikasi dibuka (sebelum halaman selesai dimuat). #splash di halaman tetap hidup sebagai pengatur waktu
 * (disembunyikan lewat visibility); saat halaman menutup splash, JS memanggil hide() dan lapisan native memudar.
 * Gambar (splash_logo.webp, splash_bg.webp) diambil dari index.html oleh patch-splash.py ke folder assets.
 * Gagal -> __nspOff() mengembalikan splash web.
 */
public final class NativeSplash {

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());

  private SplashView view;
  private boolean dead = false;
  private boolean gone = false;

  private final Runnable failsafe = new Runnable() {
    @Override public void run() { fadeOut(); }
  };

  NativeSplash(Activity a, WebView w) {
    act = a;
    web = w;
    Runnable r = new Runnable() {
      @Override public void run() { create(); }
    };
    if (Looper.myLooper() == Looper.getMainLooper()) r.run();
    else act.runOnUiThread(r);
  }

  private void js(String code) {
    try { web.evaluateJavascript("(function(){try{" + code + "}catch(e){}})()", null); } catch (Throwable t) {}
  }

  private void create() {
    try {
      ViewGroup root = (ViewGroup) act.findViewById(android.R.id.content);
      if (root == null) {
        dead = true;
        return;
      }
      view = new SplashView(act);
      view.setClickable(true);
      view.setTranslationZ(10000f);
      root.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
      loadAssets();
      main.postDelayed(failsafe, 12000);
    } catch (Throwable t) {
      fail();
    }
  }

  private void loadAssets() {
    final SplashView v = view;
    new Thread(new Runnable() {
      @Override public void run() {
        final Bitmap bg = decode("splash_bg.webp", 1600);
        final Bitmap logo = decode("splash_logo.webp", 512);
        main.post(new Runnable() {
          @Override public void run() {
            if (v != null && !gone && !dead) v.setBitmaps(bg, logo);
            else {
              try { if (bg != null) bg.recycle(); } catch (Throwable t) {}
              try { if (logo != null) logo.recycle(); } catch (Throwable t) {}
            }
          }
        });
      }
    }).start();
  }

  private Bitmap decode(String name, int max) {
    InputStream in = null;
    try {
      AssetManager am = act.getAssets();
      BitmapFactory.Options o = new BitmapFactory.Options();
      o.inJustDecodeBounds = true;
      in = am.open(name);
      BitmapFactory.decodeStream(in, null, o);
      in.close();
      in = null;
      int s = 1;
      while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= max) s *= 2;
      BitmapFactory.Options p = new BitmapFactory.Options();
      p.inSampleSize = s;
      in = am.open(name);
      return BitmapFactory.decodeStream(in, null, p);
    } catch (Throwable t) {
      return null;
    } finally {
      if (in != null) {
        try { in.close(); } catch (Throwable x) {}
      }
    }
  }

  /** true bila lapisan native tampil: JS hanya menyembunyikan splash web kalau ini true. */
  @JavascriptInterface
  public boolean on() {
    return !dead && !gone && view != null;
  }

  @JavascriptInterface
  public void hide() {
    main.post(new Runnable() {
      @Override public void run() { fadeOut(); }
    });
  }

  private void fadeOut() {
    if (gone || view == null) return;
    gone = true;
    main.removeCallbacks(failsafe);
    final SplashView v = view;
    v.animate().alpha(0f).setDuration(400).withEndAction(new Runnable() {
      @Override public void run() { remove(v); }
    }).start();
  }

  private void remove(SplashView v) {
    try {
      ViewGroup p = (ViewGroup) v.getParent();
      if (p != null) p.removeView(v);
    } catch (Throwable t) {}
    try { v.release(); } catch (Throwable t) {}
    if (view == v) view = null;
  }

  private void fail() {
    dead = true;
    main.removeCallbacks(failsafe);
    SplashView v = view;
    if (v != null) remove(v);
    js("window.__nspOff&&window.__nspOff()");
  }

  /** Menggambar seluruh splash sendiri; animasi dihitung dari waktu, tanpa Animator. */
  static final class SplashView extends View {
    private final float d;
    private final long t0 = SystemClock.uptimeMillis();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint photo = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint bmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint title = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sub = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix m = new Matrix();
    private final RectF rf = new RectF();
    private final Path path = new Path();
    private final LinearGradient barShader;
    private final float barW;

    private Shader bgShader;
    private Shader vigShader;
    private Bitmap bg;
    private Bitmap logo;
    private long tBg = 0;
    private long tLogo = 0;
    private boolean released = false;

    SplashView(Activity a) {
      super(a);
      d = a.getResources().getDisplayMetrics().density;

      ColorMatrix cm = new ColorMatrix();
      cm.setSaturation(1.1f);
      photo.setColorFilter(new ColorMatrixColorFilter(cm));

      ring.setStyle(Paint.Style.STROKE);
      ring.setStrokeWidth(Math.max(1f, d));
      ring.setColor(0x2EFFFFFF);

      title.setTextAlign(Paint.Align.CENTER);
      title.setTypeface(Typeface.DEFAULT_BOLD);
      title.setTextSize(21f * d);
      title.setLetterSpacing(0.02f);
      title.setShadowLayer(8f * d, 0f, 2f * d, 0xB3000000);

      sub.setTextAlign(Paint.Align.CENTER);
      sub.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
      sub.setTextSize(15f * d);
      sub.setLetterSpacing(0.06f);
      sub.setColor(0xFF9DB7E8);
      sub.setShadowLayer(8f * d, 0f, 2f * d, 0xB3000000);

      track.setColor(0x1FFFFFFF);
      barW = 0.4f * 132f * d;
      barShader = new LinearGradient(0f, 0f, barW, 0f, 0xFF5AA2FF, 0xFF2F6FD6, Shader.TileMode.CLAMP);
      bar.setShader(barShader);
    }

    void setBitmaps(Bitmap b, Bitmap l) {
      if (released) {
        try { if (b != null) b.recycle(); } catch (Throwable t) {}
        try { if (l != null) l.recycle(); } catch (Throwable t) {}
        return;
      }
      long now = SystemClock.uptimeMillis();
      bg = b;
      logo = l;
      tBg = now;
      tLogo = now;
      invalidate();
    }

    void release() {
      released = true;
      Bitmap b = bg, l = logo;
      bg = null;
      logo = null;
      try { if (b != null) b.recycle(); } catch (Throwable t) {}
      try { if (l != null) l.recycle(); } catch (Throwable t) {}
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
      super.onSizeChanged(w, h, ow, oh);
      if (w <= 0 || h <= 0) return;
      float cx = w * 0.5f, cy = h * 0.38f;
      RadialGradient g = new RadialGradient(cx, cy, 1.2f * w,
          new int[] {0xFF12306B, 0xFF081837, 0xFF050C1D}, new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
      Matrix gm = new Matrix();
      gm.setScale(1f, (0.8f * h) / (1.2f * w), cx, cy);
      g.setLocalMatrix(gm);
      bgShader = g;

      float vy = h * 0.48f;
      RadialGradient v = new RadialGradient(w * 0.5f, vy, 0.9f * w,
          new int[] {0x73040A1A, 0x40040A1A, 0x99030814}, new float[] {0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
      Matrix vm = new Matrix();
      vm.setScale(1f, (0.6f * h) / (0.9f * w), w * 0.5f, vy);
      v.setLocalMatrix(vm);
      vigShader = v;
    }

    private static float out2(float x) {
      if (x < 0f) x = 0f;
      if (x > 1f) x = 1f;
      return 1f - (1f - x) * (1f - x);
    }

    private static float out3(float x) {
      if (x < 0f) x = 0f;
      if (x > 1f) x = 1f;
      float k = 1f - x;
      return 1f - k * k * k;
    }

    private float baseline(Paint p, float top, float lineH) {
      Paint.FontMetrics fm = p.getFontMetrics();
      return top + lineH / 2f - (fm.ascent + fm.descent) / 2f;
    }

    @Override
    protected void onDraw(Canvas c) {
      if (released) return;
      long now = SystemClock.uptimeMillis();
      long el = now - t0;
      int w = getWidth(), h = getHeight();
      if (w <= 0 || h <= 0 || bgShader == null) return;

      // 1) latar gradasi
      fill.setShader(bgShader);
      c.drawRect(0f, 0f, w, h, fill);

      // 2) foto stadium, zoom pelan 1.18 -> 1 selama 7 dtk (CSS spZoom), muncul halus
      Bitmap b = bg;
      if (b != null && !b.isRecycled()) {
        float z = 1f + 0.18f * (1f - out2(el / 7000f));
        float s = Math.max(w * 1.08f / b.getWidth(), h * 1.08f / b.getHeight()) * z;
        m.reset();
        m.postScale(s, s);
        m.postTranslate((w - b.getWidth() * s) / 2f, (h - b.getHeight() * s) / 2f);
        photo.setAlpha(Math.round(255f * out2((now - tBg) / 300f)));
        c.drawBitmap(b, m, photo);
      }

      // 3) vinyet gelap
      if (vigShader != null) {
        fill.setShader(vigShader);
        c.drawRect(0f, 0f, w, h, fill);
      }
      fill.setShader(null);

      // 4) isi di tengah: logo, judul, subjudul, bilah proses (jarak 18 dp seperti di CSS)
      float logoS = 112f * d, gap = 18f * d, lineH = 21f * d * 1.35f, subH = 15f * d * 1.2f, barH = 3f * d;
      float total = logoS + gap + 2f * lineH + (gap - 8f * d) + subH + gap + barH;
      float y0 = (h - total) / 2f;
      float cx = w / 2f;

      Bitmap lg = logo;
      if (lg != null && !lg.isRecycled()) {
        float e = out3((now - tLogo) / 600f);
        float sc = 0.8f + 0.2f * e;
        int a = Math.round(255f * e);
        c.save();
        c.scale(sc, sc, cx, y0 + logoS / 2f);
        // bayangan hitam di bawah dan cahaya biru di sekeliling (lapisan bertumpuk, aman tanpa software layer)
        for (int i = 10; i >= 1; i--) {
          float ex = i * 4f * d;
          rf.set(cx - logoS / 2f - ex, y0 - ex + 14f * d, cx + logoS / 2f + ex, y0 + logoS + ex + 14f * d);
          glow.setColor(0x000000 | (Math.round(a * 0.06f) << 24));
          c.drawRoundRect(rf, 28f * d + ex, 28f * d + ex, glow);
        }
        for (int i = 12; i >= 1; i--) {
          float ex = i * 5f * d;
          rf.set(cx - logoS / 2f - ex, y0 - ex, cx + logoS / 2f + ex, y0 + logoS + ex);
          glow.setColor(0x2F6FD6 | (Math.round(a * 0.045f) << 24));
          c.drawRoundRect(rf, 28f * d + ex, 28f * d + ex, glow);
        }
        rf.set(cx - logoS / 2f, y0, cx + logoS / 2f, y0 + logoS);
        path.reset();
        path.addRoundRect(rf, 28f * d, 28f * d, Path.Direction.CW);
        c.save();
        c.clipPath(path);
        bmp.setAlpha(a);
        c.drawBitmap(lg, null, rf, bmp);
        c.restore();
        ring.setAlpha(Math.round(a * 0.18f));
        c.drawRoundRect(rf, 28f * d, 28f * d, ring);
        c.restore();
      }

      float ty = y0 + logoS + gap;
      title.setColor(0xFFEEF3FF);
      c.drawText("Your Football Save,", cx, baseline(title, ty, lineH), title);
      title.setColor(0xFF5AA2FF);
      c.drawText("Your Control.", cx, baseline(title, ty + lineH, lineH), title);

      float sy = ty + 2f * lineH + (gap - 8f * d);
      c.drawText("Enjoy Your Music", cx, baseline(sub, sy, subH), sub);

      float by = sy + subH + gap;
      float bl = cx - 132f * d / 2f;
      rf.set(bl, by, bl + 132f * d, by + barH);
      c.drawRoundRect(rf, barH / 2f, barH / 2f, track);
      path.reset();
      path.addRoundRect(rf, barH / 2f, barH / 2f, Path.Direction.CW);
      c.save();
      c.clipPath(path);
      float f = (el % 1100L) / 1100f;
      float ease = 0.5f - 0.5f * (float) Math.cos(Math.PI * f);
      float bx = bl + (-1.1f + 4.4f * ease) * barW;
      m.reset();
      m.setTranslate(bx, 0f);
      barShader.setLocalMatrix(m);
      rf.set(bx, by, bx + barW, by + barH);
      c.drawRoundRect(rf, barH / 2f, barH / 2f, bar);
      c.restore();

      postInvalidateOnAnimation();
    }
  }
}
