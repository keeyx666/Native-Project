package com.x.keeyx;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * Lapangan XI native (tahap L): lapangan hijau (garis, loreng, logo klub) + 11 kartu pemain di mode XI digambar View Android.
 * Lapangan web tetap hidup sebagai sumber data & logika, disembunyikan (visibility) tapi tetap memakai ruangnya, sehingga
 * tata letak halaman tidak berubah. Lapangan native mengikuti gulir halaman lewat pos().
 * Ketuk kartu = menekan elemen aslinya (window.__xpTap). Tahan ~0,26 dtk lalu geser = tukar/tempatkan pemain
 * (window.__xpDrop): bisa dijatuhkan ke kartu lain di lapangan, atau ke baris Substitutes/Reserves (NativeXi).
 * Gesek vertikal yang dimulai di atas lapangan diteruskan ke WebView supaya halaman tetap bisa digulir.
 * Gagal -> window.__xpOff() mengembalikan tampilan web.
 */
public final class NativePitch {

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());

  private Box box;
  private FrameLayout stage;
  private float sc = 1f;
  private boolean dead = false;
  private double rx, ry, cx, cy;
  // tampil hanya setelah posisi gulir pertama diterima (mencegah kedipan di posisi salah)
  private boolean got = false, want = false;
  private int cTx = 0xFFEEF3FF, cAc = 0xFF5AA2FF, cMut = 0xFF93A4C6, cInp2 = 0xFF1B2A48;

  // kartu di lapangan (urutan sama dengan JSON)
  private final ArrayList<View> tv = new ArrayList<View>();
  private final ArrayList<View> thl = new ArrayList<View>();
  private final ArrayList<String> tk = new ArrayList<String>();
  private final ArrayList<Boolean> te = new ArrayList<Boolean>();
  private final ArrayList<JSONObject> tj = new ArrayList<JSONObject>();
  private int szPx = 64;

  // geser-tukar
  private boolean armed = false, dragging = false;
  private int dragIdx = -1, hoverTok = -1, hoverRow = 0;
  private View ghost;
  private String pending = null;
  private float lastX, lastY;

  NativePitch(Activity a, WebView w) {
    act = a;
    web = w;
  }

  private int px(double css) { return Math.max(0, Math.round((float) (css * sc))); }

  private void js(String code) {
    try { web.evaluateJavascript("(function(){try{" + code + "}catch(e){}})()", null); } catch (Throwable t) {}
  }

  // ---------- dari halaman ----------

  @JavascriptInterface
  public void sync(final String json) {
    main.post(new Runnable() {
      @Override public void run() {
        if (dragging && json != null && !"{\"v\":0}".equals(json)) {
          pending = json;
          return;
        }
        apply(json);
      }
    });
  }

  /** Posisi kiri-atas lapangan (px CSS, relatif layar halaman); dipanggil tiap gulir. */
  @JavascriptInterface
  public void pos(final double x, final double y) {
    main.post(new Runnable() {
      @Override public void run() {
        cx = x;
        cy = y;
        got = true;
        place();
        if (want && box != null && box.getVisibility() != View.VISIBLE) box.setVisibility(View.VISIBLE);
      }
    });
  }

  private void place() {
    if (stage == null) return;
    stage.setTranslationX((float) ((cx - rx) * sc));
    stage.setTranslationY((float) ((cy - ry) * sc));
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
      sc = (float) (web.getWidth() / iw);
      int[] a = new int[2], b = new int[2];
      web.getLocationOnScreen(a);
      ((ViewGroup) act.findViewById(android.R.id.content)).getLocationOnScreen(b);
      int ox = a[0] - b[0], oy = a[1] - b[1];
      rx = o.optDouble("rx");
      ry = o.optDouble("ry");
      cx = o.optDouble("x", cx);
      FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) box.getLayoutParams();
      int w = Math.round((float) o.optDouble("rw") * sc), h = Math.round((float) o.optDouble("rh") * sc);
      int x = ox + Math.round((float) rx * sc), y = oy + Math.round((float) ry * sc);
      if (lp.width != w || lp.height != h || lp.leftMargin != x || lp.topMargin != y) {
        lp.width = w;
        lp.height = h;
        lp.leftMargin = x;
        lp.topMargin = y;
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        box.setLayoutParams(lp);
      }
      JSONObject th = o.optJSONObject("th");
      if (th != null) {
        cTx = NativePanel.color(th.optString("tx"), cTx);
        cAc = NativePanel.color(th.optString("ac"), cAc);
        cMut = NativePanel.color(th.optString("mut"), cMut);
        cInp2 = NativePanel.color(th.optString("inp2"), cInp2);
      }
      int pw = Math.round((float) o.optDouble("w") * sc), ph = Math.round((float) o.optDouble("h") * sc);
      if (pw < 20 || ph < 20) return;
      stage.removeAllViews();
      tv.clear();
      thl.clear();
      tk.clear();
      te.clear();
      tj.clear();
      FrameLayout.LayoutParams sp = (FrameLayout.LayoutParams) stage.getLayoutParams();
      sp.width = pw;
      sp.height = ph;
      sp.gravity = Gravity.TOP | Gravity.LEFT;
      stage.setLayoutParams(sp);
      stage.addView(new PitchBg(act), new FrameLayout.LayoutParams(pw, ph));

      String logo = o.optString("logo");
      if (logo.length() > 0 && NativeList.last != null) {
        ImageView li = new ImageView(act);
        li.setScaleType(ImageView.ScaleType.FIT_CENTER);
        li.setAlpha(0.17f);
        int ls = Math.round(pw * 0.78f);
        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(ls, ls, Gravity.TOP | Gravity.LEFT);
        llp.leftMargin = (pw - ls) / 2;
        llp.topMargin = (ph - ls) / 2;
        stage.addView(li, llp);
        NativeList.last.load(li, logo);
      }
      String dir = o.optString("dir");
      if (dir.length() > 0) {
        TextView d = text(dir, 11, 0x66FFFFFF, false);
        d.setLetterSpacing(0.12f);
        FrameLayout.LayoutParams dp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.RIGHT);
        dp.rightMargin = px(10);
        dp.bottomMargin = px(6);
        stage.addView(d, dp);
      }

      szPx = px(Math.max(30, o.optDouble("sz", 64)));
      int tw = px(Math.max(58, o.optDouble("tw", 0)));
      JSONArray ts = o.optJSONArray("toks");
      if (ts != null) for (int i = 0; i < ts.length(); i++) addToken(ts.getJSONObject(i), pw, ph, tw);
      place();
      want = true;
      if (got && box.getVisibility() != View.VISIBLE) box.setVisibility(View.VISIBLE);
    } catch (Throwable t) {
      fail();
    }
  }

  private void ensure() {
    if (box != null) return;
    box = new Box(act);
    box.setVisibility(View.GONE);
    box.setClipChildren(true);
    box.setClipToPadding(true);
    stage = new FrameLayout(act);
    stage.setClipChildren(false);
    box.addView(stage, new FrameLayout.LayoutParams(10, 10, Gravity.TOP | Gravity.LEFT));
    ViewGroup root = (ViewGroup) act.findViewById(android.R.id.content);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(10, 10, Gravity.TOP | Gravity.LEFT);
    if (root.getChildCount() >= 1) root.addView(box, 1, lp);
    else root.addView(box, lp);
  }

  private void hide() {
    got = false;
    want = false;
    if (dragging) endDrag(false);
    if (box == null || box.getVisibility() != View.VISIBLE) return;
    box.setVisibility(View.GONE);
  }

  private void fail() {
    dead = true;
    try { if (dragging) endDrag(false); } catch (Throwable t) {}
    try { if (box != null) box.setVisibility(View.GONE); } catch (Throwable t) {}
    try { web.evaluateJavascript("window.__xpOff&&window.__xpOff()", null); } catch (Throwable t) {}
  }

  // ---------- sentuhan ----------

  private final class Box extends FrameLayout {
    private float dx, dy;
    private long downTime;
    private boolean fwd;
    private final int slop;
    private final Runnable lpRun = new Runnable() {
      @Override public void run() {
        if (fwd || dragIdx < 0) return;
        armed = true;
        NativePitch.this.startDrag(dragIdx, dx, dy);
      }
    };

    Box(Context c) {
      super(c);
      slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    private void toWeb(MotionEvent src, int action, float rawX, float rawY) {
      try {
        int[] a = new int[2];
        web.getLocationOnScreen(a);
        MotionEvent m = MotionEvent.obtain(downTime, src.getEventTime(), action, rawX - a[0], rawY - a[1], 0);
        web.dispatchTouchEvent(m);
        m.recycle();
      } catch (Throwable t) {}
    }

    private void cancelLp() {
      removeCallbacks(lpRun);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
      int am = e.getActionMasked();
      if (am == MotionEvent.ACTION_DOWN) {
        dx = e.getRawX();
        dy = e.getRawY();
        downTime = e.getDownTime();
        fwd = false;
        armed = false;
        dragIdx = -1;
        cancelLp();
        int i = tokAt(dx, dy, -1);
        if (i >= 0 && !te.get(i)) {
          dragIdx = i;
          postDelayed(lpRun, 260);
        }
        return false;
      }
      if (armed) {
        handleDrag(e);
        return true;
      }
      if (am == MotionEvent.ACTION_MOVE && !fwd) {
        if (Math.abs(e.getRawX() - dx) > slop || Math.abs(e.getRawY() - dy) > slop) {
          cancelLp();
          fwd = true;
          toWeb(e, MotionEvent.ACTION_DOWN, dx, dy);
          toWeb(e, MotionEvent.ACTION_MOVE, e.getRawX(), e.getRawY());
          return true;
        }
      } else if (am == MotionEvent.ACTION_UP || am == MotionEvent.ACTION_CANCEL) {
        cancelLp();
      }
      return fwd;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
      if (armed) {
        handleDrag(e);
        return true;
      }
      if (!fwd) return false;
      int am = e.getActionMasked();
      toWeb(e, am == MotionEvent.ACTION_CANCEL ? MotionEvent.ACTION_CANCEL : am == MotionEvent.ACTION_UP ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE,
          e.getRawX(), e.getRawY());
      if (am == MotionEvent.ACTION_UP || am == MotionEvent.ACTION_CANCEL) fwd = false;
      return true;
    }
  }

  private void handleDrag(MotionEvent e) {
    int am = e.getActionMasked();
    if (am == MotionEvent.ACTION_MOVE) moveDrag(e.getRawX(), e.getRawY());
    else if (am == MotionEvent.ACTION_UP) endDrag(true);
    else if (am == MotionEvent.ACTION_CANCEL) endDrag(false);
  }

  /** Kartu di bawah titik layar (selain `skip`); kartu terdekat ke titik tengahnya dipilih. -1 = tidak ada. */
  private int tokAt(float rawX, float rawY, int skip) {
    int best = -1;
    float bd = Float.MAX_VALUE;
    int[] l = new int[2];
    for (int i = 0; i < tv.size(); i++) {
      if (i == skip) continue;
      View v = tv.get(i);
      if (v.getWidth() <= 0) continue;
      v.getLocationOnScreen(l);
      if (rawX >= l[0] && rawX <= l[0] + v.getWidth() && rawY >= l[1] && rawY <= l[1] + v.getHeight()) {
        float dxx = rawX - (l[0] + v.getWidth() / 2f), dyy = rawY - (l[1] + v.getHeight() / 2f);
        float d = dxx * dxx + dyy * dyy;
        if (d < bd) {
          bd = d;
          best = i;
        }
      }
    }
    return best;
  }

  private void haptic() {
    js("window.AndroidSave&&window.AndroidSave.haptic&&window.AndroidSave.haptic(14)");
  }

  private void startDrag(int idx, float rawX, float rawY) {
    if (idx < 0 || idx >= tv.size()) return;
    try {
      dragging = true;
      dragIdx = idx;
      hoverTok = -1;
      hoverRow = 0;
      lastX = rawX;
      lastY = rawY;
      tv.get(idx).setAlpha(0.35f);
      int g = Math.max(px(60), szPx);
      ghost = avatar(tj.get(idx), g, true);
      ghost.setAlpha(0.93f);
      ghost.setElevation(px(8));
      ViewGroup root = (ViewGroup) act.findViewById(android.R.id.content);
      root.addView(ghost, new FrameLayout.LayoutParams(g, g, Gravity.TOP | Gravity.LEFT));
      moveGhost(rawX, rawY);
      haptic();
      main.removeCallbacks(auto);
      main.postDelayed(auto, 40);
    } catch (Throwable t) {
      endDrag(false);
    }
  }

  private void moveGhost(float rawX, float rawY) {
    if (ghost == null) return;
    int[] b = new int[2];
    ((ViewGroup) act.findViewById(android.R.id.content)).getLocationOnScreen(b);
    ghost.setTranslationX(rawX - b[0] - ghost.getLayoutParams().width / 2f);
    ghost.setTranslationY(rawY - b[1] - ghost.getLayoutParams().height / 2f);
  }

  private void moveDrag(float rawX, float rawY) {
    if (!dragging) return;
    lastX = rawX;
    lastY = rawY;
    moveGhost(rawX, rawY);
    hover(rawX, rawY);
  }

  private void hover(float rawX, float rawY) {
    int ti = tokAt(rawX, rawY, dragIdx);
    int rid = 0;
    if (ti < 0 && NativeXi.last != null) rid = NativeXi.last.rowAt(Math.round(rawX), Math.round(rawY));
    if (ti != hoverTok) {
      if (hoverTok >= 0 && hoverTok < thl.size()) thl.get(hoverTok).setVisibility(View.GONE);
      hoverTok = ti;
      if (ti >= 0) thl.get(ti).setVisibility(View.VISIBLE);
    }
    if (rid != hoverRow) {
      hoverRow = rid;
      if (NativeXi.last != null) NativeXi.last.hover(rid);
    }
  }

  // gulir halaman otomatis kalau jari di dekat tepi atas / bawah area
  private final Runnable auto = new Runnable() {
    @Override public void run() {
      if (!dragging || box == null) return;
      int[] l = new int[2];
      box.getLocationOnScreen(l);
      int edge = px(80);
      int dy = 0;
      if (lastY < l[1] + edge) dy = -22;
      else if (lastY > l[1] + box.getHeight() - edge) dy = 22;
      if (dy != 0) {
        js("window.__xpScroll&&window.__xpScroll(" + dy + ")");
        main.postDelayed(new Runnable() {
          @Override public void run() { if (dragging) hover(lastX, lastY); }
        }, 60);
      }
      main.postDelayed(this, 45);
    }
  };

  private void endDrag(boolean drop) {
    boolean was = dragging;
    String src = (dragIdx >= 0 && dragIdx < tk.size()) ? tk.get(dragIdx) : null;
    int ti = hoverTok, rid = hoverRow;
    String dstKey = (ti >= 0 && ti < tk.size()) ? tk.get(ti) : null;
    armed = false;
    dragging = false;
    main.removeCallbacks(auto);
    try {
      if (ghost != null) ((ViewGroup) ghost.getParent()).removeView(ghost);
    } catch (Throwable t) {}
    ghost = null;
    try {
      if (dragIdx >= 0 && dragIdx < tv.size()) tv.get(dragIdx).setAlpha(1f);
      if (ti >= 0 && ti < thl.size()) thl.get(ti).setVisibility(View.GONE);
    } catch (Throwable t) {}
    if (NativeXi.last != null) NativeXi.last.hover(0);
    hoverTok = -1;
    hoverRow = 0;
    dragIdx = -1;
    if (was && drop && src != null) {
      if (dstKey != null) js("window.__xpDrop&&window.__xpDrop(" + JSONObject.quote(src) + ",'t'," + JSONObject.quote(dstKey) + ")");
      else if (rid > 0) js("window.__xpDrop&&window.__xpDrop(" + JSONObject.quote(src) + ",'r'," + rid + ")");
    }
    if (pending != null) {
      String p = pending;
      pending = null;
      apply(p);
    }
  }

  // ---------- pembangun view ----------

  private int col(String s, int def) { return NativePanel.color(s, def); }

  private TextView text(CharSequence s, double fsCss, int color, boolean bold) {
    TextView t = new TextView(act);
    t.setText(s);
    t.setTextColor(color);
    t.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(8f, px(fsCss)));
    t.setIncludeFontPadding(false);
    if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
    return t;
  }

  private GradientDrawable oval(int fill, int stroke, int sw) {
    GradientDrawable g = new GradientDrawable();
    g.setShape(GradientDrawable.OVAL);
    g.setColor(fill);
    if (stroke != 0 && sw > 0) g.setStroke(sw, stroke);
    return g;
  }

  private GradientDrawable round(int fill, double rCss) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(fill);
    g.setCornerRadius(px(rCss));
    return g;
  }

  /** Foto bulat: dipotong "cover" dengan titik potong atas/zoom sama seperti di halaman (--fx --fy --fz). */
  private final class FaceImg extends ImageView {
    private float fx = 50f, fy = 0f, fz = 1f;

    FaceImg(Context c) {
      super(c);
      setScaleType(ImageView.ScaleType.MATRIX);
    }

    void crop(float x, float y, float z) {
      fx = x;
      fy = y;
      fz = z <= 0 ? 1f : z;
      fit();
    }

    @Override public void setImageBitmap(Bitmap b) {
      super.setImageBitmap(b);
      fit();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
      super.onSizeChanged(w, h, ow, oh);
      fit();
    }

    private void fit() {
      Drawable d = getDrawable();
      int vw = getWidth(), vh = getHeight();
      if (d == null || vw <= 0 || vh <= 0) return;
      float bw = d.getIntrinsicWidth(), bh = d.getIntrinsicHeight();
      if (bw <= 0 || bh <= 0) return;
      float s = Math.max(vw / bw, vh / bh);
      Matrix m = new Matrix();
      m.setScale(s, s);
      m.postTranslate((vw - bw * s) / 2f, (vh - bh * s) * fy / 100f);
      if (fz != 1f) m.postScale(fz, fz, vw * fx / 100f, vh * fy / 100f);
      setImageMatrix(m);
    }
  }

  private String ini(JSONObject o) {
    String s = o.optString("ini");
    if (s.length() > 0) return s;
    StringBuilder b = new StringBuilder();
    for (String w : o.optString("nm").split("\\s+")) {
      if (w.length() > 0 && b.length() < 2) b.append(w.substring(0, 1));
    }
    return b.toString();
  }

  /** Lingkaran pemain: foto/inisial + garis tepi warna posisi. `ghostMode` = tanpa lencana. */
  private FrameLayout avatar(JSONObject o, int size, boolean ghostMode) {
    boolean emp = o.optInt("emp", 0) == 1;
    int rc = col(o.optString("rc"), 0xFF4A90E2);
    int bw = Math.max(2, px(3));
    FrameLayout av = new FrameLayout(act);
    av.setClipChildren(false);
    GradientDrawable bg = oval(cInp2, rc, bw);
    if (emp) bg.setStroke(bw, rc, px(5), px(4));
    av.setBackground(bg);
    FrameLayout face = new FrameLayout(act);
    face.setBackground(oval(cInp2, 0, 0));
    face.setClipToOutline(true);
    FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(size - 2 * bw, size - 2 * bw, Gravity.CENTER);
    av.addView(face, fp);
    if (emp) {
      TextView q = text("?", 12, cMut, false);
      face.addView(q, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    } else {
      TextView it = text(ini(o), 11, cMut, true);
      face.addView(it, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
      String src = o.optString("img");
      if (src.length() > 0 && NativeList.last != null) {
        FaceImg iv = new FaceImg(act);
        JSONObject cr = o.optJSONObject("cr");
        if (cr != null) iv.crop((float) cr.optDouble("x", 50), (float) cr.optDouble("y", 0), (float) cr.optDouble("z", 1));
        face.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        NativeList.last.load(iv, src);
      }
    }
    if (!ghostMode) {
      String pos = o.optString("pos");
      if (pos.length() > 0) {
        TextView pt = text(pos, 10, 0xFF06101F, true);
        pt.setBackground(round(rc, 4));
        pt.setPadding(px(5), 0, px(5), 0);
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT);
        pp.leftMargin = -px(6);
        pp.topMargin = -px(8);
        av.addView(pt, pp);
      }
      if (o.optInt("cap", 0) == 1) {
        TextView c = text("C", 10, 0xFF0B1020, true);
        c.setGravity(Gravity.CENTER);
        c.setBackground(oval(0xFFFFFFFF, 0, 0));
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(px(16), px(16), Gravity.TOP | Gravity.RIGHT);
        cp.rightMargin = -px(5);
        cp.topMargin = -px(6);
        av.addView(c, cp);
      }
    }
    if (emp && !ghostMode) av.setAlpha(0.6f);
    return av;
  }

  private void addToken(JSONObject o, int pw, int ph, int tw) {
    final String key = o.optString("k");
    boolean emp = o.optInt("emp", 0) == 1;
    LinearLayout tok = new LinearLayout(act);
    tok.setOrientation(LinearLayout.VERTICAL);
    tok.setGravity(Gravity.CENTER_HORIZONTAL);
    tok.setClipChildren(false);

    // pembungkus lingkaran: cincin pilihan / sorotan jatuh berada di luar lingkaran
    FrameLayout wrap = new FrameLayout(act);
    wrap.setClipChildren(false);
    if (o.optInt("sel", 0) == 1) {
      int g1 = px(14), g2 = px(8), r3 = px(3);
      wrap.addView(extra(szPx + 2 * g1, g1, (cAc & 0x00FFFFFF) | 0x38000000, 0, 0));
      wrap.addView(extra(szPx + 2 * g2, g2, (cAc & 0x00FFFFFF) | 0x66000000, 0, 0));
      wrap.addView(extra(szPx + 2 * r3, r3, 0, 0xFFFFFFFF, r3));
    }
    FrameLayout av = avatar(o, szPx, false);
    wrap.addView(av, new FrameLayout.LayoutParams(szPx, szPx, Gravity.CENTER));
    View hl = extra(szPx + 2 * px(3), px(3), (cAc & 0x00FFFFFF) | 0x55000000, cAc, px(3));
    hl.setVisibility(View.GONE);
    wrap.addView(hl);
    tok.addView(wrap, new LinearLayout.LayoutParams(szPx, szPx));

    TextView nm = text(o.optString("nm"), 12, cTx, true);
    nm.setSingleLine(true);
    nm.setEllipsize(TextUtils.TruncateAt.END);
    nm.setGravity(Gravity.CENTER);
    nm.setShadowLayer(px(3), 0, px(1), 0xFF000000);
    LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(tw, ViewGroup.LayoutParams.WRAP_CONTENT);
    np.topMargin = px(4);
    tok.addView(nm, np);

    tok.measure(View.MeasureSpec.makeMeasureSpec(tw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
    int th = tok.getMeasuredHeight();
    // pusat kartu: x = left%, y = tinggi - bottom% (sama dengan translate(-50%,50%) di CSS)
    double lx = o.optDouble("x", 50), by = o.optDouble("y", 50);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(tw, th, Gravity.TOP | Gravity.LEFT);
    lp.leftMargin = Math.round((float) (pw * lx / 100.0 - tw / 2.0));
    lp.topMargin = Math.round((float) (ph * (1 - by / 100.0) - th / 2.0));
    tok.setClickable(true);
    tok.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) {
        js("window.__xpTap&&window.__xpTap(" + JSONObject.quote(key) + ")");
      }
    });
    stage.addView(tok, lp);
    tv.add(tok);
    thl.add(hl);
    tk.add(key);
    te.add(emp);
    tj.add(o);
  }

  /** Lingkaran tambahan di sekeliling lingkaran pemain (cincin, cahaya), `grow` = jarak keluar. */
  private View extra(int size, int grow, int fill, int stroke, int sw) {
    View v = new View(act);
    v.setBackground(oval(fill, stroke, sw));
    FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(size, size, Gravity.CENTER);
    v.setLayoutParams(p);
    return v;
  }

  // ---------- lapangan ----------

  private final class PitchBg extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    PitchBg(Context c) { super(c); }

    private void line(Canvas c, float x1, float y1, float x2, float y2) { c.drawLine(x1, y1, x2, y2, p); }

    @Override protected void onDraw(Canvas c) {
      int W = getWidth(), H = getHeight();
      if (W <= 0 || H <= 0) return;
      float r = px(14);
      path.reset();
      path.addRoundRect(new RectF(0, 0, W, H), r, r, Path.Direction.CW);
      c.save();
      c.clipPath(path);
      p.setShader(null);
      p.setStyle(Paint.Style.FILL);
      p.setColor(0xFF164B2A);
      c.drawRect(0, 0, W, H, p);
      // loreng rumput
      float sh = H * 0.0594f;
      p.setColor(0xFF1A5530);
      for (int i = 0; ; i += 2) {
        float y = i * sh;
        if (y >= H) break;
        c.drawRect(0, y, W, Math.min(H, y + sh), p);
      }
      // cahaya tengah
      Matrix m = new Matrix();
      m.setScale(W * 0.70f, H * 0.45f);
      m.postTranslate(W / 2f, H / 2f);
      RadialGradient rg = new RadialGradient(0, 0, 1f, new int[] { 0x12FFFFFF, 0x00FFFFFF }, new float[] { 0f, 0.7f }, Shader.TileMode.CLAMP);
      rg.setLocalMatrix(m);
      p.setShader(rg);
      c.drawRect(0, 0, W, H, p);
      // atas & bawah digelapkan
      p.setShader(new LinearGradient(0, 0, 0, H * 0.22f, 0x47000000, 0x00000000, Shader.TileMode.CLAMP));
      c.drawRect(0, 0, W, H * 0.22f, p);
      p.setShader(new LinearGradient(0, H * 0.78f, 0, H, 0x00000000, 0x47000000, Shader.TileMode.CLAMP));
      c.drawRect(0, H * 0.78f, W, H, p);
      // bayangan tepi (inset)
      float v = px(46);
      int s = 0x70000000, z = 0x00000000;
      p.setShader(new LinearGradient(0, 0, v, 0, s, z, Shader.TileMode.CLAMP));
      c.drawRect(0, 0, v, H, p);
      p.setShader(new LinearGradient(W - v, 0, W, 0, z, s, Shader.TileMode.CLAMP));
      c.drawRect(W - v, 0, W, H, p);
      p.setShader(new LinearGradient(0, 0, 0, v, s, z, Shader.TileMode.CLAMP));
      c.drawRect(0, 0, W, v, p);
      p.setShader(new LinearGradient(0, H - v, 0, H, z, s, Shader.TileMode.CLAMP));
      c.drawRect(0, H - v, W, H, p);
      p.setShader(null);

      // garis lapangan
      float sw = Math.max(2f, px(2)), h = sw / 2f;
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(sw);
      p.setColor(0x9EFFFFFF);
      float rr = Math.max(1f, px(2));
      c.drawRoundRect(new RectF(W * 0.025f + h, H * 0.025f + h, W * 0.975f - h, H * 0.975f - h), rr, rr, p);
      line(c, W * 0.025f, H * 0.5f + h, W * 0.975f, H * 0.5f + h);
      c.drawOval(new RectF(W * 0.365f + h, H * 0.408f + h, W * 0.635f - h, H * 0.592f - h), p);
      // kotak penalti & gawang
      box(c, W * 0.205f, W * 0.795f, H * 0.82f, H * 0.975f, h, false);
      box(c, W * 0.365f, W * 0.635f, H * 0.921f, H * 0.975f, h, false);
      box(c, W * 0.205f, W * 0.795f, H * 0.025f, H * 0.18f, h, true);
      box(c, W * 0.365f, W * 0.635f, H * 0.025f, H * 0.079f, h, true);
      // busur penalti
      float ah = H * 0.174f;
      c.save();
      float t2 = H * 0.783f;
      c.clipRect(0, t2, W, t2 + ah * 0.21f);
      c.drawOval(new RectF(W * 0.37f + h, t2 + h, W * 0.63f - h, t2 + ah - h), p);
      c.restore();
      c.save();
      float t1 = H * 0.043f;
      c.clipRect(0, t1 + ah * 0.79f, W, t1 + ah);
      c.drawOval(new RectF(W * 0.37f + h, t1 + h, W * 0.63f - h, t1 + ah - h), p);
      c.restore();
      // gawang
      p.setStyle(Paint.Style.FILL);
      p.setColor(0x14FFFFFF);
      c.drawRect(W * 0.44f, H * 0.009f, W * 0.56f, H * 0.025f, p);
      c.drawRect(W * 0.44f, H * 0.975f, W * 0.56f, H * 0.991f, p);
      p.setStyle(Paint.Style.STROKE);
      p.setColor(0xCCFFFFFF);
      box(c, W * 0.44f, W * 0.56f, H * 0.009f, H * 0.025f, h, false);
      box(c, W * 0.44f, W * 0.56f, H * 0.975f, H * 0.991f, h, true);
      // titik tengah & penalti
      p.setStyle(Paint.Style.FILL);
      p.setColor(0xBFFFFFFF);
      float dr = Math.max(2f, px(3));
      c.drawCircle(W * 0.5f, H * 0.5f, dr, p);
      c.drawCircle(W * 0.5f, H * 0.13f, dr, p);
      c.drawCircle(W * 0.5f, H * 0.87f, dr, p);
      c.restore();
      // bingkai tipis
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(Math.max(1f, px(1)));
      p.setColor(0x1FFFFFFF);
      c.drawRoundRect(new RectF(0.5f, 0.5f, W - 0.5f, H - 0.5f), r, r, p);
    }

    /** Kotak tanpa sisi gawang: `top`=true -> sisi atas terbuka (kotak dekat gawang atas), false -> sisi bawah terbuka. */
    private void box(Canvas c, float l, float r, float t, float b, float h, boolean topGoal) {
      path.reset();
      if (topGoal) {
        path.moveTo(l + h, t);
        path.lineTo(l + h, b - h);
        path.lineTo(r - h, b - h);
        path.lineTo(r - h, t);
      } else {
        path.moveTo(l + h, b);
        path.lineTo(l + h, t + h);
        path.lineTo(r - h, t + h);
        path.lineTo(r - h, b);
      }
      c.drawPath(path, p);
    }
  }
}
