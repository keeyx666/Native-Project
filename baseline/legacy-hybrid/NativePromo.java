package com.x.keeyx;

import android.app.Activity;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.util.TypedValue;
import android.view.animation.LinearInterpolator;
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

/**
 * Banner promo / VIP native (tahap M): kartu #promoBn .pbc (promo, VIP hampir habis, VIP berakhir) digambar View Android.
 * Banner web tetap sumber logika dan disembunyikan; ketukan native menekan elemen aslinya lewat __nbTap / __nbClose.
 * Lapisan native hanya seluas area terlihat (di bawah header, di atas menu bawah) supaya ikut terpotong saat digulir.
 */
public final class NativePromo {

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());

  private FrameLayout box;
  private FrameLayout card;
  private String lastContent = "";
  private boolean dead = false;
  private float sc = 1f;

  NativePromo(Activity a, WebView w) {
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

      // lapisan = area terlihat (koordinat WebView -> piksel)
      int bx = ox + Math.round((float) o.optDouble("cx", 0) * sc), by = oy + Math.round((float) o.optDouble("cy", 0) * sc);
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

      String content = o.optString("g") + "|" + o.optString("i") + "|" + o.optString("t") + "|" + o.optString("s") + "|"
          + o.optString("e") + "|" + o.optString("bc") + "|" + o.optDouble("r") + "|" + sc;
      if (card == null || !content.equals(lastContent)) {
        lastContent = content;
        build(o);
      }

      int w = Math.round((float) o.optDouble("w") * sc), h = Math.round((float) o.optDouble("h") * sc);
      int x = Math.round((float) (o.optDouble("x") - o.optDouble("cx", 0)) * sc);
      int y = Math.round((float) (o.optDouble("y") - o.optDouble("cy", 0)) * sc);
      FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) card.getLayoutParams();
      if (lp.width != w || lp.height != h || lp.leftMargin != x || lp.topMargin != y) {
        lp.width = w;
        lp.height = h;
        lp.leftMargin = x;
        lp.topMargin = y;
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        card.setLayoutParams(lp);
      }
      card.setAlpha((float) o.optDouble("op", 1));
      box.setVisibility(View.VISIBLE);
    } catch (Throwable t) {
      fail();
    }
  }

  private int col(String s, int def) { return NativePanel.color(s, def); }

  private TextView tv(CharSequence s, double fsCss, boolean bold, int color) {
    TextView t = new TextView(act);
    t.setText(s);
    t.setTextColor(color);
    t.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(8f, px(fsCss)));
    t.setIncludeFontPadding(false);
    if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
    return t;
  }

  private GradientDrawable round(int fill, double rCss) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(fill);
    g.setCornerRadius(px(rCss));
    return g;
  }

  private void build(JSONObject o) throws Exception {
    if (card != null) box.removeView(card);
    card = new FrameLayout(act);
    card.setClickable(true);

    // latar: gradien (CSS: 2-3 warna; warna ketiga berhenti di 140% -> dipotong ke 100%)
    JSONArray ga = new JSONArray(o.optString("g", "[]"));
    int n = ga.length();
    GradientDrawable bg = new GradientDrawable();
    if (n >= 2) {
      int c1 = col(ga.optString(0), 0xFF2F6FD6), c2 = col(ga.optString(1), 0xFF5AA2FF);
      int[] cs;
      if (n >= 3) {
        int c3 = col(ga.optString(2), c2);
        float t = 0.45f / 0.85f;
        int c3b = Color.argb(255, Math.round(Color.red(c2) + (Color.red(c3) - Color.red(c2)) * t),
            Math.round(Color.green(c2) + (Color.green(c3) - Color.green(c2)) * t),
            Math.round(Color.blue(c2) + (Color.blue(c3) - Color.blue(c2)) * t));
        cs = new int[] { c1, c2, c3b };
      } else {
        cs = new int[] { c1, c2 };
      }
      bg.setOrientation(GradientDrawable.Orientation.TL_BR);
      bg.setColors(cs);
    } else {
      bg.setColor(0xFF2F6FD6);
    }
    bg.setCornerRadius(px(o.optDouble("r", 16)));
    bg.setStroke(Math.max(1, px(1)), col(o.optString("bc"), 0x47FFFFFF));
    card.setBackground(bg);
    card.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) { js("window.__nbTap&&window.__nbTap()"); }
    });

    LinearLayout row = new LinearLayout(act);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(px(12), px(12), px(40), px(12));
    card.addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    TextView ic = tv(o.optString("i"), 22, false, 0xFFFFFFFF);
    ic.setGravity(Gravity.CENTER);
    ic.setBackground(round(0x33FFFFFF, 13));
    row.addView(ic, new LinearLayout.LayoutParams(px(42), px(42)));

    // kilau yang menyapu kartu (CSS pbSh: 3,6 dtk, diam di 55% pertama)
    card.addView(new Shine(act, px(o.optDouble("r", 16))),
        new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    LinearLayout colL = new LinearLayout(act);
    colL.setOrientation(LinearLayout.VERTICAL);
    LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    cl.leftMargin = px(12);
    row.addView(colL, cl);

    colL.addView(tv(o.optString("t"), 14.5, true, 0xFFFFFFFF),
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    CharSequence sub = Build.VERSION.SDK_INT >= 24
        ? Html.fromHtml(o.optString("s"), Html.FROM_HTML_MODE_LEGACY) : Html.fromHtml(o.optString("s"));
    TextView st = tv(sub, 11.5, false, 0xFFFFFFFF);
    st.setAlpha(0.92f);
    LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    sl.topMargin = px(2);
    colL.addView(st, sl);

    String e = o.optString("e");
    if (e.length() > 0) {
      TextView pill = tv(e, 10.5, true, 0xFFFFFFFF);
      pill.setBackground(round(0x42000000, 99));
      pill.setPadding(px(9), px(2), px(9), px(2));
      LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      pl.topMargin = px(5);
      colL.addView(pill, pl);
    }

    TextView x = tv("\u2715", 14, false, 0xFFFFFFFF);
    x.setGravity(Gravity.CENTER);
    x.setBackground(round(0x33000000, 13));
    x.setClickable(true);
    x.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) { js("window.__nbClose&&window.__nbClose()"); }
    });
    FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(px(26), px(26), Gravity.TOP | Gravity.RIGHT);
    xp.topMargin = px(6);
    xp.rightMargin = px(6);
    card.addView(x, xp);

    box.addView(card, new FrameLayout.LayoutParams(0, 0));
  }

  /** Kilau diagonal (tidak menangkap sentuhan). Animasi hanya jalan saat view tampil. */
  private final class Shine extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF rect = new RectF();
    private final float rad;
    private float ph = 0f;
    private ValueAnimator an;

    Shine(Activity a, float rad) {
      super(a);
      this.rad = rad;
    }

    private void stop() {
      if (an != null) { an.cancel(); an = null; }
    }

    @Override
    public void onVisibilityAggregated(boolean vis) {
      super.onVisibilityAggregated(vis);
      if (vis && an == null) {
        an = ValueAnimator.ofFloat(0f, 1f);
        an.setDuration(3600);
        an.setRepeatCount(ValueAnimator.INFINITE);
        an.setInterpolator(new LinearInterpolator());
        an.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
          @Override public void onAnimationUpdate(ValueAnimator v) {
            ph = (Float) v.getAnimatedValue();
            invalidate();
          }
        });
        an.start();
      } else if (!vis) {
        stop();
      }
    }

    @Override
    protected void onDetachedFromWindow() {
      stop();
      super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas cv) {
      if (ph < 0.55f) return;
      float k = (ph - 0.55f) / 0.45f;
      k = k * k * (3f - 2f * k);   // ease-in-out
      float w = getWidth(), h = getHeight(), bw = 60f * sc;
      if (w <= 0 || h <= 0) return;
      float left = -80f * sc + (1.15f * w + 80f * sc) * k;
      clip.reset();
      rect.set(0, 0, w, h);
      clip.addRoundRect(rect, rad, rad, Path.Direction.CW);
      int save = cv.save();
      cv.clipPath(clip);
      cv.translate(left, h / 2f);
      cv.skew(-0.3249f, 0f);   // skewX(-18deg)
      cv.translate(0f, -h / 2f);
      p.setShader(new LinearGradient(0f, 0f, bw, 0f, new int[] { 0x00FFFFFF, 0x59FFFFFF, 0x00FFFFFF },
          new float[] { 0f, 0.5f, 1f }, Shader.TileMode.CLAMP));
      cv.drawRect(0f, 0f, bw, h, p);
      cv.restoreToCount(save);
    }
  }

  private void ensure() {
    if (box != null) return;
    box = new FrameLayout(act);
    box.setVisibility(View.GONE);
    // tidak clickable: area kosong diteruskan ke WebView; hanya kartu banner yang menangkap sentuhan
    ((ViewGroup) act.findViewById(android.R.id.content)).addView(box, new FrameLayout.LayoutParams(0, 0));
  }

  private void hide() {
    if (box != null) box.setVisibility(View.GONE);
  }

  private void fail() {
    dead = true;
    try { hide(); } catch (Throwable t) {}
    js("window.__nbOff&&window.__nbOff()");
  }
}
