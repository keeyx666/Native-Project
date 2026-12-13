package com.x.keeyx;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * Panel popup musik 100% native (View Android): tanpa WebView, tanpa CSS/JS.
 * Data datang dari halaman utama lewat JSON ("pm") yang disusun di ovSync(); perintah dikirim balik lewat Host.
 */
public class NativePanel extends FrameLayout {

  interface Host {
    void cmd(String c);
    void close();
    void openApp();
    void add();
    void power();
    void typing(boolean on);
    void swap(Runnable fn, int outMs, int inMs);
    void size(int px);
  }


  /** Huruf "X" berwarna aksen yang kesambar petir: X menyala putih, bergetar, cahaya di sekelilingnya,
   *  petir bercabang (zigzag, inti putih, pendar emas) dan percikan listrik. Berkedip tiap beberapa detik (BoltX.phase). */
  static final class BoltX extends android.text.style.ReplacementSpan {
    static volatile float phase = -1f; // -1 = animasi mati (X biasa berwarna aksen)
    final int accent;
    final float scale;
    final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path main = new Path(), br1 = new Path(), br2 = new Path(), arcs = new Path();
    // petir utama + dua cabang, koordinat satuan (0..1) di dalam kotak petir
    static final float[][] MAIN = {{.62f,0f},{.47f,.17f},{.57f,.30f},{.37f,.49f},{.48f,.57f},{.29f,.76f},{.38f,.82f},{.22f,1f}};
    static final float[][] B1 = {{.37f,.49f},{.58f,.56f},{.66f,.70f},{.74f,.78f}};
    static final float[][] B2 = {{.57f,.30f},{.76f,.37f},{.84f,.52f}};
    static final float[][] ARC = {{.06f,.34f,-.06f,.44f,.04f,.52f},{.94f,.30f,1.08f,.40f,.98f,.50f},{.10f,.72f,-.02f,.80f,.08f,.90f},{.92f,.70f,1.06f,.78f,.96f,.88f}};

    BoltX(int accent, float scale) { this.accent = accent; this.scale = scale; }

    /** Kekuatan kilat 0..1 menurut fase siklus (meniru kedipan di header halaman). */
    static float power(float p) {
      if (p < .84f) return 0f;
      if (p < .87f) return 1f;
      if (p < .885f) return .12f;
      if (p < .92f) return 1f;
      if (p < .94f) return (.94f - p) / .02f * .85f;
      return 0f;
    }

    @Override
    public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
      return Math.round(paint.measureText(text, start, end));
    }

    private void build(Path path, float[][] pts, float l, float t, float bw, float h) {
      path.reset();
      for (int k = 0; k < pts.length; k++) {
        float px = l + bw * pts[k][0], py = t + h * pts[k][1];
        if (k == 0) path.moveTo(px, py); else path.lineTo(px, py);
      }
    }

    private void stroke(Canvas c, Path path, int col, float a, float w) {
      bp.setShader(null);
      bp.setStyle(Paint.Style.STROKE);
      bp.setStrokeJoin(Paint.Join.ROUND);
      bp.setStrokeCap(Paint.Cap.ROUND);
      bp.setColor(alphaC(col, a));
      bp.setStrokeWidth(w);
      c.drawPath(path, bp);
    }

    @Override
    public void draw(Canvas c, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint paint) {
      float a = power(phase);
      float w = paint.measureText(text, start, end);
      float cx = x + w / 2f, cy = (top + bottom) / 2f;
      tp.set(paint);
      c.save();
      if (a > 0f) { // X ikut tersambar: membesar sedikit, miring, bergetar
        float sc = 1f + .2f * a;
        c.translate(cx, cy);
        c.scale(sc, sc);
        c.skew(-.13f * a * ((phase * 997f) % 2f < 1f ? 1f : -1f), 0);
        c.translate(-cx, -cy);
        tp.setColor(mix(accent, 0xFFFFFFFF, .85f * a));
        tp.setShadowLayer(Math.max(1f, (bottom - top) * .55f * a), 0, 0, accent);
      } else {
        tp.setColor(accent);
        tp.clearShadowLayer();
      }
      c.drawText(text, start, end, x, y, tp);
      tp.clearShadowLayer();
      if (a > 0.02f) {
        float h = (bottom - top) * scale;
        float bw = h * .72f;
        float l = cx - bw / 2f, t = cy - h / 2f;
        build(main, MAIN, l, t, bw, h);
        build(br1, B1, l, t, bw, h);
        build(br2, B2, l, t, bw, h);
        arcs.reset();
        for (float[] r : ARC) {
          arcs.moveTo(l + bw * r[0], t + h * r[1]);
          arcs.lineTo(l + bw * r[2], t + h * r[3]);
          arcs.lineTo(l + bw * r[4], t + h * r[5]);
        }
        float g = Math.max(1.4f, h * .05f);
        int gold = 0xFFFFE66B;
        // pendar
        stroke(c, main, accent, .22f * a, g * 6f);
        stroke(c, main, gold, .40f * a, g * 3.2f);
        stroke(c, br1, gold, .30f * a, g * 2.4f);
        stroke(c, br2, gold, .30f * a, g * 2.4f);
        // inti putih
        stroke(c, main, 0xFFFFFFFF, a, g * 1.25f);
        stroke(c, br1, 0xFFFFFFFF, .9f * a, g * .8f);
        stroke(c, br2, 0xFFFFFFFF, .9f * a, g * .8f);
        // percikan listrik di sekitar huruf
        stroke(c, arcs, gold, .75f * a, g * .7f);
      }
      c.restore();
    }

    static int alphaC(int col, float a) { return (col & 0x00FFFFFF) | (Math.max(0, Math.min(255, Math.round(a * 255))) << 24); }

    static int mix(int a, int b, float t) {
      int r = Math.round(Color.red(a) * (1 - t) + Color.red(b) * t);
      int g = Math.round(Color.green(a) * (1 - t) + Color.green(b) * t);
      int bl = Math.round(Color.blue(a) * (1 - t) + Color.blue(b) * t);
      return Color.rgb(r, g, bl);
    }
  }

  // ---------- ikon (digambar manual, kisi 24x24) ----------
  static final int PREV = 1, NEXT = 2, PLAY = 3, PAUSE = 4, STOP = 5, SEQ = 6, SHUF = 7, REP = 8, VOL = 9, MUTE = 10,
      PLUS = 11, TRASH = 12, CLOCK = 13, CLOSE = 14, OPEN = 15, POWER = 16, HEADSET = 17, BT = 18, SPEAKER = 19;

  static final class Ic extends View {
    int type;
    int color = Color.WHITE;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path = new Path();
    final RectF rf = new RectF();

    Ic(Context c, int type) {
      super(c);
      this.type = type;
    }

    void set(int type, int color) {
      if (this.type == type && this.color == color) return;
      this.type = type;
      this.color = color;
      invalidate();
    }

    private void line(Canvas c, float a, float b, float x, float y) { c.drawLine(a, b, x, y, p); }

    private void poly(Canvas c, boolean close, float... v) {
      path.reset();
      path.moveTo(v[0], v[1]);
      for (int i = 2; i + 1 < v.length; i += 2) path.lineTo(v[i], v[i + 1]);
      if (close) path.close();
      c.drawPath(path, p);
    }

    @Override
    protected void onDraw(Canvas c) {
      float s = Math.min(getWidth(), getHeight()) / 24f;
      c.save();
      c.translate((getWidth() - 24 * s) / 2f, (getHeight() - 24 * s) / 2f);
      c.scale(s, s);
      p.setColor(color);
      p.setStrokeWidth(2f);
      p.setStrokeCap(Paint.Cap.ROUND);
      p.setStrokeJoin(Paint.Join.ROUND);
      p.setStyle(Paint.Style.STROKE);
      switch (type) {
        case PREV:
          poly(c, true, 19, 20, 9, 12, 19, 4);
          line(c, 5, 5, 5, 19);
          break;
        case NEXT:
          poly(c, true, 5, 4, 15, 12, 5, 20);
          line(c, 19, 5, 19, 19);
          break;
        case PLAY:
          p.setStyle(Paint.Style.FILL);
          poly(c, true, 7, 3.5f, 20, 12, 7, 20.5f);
          break;
        case PAUSE:
          p.setStyle(Paint.Style.FILL);
          c.drawRect(6, 4, 10, 20, p);
          c.drawRect(14, 4, 18, 20, p);
          break;
        case STOP:
          p.setStyle(Paint.Style.FILL);
          c.drawRect(6, 6, 18, 18, p);
          break;
        case SEQ:
          line(c, 4, 12, 19, 12);
          poly(c, false, 14, 7, 19, 12, 14, 17);
          break;
        case SHUF:
          poly(c, false, 16, 3, 21, 3, 21, 8);
          line(c, 4, 20, 21, 3);
          poly(c, false, 21, 16, 21, 21, 16, 21);
          line(c, 15, 15, 21, 21);
          line(c, 4, 4, 9, 9);
          break;
        case REP:
          path.reset();
          path.moveTo(3, 11);
          path.lineTo(3, 10);
          path.quadTo(3, 6, 7, 6);
          path.lineTo(21, 6);
          c.drawPath(path, p);
          poly(c, false, 17, 2, 21, 6, 17, 10);
          path.reset();
          path.moveTo(21, 13);
          path.lineTo(21, 14);
          path.quadTo(21, 18, 17, 18);
          path.lineTo(3, 18);
          c.drawPath(path, p);
          poly(c, false, 7, 22, 3, 18, 7, 14);
          break;
        case VOL:
        case MUTE:
          poly(c, true, 11, 5, 6, 9, 2, 9, 2, 15, 6, 15, 11, 19);
          if (type == VOL) {
            rf.set(7, 8, 17, 16);
            c.drawArc(rf, -50, 100, false, p);
            rf.set(5, 3, 21, 21);
            c.drawArc(rf, -40, 80, false, p);
          } else {
            line(c, 16, 9, 22, 15);
            line(c, 22, 9, 16, 15);
          }
          break;
        case PLUS:
          line(c, 12, 5, 12, 19);
          line(c, 5, 12, 19, 12);
          break;
        case TRASH:
          line(c, 3, 6, 21, 6);
          poly(c, false, 19, 6, 18, 20, 6, 20, 5, 6);
          poly(c, false, 8, 6, 8, 4, 16, 4, 16, 6);
          line(c, 10, 11, 10, 17);
          line(c, 14, 11, 14, 17);
          break;
        case CLOCK:
          c.drawCircle(12, 13, 8, p);
          poly(c, false, 12, 9, 12, 13, 14, 15);
          line(c, 9, 2, 15, 2);
          break;
        case CLOSE:
          line(c, 6, 6, 18, 18);
          line(c, 18, 6, 6, 18);
          break;
        case OPEN:
          poly(c, false, 14, 4, 20, 4, 20, 10);
          line(c, 20, 4, 11, 13);
          poly(c, false, 10, 6, 5, 6, 5, 20, 18, 20, 18, 14);
          break;
        case POWER:
          p.setStrokeWidth(2.4f);
          line(c, 12, 3, 12, 12);
          rf.set(4, 4, 20, 20);
          c.drawArc(rf, -50, 280, false, p);
          break;
        case HEADSET:
          rf.set(3, 3, 21, 21);
          c.drawArc(rf, 180, 180, false, p);
          poly(c, false, 3, 12, 3, 18);
          poly(c, false, 21, 12, 21, 18);
          c.drawRect(3, 14, 7, 21, p);
          c.drawRect(17, 14, 21, 21, p);
          break;
        case BT:
          poly(c, false, 7, 7, 17, 17, 12, 22, 12, 2, 17, 7, 7, 17);
          break;
        case SPEAKER: // kotak speaker: tweeter kecil + woofer besar
          rf.set(5.5f, 2.5f, 18.5f, 21.5f);
          c.drawRoundRect(rf, 3f, 3f, p);
          c.drawCircle(12, 7.6f, 1.5f, p);
          c.drawCircle(12, 14.6f, 3.8f, p);
          break;
        default:
          break;
      }
      c.restore();
    }
  }


  /** Pil baterai kecil (garis luar + isi + angka), meniru batSvg() di halaman web. */
  static final class BatView extends View {
    int pct = -1;
    int color = Color.WHITE;
    final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF r = new RectF();

    BatView(Context c) { super(c); }

    void set(int pct, int color) {
      if (this.pct == pct && this.color == color) return;
      this.pct = pct;
      this.color = color;
      invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
      if (pct < 0) return;
      int p = Math.max(0, Math.min(100, pct));
      int col = p <= 20 ? 0xFFFF4D4D : color;
      float w = getWidth(), h = getHeight();
      float u = h / 14f; // kisi 28x14 seperti SVG
      float bodyW = 25f * u;
      bp.setStyle(Paint.Style.STROKE);
      bp.setStrokeWidth(1.5f * u);
      bp.setColor(col);
      r.set(.75f * u, .75f * u, .75f * u + 24f * u, .75f * u + 12.5f * u);
      c.drawRoundRect(r, 3.2f * u, 3.2f * u, bp);
      bp.setStyle(Paint.Style.FILL);
      bp.setColor(NativePanel.BoltX.alphaC(col, .28f));
      r.set(2.5f * u, 2.5f * u, 2.5f * u + 21f * u * p / 100f, 11.5f * u);
      if (r.width() > 0) c.drawRoundRect(r, 1.8f * u, 1.8f * u, bp);
      bp.setColor(col);
      r.set(25.8f * u, 4.5f * u, 28f * u, 9.5f * u);
      c.drawRoundRect(r, u, u, bp);
      bp.setTextAlign(Paint.Align.CENTER);
      bp.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
      bp.setTextSize((p >= 100 ? 8f : 10f) * u);
      c.drawText(String.valueOf(p), 13.25f * u, 10.4f * u, bp);
    }
  }

  /** Penanda keluaran suara di header: ikon speaker / headset, tanda Bluetooth, dan baterai perangkatnya.
   *  Saat petir menyambar, ikon ikut bercahaya dan disambar cabang petir. */
  static final class OutBadge extends LinearLayout {
    final Ic main, bt;
    final BatView bat;
    final float dp;
    int kind = -1, pct = -1, tx = Color.WHITE, accent = 0xFF5AA2FF;
    final Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG);

    OutBadge(Context c) {
      super(c);
      dp = c.getResources().getDisplayMetrics().density;
      setOrientation(HORIZONTAL);
      setGravity(Gravity.CENTER_VERTICAL);
      setWillNotDraw(false);
      setClipChildren(false);
      main = new Ic(c, SPEAKER);
      addView(main, new LinearLayout.LayoutParams(px(20), px(20)));
      bt = new Ic(c, BT);
      LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(px(13), px(13));
      lb.leftMargin = px(3);
      addView(bt, lb);
      bat = new BatView(c);
      LinearLayout.LayoutParams lt = new LinearLayout.LayoutParams(px(24), px(12));
      lt.leftMargin = px(5);
      addView(bat, lt);
      setVisibility(GONE);
    }

    private int px(float v) { return (int) (v * dp + .5f); }

    /** kind: 0 speaker HP, 1 headset kabel, 2 headset Bluetooth, 3 speaker Bluetooth. pct < 0: baterai tidak diketahui. */
    void show(int kind, int pct, int tx, int accent) {
      this.kind = kind; this.pct = pct; this.tx = tx; this.accent = accent;
      boolean isBt = kind >= 2;
      main.set(kind == 0 || kind == 3 ? SPEAKER : HEADSET, tx);
      bt.setVisibility(isBt ? VISIBLE : GONE);
      bt.set(BT, tx);
      bat.setVisibility(isBt && pct >= 0 ? VISIBLE : GONE);
      bat.set(pct, tx);
      setVisibility(VISIBLE);
    }

    /** Titik pusat ikon utama dalam koordinat induk (untuk ujung petir). */
    float iconCx() { return getLeft() + main.getLeft() + main.getWidth() / 2f; }
    float iconCy() { return getTop() + main.getTop() + main.getHeight() / 2f; }

    @Override
    protected void dispatchDraw(Canvas c) {
      float a = BoltX.power(BoltX.phase);
      float cx = main.getLeft() + main.getWidth() / 2f, cy = main.getTop() + main.getHeight() / 2f;
      if (a > 0f && getVisibility() == VISIBLE) { // cahaya di belakang ikon
        gp.setStyle(Paint.Style.FILL);
        gp.setColor(BoltX.alphaC(accent, .38f * a));
        c.drawCircle(cx, cy, px(14) * (.8f + .3f * a), gp);
        gp.setColor(BoltX.alphaC(0xFFFFFFFF, .35f * a));
        c.drawCircle(cx, cy, px(8) * (.8f + .3f * a), gp);
      }
      super.dispatchDraw(c);
      if (a > 0.02f && getVisibility() == VISIBLE) { // percikan listrik di sekitar ikon
        gp.setStyle(Paint.Style.STROKE);
        gp.setStrokeCap(Paint.Cap.ROUND);
        gp.setStrokeJoin(Paint.Join.ROUND);
        gp.setStrokeWidth(Math.max(1f, 1.1f * dp));
        gp.setColor(BoltX.alphaC(0xFFFFE66B, .85f * a));
        float r = px(13);
        for (int k = 0; k < 4; k++) {
          double an = k * Math.PI / 2 + .6 + (BoltX.phase * 40f % 1f);
          float x0 = cx + (float) Math.cos(an) * r * .7f, y0 = cy + (float) Math.sin(an) * r * .7f;
          float x1 = cx + (float) Math.cos(an + .35) * r * 1.05f, y1 = cy + (float) Math.sin(an + .35) * r * 1.05f;
          float x2 = cx + (float) Math.cos(an + .1) * r * 1.35f, y2 = cy + (float) Math.sin(an + .1) * r * 1.35f;
          c.drawLine(x0, y0, x1, y1, gp);
          c.drawLine(x1, y1, x2, y2, gp);
        }
      }
    }
  }

  /** Baris header: setelah anak-anaknya digambar, petir zigzag melompat dari huruf X di judul ke ikon keluaran. */
  final class HeadRow extends LinearLayout {
    final Path zz = new Path();
    final Paint zp = new Paint(Paint.ANTI_ALIAS_FLAG);

    HeadRow(Context c) { super(c); }

    @Override
    protected void dispatchDraw(Canvas c) {
      super.dispatchDraw(c);
      float a = BoltX.power(BoltX.phase);
      if (a <= 0.02f || badge == null || badge.getVisibility() != VISIBLE || title.getLayout() == null) return;
      android.text.Layout lay = title.getLayout();
      float x0 = title.getLeft() + title.getPaddingLeft() + (lay.getPrimaryHorizontal(4) + lay.getPrimaryHorizontal(5)) / 2f;
      float y0 = title.getTop() + title.getHeight() / 2f;
      float x1 = badge.iconCx() - d(9), y1 = badge.iconCy();
      if (x1 <= x0 + d(10)) return;
      zz.reset();
      zz.moveTo(x0 + d(5), y0);
      int n = 6;
      // lompatan zigzag; simpangan tetap per siklus supaya terlihat seperti satu sambaran
      int seed = (int) (BoltX.phase * 1000f) / 40;
      for (int k = 1; k < n; k++) {
        float t = k / (float) n;
        float jy = ((((seed + k) * 7919) % 11) - 5) / 5f * d(6);
        zz.lineTo(x0 + d(5) + (x1 - x0 - d(5)) * t, y0 + (y1 - y0) * t + jy);
      }
      zz.lineTo(x1, y1);
      zp.setStyle(Paint.Style.STROKE);
      zp.setStrokeCap(Paint.Cap.ROUND);
      zp.setStrokeJoin(Paint.Join.ROUND);
      float g = Math.max(1.4f, d(2) * .6f);
      zp.setColor(BoltX.alphaC(ac, .25f * a));
      zp.setStrokeWidth(g * 6f);
      c.drawPath(zz, zp);
      zp.setColor(BoltX.alphaC(0xFFFFE66B, .45f * a));
      zp.setStrokeWidth(g * 3.2f);
      c.drawPath(zz, zp);
      zp.setColor(BoltX.alphaC(0xFFFFFFFF, a));
      zp.setStrokeWidth(g * 1.2f);
      c.drawPath(zz, zp);
    }
  }

  // ---------- slider ----------
  interface BarListener {
    void onStart();
    void onChange(int v, boolean user);
    void onEnd(int v);
  }

  static final class Bar extends View {
    int max = 1, val = 0;
    boolean enabled = true, drag = false;
    int ac = 0xFF5AA2FF, ac2 = 0xFF2F6FD6, track = 0x2EFFFFFF, thumbCol = 0xFFFFFFFF;
    BarListener l;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rf = new RectF();
    final float dp;

    Bar(Context c) {
      super(c);
      dp = c.getResources().getDisplayMetrics().density;
    }

    void setMaxVal(int m) {
      max = Math.max(1, m);
      if (val > max) val = max;
      invalidate();
    }

    void setVal(int v) {
      if (drag) return;
      v = Math.max(0, Math.min(max, v));
      if (v == val) return;
      val = v;
      invalidate();
    }

    private int fromX(float x) {
      float pad = 9 * dp, w = Math.max(1f, getWidth() - 2 * pad);
      float f = Math.max(0f, Math.min(1f, (x - pad) / w));
      return Math.round(f * max);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
      if (!enabled) return true;
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          getParent().requestDisallowInterceptTouchEvent(true);
          drag = true;
          if (l != null) l.onStart();
          val = fromX(e.getX());
          if (l != null) l.onChange(val, true);
          invalidate();
          return true;
        case MotionEvent.ACTION_MOVE:
          if (!drag) return true;
          val = fromX(e.getX());
          if (l != null) l.onChange(val, true);
          invalidate();
          return true;
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          if (!drag) return true;
          drag = false;
          if (l != null) l.onEnd(val);
          invalidate();
          return true;
        default:
          return true;
      }
    }

    @Override
    protected void onDraw(Canvas c) {
      float pad = 9 * dp, h = 6 * dp, cy = getHeight() / 2f, w = getWidth() - 2 * pad;
      if (w <= 0) return;
      p.setShader(null);
      p.setStyle(Paint.Style.FILL);
      p.setColor(enabled ? track : (track & 0x00FFFFFF) | 0x14000000);
      rf.set(pad, cy - h / 2, pad + w, cy + h / 2);
      c.drawRoundRect(rf, h / 2, h / 2, p);
      float f = max > 0 ? Math.max(0f, Math.min(1f, val / (float) max)) : 0f;
      if (f > 0f && enabled) {
        p.setShader(new android.graphics.LinearGradient(pad, 0, pad + w, 0, ac2, ac, android.graphics.Shader.TileMode.CLAMP));
        rf.set(pad, cy - h / 2, pad + w * f, cy + h / 2);
        c.drawRoundRect(rf, h / 2, h / 2, p);
        p.setShader(null);
      }
      if (enabled) {
        p.setColor(thumbCol);
        c.drawCircle(pad + w * f, cy, (drag ? 9.5f : 8f) * dp, p);
      }
    }
  }

  // ---------- model ----------
  private final Host host;
  private final float dp;
  private final LinearLayout col;
  private final LinearLayout head, timeRow, ctl, volRow, plHead, findRow, addRow;
  private final TextView title, tNow, tCur, tDur, tCount, tPl, tLoad, tHint, tCredit, tSleep;
  private final OutBadge badge;
  private final Ic icOpen, icPower, icPrev, icTog, icNext, icStop, icMode, icMute, icSleep, icAdd, icClear;
  private final View bPrev, bTog, bNext, bStop, bMode, bMute, bSleep, bAdd, bClear, bOpen, bPower;
  private final TextView tAdd, tClear;
  private final Bar seek, volume;
  private final EditText find;
  private final ListView list;
  private final Adapter adapter = new Adapter();
  private FrameLayout askLayer;
  private final ImageView logoView;   // logo klub di header (Pro), sama dengan yang ada di kaset
  private String logoSrc = "";
  private String lastLogo = "";    // data logo terakhir (JSON boleh tidak mengirim ulang kalau tidak berubah)
  private boolean inApp = false;

  private final ArrayList<String> songs = new ArrayList<String>();
  private final ArrayList<Integer> shown = new ArrayList<Integer>(); // indeks asli lagu yang lolos filter
  private int curIdx = -1;
  private String songsKey = "";
  private boolean typing = false, seeking = false, volDrag = false, en = false, glass = false, listInit = false;
  private long listTouchT = 0;
  private int lastDur = 0, holdV = -1;
  private long holdUntil = 0;
  private String curSong = "";
  private int bgo = 0, tx = 0xFFFFFFFF, ac = 0xFF5AA2FF, ac2 = 0xFF2F6FD6, bg = 0xFF18233B, line = 0x3DFFFFFF, inp = 0x24FFFFFF, mut = 0xB3FFFFFF;
  private final GradientDrawable bgDraw = new GradientDrawable();

  NativePanel(Context ctx, Host h) {
    super(ctx);
    host = h;
    dp = ctx.getResources().getDisplayMetrics().density;
    setFocusable(true);
    setFocusableInTouchMode(true);

    col = new LinearLayout(ctx);
    col.setOrientation(LinearLayout.VERTICAL);
    col.setPadding(d(14), d(12), d(14), d(12));
    addView(col, new FrameLayout.LayoutParams(-1, -1));

    // header
    head = new HeadRow(ctx);
    head.setOrientation(LinearLayout.HORIZONTAL);
    head.setGravity(Gravity.CENTER_VERTICAL);
    logoView = new ImageView(ctx);
    logoView.setScaleType(ImageView.ScaleType.FIT_CENTER);
    logoView.setVisibility(GONE);
    LinearLayout.LayoutParams llg = new LinearLayout.LayoutParams(d(36), d(36));
    llg.rightMargin = d(8);
    head.addView(logoView, llg);
    title = new TextView(ctx);
    title.setTextSize(19);
    title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    title.setSingleLine(true);
    title.setPadding(d(11), d(6), d(11), d(6));
    head.addView(title, new LinearLayout.LayoutParams(-2, -2));
    badge = new OutBadge(ctx);
    LinearLayout.LayoutParams lo = new LinearLayout.LayoutParams(-2, -2);
    lo.leftMargin = d(8);
    head.addView(badge, lo);
    View sp = new View(ctx);
    head.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
    icOpen = new Ic(ctx, OPEN);
    bOpen = round(icOpen, d(36));
    LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(d(36), d(36));
    lb.rightMargin = d(8);
    head.addView(bOpen, lb);
    icPower = new Ic(ctx, POWER);
    bPower = round(icPower, d(36));
    head.addView(bPower, new LinearLayout.LayoutParams(d(36), d(36)));
    col.addView(head, new LinearLayout.LayoutParams(-1, -2));

    tNow = new TextView(ctx);
    tNow.setTextSize(14);
    tNow.setSingleLine(true);
    tNow.setEllipsize(TextUtils.TruncateAt.MARQUEE);
    tNow.setMarqueeRepeatLimit(-1);
    tNow.setSelected(true);
    LinearLayout.LayoutParams ln = new LinearLayout.LayoutParams(-1, -2);
    ln.topMargin = d(8);
    col.addView(tNow, ln);

    // waktu + seekbar
    timeRow = new LinearLayout(ctx);
    timeRow.setOrientation(LinearLayout.HORIZONTAL);
    timeRow.setGravity(Gravity.CENTER_VERTICAL);
    tCur = new TextView(ctx);
    tCur.setTextSize(12);
    tDur = new TextView(ctx);
    tDur.setTextSize(12);
    seek = new Bar(ctx);
    timeRow.addView(tCur, new LinearLayout.LayoutParams(-2, -2));
    timeRow.addView(seek, new LinearLayout.LayoutParams(0, d(28), 1f));
    timeRow.addView(tDur, new LinearLayout.LayoutParams(-2, -2));
    LinearLayout.LayoutParams lt = new LinearLayout.LayoutParams(-1, -2);
    lt.topMargin = d(6);
    col.addView(timeRow, lt);

    // kontrol
    ctl = new LinearLayout(ctx);
    ctl.setOrientation(LinearLayout.HORIZONTAL);
    ctl.setGravity(Gravity.CENTER);
    icPrev = new Ic(ctx, PREV);
    icTog = new Ic(ctx, PAUSE);
    icNext = new Ic(ctx, NEXT);
    icStop = new Ic(ctx, STOP);
    icMode = new Ic(ctx, SEQ);
    bPrev = round(icPrev, d(44));
    bTog = round(icTog, d(44));
    bNext = round(icNext, d(44));
    bStop = round(icStop, d(44));
    bMode = round(icMode, d(44));
    View[] bs = {bPrev, bTog, bNext, bStop, bMode};
    for (int i = 0; i < bs.length; i++) {
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, d(44), 1f);
      lp.leftMargin = i == 0 ? 0 : d(6);
      ctl.addView(bs[i], lp);
    }
    LinearLayout.LayoutParams lc = new LinearLayout.LayoutParams(-1, -2);
    lc.topMargin = d(6);
    col.addView(ctl, lc);

    // volume
    volRow = new LinearLayout(ctx);
    volRow.setOrientation(LinearLayout.HORIZONTAL);
    volRow.setGravity(Gravity.CENTER_VERTICAL);
    icMute = new Ic(ctx, VOL);
    bMute = round(icMute, d(36));
    volume = new Bar(ctx);
    volume.max = 100;
    volRow.addView(bMute, new LinearLayout.LayoutParams(d(36), d(36)));
    volRow.addView(volume, new LinearLayout.LayoutParams(0, d(28), 1f));
    LinearLayout.LayoutParams lv = new LinearLayout.LayoutParams(-1, -2);
    lv.topMargin = d(8);
    col.addView(volRow, lv);

    // header playlist
    plHead = new LinearLayout(ctx);
    plHead.setOrientation(LinearLayout.HORIZONTAL);
    plHead.setGravity(Gravity.CENTER_VERTICAL);
    tPl = new TextView(ctx);
    tPl.setTextSize(14);
    tPl.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    tCount = new TextView(ctx);
    tCount.setTextSize(12);
    plHead.addView(tPl, new LinearLayout.LayoutParams(0, -2, 1f));
    plHead.addView(tCount, new LinearLayout.LayoutParams(-2, -2));
    LinearLayout.LayoutParams lph = new LinearLayout.LayoutParams(-1, -2);
    lph.topMargin = d(12);
    col.addView(plHead, lph);

    // cari + timer tidur
    findRow = new LinearLayout(ctx);
    findRow.setOrientation(LinearLayout.HORIZONTAL);
    findRow.setGravity(Gravity.CENTER_VERTICAL);
    find = new EditText(ctx);
    find.setSingleLine(true);
    find.setTextSize(14);
    find.setInputType(InputType.TYPE_CLASS_TEXT);
    find.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
    find.setPadding(d(12), 0, d(12), 0);
    find.setGravity(Gravity.CENTER_VERTICAL);
    bSleep = new LinearLayout(ctx);
    ((LinearLayout) bSleep).setOrientation(LinearLayout.HORIZONTAL);
    ((LinearLayout) bSleep).setGravity(Gravity.CENTER);
    icSleep = new Ic(ctx, CLOCK);
    tSleep = new TextView(ctx);
    tSleep.setTextSize(12);
    ((LinearLayout) bSleep).addView(icSleep, new LinearLayout.LayoutParams(d(16), d(16)));
    LinearLayout.LayoutParams lsl = new LinearLayout.LayoutParams(-2, -2);
    lsl.leftMargin = d(4);
    ((LinearLayout) bSleep).addView(tSleep, lsl);
    bSleep.setPadding(d(10), 0, d(10), 0);
    findRow.addView(find, new LinearLayout.LayoutParams(0, d(38), 1f));
    LinearLayout.LayoutParams lsb = new LinearLayout.LayoutParams(-2, d(38));
    lsb.leftMargin = d(8);
    findRow.addView(bSleep, lsb);
    LinearLayout.LayoutParams lf = new LinearLayout.LayoutParams(-1, -2);
    lf.topMargin = d(8);
    col.addView(findRow, lf);

    // daftar lagu
    list = new ListView(ctx);
    list.setDivider(null);
    list.setDividerHeight(0);
    list.setSelector(new ColorDrawable(0));
    list.setOverScrollMode(View.OVER_SCROLL_NEVER);
    list.setVerticalScrollBarEnabled(false);
    list.setAdapter(adapter);
    list.setOnTouchListener(new View.OnTouchListener() {
      public boolean onTouch(View v, MotionEvent e) {
        listTouchT = System.currentTimeMillis();
        return false;
      }
    });
    LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, 0, 1f); // tinggi daftar mengisi sisa jendela
    ll.topMargin = d(6);
    col.addView(list, ll);

    // tambah / kosongkan
    addRow = new LinearLayout(ctx);
    addRow.setOrientation(LinearLayout.HORIZONTAL);
    icAdd = new Ic(ctx, PLUS);
    icClear = new Ic(ctx, TRASH);
    tAdd = new TextView(ctx);
    tAdd.setTextSize(13);
    tAdd.setSingleLine(true);
    tAdd.setEllipsize(TextUtils.TruncateAt.END);
    tClear = new TextView(ctx);
    tClear.setTextSize(13);
    tClear.setSingleLine(true);
    bAdd = labelButton(icAdd, tAdd);
    bClear = labelButton(icClear, tClear);
    addRow.addView(bAdd, new LinearLayout.LayoutParams(0, d(40), 1.6f));
    LinearLayout.LayoutParams lcl = new LinearLayout.LayoutParams(0, d(40), 1f);
    lcl.leftMargin = d(6);
    addRow.addView(bClear, lcl);
    LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(-1, -2);
    la.topMargin = d(8);
    col.addView(addRow, la);

    tLoad = new TextView(ctx);
    tLoad.setTextSize(12);
    tLoad.setVisibility(GONE);
    LinearLayout.LayoutParams lld = new LinearLayout.LayoutParams(-1, -2);
    lld.topMargin = d(6);
    col.addView(tLoad, lld);

    tHint = new TextView(ctx);
    tHint.setTextSize(11.5f);
    LinearLayout.LayoutParams lh = new LinearLayout.LayoutParams(-1, -2);
    lh.topMargin = d(6);
    col.addView(tHint, lh);

    tCredit = new TextView(ctx);
    tCredit.setTextSize(12);
    tCredit.setPadding(0, d(10), 0, d(10));
    tCredit.setClipToOutline(false);
    col.setClipChildren(true);
    col.setClipToPadding(true);
    tCredit.setGravity(Gravity.CENTER);
    LinearLayout.LayoutParams lcr = new LinearLayout.LayoutParams(-1, -2);
    lcr.topMargin = d(8);
    col.addView(tCredit, lcr);

    wire();
    paint();
  }

  private int d(int v) { return (int) (v * dp + .5f); }

  /** Dipakai AppPanel: panel ditempel di atas WebView aplikasi (bukan jendela melayang). */
  void setInApp(boolean on) {
    inApp = on;
    bOpen.setVisibility(on ? GONE : VISIBLE);
    setElevation(on && !glass ? d(10) : 0);
    paint();
  }

  private View round(Ic ic, int size) {
    FrameLayout f = new FrameLayout(getContext());
    f.addView(ic, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
    ic.setPadding(0, 0, 0, 0);
    f.setClickable(true);
    f.setTag(ic);
    return f;
  }

  private View labelButton(Ic ic, TextView t) {
    LinearLayout l = new LinearLayout(getContext());
    l.setOrientation(LinearLayout.HORIZONTAL);
    l.setGravity(Gravity.CENTER);
    l.setClickable(true);
    l.addView(ic, new LinearLayout.LayoutParams(d(16), d(16)));
    LinearLayout.LayoutParams lt = new LinearLayout.LayoutParams(-2, -2);
    lt.leftMargin = d(6);
    l.addView(t, lt);
    return l;
  }

  private GradientDrawable fill(int color, int radiusDp, int strokeColor) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(color);
    g.setCornerRadius(d(radiusDp));
    if (strokeColor != 0) g.setStroke(Math.max(1, d(1)), strokeColor);
    return g;
  }

  private static int alpha(int c, float a) {
    return (c & 0x00FFFFFF) | (Math.max(0, Math.min(255, Math.round(a * 255))) << 24);
  }

  // ---------- tampilan ----------
  private void paint() {
    // di luar aplikasi (melayang di atas layar lain) latar harus pekat, supaya ikon/wallpaper di belakang tidak tembus
    bgDraw.setColor(!inApp && glass && bgo != 0 ? (bgo | 0xFF000000) : bg);
    bgDraw.setCornerRadius(d(14));
    if (glass) bgDraw.setStroke(Math.max(1, d(1)), 0x29FFFFFF); else bgDraw.setStroke(0, 0);
    setBackground(bgDraw);
    if (inApp) setElevation(glass ? 0 : d(10));
    title.setTextColor(tx);
    title.setBackground(fill(0, 8, ac));
    refreshTitle();
    int btn = alpha(tx, .12f);
    for (View v : new View[]{bPrev, bNext, bStop, bMode, bMute, bOpen}) v.setBackground(fill(btn, 22, 0));
    bTog.setBackground(fill(ac2, 22, 0));
    bPower.setBackground(fill(0x24FF5A5A, 18, 0x99FF7A7A));
    bOpen.setBackground(fill(alpha(tx, .12f), 18, 0));
    bSleep.setBackground(fill(inp, 10, 0));
    bAdd.setBackground(fill(inp, 10, 0));
    bClear.setBackground(fill(inp, 10, 0));
    find.setBackground(fill(inp, 10, 0));
    find.setTextColor(tx);
    find.setHintTextColor(mut);
    tNow.setTextColor(tx);
    tCur.setTextColor(mut);
    tDur.setTextColor(mut);
    tPl.setTextColor(tx);
    tCount.setTextColor(mut);
    tSleep.setTextColor(tx);
    tAdd.setTextColor(tx);
    tClear.setTextColor(tx);
    tLoad.setTextColor(mut);
    tHint.setTextColor(mut);
    tCredit.setTextColor(alpha(mut, .75f));
    refreshCredit();
    seek.ac = ac; seek.ac2 = ac2; seek.track = alpha(tx, .18f); seek.thumbCol = tx;
    volume.ac = ac; volume.ac2 = ac2; volume.track = alpha(tx, .18f); volume.thumbCol = tx;
    if (badge.kind >= 0) badge.show(badge.kind, badge.pct, tx, ac);
    icOpen.set(OPEN, Color.WHITE);
    icPower.set(POWER, 0xFFFF8A8A);
    icPrev.set(PREV, tx);
    icNext.set(NEXT, tx);
    icStop.set(STOP, tx);
    icTog.set(icTog.type, Color.WHITE);
    icAdd.set(PLUS, tx);
    icClear.set(TRASH, tx);
    adapter.notifyDataSetChanged();
  }

  // ---------- kedipan petir di footer (tiap ~5 dtk, singkat; mati kalau animasi HP dimatikan) ----------
  private android.animation.ValueAnimator boltAnim;
  private final Runnable boltRun = new Runnable() {
    public void run() {
      try {
        float k = android.provider.Settings.Global.getFloat(getContext().getContentResolver(),
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        if (k <= 0f) { BoltX.phase = -1f; postDelayed(this, 5000); return; }
        boltAnim = android.animation.ValueAnimator.ofFloat(.84f, .95f);
        boltAnim.setDuration(Math.round(700 * k));
        boltAnim.setInterpolator(new android.view.animation.LinearInterpolator());
        boltAnim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
          public void onAnimationUpdate(android.animation.ValueAnimator va) {
            BoltX.phase = (Float) va.getAnimatedValue();
            tCredit.invalidate();
            title.invalidate();
            head.invalidate();
          }
        });
        boltAnim.addListener(new android.animation.AnimatorListenerAdapter() {
          public void onAnimationEnd(android.animation.Animator an) { BoltX.phase = -1f; tCredit.invalidate(); title.invalidate(); head.invalidate(); }
        });
        boltAnim.start();
      } catch (Throwable t) {}
      postDelayed(this, 5000);
    }
  };

  @Override
  protected void onAttachedToWindow() {
    super.onAttachedToWindow();
    removeCallbacks(boltRun);
    postDelayed(boltRun, 1500);
  }

  @Override
  protected void onDetachedFromWindow() {
    removeCallbacks(boltRun);
    try { if (boltAnim != null) boltAnim.cancel(); } catch (Throwable t) {}
    BoltX.phase = -1f;
    super.onDetachedFromWindow();
  }

  private void refreshTitle() {
    android.text.SpannableStringBuilder s = new android.text.SpannableStringBuilder("KeeyX Musik");
    s.setSpan(new android.text.style.ForegroundColorSpan(tx), 0, 4, 0);
    s.setSpan(new android.text.style.ForegroundColorSpan(ac), 4, 5, 0);
    s.setSpan(new android.text.style.ForegroundColorSpan(tx), 6, 11, 0);
    s.setSpan(new BoltX(ac, 1.25f), 4, 5, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    title.setText(s);
  }

  private void refreshCredit() {
    android.text.SpannableStringBuilder s = new android.text.SpannableStringBuilder("Designed by KeeyX");
    int k = "Designed by ".length();
    s.setSpan(new android.text.style.ForegroundColorSpan(alpha(mut, .75f)), 0, k, 0);
    s.setSpan(new android.text.style.ForegroundColorSpan(tx), k, k + 4, 0);
    s.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), k, k + 5, 0);
    s.setSpan(new BoltX(ac, 2.3f), k + 4, k + 5, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    tCredit.setText(s);
  }

  private void applyTypingLayout() {
    int vis = typing ? GONE : VISIBLE;
    head.setVisibility(vis);
    tNow.setVisibility(vis);
    timeRow.setVisibility(vis);
    ctl.setVisibility(vis);
    volRow.setVisibility(vis);
    addRow.setVisibility(vis);
    tHint.setVisibility(typing || tHint.length() == 0 ? GONE : VISIBLE);
    tCredit.setVisibility(vis);
    LinearLayout.LayoutParams lph = (LinearLayout.LayoutParams) plHead.getLayoutParams();
    lph.topMargin = typing ? 0 : d(12);
    plHead.setLayoutParams(lph);
  }

  private int listHeight() {
    return Math.min(d(typing ? 240 : 200), Math.max(d(40), shown.size() * d(40)));
  }

  // tinggi isi yang diinginkan (px), dilaporkan ke jendela
  int desiredHeight(int widthPx) {
    int wspec = MeasureSpec.makeMeasureSpec(widthPx - col.getPaddingLeft() - col.getPaddingRight(), MeasureSpec.EXACTLY);
    int hspec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
    int total = col.getPaddingTop() + col.getPaddingBottom();
    for (int i = 0; i < col.getChildCount(); i++) {
      View c = col.getChildAt(i);
      if (c.getVisibility() == GONE) continue;
      LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) c.getLayoutParams();
      int h;
      if (c == list) {
        h = listHeight();
      } else {
        c.measure(wspec, hspec);
        h = c.getMeasuredHeight();
      }
      total += h + lp.topMargin + lp.bottomMargin;
    }
    return total;
  }

  void report() {
    post(new Runnable() {
      public void run() {
        int w = getWidth() > 0 ? getWidth() : (getLayoutParams() != null ? getLayoutParams().width : 0);
        if (w <= 0) return;
        host.size(desiredHeight(w));
      }
    });
  }

  // ---------- interaksi ----------
  private void click(View v, final Runnable r) {
    v.setOnClickListener(new View.OnClickListener() {
      public void onClick(View x) { r.run(); }
    });
  }

  private void wire() {
    click(bOpen, new Runnable() { public void run() { host.openApp(); } });
    click(bPower, new Runnable() {
      public void run() {
        ask(en ? "Stop the music, shut down all app processes and exit? Unsaved changes will be lost."
            : "Matikan musik dan semua proses aplikasi, lalu keluar? Perubahan yang belum disimpan akan hilang.",
            en ? "Exit" : "Keluar", new Runnable() { public void run() { host.power(); } });
      }
    });
    click(bPrev, new Runnable() { public void run() { host.cmd("muPrev"); } });
    click(bTog, new Runnable() { public void run() { host.cmd("muToggle"); } });
    click(bNext, new Runnable() { public void run() { host.cmd("muNext"); } });
    click(bStop, new Runnable() { public void run() { host.cmd("muStop"); } });
    click(bMode, new Runnable() { public void run() { host.cmd("muMode"); } });
    click(bMute, new Runnable() { public void run() { host.cmd("muMute"); } });
    click(bSleep, new Runnable() { public void run() { host.cmd("muSleep"); } });
    click(bAdd, new Runnable() { public void run() { host.add(); } });
    click(bClear, new Runnable() {
      public void run() {
        ask(en ? "Clear the playlist? All " + songs.size() + " songs will be removed and cannot be restored."
            : "Kosongkan playlist? Semua " + songs.size() + " lagu akan dihapus dan tidak bisa dikembalikan.",
            en ? "Delete" : "Hapus", new Runnable() { public void run() { host.cmd("clear"); } });
      }
    });

    seek.l = new BarListener() {
      public void onStart() { seeking = true; }
      public void onChange(int v, boolean user) { tCur.setText(clock(v)); }
      public void onEnd(int v) {
        seeking = false;
        holdV = v;
        holdUntil = System.currentTimeMillis() + 1500;
        host.cmd("seek:" + v);
      }
    };
    volume.l = new BarListener() {
      public void onStart() { volDrag = true; }
      public void onChange(int v, boolean user) { if (user) host.cmd("vol:" + Math.max(1, v)); }
      public void onEnd(int v) { volDrag = false; }
    };

    list.setOnItemClickListener(null);

    find.setOnFocusChangeListener(new View.OnFocusChangeListener() {
      public void onFocusChange(View v, boolean has) {
        if (has) { if (!typing) typeOn(); }
        else postDelayed(new Runnable() { public void run() { if (typing && !find.hasFocus()) typeOff(); } }, 300);
      }
    });
    find.setOnClickListener(new View.OnClickListener() {
      public void onClick(View v) { if (!typing) typeOn(); }
    });
    find.setOnEditorActionListener(new TextView.OnEditorActionListener() {
      public boolean onEditorAction(TextView v, int a, KeyEvent e) {
        find.clearFocus();
        return true;
      }
    });
    find.addTextChangedListener(new TextWatcher() {
      public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
      public void onTextChanged(CharSequence s, int a, int b, int c) {}
      public void afterTextChanged(Editable e) {
        refilter();
        if (typing) report();
      }
    });
  }

  void typeOn() {
    if (typing) return;
    host.swap(new Runnable() {
      public void run() {
        typing = true;
        applyTypingLayout();
        host.typing(true);
        report();
      }
    }, 120, 310);
  }

  void typeOff() {
    if (!typing) return;
    host.swap(new Runnable() {
      public void run() {
        typing = false;
        find.setText("");
        find.clearFocus();
        host.typing(false);
        refilter();
        applyTypingLayout();
        report();
      }
    }, 90, 240);
  }

  // dipanggil layanan saat popup perlu keluar dari mode cari tanpa transisi (geser piringan, tutup)
  void typeReset() {
    typing = false;
    find.setText("");
    find.clearFocus();
    applyTypingLayout();
  }

  void showKeyboard() {
    find.requestFocus();
    try {
      ((InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(find, 0);
    } catch (Throwable t) {}
  }

  boolean isTyping() { return typing; }

  @Override
  public boolean dispatchKeyEventPreIme(KeyEvent e) {
    if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
      if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) {
        if (askLayer != null) closeAsk(); else host.close();
      }
      return true;
    }
    return super.dispatchKeyEventPreIme(e);
  }

  // ---------- dialog konfirmasi ----------
  private void ask(String msg, String yesLabel, final Runnable yes) {
    closeAsk();
    askLayer = new FrameLayout(getContext());
    askLayer.setBackgroundColor(glass ? 0x33000000 : 0x99000000);
    askLayer.setClickable(true);
    click(askLayer, new Runnable() { public void run() { closeAsk(); } });
    LinearLayout card = new LinearLayout(getContext());
    card.setOrientation(LinearLayout.VERTICAL);
    card.setPadding(d(14), d(14), d(14), d(14));
    card.setBackground(fill(bg | 0xFF000000, 14, 0x3DFFFFFF));
    card.setClickable(true);
    TextView t = new TextView(getContext());
    t.setText(msg);
    t.setTextColor(tx);
    t.setTextSize(14);
    card.addView(t, new LinearLayout.LayoutParams(-1, -2));
    LinearLayout row = new LinearLayout(getContext());
    row.setOrientation(LinearLayout.HORIZONTAL);
    TextView no = btnText(en ? "Cancel" : "Batal", inp, tx);
    TextView ok = btnText(yesLabel, 0xFFC0392B, Color.WHITE);
    click(no, new Runnable() { public void run() { closeAsk(); } });
    click(ok, new Runnable() {
      public void run() {
        closeAsk();
        yes.run();
      }
    });
    LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, d(40), 1f);
    LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(0, d(40), 1f);
    b.leftMargin = d(8);
    row.addView(no, a);
    row.addView(ok, b);
    LinearLayout.LayoutParams lr = new LinearLayout.LayoutParams(-1, -2);
    lr.topMargin = d(12);
    card.addView(row, lr);
    FrameLayout.LayoutParams lc = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
    lc.leftMargin = lc.rightMargin = d(16);
    askLayer.addView(card, lc);
    addView(askLayer, new FrameLayout.LayoutParams(-1, -1));
    askLayer.setAlpha(0f);
    askLayer.animate().alpha(1f).setDuration(140).start();
  }

  private TextView btnText(String s, int bgc, int fg) {
    TextView t = new TextView(getContext());
    t.setText(s);
    t.setTextColor(fg);
    t.setTextSize(14);
    t.setGravity(Gravity.CENTER);
    t.setBackground(fill(bgc, 10, 0));
    t.setClickable(true);
    return t;
  }

  private void closeAsk() {
    if (askLayer == null) return;
    removeView(askLayer);
    askLayer = null;
  }

  // ---------- data ----------
  private static String clock(int t) {
    t = Math.max(0, t);
    return (t / 60) + ":" + (t % 60 < 10 ? "0" : "") + (t % 60);
  }

  static int color(String s, int def) {
    if (s == null) return def;
    s = s.trim();
    try {
      if (s.startsWith("#")) return Color.parseColor(s);
      int i = s.indexOf('(');
      if (i < 0) return def;
      String in = s.substring(i + 1, s.indexOf(')')).replace(",", " ").replace("/", " ").trim();
      String[] p = in.split("\\s+");
      if (s.startsWith("color(")) { // color(srgb r g b / a) dengan nilai 0..1
        float[] v = new float[4];
        v[3] = 1f;
        int k = 0;
        for (String q : p) {
          if (q.equals("srgb") || q.equals("display-p3")) continue;
          if (k < 4) v[k++] = Float.parseFloat(q.replace("%", ""));
        }
        return Color.argb(Math.round(v[3] * 255), Math.round(v[0] * 255), Math.round(v[1] * 255), Math.round(v[2] * 255));
      }
      int r = Math.round(Float.parseFloat(p[0])), g = Math.round(Float.parseFloat(p[1])), b = Math.round(Float.parseFloat(p[2]));
      float a = p.length > 3 ? Float.parseFloat(p[3]) : 1f;
      return Color.argb(Math.round(a * 255), r, g, b);
    } catch (Throwable t) {
      return def;
    }
  }

  void update(String json) {
    try {
      JSONObject o = new JSONObject(json);
      JSONObject m = o.optJSONObject("pm");
      if (m == null) return;
      en = o.optBoolean("en", false);
      glass = m.optBoolean("glass", false);
      JSONObject pal = m.optJSONObject("pal");
      boolean repaint = false;
      if (pal != null) {
        int ntx = color(pal.optString("tx"), tx), nac = color(pal.optString("ac"), ac), nac2 = color(pal.optString("ac2"), ac2),
            nbg = color(pal.optString("bg"), bg), nbo = color(pal.optString("bgo"), 0), nin = color(pal.optString("inp"), inp), nmu = color(pal.optString("mut"), mut);
        if (ntx != tx || nac != ac || nac2 != ac2 || nbg != bg || nbo != bgo || nin != inp || nmu != mut) repaint = true;
        bgo = nbo;
        tx = ntx; ac = nac; ac2 = nac2; bg = nbg; inp = nin; mut = nmu;
      }
      if (repaint || bgDraw.getCornerRadius() == 0f) paint();

      String ls = o.has("dlogo") ? o.optString("dlogo", "") : lastLogo;
      lastLogo = ls;
      if (ls.length() == 0) {
        logoView.setVisibility(GONE);
        logoView.setImageDrawable(null);
        logoSrc = "";
        title.setTextSize(19);
      } else {
        if (!ls.equals(logoSrc)) {
          int k = ls.indexOf(',');
          byte[] lb = android.util.Base64.decode(k >= 0 ? ls.substring(k + 1) : ls, android.util.Base64.DEFAULT);
          android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeByteArray(lb, 0, lb.length);
          if (bm != null) { logoView.setImageBitmap(bm); logoSrc = ls; }
        }
        boolean ok = logoSrc.equals(ls);
        logoView.setVisibility(ok ? VISIBLE : GONE);
        title.setTextSize(ok ? 17 : 19);
      }
      tNow.setText(m.optString("now"));
      tPl.setText(m.optString("plTx", "Playlist"));
      tCount.setText(m.optString("count"));
      tAdd.setText(m.optString("addTx"));
      tClear.setText(m.optString("clearTx"));
      find.setHint(m.optString("findPh", "Cari lagu…"));
      refreshCredit();

      enable(bPrev, m.optBoolean("prevEn"), icPrev);
      enable(bNext, m.optBoolean("nextEn"), icNext);
      enable(bTog, m.optBoolean("togEn"), icTog);
      enable(bStop, m.optBoolean("stopEn"), icStop);
      enable(bClear, m.optBoolean("clearEn"), null);
      icTog.set(m.optBoolean("play") ? PAUSE : PLAY, Color.WHITE);
      String md = m.optString("mode", "seq");
      icMode.set("shuf".equals(md) ? SHUF : "rep".equals(md) ? REP : SEQ, "seq".equals(md) ? tx : ac);
      boolean mute = m.optBoolean("mute");
      icMute.set(mute ? MUTE : VOL, mute ? ac : tx);
      boolean sl = m.optBoolean("sleepOn");
      tSleep.setText(m.optString("sleep"));
      tSleep.setTextColor(sl ? ac : tx);
      icSleep.set(CLOCK, sl ? ac : tx);

      seek.enabled = m.optBoolean("seekEn");
      seek.invalidate();
      if (!volDrag) { volume.val = Math.max(1, m.optInt("vol", 50)); volume.invalidate(); }

      badge.show(Math.max(0, Math.min(3, m.optInt("out", 0))), m.optInt("outb", -1), tx, ac);

      boolean loading = m.optBoolean("loading");
      tLoad.setVisibility(loading ? VISIBLE : GONE);
      tLoad.setText(m.optString("loadTx"));
      String hint = m.optString("hint");
      tHint.setText(hint);
      tHint.setVisibility(typing || hint.length() == 0 ? GONE : VISIBLE);
      tHint.setTextColor(m.optBoolean("hintWarn") ? ac : mut);

      JSONArray sg = m.optJSONArray("songs");
      ArrayList<String> ns = new ArrayList<String>();
      StringBuilder key = new StringBuilder();
      if (sg != null) for (int i = 0; i < sg.length(); i++) { String n = sg.optString(i); ns.add(n); key.append(n).append('\u0001'); }
      int nc = m.optInt("cur", -1);
      boolean changedList = !key.toString().equals(songsKey);
      boolean curChanged = nc != curIdx;
      songs.clear();
      songs.addAll(ns);
      songsKey = key.toString();
      curIdx = nc;
      if (changedList || curChanged) {
        refilter();
        if (!typing && (!listInit || curChanged) && System.currentTimeMillis() - listTouchT > 1500) {
          scrollToCurrent();
          listInit = true;
        }
      }
      if (!typing) applyTypingLayout();
      report();
    } catch (Throwable t) {}
  }

  private void enable(View v, boolean on, Ic ic) {
    v.setEnabled(on);
    v.setClickable(on);
    v.setAlpha(on ? 1f : .4f);
  }

  void setTime(int cur, int dur) {
    lastDur = dur;
    if (!seeking) {
      seek.setMaxVal(dur > 0 ? dur : 1);
      tDur.setText(clock(dur));
      if (holdV >= 0) {
        if (System.currentTimeMillis() < holdUntil && Math.abs(cur - holdV) > 2) return;
        holdV = -1;
      }
      seek.setVal(cur);
      tCur.setText(clock(cur));
    }
  }

  private void refilter() {
    String q = find.getText().toString().trim().toLowerCase();
    shown.clear();
    for (int i = 0; i < songs.size(); i++) if (q.length() == 0 || songs.get(i).toLowerCase().contains(q)) shown.add(i);
    adapter.notifyDataSetChanged();
  }

  private void scrollToCurrent() {
    for (int i = 0; i < shown.size(); i++) if (shown.get(i) == curIdx) { final int pos = i; list.post(new Runnable() { public void run() { list.setSelection(pos); } }); return; }
  }

  // ---------- adapter daftar ----------
  private final class Adapter extends BaseAdapter {
    public int getCount() { return shown.size(); }
    public Object getItem(int i) { return songs.get(shown.get(i)); }
    public long getItemId(int i) { return shown.get(i); }

    public View getView(int pos, View cv, ViewGroup parent) {
      LinearLayout row;
      TextView name;
      Ic del;
      if (cv == null) {
        row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(new ListView.LayoutParams(-1, d(40)));
        name = new TextView(getContext());
        name.setTextSize(13.5f);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setPadding(d(10), 0, d(4), 0);
        name.setGravity(Gravity.CENTER_VERTICAL);
        name.setClickable(true);
        row.addView(name, new LinearLayout.LayoutParams(0, -1, 1f));
        FrameLayout f = new FrameLayout(getContext());
        f.setClickable(true);
        del = new Ic(getContext(), CLOSE);
        f.addView(del, new FrameLayout.LayoutParams(d(16), d(16), Gravity.CENTER));
        row.addView(f, new LinearLayout.LayoutParams(d(40), -1));
        row.setTag(new Object[]{name, del, f});
      } else {
        row = (LinearLayout) cv;
      }
      Object[] t = (Object[]) row.getTag();
      name = (TextView) t[0];
      del = (Ic) t[1];
      final int idx = shown.get(pos);
      boolean on = idx == curIdx;
      name.setText(songs.get(idx));
      name.setTextColor(tx);
      name.setTypeface(on ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
      row.setBackground(on ? fill(alpha(tx, .09f), 8, 0) : null);
      del.set(CLOSE, mut);
      name.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) {
          host.cmd("song:" + idx);
          if (typing) typeOff();
        }
      });
      ((View) t[2]).setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) {
          if (typing) typeOff();
          final String nm = songs.get(idx);
          ask(en ? "Remove \"" + nm + "\" from the playlist?" : "Hapus \"" + nm + "\" dari playlist?",
              en ? "Delete" : "Hapus", new Runnable() { public void run() { host.cmd("del:" + idx); } });
        }
      });
      return row;
    }
  }
}
