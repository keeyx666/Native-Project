package com.x.keeyx;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.core.graphics.PathParser;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

/**
 * Header native (tahap E + F): tombol ID, XI, Buka, Simpan; judul KeeyX (huruf X berwarna); lencana VIP;
 * ikon Transparan dan Pengaturan digambar View Android. Elemen web tetap hidup sebagai sumber logika,
 * hanya tak tampak. Ketukan native diteruskan sebagai sentuhan asli ke WebView (bukan .click()), supaya
 * pemilih file tombol Buka tetap dibuka sebagai gestur pengguna.
 */
public final class NativeHeader {

  /** Ikon SVG (path dan lingkaran dari web) digambar native dalam kotak ox,oy,ow,oh di dalam tombol. */
  private static final class IconView extends TextView {
    final ArrayList<Path> paths = new ArrayList<>();
    final ArrayList<Float> alphas = new ArrayList<>();
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    float sk = 2f, ox, oy, ow, oh;

    IconView(Activity a) {
      super(a);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeCap(Paint.Cap.ROUND);
      p.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override protected void onDraw(Canvas c) {
      if (paths.isEmpty() || ow <= 0 || oh <= 0) return;
      float s = Math.min(ow, oh) / 24f; // viewBox web 0 0 24 24
      c.save();
      c.translate(ox, oy);
      c.scale(s, s);
      p.setStrokeWidth(sk);
      for (int i = 0; i < paths.size(); i++) {
        p.setColor(getCurrentTextColor());
        p.setAlpha(Math.round(alphas.get(i) * 255f));
        c.drawPath(paths.get(i), p);
      }
      c.restore();
    }
  }

  private static final class Btn {
    final TextView v;
    final IconView iv; // null untuk tombol/teks
    final GradientDrawable bg = new GradientDrawable();
    float cx, cy, op = 1f;
    boolean dis, pressed;

    Btn(Activity a, boolean icon) {
      iv = icon ? new IconView(a) : null;
      if (icon) {
        v = iv;
      } else {
        v = new TextView(a);
        v.setSingleLine(true);
        v.setIncludeFontPadding(false);
        v.setGravity(Gravity.CENTER);
      }
      v.setBackground(bg);
    }
  }

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final HashMap<String, Btn> byKey = new HashMap<>();

  private FrameLayout box;
  private boolean dead = false;

  NativeHeader(Activity a, WebView w) {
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

      // Layer sebesar WebView: hanya elemen di dalamnya yang menangkap sentuhan
      FrameLayout.LayoutParams blp = (FrameLayout.LayoutParams) box.getLayoutParams();
      if (blp.width != web.getWidth() || blp.height != web.getHeight() || blp.leftMargin != ox || blp.topMargin != oy) {
        blp.width = web.getWidth();
        blp.height = web.getHeight();
        blp.leftMargin = ox;
        blp.topMargin = oy;
        blp.gravity = Gravity.TOP | Gravity.LEFT;
        box.setLayoutParams(blp);
      }

      JSONArray items = o.optJSONArray("items");
      int n = items == null ? 0 : items.length();
      HashSet<String> seen = new HashSet<>();
      for (int i = 0; i < n; i++) {
        JSONObject it = items.getJSONObject(i);
        String k = it.optString("k", "");
        if (k.length() == 0) continue;
        Btn bt = byKey.get(k);
        if (bt == null) {
          bt = new Btn(act, "icon".equals(it.optString("type")));
          attach(bt);
          byKey.put(k, bt);
        }
        bt.v.setVisibility(View.VISIBLE);
        seen.add(k);
        paint(bt, it, sc);
      }
      for (Map.Entry<String, Btn> e : byKey.entrySet()) {
        if (!seen.contains(e.getKey())) e.getValue().v.setVisibility(View.GONE);
      }
      box.setVisibility(View.VISIBLE);
    } catch (Throwable t) {
      fail();
    }
  }

  private void paint(Btn bt, JSONObject s, float sc) {
    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bt.v.getLayoutParams();
    int w = Math.round((float) s.optDouble("w") * sc), h = Math.round((float) s.optDouble("h") * sc);
    int x = Math.round((float) s.optDouble("x") * sc), y = Math.round((float) s.optDouble("y") * sc);
    if (lp.width != w || lp.height != h || lp.leftMargin != x || lp.topMargin != y) {
      lp.width = w;
      lp.height = h;
      lp.leftMargin = x;
      lp.topMargin = y;
      lp.gravity = Gravity.TOP | Gravity.LEFT;
      bt.v.setLayoutParams(lp);
    }

    String f2 = s.optString("f2"), g = s.optString("g");
    if (f2.length() > 0 && g.length() > 0) {
      bt.bg.setOrientation(GradientDrawable.Orientation.TL_BR);
      bt.bg.setColors(new int[] { NativePanel.color(f2, 0xFF193465), NativePanel.color(g, 0xFF121A2E) });
    } else {
      bt.bg.setColors(null);
      bt.bg.setColor(NativePanel.color(s.optString("f"), 0x00000000));
    }
    bt.bg.setCornerRadius(Math.max(0f, (float) s.optDouble("r", 0) * sc));
    float bw = (float) s.optDouble("bw", 0) * sc;
    String bc = s.optString("bc");
    if (bw > 0 && bc.length() > 0) bt.bg.setStroke(Math.max(1, Math.round(bw)), NativePanel.color(bc, 0x24FFFFFF));
    else bt.bg.setStroke(0, 0);

    // opacity dibaca dari web (sudah memuat .4 saat tombol nonaktif, .55 untuk Transparan)
    bt.op = (float) s.optDouble("op", 1);
    bt.dis = s.optInt("dis", 0) == 1;
    if (!bt.pressed) bt.v.setAlpha(bt.op);
    bt.cx = (float) s.optDouble("cx") * sc;
    bt.cy = (float) s.optDouble("cy") * sc;
    bt.v.setTextColor(NativePanel.color(s.optString("c"), 0xFFFFFFFF));

    if (bt.iv != null) {
      bt.iv.ox = (float) s.optDouble("sx") * sc;
      bt.iv.oy = (float) s.optDouble("sy") * sc;
      bt.iv.ow = (float) s.optDouble("sw") * sc;
      bt.iv.oh = (float) s.optDouble("sh") * sc;
      bt.iv.sk = (float) s.optDouble("sk", 2);
      bt.iv.paths.clear();
      bt.iv.alphas.clear();
      JSONArray ps = s.optJSONArray("paths");
      if (ps != null) {
        for (int j = 0; j < ps.length(); j++) {
          JSONObject po = ps.optJSONObject(j);
          if (po == null) continue;
          Path pa = PathParser.createPathFromPathData(po.optString("d", ""));
          if (pa != null) {
            bt.iv.paths.add(pa);
            bt.iv.alphas.add((float) po.optDouble("a", 1));
          }
        }
      }
      bt.iv.invalidate();
      return;
    }

    bt.v.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(8f, (float) s.optDouble("fs", 13) * sc));
    bt.v.setTypeface(s.optInt("fw", 400) >= 600 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    bt.v.setGravity("l".equals(s.optString("ga")) ? (Gravity.CENTER_VERTICAL | Gravity.LEFT) : Gravity.CENTER);
    int pl = Math.round((float) s.optDouble("pl", 0) * sc);
    bt.v.setPadding(pl, 0, pl, 0);
    String t = s.optString("t", ""), t2 = s.optString("t2", "");
    if (t2.length() > 0) {
      // judul: "Keey" + "X" dengan warna sendiri
      SpannableString ss = new SpannableString(t + t2);
      ss.setSpan(new ForegroundColorSpan(NativePanel.color(s.optString("c2"), 0xFFFFFFFF)),
          t.length(), t.length() + t2.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
      bt.v.setText(ss);
    } else {
      bt.v.setText(t);
    }
  }

  private void attach(final Btn bt) {
    bt.v.setOnTouchListener(new View.OnTouchListener() {
      @Override public boolean onTouch(View v, MotionEvent e) {
        boolean in = e.getX() >= 0 && e.getY() >= 0 && e.getX() <= v.getWidth() && e.getY() <= v.getHeight();
        switch (e.getActionMasked()) {
          case MotionEvent.ACTION_DOWN:
            bt.pressed = true;
            v.setAlpha(bt.op * .7f);
            return true;
          case MotionEvent.ACTION_MOVE:
            v.setAlpha(in ? bt.op * .7f : bt.op);
            return true;
          case MotionEvent.ACTION_UP:
            bt.pressed = false;
            v.setAlpha(bt.op);
            if (in && !bt.dis) tap(bt.cx, bt.cy);
            return true;
          case MotionEvent.ACTION_CANCEL:
            bt.pressed = false;
            v.setAlpha(bt.op);
            return true;
          default:
            return true;
        }
      }
    });
    box.addView(bt.v, new FrameLayout.LayoutParams(0, 0));
  }

  /** Sentuhan asli (turun lalu angkat) di titik (px, py) dalam piksel WebView. */
  private void tap(float px, float py) {
    try {
      long t0 = SystemClock.uptimeMillis();
      final MotionEvent down = MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, px, py, 0);
      final MotionEvent up = MotionEvent.obtain(t0, t0 + 60, MotionEvent.ACTION_UP, px, py, 0);
      web.dispatchTouchEvent(down);
      main.postDelayed(new Runnable() {
        @Override public void run() {
          try { web.dispatchTouchEvent(up); } catch (Throwable t) {}
          finally { up.recycle(); down.recycle(); }
        }
      }, 60);
    } catch (Throwable t) {}
  }

  private void ensure() {
    if (box != null) return;
    box = new FrameLayout(act);
    box.setVisibility(View.GONE);
    // tidak clickable: area kosong diteruskan ke WebView di bawahnya
    ((ViewGroup) act.findViewById(android.R.id.content)).addView(box, new FrameLayout.LayoutParams(0, 0));
  }

  private void hide() {
    if (box != null) box.setVisibility(View.GONE);
  }

  private void fail() {
    dead = true;
    try { hide(); } catch (Throwable t) {}
    js("window.__nhdOff&&window.__nhdOff()");
  }
}
