package com.x.keeyx;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Kartu atas editor pemain native (tahap K): kartu pahlawan (foto, nama, klub, posisi, umur, bangsa, tipe kartu,
 * gaya bermain, skill) + kartu "Identitas &amp; pesdb.net" (nama tampilan, ID, serial, Salin ID, tautan pesdb)
 * + kartu "Profil" dan "Data utama" (kolom angka & pilihan) digambar View Android. Kartu web tetap hidup sebagai sumber logika, disembunyikan (visibility) dan diberi tinggi
 * sama dengan tinggi kartu native; kartu native mengikuti gulir area isi (#sheet > .body) lewat pos().
 * Gesek vertikal yang dimulai di atas kartu native diteruskan ke WebView supaya halaman tetap bisa digulir.
 * Ketukan menekan elemen aslinya (window.__nkTap / __nkLock / __nkLink / __nkName).
 * Gagal -> window.__nkOff() mengembalikan tampilan web.
 */
public final class NativeCards {

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());

  private Box box;
  private LinearLayout inner;
  private float sc = 1f;
  private boolean dead = false;
  private double rx, ry, cx, cy;
  private double lastH1 = -1, lastH2 = -1, lastH3 = -1, lastH4 = -1, lastH5 = -1, lastH6 = -1, lastH7 = -1, lastH8 = -1, lastH9 = -1, lastH10 = -1, lastH11 = -1, lastH12 = -1, lastH13 = -1, lastH14 = -1, lastH15 = -1, lastH16 = -1;
  private String skQuery = "";
  // tampil hanya setelah posisi gulir pertama diterima (mencegah kedipan di posisi salah)
  private boolean got = false, want = false;
  // sedang mengetik di kolom nama native: jangan bangun ulang tampilan (fokus & kursor hilang)
  private boolean editing = false;
  private String pending = null;
  private int cBg = 0xFF0B1020, cTx = 0xFFEEF3FF, cAc = 0xFF5AA2FF, cAc2 = 0xFF2F6FD6, cLine = 0xFF2A3A5C,
      cSf = 0xFF223457, cMut = 0xFF93A4C6, cBg2 = 0xFF121A2E, cWarn = 0xFFFFC857, cCard = 0xFF18233B,
      cInp = 0xFF0E172B;

  NativeCards(Activity a, WebView w) {
    act = a;
    web = w;
  }

  private int px(double css) { return Math.max(0, Math.round((float) (css * sc))); }

  private void js(String code) {
    try { web.evaluateJavascript("(function(){try{" + code + "}catch(e){}})()", null); } catch (Throwable t) {}
  }

  private void tap(int id) {
    if (id > 0) js("window.__nkTap&&window.__nkTap(" + id + ")");
  }

  private void lockTap() { js("window.__nkLock&&window.__nkLock()"); }

  // ---------- dari halaman ----------

  @JavascriptInterface
  public void sync(final String json) {
    main.post(new Runnable() {
      @Override public void run() {
        if (editing && json != null && !"{\"v\":0}".equals(json)) {
          pending = json;
          return;
        }
        apply(json);
      }
    });
  }

  /** Posisi kiri-atas kartu pertama (px CSS, relatif layar halaman); dipanggil tiap gulir. */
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
    if (inner == null) return;
    inner.setTranslationX((float) ((cx - rx) * sc));
    inner.setTranslationY((float) ((cy - ry) * sc));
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
      cx = o.optDouble("x");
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
        cBg = col(th.optString("bg"), cBg);
        cTx = col(th.optString("tx"), cTx);
        cAc = col(th.optString("ac"), cAc);
        cAc2 = col(th.optString("ac2"), cAc2);
        cLine = col(th.optString("line"), cLine);
        cSf = col(th.optString("sf"), cSf);
        cMut = col(th.optString("mut"), cMut);
        cBg2 = col(th.optString("bg2"), cBg2);
        cWarn = col(th.optString("warn"), cWarn);
        cCard = col(th.optString("card"), cCard);
        cInp = col(th.optString("inp"), cInp);
      }
      int cw = Math.round((float) o.optDouble("w") * sc);
      inner.removeAllViews();
      FrameLayout.LayoutParams ip = (FrameLayout.LayoutParams) inner.getLayoutParams();
      ip.width = cw;
      ip.gravity = Gravity.TOP | Gravity.LEFT;
      inner.setLayoutParams(ip);

      View hv = hero(o.getJSONObject("hero"));
      inner.addView(hv, lpv(0));
      JSONObject idj = o.optJSONObject("id");   // layar Tambah pemain: tanpa kartu Identitas
      View iv = null;
      if (idj != null) {
        iv = ident(idj);
        inner.addView(iv, lpv(px(o.optDouble("gap", 12))));
      }

      ttObj = o.optJSONObject("tt");   // judul seksi layar Tambah pemain (tahap K5)
      JSONObject pro = o.optJSONObject("pro"), data = o.optJSONObject("data");
      JSONObject posj = o.optJSONObject("pos");
      View pv = null, dv = null, posv = null;
      boolean addm = o.optInt("add", 0) == 1;   // layar Tambah pemain: urutan Data pemain, Profil, Data utama, Gaya, Posisi
      JSONObject impj = o.optJSONObject("imp");
      View impv = null;
      if (impj != null) {
        impv = impCard(impj);
        inner.addView(impv, lpv(px(o.optDouble("imgap", 12))));
      }
      JSONObject dpj = o.optJSONObject("dp");
      View dpv = null;
      if (dpj != null) {
        dpv = gridCard(dpj);
        putGap(dpv, o.optDouble("dpgap", 12), tt("dp"));
      }
      if (pro != null) {
        pv = gridCard(pro);
        putGap(pv, o.optDouble("gap", 12), tt("p"));
      }
      if (posj != null && !addm) {
        posv = posCard(posj);
        inner.addView(posv, lpv(px(o.optDouble("pgap", 12))));
      }
      if (data != null) {
        dv = gridCard(data);
        putGap(dv, o.optDouble("dgap", 12), tt("d"));
      }

      JSONObject kon = o.optJSONObject("kon"), gay = o.optJSONObject("gay");
      JSONObject del = o.optJSONObject("del"), qk = o.optJSONObject("qk"), att = o.optJSONObject("att");
      JSONObject skl = o.optJSONObject("skl");
      View kv = null, gv = null, xv = null, qv = null, av2 = null, sv = null;
      if (kon != null) {
        kv = gridCard(kon);
        inner.addView(kv, lpv(px(o.optDouble("kgap", 12))));
      }
      if (del != null) {
        xv = gridCard(del);
        inner.addView(xv, lpv(px(o.optDouble("xgap", 12))));
      }
      if (gay != null) {
        gv = gridCard(gay);
        putGap(gv, o.optDouble("ggap", 12), tt("g"));
      }
      if (posj != null && addm) {
        posv = posCard(posj);
        putGap(posv, o.optDouble("pgap", 12), tt("pc"));
      }
      if (skl != null) {
        sv = sklCard(skl);
        inner.addView(sv, lpv(px(o.optDouble("skgap", 12))));
        skPick(skl.optJSONObject("pick"));
      } else {
        skPick(null);
      }
      if (qk != null) {
        qv = quickCard(qk);
        inner.addView(qv, lpv(px(o.optDouble("qgap", 12))));
      }
      if (att != null) {
        av2 = gridCard(att);
        putGap(av2, o.optDouble("agap", 12), tt("a"));
      }
      JSONObject bldj = o.optJSONObject("bld"), askj = o.optJSONObject("ask"), savj = o.optJSONObject("sav");
      View bldv = null, askv = null, savv = null;
      if (bldj != null) {
        bldv = bldCard(bldj);
        putGap(bldv, o.optDouble("blgap", 12), tt("bl"));
      }
      if (askj != null) {
        askv = askCard(askj);
        putGap(askv, o.optDouble("akgap", 12), tt("ak"));
      }
      if (savj != null) {
        savv = gridCard(savj);
        inner.addView(savv, lpv(px(o.optDouble("svgap", 12))));
      }

      // tinggi kartu native dilaporkan ke halaman supaya kartu web yang disembunyikan setinggi itu
      inner.measure(View.MeasureSpec.makeMeasureSpec(cw, View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
      double h1 = hv.getMeasuredHeight() / (double) sc, h2 = iv == null ? 0 : iv.getMeasuredHeight() / (double) sc;
      double h3 = pv == null ? 0 : pv.getMeasuredHeight() / (double) sc;
      double h4 = dv == null ? 0 : dv.getMeasuredHeight() / (double) sc;
      double h5 = kv == null ? 0 : kv.getMeasuredHeight() / (double) sc;
      double h6 = gv == null ? 0 : gv.getMeasuredHeight() / (double) sc;
      double h7 = xv == null ? 0 : xv.getMeasuredHeight() / (double) sc;
      double h8 = qv == null ? 0 : qv.getMeasuredHeight() / (double) sc;
      double h9 = av2 == null ? 0 : av2.getMeasuredHeight() / (double) sc;
      double h10 = posv == null ? 0 : posv.getMeasuredHeight() / (double) sc;
      double h11 = sv == null ? 0 : sv.getMeasuredHeight() / (double) sc;
      double h12 = dpv == null ? 0 : dpv.getMeasuredHeight() / (double) sc;
      double h13 = impv == null ? 0 : impv.getMeasuredHeight() / (double) sc;
      double h14 = bldv == null ? 0 : bldv.getMeasuredHeight() / (double) sc;
      double h15 = askv == null ? 0 : askv.getMeasuredHeight() / (double) sc;
      double h16 = savv == null ? 0 : savv.getMeasuredHeight() / (double) sc;
      if (Math.abs(h1 - lastH1) > 0.5 || Math.abs(h2 - lastH2) > 0.5 || Math.abs(h3 - lastH3) > 0.5
          || Math.abs(h4 - lastH4) > 0.5 || Math.abs(h5 - lastH5) > 0.5 || Math.abs(h6 - lastH6) > 0.5
          || Math.abs(h7 - lastH7) > 0.5 || Math.abs(h8 - lastH8) > 0.5 || Math.abs(h9 - lastH9) > 0.5 || Math.abs(h10 - lastH10) > 0.5
          || Math.abs(h11 - lastH11) > 0.5 || Math.abs(h12 - lastH12) > 0.5
          || Math.abs(h13 - lastH13) > 0.5 || Math.abs(h14 - lastH14) > 0.5 || Math.abs(h15 - lastH15) > 0.5 || Math.abs(h16 - lastH16) > 0.5) {
        lastH1 = h1;
        lastH2 = h2;
        lastH3 = h3;
        lastH4 = h4;
        lastH5 = h5;
        lastH6 = h6;
        lastH7 = h7;
        lastH8 = h8;
        lastH9 = h9;
        lastH10 = h10;
        lastH11 = h11;
        lastH12 = h12;
        lastH13 = h13;
        lastH14 = h14;
        lastH15 = h15;
        lastH16 = h16;
        js("window.__nkH&&window.__nkH(" + h1 + "," + h2 + "," + h3 + "," + h4 + "," + h5 + "," + h6 + "," + h7 + "," + h8 + "," + h9 + "," + h10 + "," + h11 + "," + h12 + "," + h13 + "," + h14 + "," + h15 + "," + h16 + ")");
      }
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
    inner = new LinearLayout(act);
    inner.setOrientation(LinearLayout.VERTICAL);
    box.addView(inner, new FrameLayout.LayoutParams(10, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT));
    ViewGroup root = (ViewGroup) act.findViewById(android.R.id.content);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(10, 10, Gravity.TOP | Gravity.LEFT);
    if (root.getChildCount() >= 1) root.addView(box, 1, lp);
    else root.addView(box, lp);
  }

  private void hide() {
    lastH1 = -1;
    lastH2 = -1;
    lastH3 = -1;
    lastH4 = -1;
    lastH5 = -1;
    lastH6 = -1;
    lastH7 = -1;
    lastH8 = -1;
    lastH9 = -1;
    lastH10 = -1;
    lastH11 = -1;
    lastH12 = -1;
    lastH13 = -1;
    lastH14 = -1;
    lastH15 = -1;
    lastH16 = -1;
    skQuery = "";
    skPick(null);
    got = false;
    want = false;
    editing = false;
    pending = null;
    if (box == null || box.getVisibility() != View.VISIBLE) return;
    View f = box.findFocus();
    if (f != null) {
      hideKeyboard(f);
      f.clearFocus();
    }
    box.setVisibility(View.GONE);
  }

  private void hideKeyboard(View v) {
    try {
      InputMethodManager im = (InputMethodManager) act.getSystemService(Context.INPUT_METHOD_SERVICE);
      if (im != null) im.hideSoftInputFromWindow(v.getWindowToken(), 0);
    } catch (Throwable t) {}
  }

  private void fail() {
    dead = true;
    try { if (box != null) box.setVisibility(View.GONE); } catch (Throwable t) {}
    try { web.evaluateJavascript("window.__nkOff&&window.__nkOff()", null); } catch (Throwable t) {}
  }

  // ---------- teruskan gesekan ke WebView ----------

  /**
   * Wadah kartu: ketukan ditangani View native, tetapi begitu jari bergeser melewati ambang sentuh, gesekan
   * diambil alih dan diteruskan ke WebView (gulir halaman), karena yang bergerak mengikuti gulir itu adalah web.
   * Sentuhan di area kosong tidak dipakai wadah ini, jadi langsung sampai ke WebView.
   */
  private final class Box extends FrameLayout {
    private float dx, dy;
    private long downTime;
    private boolean fwd;
    private final int slop;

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

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
      int am = e.getActionMasked();
      if (am == MotionEvent.ACTION_DOWN) {
        dx = e.getRawX();
        dy = e.getRawY();
        downTime = e.getDownTime();
        fwd = false;
      } else if (am == MotionEvent.ACTION_MOVE && !fwd) {
        if (Math.abs(e.getRawX() - dx) > slop || Math.abs(e.getRawY() - dy) > slop) {
          fwd = true;
          toWeb(e, MotionEvent.ACTION_DOWN, dx, dy);
          toWeb(e, MotionEvent.ACTION_MOVE, e.getRawX(), e.getRawY());
          return true;
        }
      }
      return fwd;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
      if (!fwd) return false;
      int am = e.getActionMasked();
      toWeb(e, am == MotionEvent.ACTION_CANCEL ? MotionEvent.ACTION_CANCEL : am == MotionEvent.ACTION_UP ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE,
          e.getRawX(), e.getRawY());
      if (am == MotionEvent.ACTION_UP || am == MotionEvent.ACTION_CANCEL) fwd = false;
      return true;
    }
  }

  // ---------- pembangun view ----------

  private int col(String s, int def) { return NativePanel.color(s, def); }

  private static int mix(int a, int b, float t) {
    return Color.argb(
        Math.round(Color.alpha(a) * t + Color.alpha(b) * (1 - t)),
        Math.round(Color.red(a) * t + Color.red(b) * (1 - t)),
        Math.round(Color.green(a) * t + Color.green(b) * (1 - t)),
        Math.round(Color.blue(a) * t + Color.blue(b) * (1 - t)));
  }

  private TextView text(CharSequence s, double fsCss, int color, boolean bold) {
    TextView t = new TextView(act);
    t.setText(s);
    t.setTextColor(color);
    t.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(8f, px(fsCss)));
    t.setIncludeFontPadding(false);
    if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
    return t;
  }

  private GradientDrawable shape(int fill, double rCss, int stroke, double swCss) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(fill);
    g.setCornerRadius(px(rCss));
    if (stroke != 0 && swCss > 0) g.setStroke(Math.max(1, px(swCss)), stroke);
    return g;
  }

  // ---------- tahap K5: judul seksi layar Tambah pemain ----------
  private JSONObject ttObj;

  private JSONObject tt(String k) { return ttObj == null ? null : ttObj.optJSONObject(k); }

  /** Pasang kartu; kalau ada judul seksi di atasnya, ruang jarak diisi view judul (tinggi sama dengan jarak biasa). */
  private void putGap(View v, double gap, JSONObject t) {
    if (t != null && t.optString("t").length() > 0) {
      inner.addView(new SecTitle(act, t, px(gap)), lpv(0));
      inner.addView(v, lpv(0));
    } else {
      inner.addView(v, lpv(px(gap)));
    }
  }

  private final class SecTitle extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String t, s;
    private final float y, h, fs, sfs, ml;
    private final int c, c2, gapPx;

    SecTitle(Context ctx, JSONObject o, int gapPx) {
      super(ctx);
      this.gapPx = gapPx;
      t = o.optString("t");
      s = o.optString("s");
      y = (float) o.optDouble("y", 0);
      h = (float) o.optDouble("h", 18);
      fs = (float) o.optDouble("fs", 15);
      sfs = (float) o.optDouble("sfs", 11);
      ml = (float) o.optDouble("ml", 2);
      c = col(o.optString("c"), cTx);
      c2 = col(o.optString("sc"), cMut);
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
      setMeasuredDimension(MeasureSpec.getSize(wSpec), gapPx);
    }

    @Override
    protected void onDraw(Canvas cv) {
      float cy = (y + h / 2f) * sc, x = ml * sc;
      p.setTypeface(Typeface.DEFAULT_BOLD);
      p.setTextSize(Math.max(8f, fs * sc));
      p.setColor(c);
      Paint.FontMetrics m = p.getFontMetrics();
      float maxW = getWidth() - 2 * x;
      String tx = t;
      if (p.measureText(tx) > maxW) tx = (String) android.text.TextUtils.ellipsize(tx, new android.text.TextPaint(p), maxW, android.text.TextUtils.TruncateAt.END);
      cv.drawText(tx, x, cy - (m.ascent + m.descent) / 2f, p);
      if (s.length() > 0) {
        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(Math.max(8f, sfs * sc));
        p.setColor(c2);
        Paint.FontMetrics m2 = p.getFontMetrics();
        float w = p.measureText(s);
        cv.drawText(s, Math.max(x, getWidth() - x - w), cy - (m2.ascent + m2.descent) / 2f, p);
      }
    }
  }

  private LinearLayout.LayoutParams lpv(int top) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    p.topMargin = top;
    return p;
  }

  private LinearLayout.LayoutParams lpw(int left) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    p.leftMargin = left;
    return p;
  }

  private int visible(int c, int fallback) { return Color.alpha(c) == 0 ? fallback : c; }

  /** Tata letak mengalir (baris baru bila tidak muat), untuk pil gaya bermain & tag skill. */
  private static final class Flow extends ViewGroup {
    private final int hg, vg;
    private int[] xs = new int[0], ys = new int[0];

    Flow(Context c, int h, int v) {
      super(c);
      hg = h;
      vg = v;
    }

    @Override
    protected void onMeasure(int ws, int hs) {
      int maxW = MeasureSpec.getSize(ws);
      int n = getChildCount();
      xs = new int[n];
      ys = new int[n];
      int x = 0, y = 0, rowH = 0, used = 0;
      for (int i = 0; i < n; i++) {
        View c = getChildAt(i);
        if (c.getVisibility() == GONE) continue;
        c.measure(MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int cw = c.getMeasuredWidth(), ch = c.getMeasuredHeight();
        if (x > 0 && x + cw > maxW) {
          x = 0;
          y += rowH + vg;
          rowH = 0;
        }
        xs[i] = x;
        ys[i] = y;
        x += cw + hg;
        used = Math.max(used, x - hg);
        rowH = Math.max(rowH, ch);
      }
      setMeasuredDimension(MeasureSpec.getMode(ws) == MeasureSpec.EXACTLY ? maxW : used, y + rowH);
    }

    @Override
    protected void onLayout(boolean ch, int l, int t, int r, int b) {
      for (int i = 0; i < getChildCount() && i < xs.length; i++) {
        View c = getChildAt(i);
        if (c.getVisibility() == GONE) continue;
        c.layout(xs[i], ys[i], xs[i] + c.getMeasuredWidth(), ys[i] + c.getMeasuredHeight());
      }
    }
  }

  /** Lencana klub cadangan (perisai + inisial), sama dengan badgeSVG di halaman (viewBox 64x68). */
  static final class Shield extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int f1, f2;
    private final String ini;

    Shield(Context c, int f1, int f2, String ini) {
      super(c);
      this.f1 = f1;
      this.f2 = f2;
      this.ini = ini == null ? "" : ini;
    }

    @Override
    protected void onDraw(Canvas cv) {
      float w = getWidth(), h = getHeight();
      float s = Math.min(w / 64f, h / 68f);
      cv.save();
      cv.translate((w - 64f * s) / 2f, (h - 68f * s) / 2f);
      cv.scale(s, s);
      Path a = new Path();
      a.moveTo(32, 3);
      a.lineTo(58, 11);
      a.lineTo(58, 33);
      a.cubicTo(58, 49, 46, 60, 32, 65);
      a.cubicTo(18, 60, 6, 49, 6, 33);
      a.lineTo(6, 11);
      a.close();
      p.setStyle(Paint.Style.FILL);
      p.setColor(f1);
      cv.drawPath(a, p);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(3f);
      p.setColor(Color.WHITE);
      cv.drawPath(a, p);
      Path b = new Path();
      b.moveTo(32, 9);
      b.lineTo(52, 15);
      b.lineTo(52, 33);
      b.cubicTo(52, 45, 43, 54, 32, 58);
      b.cubicTo(21, 54, 12, 45, 12, 33);
      b.lineTo(12, 15);
      b.close();
      p.setStyle(Paint.Style.FILL);
      p.setColor(f2);
      p.setAlpha(Math.round(255 * 0.85f));
      cv.drawPath(b, p);
      p.setAlpha(255);
      p.setColor(Color.WHITE);
      p.setTypeface(Typeface.DEFAULT_BOLD);
      p.setTextAlign(Paint.Align.CENTER);
      p.setTextSize(ini.length() > 2 ? 17f : 21f);
      cv.drawText(ini, 32f, 40f, p);
      cv.restore();
    }
  }

  /** Ikon gaya bermain (kotak bersudut + chevron), sama dengan psIco() di halaman. */
  private static final class PsIcon extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean def;

    PsIcon(Context c, boolean def) {
      super(c);
      this.def = def;
    }

    @Override
    protected void onDraw(Canvas cv) {
      int c = def ? 0xFF25E1F2 : 0xFFFF4577;
      float s = Math.min(getWidth(), getHeight()) / 24f;
      cv.save();
      cv.scale(s, s);
      p.setColor(c);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(2.2f);
      cv.drawRoundRect(2.6f, 2.6f, 21.4f, 21.4f, 2.8f, 2.8f, p);
      Path d = new Path();
      if (def) {
        d.moveTo(5.2f, 7.4f);
        d.lineTo(12f, 10.2f);
        d.lineTo(18.8f, 7.4f);
        d.lineTo(18.8f, 14.2f);
        d.lineTo(12f, 17f);
        d.lineTo(5.2f, 14.2f);
      } else {
        d.moveTo(5.2f, 9.8f);
        d.lineTo(12f, 7f);
        d.lineTo(18.8f, 9.8f);
        d.lineTo(18.8f, 17f);
        d.lineTo(12f, 14.5f);
        d.lineTo(5.2f, 17f);
      }
      d.close();
      p.setStyle(Paint.Style.FILL);
      cv.drawPath(d, p);
      cv.restore();
    }
  }

  /** Bingkai dengan topeng gradasi (logo klub samar di pojok kanan kartu): terlihat penuh di kanan, hilang ke kiri. */
  private static final class Mask extends FrameLayout {
    private final Paint mp = new Paint();

    Mask(Context c) {
      super(c);
      mp.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
      setWillNotDraw(false);
    }

    @Override
    protected void dispatchDraw(Canvas cv) {
      int w = getWidth(), h = getHeight();
      int n = cv.saveLayer(0, 0, w, h, null);
      super.dispatchDraw(cv);
      mp.setShader(new LinearGradient(w, 0, 0, 0, new int[] { Color.BLACK, Color.BLACK, Color.TRANSPARENT },
          new float[] { 0f, 0.45f, 1f }, Shader.TileMode.CLAMP));
      cv.drawRect(0, 0, w, h, mp);
      cv.restoreToCount(n);
    }
  }

  /** Kartu pahlawan: isi (body) menentukan tinggi; logo samar di belakang diletakkan manual (tidak menambah tinggi). */
  private static final class Hero extends ViewGroup {
    private final View body, logo;

    Hero(Context c, View body, View logo) {
      super(c);
      this.body = body;
      this.logo = logo;
      if (logo != null) addView(logo);
      addView(body);
    }

    @Override
    protected void onMeasure(int ws, int hs) {
      int w = MeasureSpec.getSize(ws);
      body.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
      if (logo != null) {
        int s = Math.round(w * 0.66f);
        logo.measure(MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY));
      }
      setMeasuredDimension(w, body.getMeasuredHeight());
    }

    @Override
    protected void onLayout(boolean ch, int l, int t, int r, int b) {
      int w = r - l, h = b - t;
      body.layout(0, 0, w, h);
      if (logo != null) {
        int s = logo.getMeasuredWidth(), x = Math.round(w * 0.43f), y = Math.round(-0.06f * h);
        logo.layout(x, y, x + s, y + s);
      }
    }
  }

  /** Garis putus-putus (border-bottom dashed). */
  private static final class Dash extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    Dash(Context c, int color, float wpx) {
      super(c);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(wpx);
      p.setColor(color);
      p.setPathEffect(new DashPathEffect(new float[] { Math.max(3f, wpx * 3f), Math.max(3f, wpx * 3f) }, 0f));
    }

    @Override
    protected void onDraw(Canvas cv) {
      float y = getHeight() / 2f;
      cv.drawLine(0, y, getWidth(), y, p);
    }
  }

  /** Lencana / logo klub dari JSON {img, f1, f2, ini}: gambar bila ada, selain itu perisai cadangan. */
  private View badge(JSONObject c, int sizePx) {
    String src = c == null ? "" : c.optString("img");
    if (src.length() > 0 && NativeList.last != null) {
      ImageView iv = new ImageView(act);
      iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
      NativeList.last.load(iv, src);
      return iv;
    }
    return new Shield(act, col(c == null ? "" : c.optString("f1"), 0xFF2F6FD6), col(c == null ? "" : c.optString("f2"), 0xFF5AA2FF),
        c == null ? "" : c.optString("ini"));
  }

  /** Bangun kartu pahlawan. */
  private View hero(JSONObject h) {
    LinearLayout body = new LinearLayout(act);
    body.setOrientation(LinearLayout.VERTICAL);
    body.setPadding(px(15), px(15), px(15), px(15));

    LinearLayout top = new LinearLayout(act);
    top.setOrientation(LinearLayout.HORIZONTAL);
    top.setGravity(Gravity.CENTER_VERTICAL);

    // foto
    JSONObject av = h.optJSONObject("av");
    FrameLayout ava = new FrameLayout(act);
    GradientDrawable ag = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] { cSf, cInp });
    ag.setCornerRadius(px(10));
    ag.setStroke(Math.max(1, px(1)), cLine);
    ava.setBackground(ag);
    ava.setClipToOutline(true);
    TextView ini = text(av == null ? "" : av.optString("ini"), 15, cAc, true);
    ava.addView(ini, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    String src = av == null ? "" : av.optString("img");
    if (src.length() > 0 && NativeList.last != null) {
      ImageView iv = new ImageView(act);
      iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
      ava.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
      NativeList.last.load(iv, src);
    }
    top.addView(ava, new LinearLayout.LayoutParams(px(96), px(128)));

    LinearLayout info = new LinearLayout(act);
    info.setOrientation(LinearLayout.VERTICAL);
    LinearLayout.LayoutParams infoP = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    infoP.leftMargin = px(13);
    top.addView(info, infoP);

    final int nameId = h.optInt("nid", 0);
    TextView nm;
    if (nameId > 0) {
      // layar Tambah pemain: nama bisa diketik langsung (salinan ke kolom web #aName lewat draf)
      EditText ne = new EditText(act);
      ne.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(19));
      ne.setTextColor(cTx);
      ne.setHintTextColor((cMut & 0x00FFFFFF) | 0x99000000);
      ne.setHint(h.optString("nph"));
      ne.setText(h.optString("name"));
      ne.setTypeface(ne.getTypeface(), android.graphics.Typeface.BOLD);
      ne.setSingleLine(true);
      ne.setIncludeFontPadding(false);
      ne.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
      ne.setBackground(null);
      ne.setPadding(0, 0, 0, px(5));
      bind(ne, nameId);
      nm = ne;
    } else {
      nm = text(h.optString("name"), 19, cTx, true);
      nm.setPadding(0, 0, 0, px(5));
    }
    info.addView(nm, lpv(0));

    // klub · posisi · umur · bangsa
    LinearLayout sub = new LinearLayout(act);
    sub.setOrientation(LinearLayout.HORIZONTAL);
    sub.setGravity(Gravity.CENTER_VERTICAL);
    sub.setMinimumHeight(px(22));
    JSONObject club = h.optJSONObject("club");
    if (club != null) {
      sub.addView(badge(club, px(18)), new LinearLayout.LayoutParams(px(18), px(18)));
    }
    JSONObject pos = h.optJSONObject("pos");
    if (pos != null) {
      TextView pc = text(pos.optString("t"), 11, 0xFF06101F, true);
      pc.setBackground(shape(col(pos.optString("c"), 0xFF7C8499), 5, 0, 0));
      pc.setPadding(px(6), px(2), px(6), px(2));
      sub.addView(pc, lpw(club != null ? px(6) : 0));
    }
    JSONObject age = h.optJSONObject("age");
    if (age != null) {
      TextView at = text(age.optString("t"), 13, age.optInt("red", 0) == 1 ? 0xFFFF6B6B : cMut, age.optInt("red", 0) == 1);
      sub.addView(at, lpw(px(6)));
    }
    String nat = h.optString("nat");
    if (nat.length() > 0) {
      TextView dot = text("·", 13, cMut, false);
      sub.addView(dot, lpw(px(6)));
      TextView nt = text(nat, 13, cMut, false);
      nt.setSingleLine(true);
      nt.setEllipsize(TextUtils.TruncateAt.END);
      LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
      np.leftMargin = px(6);
      sub.addView(nt, np);
    }
    info.addView(sub, lpv(px(2)));

    // tipe kartu + gaya bermain
    LinearLayout tags = new LinearLayout(act);
    tags.setOrientation(LinearLayout.VERTICAL);
    JSONObject type = h.optJSONObject("type");
    if (type != null) {
      TextView tg = text(type.optString("t"), 11, visible(col(type.optString("c"), 0xFFBCD0F5), 0xFFBCD0F5), false);
      int bc = col(type.optString("bc"), 0);
      tg.setBackground(shape(col(type.optString("f"), cSf), 99, bc, 1));
      tg.setPadding(px(7), px(2), px(7), px(2));
      tg.setGravity(Gravity.CENTER_VERTICAL);
      tags.addView(tg, lpw(0));
    }
    JSONArray pss = h.optJSONArray("ps");
    if (pss != null && pss.length() > 0) {
      Flow fl = new Flow(act, px(6), px(6));
      for (int i = 0; i < pss.length(); i++) fl.addView(psPill(pss.optJSONObject(i)));
      tags.addView(fl, lpv(type != null ? px(5) : 0));
    }
    info.addView(tags, lpv(px(7)));
    body.addView(top, lpv(0));

    // skill
    JSONArray sk = h.optJSONArray("sk");
    if (sk != null && sk.length() > 0) {
      Flow fl = new Flow(act, px(5), px(5));
      int tc = col(h.optString("skc"), 0xFFBCD0F5);
      for (int i = 0; i < sk.length(); i++) {
        TextView t = text(sk.optString(i), 11, visible(tc, 0xFFBCD0F5), false);
        t.setBackground(shape(cSf, 99, 0, 0));
        t.setPadding(px(8), px(4), px(8), px(4));
        fl.addView(t);
      }
      body.addView(fl, lpv(px(12)));
    } else if (h.optString("sk0").length() > 0) {
      body.addView(text(h.optString("sk0"), 12.5, cMut, false), lpv(px(12)));
    }

    View logo = null;
    JSONObject lg = h.optJSONObject("logo");
    if (lg != null) {
      Mask m = new Mask(act);
      m.addView(badge(lg, 0), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
      m.setAlpha(0.3f);
      logo = m;
    }
    Hero card = new Hero(act, body, logo);
    GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] { mix(cAc2, cCard, 0.30f), cCard });
    bg.setCornerRadius(px(16));
    bg.setStroke(Math.max(1, px(1)), cAc2);
    card.setBackground(bg);
    card.setClipToOutline(true);
    return card;
  }

  private View psPill(final JSONObject o) {
    final int id = o.optInt("id", 0);
    boolean none = o.optInt("none", 0) == 1;
    LinearLayout p = new LinearLayout(act);
    p.setOrientation(LinearLayout.HORIZONTAL);
    p.setGravity(Gravity.CENTER_VERTICAL);
    p.setBackground(shape(cBg2, 99, cLine, 1));
    p.setPadding(px(8), px(1), px(8), px(1));
    p.setMinimumHeight(px(21));
    if (!none || o.optInt("ico", 0) == 1) {
      PsIcon ic = new PsIcon(act, o.optInt("k", 0) == 1);
      LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(px(15), px(15));
      ip.rightMargin = px(5);
      p.addView(ic, ip);
    }
    TextView t = text(o.optString("t"), 12, cMut, false);
    t.setSingleLine(true);
    t.setEllipsize(TextUtils.TruncateAt.END);
    p.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    if (none) p.setAlpha(0.5f);
    p.setClickable(true);
    p.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) { tap(id); }
    });
    return p;
  }

  /** Kartu "Identitas & pesdb.net". */
  private View ident(JSONObject d) {
    final boolean lock = d.optInt("lock", 0) == 1;
    FrameLayout card = new FrameLayout(act);
    card.setBackground(shape(cCard, 16, cLine, 1));
    card.setClipToOutline(true);

    LinearLayout wrap = new LinearLayout(act);
    wrap.setOrientation(LinearLayout.VERTICAL);
    wrap.setPadding(px(15), px(15), px(15), px(15));
    if (lock) wrap.setAlpha(0.42f);
    card.addView(wrap, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    TextView h2 = text(d.optString("h").toUpperCase(), 14, cMut, true);
    h2.setLetterSpacing(0.02f);
    wrap.addView(h2, lpv(0));
    wrap.addView(text(d.optString("nl"), 12, cMut, false), lpv(px(10)));

    // kolom nama
    JSONObject in = d.optJSONObject("inp");
    final int nid = in == null ? 0 : in.optInt("id", 0);
    EditText et = new EditText(act);
    int fcol = in == null ? cTx : visible(col(in.optString("c"), cTx), cTx);
    double fs = in == null ? 15 : in.optDouble("fs", 15);
    et.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(8f, px(fs)));
    et.setTextColor(fcol);
    et.setHintTextColor((cMut & 0x00FFFFFF) | 0x99000000);
    et.setHint(in == null ? "" : in.optString("ph"));
    et.setText(in == null ? "" : in.optString("v"));
    et.setSingleLine(true);
    et.setIncludeFontPadding(false);
    et.setInputType(InputType.TYPE_CLASS_TEXT);
    et.setImeOptions(EditorInfo.IME_ACTION_DONE);
    et.setBackground(shape(in == null ? cInp : col(in.optString("f"), cInp), in == null ? 9 : in.optDouble("r", 9),
        in == null ? cLine : visible(col(in.optString("bc"), cLine), cLine), 1));
    et.setPadding(px(10), px(8), px(10), px(8));
    et.setMinHeight(px(fs * 1.45 + 18));
    et.setGravity(Gravity.CENTER_VERTICAL);
    wrap.addView(et, lpv(px(3)));
    if (lock) {
      et.setFocusable(false);
      et.setFocusableInTouchMode(false);
      et.setCursorVisible(false);
    } else {
      bind(et, nid);
    }

    // ID kartu + serial
    JSONArray kv = d.optJSONArray("kv");
    if (kv != null) {
      for (int i = 0; i < kv.length(); i++) {
        JSONObject k = kv.optJSONObject(i);
        if (k == null) continue;
        LinearLayout r = new LinearLayout(act);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, px(6), 0, px(6));
        TextView l = text(k.optString("l"), 12, visible(col(k.optString("lc"), cTx), cTx), false);
        l.setLetterSpacing(0.017f);
        r.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = text(k.optString("v"), 14, visible(col(k.optString("vc"), cTx), cTx), true);
        r.addView(v, lpw(px(10)));
        wrap.addView(r, lpv(i == 0 ? px(10) : 0));
        wrap.addView(new Dash(act, col(k.optString("bc"), cLine), Math.max(1f, px(1))), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, px(1))));
      }
    }

    // tombol: Salin ID + tautan pesdb
    Flow row = new Flow(act, px(8), px(8));
    final JSONObject b1 = d.optJSONObject("b1"), b2 = d.optJSONObject("b2");
    final String cid = d.optString("cid");
    if (b1 != null) {
      row.addView(button(b1, new View.OnClickListener() {
        @Override public void onClick(View v) {
          if (lock) { lockTap(); return; }
          copyId(cid);
        }
      }, lock));
    }
    if (b2 != null) {
      final int id2 = b2.optInt("id", 0);
      row.addView(button(b2, new View.OnClickListener() {
        @Override public void onClick(View v) {
          if (lock) { lockTap(); return; }
          js("window.__nkLink&&window.__nkLink(" + id2 + ")");
        }
      }, lock));
    }
    wrap.addView(row, lpv(px(10)));

    if (lock) {
      // "🔒 VIP" di pojok kanan atas + seluruh kartu menjadi tombol yang membuka dialog Pro
      TextView vip = text("🔒  VIP", 12, cAc, true);
      FrameLayout.LayoutParams vp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
      vp.topMargin = px(11);
      vp.rightMargin = px(14);
      card.addView(vip, vp);
      View cover = new View(act);
      cover.setClickable(true);
      cover.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View v) { lockTap(); }
      });
      card.addView(cover, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }
    return card;
  }

  private View button(JSONObject b, View.OnClickListener l, boolean lock) {
    TextView t = text(b.optString("t"), b.optDouble("fs", 13), visible(col(b.optString("c"), cTx), cAc), b.optInt("bold", 0) == 1);
    t.setGravity(Gravity.CENTER);
    t.setSingleLine(true);
    t.setEllipsize(TextUtils.TruncateAt.END);
    int bc = col(b.optString("bc"), cLine);
    t.setBackground(shape(col(b.optString("f"), 0), b.optDouble("r", 10), bc, b.optDouble("bw", 1)));
    t.setPadding(px(b.optDouble("pl", 10)), px(b.optDouble("pt", 6)), px(b.optDouble("pl", 10)), px(b.optDouble("pt", 6)));
    t.setClickable(!lock);
    if (!lock) t.setOnClickListener(l);
    return t;
  }

  private void copyId(String id) {
    try {
      ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
      if (cm == null) throw new RuntimeException();
      cm.setPrimaryClip(ClipData.newPlainText("ID", id));
      js("typeof toast==='function'&&toast(" + JSONObject.quote((MusicService.en ? "ID copied: " : "ID disalin: ") + id) + ")");
    } catch (Throwable t) {
      js("window.__nkTapCopy&&window.__nkTapCopy()");
    }
  }

  /** Kartu kisi kolom (Profil, Data utama): label di atas kolom angka atau tombol pilihan. */
  private View gridCard(JSONObject d) {
    LinearLayout card = new LinearLayout(act);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setBackground(shape(cCard, 16, cLine, 1));
    card.setPadding(px(15), px(15), px(15), px(15));

    final boolean hasTitle = d.optString("h").length() > 0;   // layar Tambah pemain: judul ada di luar kartu
    if (hasTitle) {
      TextView h2 = text(d.optString("h").toUpperCase(), 14, cMut, true);
      h2.setLetterSpacing(0.02f);
      card.addView(h2, lpv(0));
    }

    JSONArray f = d.optJSONArray("f");
    int cols = Math.max(1, d.optInt("cols", 2));
    int cg = px(d.optDouble("cg", 10)), rg = px(d.optDouble("rg", 10));
    LinearLayout row = null;
    int n = f == null ? 0 : f.length(), cc = 0;
    for (int i = 0; i < n; i++) {
      JSONObject fo = f.optJSONObject(i);
      boolean span = fo != null && fo.optInt("span", 0) == 1 && cols > 1;
      if (span && cc != 0) {
        for (; cc != 0; cc = (cc + 1) % cols) row.addView(new View(act), cell(cg));
      }
      if (cc == 0) {
        boolean first = row == null;
        row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(false);
        card.addView(row, lpv(first ? (hasTitle ? px(10) : 0) : rg));
      }
      row.addView(field(fo), cell(cc == 0 ? 0 : cg));
      cc = span ? 0 : (cc + 1) % cols;
    }
    // sel kosong supaya kolom di baris terakhir tetap selebar kolom lainnya
    for (; row != null && cc != 0; cc = (cc + 1) % cols) row.addView(new View(act), cell(cg));

    String hint = d.optString("hint");
    boolean bf = d.optInt("bf", 0) == 1;
    if (!bf && hint.length() > 0) card.addView(text(hint, 12, cMut, false), lpv(px(10)));
    if (d.optString("warn").length() > 0) card.addView(text(d.optString("warn"), 12, cWarn, false), lpv(px(6)));
    JSONObject bj = d.optJSONObject("btn");
    if (bj != null) {
      final int bid = bj.optInt("id", 0);
      View bv = button(bj, new View.OnClickListener() {
        @Override public void onClick(View x) { tap(bid); }
      }, false);
      LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(d.optInt("wide", 0) == 1 ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      bp.topMargin = px(10);
      card.addView(bv, bp);
    }
    if (bf && hint.length() > 0) card.addView(text(hint, 12, cMut, false), lpv(px(10)));
    return card;
  }

  /** Kartu Skill: chip skill bawaan, tombol Pulihkan / Tambah, slot skill tambahan, tombol Kosongkan. */
  private View sklCard(JSONObject d) {
    LinearLayout card = new LinearLayout(act);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setBackground(shape(cCard, 16, cLine, 1));
    card.setPadding(px(15), px(15), px(15), px(15));

    TextView h1 = text(d.optString("h1").toUpperCase(), 14, cMut, true);
    h1.setLetterSpacing(0.02f);
    card.addView(h1, lpv(0));
    String hint = d.optString("hint");
    if (hint.length() > 0) card.addView(text(hint, 12, cMut, false), lpv(px(6)));

    JSONArray ch = d.optJSONArray("chips");
    if (ch != null && ch.length() > 0) {
      Flow fl = new Flow(act, px(8), px(8));
      int cf = col(d.optString("cf"), cSf), cc = visible(col(d.optString("cc"), cTx), cTx);
      for (int i = 0; i < ch.length(); i++) {
        JSONObject c = ch.optJSONObject(i);
        if (c == null) continue;
        final int id = c.optInt("id", 0);
        TextView t = text(c.optString("t") + "  ×", d.optDouble("cfs", 12.5), cc, false);
        t.setBackground(shape(cf, 99, 0, 0));
        t.setPadding(px(10), px(5), px(10), px(5));
        t.setClickable(true);
        t.setOnClickListener(new View.OnClickListener() {
          @Override public void onClick(View x) { tap(id); }
        });
        fl.addView(t);
      }
      card.addView(fl, lpv(px(10)));
    } else {
      card.addView(text(d.optString("empty", ""), 12, cMut, false), lpv(px(10)));
    }

    JSONObject und = d.optJSONObject("und"), add = d.optJSONObject("add");
    if (und != null) card.addView(sklBtn(und), lpv(px(10)));
    if (add != null) card.addView(sklBtn(add), lpv(px(10)));

    TextView h2 = text(d.optString("h2").toUpperCase(), 14, cMut, true);
    h2.setLetterSpacing(0.02f);
    card.addView(h2, lpv(px(18)));

    JSONArray sl = d.optJSONArray("slots");
    int n = sl == null ? 0 : sl.length();
    LinearLayout row = null;
    int cg = px(10);
    for (int i = 0; i < n; i++) {
      if (i % 2 == 0) {
        row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(false);
        card.addView(row, lpv(i == 0 ? px(10) : cg));
      }
      row.addView(sklSlot(sl.optJSONObject(i)), cell(i % 2 == 0 ? 0 : cg));
    }
    if (row != null && n % 2 == 1) row.addView(new View(act), cell(cg));

    JSONObject clr = d.optJSONObject("clr");
    if (clr != null) card.addView(sklBtn(clr), lpv(px(12)));
    return card;
  }

  private View sklBtn(JSONObject b) {
    final int id = b.optInt("id", 0);
    View v = button(b, new View.OnClickListener() {
      @Override public void onClick(View x) { tap(id); }
    }, false);
    if (v instanceof TextView) {
      ((TextView) v).setSingleLine(false);
      ((TextView) v).setMaxLines(2);
    }
    return v;
  }

  private View sklSlot(JSONObject o) {
    final int id = o.optInt("id", 0);
    LinearLayout w = new LinearLayout(act);
    w.setOrientation(LinearLayout.HORIZONTAL);
    w.setGravity(Gravity.CENTER_VERTICAL);
    boolean sel = o.optInt("sel", 0) == 1;
    int bc = sel ? cAc : col(o.optString("bc"), cAc2);
    w.setBackground(shape(col(o.optString("f"), cSf), o.optDouble("r", 14), bc, sel ? 2 : 1.5));
    w.setPadding(px(12), px(10), px(12), px(10));
    w.setMinimumHeight(px(52));
    w.setAlpha((float) Math.max(0.3, Math.min(1.0, o.optDouble("op", 1))));
    TextView n = text(o.optString("n"), 12, visible(col(o.optString("nc"), cTx), cTx), true);
    n.setGravity(Gravity.CENTER);
    int nf = col(o.optString("nf"), 0);
    n.setBackground(shape(Color.alpha(nf) == 0 ? cAc2 : nf, 99, 0, 0));
    int nd = px(22);
    w.addView(n, new LinearLayout.LayoutParams(nd, nd));
    boolean empty = o.optInt("empty", 0) == 1;
    TextView t = text(o.optString("t"), o.optDouble("fs", 14), empty ? cMut : visible(col(o.optString("c"), cTx), cTx), !empty);
    t.setMaxLines(2);
    t.setEllipsize(TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    tp.leftMargin = px(10);
    w.addView(t, tp);
    w.setClickable(true);
    w.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View x) { tap(id); }
    });
    return w;
  }

  // ---------- dialog pilih skill (menggantikan lembar .skpick web) ----------
  private android.app.Dialog skDlg;
  private String skKind = "";
  private LinearLayout skListBox, skBtnRow;
  private TextView skTitle;
  private EditText skQ;
  private boolean skSilent = false, skClosing = false;
  private int skCancelId = 0;

  private void skPick(JSONObject pk) {
    try {
      if (pk == null) {
        if (skDlg != null) {
          final android.app.Dialog dd = skDlg;
          skDlg = null;
          skClosing = true;
          try { View f = dd.getCurrentFocus(); if (f != null) hideKeyboard(f); } catch (Throwable t) {}
          try { dd.dismiss(); } catch (Throwable t) {}
          skClosing = false;
        }
        return;
      }
      String kind = pk.optString("kind", "as");
      if (skDlg == null || !kind.equals(skKind)) {
        if (skDlg != null) skPick(null);
        skKind = kind;
        skBuild(pk);
      }
      skFill(pk);
    } catch (Throwable t) {
      skDlg = null;
    }
  }

  private void skBuild(final JSONObject pk) {
    final android.app.Dialog dlg = new android.app.Dialog(act);
    dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
    LinearLayout root = new LinearLayout(act);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackground(shape(cBg2, 20, cLine, 1));
    root.setPadding(px(16), px(16), px(16), px(16));

    skTitle = text("", 16, cTx, true);
    root.addView(skTitle, lpv(0));

    skQ = new EditText(act);
    skQ.setSingleLine(true);
    skQ.setHint(pk.optString("ph"));
    skQ.setHintTextColor(cMut);
    skQ.setTextColor(cTx);
    skQ.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(8f, px(15)));
    skQ.setBackground(shape(cInp, 12, cLine, 1));
    skQ.setPadding(px(12), px(10), px(12), px(10));
    skQ.setImeOptions(EditorInfo.IME_ACTION_DONE);
    root.addView(skQ, lpv(px(10)));
    skQ.addTextChangedListener(new TextWatcher() {
      @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
      @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
      @Override public void afterTextChanged(Editable s) {
        if (skSilent) return;
        js("window.__nkSkQ&&window.__nkSkQ(" + pk.optInt("qid", 0) + "," + JSONObject.quote(s.toString()) + ")");
      }
    });

    android.widget.ScrollView sv = new android.widget.ScrollView(act);
    skListBox = new LinearLayout(act);
    skListBox.setOrientation(LinearLayout.VERTICAL);
    sv.addView(skListBox, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.5f);
    LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
    sp.topMargin = px(10);
    root.addView(sv, sp);

    skBtnRow = new LinearLayout(act);
    skBtnRow.setOrientation(LinearLayout.HORIZONTAL);
    root.addView(skBtnRow, lpv(px(10)));

    dlg.setContentView(root);
    dlg.setCanceledOnTouchOutside(true);
    dlg.setOnCancelListener(new android.content.DialogInterface.OnCancelListener() {
      @Override public void onCancel(android.content.DialogInterface x) {
        if (skClosing) return;
        skDlg = null;
        tap(skCancelId);
      }
    });
    android.view.Window w = dlg.getWindow();
    if (w != null) {
      w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
      w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
      int dw = Math.round(act.getResources().getDisplayMetrics().widthPixels * 0.92f);
      int dh = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.82f);
      w.setLayout(dw, ViewGroup.LayoutParams.WRAP_CONTENT);
      root.setMinimumHeight(Math.min(dh, px(320)));
      w.setGravity(Gravity.CENTER);
      w.setDimAmount(0.55f);
    }
    skDlg = dlg;
    dlg.show();
  }

  private void skFill(final JSONObject pk) {
    skTitle.setText(pk.optString("t"));
    String q = pk.optString("q");
    if (!skQ.getText().toString().equals(q) && !skQ.hasFocus()) {
      skSilent = true;
      skQ.setText(q);
      skQ.setSelection(q.length());
      skSilent = false;
    }
    skListBox.removeAllViews();
    JSONArray its = pk.optJSONArray("items");
    int n = its == null ? 0 : its.length();
    for (int i = 0; i < n; i++) {
      JSONObject o = its.optJSONObject(i);
      if (o == null) continue;
      final int id = o.optInt("id", 0);
      boolean off = o.optInt("off", 0) == 1;
      TextView t = text(o.optString("t"), 15, cTx, true);
      t.setBackground(shape(cSf, 14, cLine, 1));
      t.setPadding(px(16), px(14), px(16), px(14));
      t.setAlpha(off ? 0.35f : 1f);
      if (!off) {
        t.setClickable(true);
        t.setOnClickListener(new View.OnClickListener() {
          @Override public void onClick(View x) { tap(id); }
        });
      }
      skListBox.addView(t, lpv(i == 0 ? 0 : px(8)));
    }
    if (n == 0) skListBox.addView(text(pk.optString("none"), 13, cMut, false), lpv(px(4)));
    skBtnRow.removeAllViews();
    JSONArray bs = pk.optJSONArray("bs");
    skCancelId = 0;
    for (int i = 0; bs != null && i < bs.length(); i++) {
      JSONObject b = bs.optJSONObject(i);
      if (b == null) continue;
      final int id = b.optInt("id", 0);
      if (b.optInt("del", 0) == 0 && skCancelId == 0) skCancelId = id;
      TextView t = text(b.optString("t"), 14, cTx, true);
      t.setGravity(Gravity.CENTER);
      t.setBackground(shape(cSf, 12, cLine, 1));
      t.setPadding(px(10), px(12), px(10), px(12));
      t.setClickable(true);
      t.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View x) { tap(id); }
      });
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
      if (i > 0) lp.leftMargin = px(10);
      skBtnRow.addView(t, lp);
    }
  }

  /** Kartu Posisi pemain: kiri legenda + baris + pilihan posisi utama, kanan lapangan zona (ketuk zona = tekan zona web aslinya). */
  private View posCard(JSONObject d) {
    LinearLayout card = new LinearLayout(act);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setBackground(shape(cCard, 16, cLine, 1));
    card.setPadding(px(15), px(15), px(15), px(15));
    TextView h2 = text(d.optString("h").toUpperCase(), 14, cMut, true);
    h2.setLetterSpacing(0.02f);
    card.addView(h2, lpv(0));
    LinearLayout wrap = new LinearLayout(act);
    wrap.setOrientation(LinearLayout.HORIZONTAL);
    wrap.setBaselineAligned(false);
    LinearLayout left = new LinearLayout(act);
    left.setOrientation(LinearLayout.VERTICAL);
    JSONArray lg = d.optJSONArray("leg");
    for (int i = 0; lg != null && i < lg.length(); i++) {
      JSONObject l = lg.optJSONObject(i);
      LinearLayout lr = new LinearLayout(act);
      lr.setOrientation(LinearLayout.HORIZONTAL);
      lr.setGravity(Gravity.CENTER_VERTICAL);
      View sq = new View(act);
      sq.setBackground(shape(col(l.optString("c"), cAc), 5, 0, 0));
      lr.addView(sq, new LinearLayout.LayoutParams(px(20), px(20)));
      TextView lt = text(l.optString("t"), 15, cTx, false);
      LinearLayout.LayoutParams ltp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      ltp.leftMargin = px(10);
      lr.addView(lt, ltp);
      left.addView(lr, lpv(i == 0 ? px(2) : px(12)));
    }
    JSONArray rows = d.optJSONArray("rows");
    for (int i = 0; rows != null && i < rows.length(); i++) {
      JSONObject r = rows.optJSONObject(i);
      LinearLayout rr = new LinearLayout(act);
      rr.setOrientation(LinearLayout.VERTICAL);
      rr.setPadding(0, px(i == 0 ? 14 : 8), 0, px(8));
      TextView rl = text(r.optString("l"), 14, visible(col(r.optString("lc"), cMut), cMut), false);
      TextView rv = text(r.optString("v"), 16, cTx, true);
      rr.addView(rl, lpv(0));
      rr.addView(rv, lpv(px(2)));
      View ln = new View(act);
      ln.setBackgroundColor(col(r.optString("bc"), cLine));
      left.addView(ln, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, px(1))));
      left.addView(rr, lpv(0));
    }
    JSONObject sj = d.optJSONObject("sel");
    if (sj != null) {
      try { sj.put("l", ""); } catch (Throwable t) {}
      left.addView(field(sj), lpv(px(6)));
    }
    wrap.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    int pw = px(d.optDouble("pw", 140)), ph = Math.round(pw * 379f / 297f);
    LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(pw, ph);
    pp.leftMargin = px(d.optDouble("cg", 14));
    wrap.addView(new PosPitch(act, d), pp);
    card.addView(wrap, lpv(px(10)));
    String hint = d.optString("hint");
    if (hint.length() > 0) card.addView(text(hint, 12, cMut, false), lpv(px(8)));
    JSONArray bs = d.optJSONArray("b");
    for (int i = 0; bs != null && i < bs.length(); i++) {
      JSONObject bj = bs.optJSONObject(i);
      if (bj == null) continue;
      final int bid = bj.optInt("id", 0);
      View bv = button(bj, new View.OnClickListener() {
        @Override public void onClick(View x) { tap(bid); }
      }, false);
      LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(i == 0 ? ViewGroup.LayoutParams.WRAP_CONTENT : ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      bp.topMargin = px(10);
      card.addView(bv, bp);
    }
    return card;
  }

  /** Lapangan zona posisi (viewBox 297x379, sama dengan PDBSVG di halaman). Ketuk = tekan zona web aslinya. */
  private final class PosPitch extends View {
    private final JSONArray z;
    private final int fill, line;
    private final float lw;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float tx, ty;
    PosPitch(Context c, JSONObject d) {
      super(c);
      z = d.optJSONArray("z") == null ? new JSONArray() : d.optJSONArray("z");
      fill = col(d.optString("pf"), 0xFF0A0C12);
      line = col(d.optString("pb"), 0xFF19C7D9);
      lw = Math.max(1f, px(d.optDouble("pbw", 2)));
      setClickable(true);
      setOnTouchListener(new View.OnTouchListener() {
        @Override public boolean onTouch(View v, MotionEvent e) {
          if (e.getActionMasked() == MotionEvent.ACTION_DOWN || e.getActionMasked() == MotionEvent.ACTION_UP) { tx = e.getX(); ty = e.getY(); }
          return false;
        }
      });
      setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View v) {
          float fx = tx / Math.max(1, getWidth()) * 100f, fy = ty / Math.max(1, getHeight()) * 100f;
          for (int i = 0; i < z.length(); i++) {
            JSONObject o = z.optJSONObject(i);
            if (o == null) continue;
            double x = o.optDouble("x"), y = o.optDouble("y");
            if (fx >= x && fx <= x + o.optDouble("w") && fy >= y && fy <= y + o.optDouble("h")) {
              tap(o.optInt("id", 0));
              return;
            }
          }
        }
      });
    }
    @Override protected void onDraw(Canvas cv) {
      float w = getWidth(), h = getHeight();
      p.setStyle(Paint.Style.FILL);
      p.setColor(fill);
      cv.drawRect(0, 0, w, h, p);
      for (int i = 0; i < z.length(); i++) {
        JSONObject o = z.optJSONObject(i);
        if (o == null || o.optInt("v") <= 0) continue;
        p.setColor(col(o.optString("f"), o.optInt("v") == 2 ? 0xFF30C75E : 0xFF1F6B38));
        cv.drawRect((float) (o.optDouble("x") * w / 100), (float) (o.optDouble("y") * h / 100),
            (float) ((o.optDouble("x") + o.optDouble("w")) * w / 100), (float) ((o.optDouble("y") + o.optDouble("h")) * h / 100), p);
      }
      float s = w / 297f;
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(lw);
      p.setColor(line);
      cv.drawLine(0, 189.5f * s, w, 189.5f * s, p);
      cv.drawCircle(148.5f * s, 189.5f * s, 34 * s, p);
      cv.drawRect(75 * s, 0, 222 * s, 58 * s, p);
      cv.drawRect(113 * s, 0, 183 * s, 20 * s, p);
      cv.drawRect(75 * s, 321 * s, 222 * s, 379 * s, p);
      cv.drawRect(113 * s, 359 * s, 183 * s, 379 * s, p);
      cv.drawArc(new RectF(115 * s, 24 * s, 183 * s, 92 * s), 0, 180, false, p);
      cv.drawArc(new RectF(115 * s, 287 * s, 183 * s, 355 * s), 180, 180, false, p);
      p.setStrokeWidth(lw * 2);
      cv.drawRect(0, 0, w, h, p);
    }
  }

  /** Kartu Atribut cepat: judul, [kolom angka + tombol Naikkan], kotak centang. Ketukan diteruskan ke elemen web aslinya. */
  private View quickCard(JSONObject q) {
    LinearLayout card = new LinearLayout(act);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setBackground(shape(cCard, 16, cLine, 1));
    card.setPadding(px(15), px(15), px(15), px(15));
    TextView h2 = text(q.optString("h").toUpperCase(), 14, cMut, true);
    h2.setLetterSpacing(0.02f);
    card.addView(h2, lpv(0));
    LinearLayout row = new LinearLayout(act);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    JSONObject in = q.optJSONObject("inp"), bj = q.optJSONObject("btn");
    if (in != null) {
      try { in.put("l", ""); } catch (Throwable t) {}
      row.addView(field(in), new LinearLayout.LayoutParams(px(90), ViewGroup.LayoutParams.WRAP_CONTENT));
    }
    if (bj != null) {
      final int bid = bj.optInt("id", 0);
      View bv = button(bj, new View.OnClickListener() {
        @Override public void onClick(View x) { tap(bid); }
      }, false);
      if (bv instanceof TextView) {
        ((TextView) bv).setSingleLine(false);
        ((TextView) bv).setMaxLines(2);
      }
      LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
      bp.leftMargin = px(10);
      row.addView(bv, bp);
    }
    card.addView(row, lpv(px(10)));
    JSONObject ck = q.optJSONObject("chk");
    if (ck != null) {
      final int cid = ck.optInt("id", 0);
      android.widget.CheckBox cb = new android.widget.CheckBox(act);
      cb.setText(ck.optString("t"));
      cb.setTextColor(visible(col(ck.optString("c"), cTx), cTx));
      cb.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(8f, px(13)));
      cb.setChecked(ck.optInt("on", 0) == 1);
      cb.setButtonTintList(android.content.res.ColorStateList.valueOf(cAc));
      cb.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View x) { tap(cid); }
      });
      card.addView(cb, lpv(px(10)));
    }
    return card;
  }

  private LinearLayout.LayoutParams cell(int left) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    p.leftMargin = left;
    return p;
  }

  private View field(JSONObject o) {
    LinearLayout box = new LinearLayout(act);
    box.setOrientation(LinearLayout.VERTICAL);
    TextView label = text(o.optString("l"), o.optDouble("lfs", 12), visible(col(o.optString("lc"), cMut), cMut), false);
    if (o.optString("l").length() > 0) box.addView(label, lpv(0));

    final int id = o.optInt("id", 0);
    boolean sel = o.optInt("sel", 0) == 1, off = o.optInt("off", 0) == 1;
    double fs = o.optDouble("fs", 15);
    int color = visible(col(o.optString("c"), cTx), cTx);
    boolean mod = o.optInt("mod", 0) == 1;
    if (mod) color = cAc;
    TextView v = sel ? new TextView(act) : new EditText(act);
    v.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(8f, px(fs)));
    v.setTextColor(color);
    v.setIncludeFontPadding(false);
    v.setSingleLine(true);
    v.setText(o.optString("v"));
    v.setBackground(shape(col(o.optString("f"), cInp), o.optDouble("r", 9), mod ? cAc : visible(col(o.optString("bc"), cLine), cLine), 1));
    v.setPadding(px(10), px(8), px(10), px(8));
    v.setMinHeight(px(o.optDouble("hh", fs * 1.45 + 18)));
    v.setMinimumHeight(px(o.optDouble("hh", fs * 1.45 + 18)));
    v.setGravity(Gravity.CENTER_VERTICAL);

    if (off) {
      v.setFocusable(false);
      v.setFocusableInTouchMode(false);
      v.setEnabled(false);
      v.setAlpha(0.5f);
    } else if (sel) {
      v.setEllipsize(TextUtils.TruncateAt.END);
      v.setClickable(true);
      v.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View x) {
          View f = NativeCards.this.box.findFocus();
          if (f != null) {
            hideKeyboard(f);
            f.clearFocus();
          }
          js("window.__nkSel&&window.__nkSel(" + id + ")");
        }
      });
    } else {
      EditText et = (EditText) v;
      if (o.optInt("tx", 0) == 1) {   // kolom teks (layar Tambah pemain)
        et.setInputType(InputType.TYPE_CLASS_TEXT
            | (o.optInt("uri", 0) == 1 ? InputType.TYPE_TEXT_VARIATION_URI : InputType.TYPE_TEXT_FLAG_CAP_WORDS));
      } else {
        et.setInputType(InputType.TYPE_CLASS_NUMBER
            | (o.optInt("dec", 0) == 1 ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
      }
      if (o.optString("ph").length() > 0) {
        et.setHint(o.optString("ph"));
        et.setHintTextColor((cMut & 0x00FFFFFF) | 0x99000000);
      }
      et.setSelectAllOnFocus(true);
      bind(et, id);
    }

    FrameLayout wrap = new FrameLayout(act);
    wrap.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    if (sel) {
      FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
          ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.RIGHT);
      ap.rightMargin = px(10);
      wrap.addView(text("▾", 12, cMut, false), ap);
      v.setPadding(px(10), px(8), px(26), px(8));
    }
    box.addView(wrap, lpv(px(3)));
    return box;
  }


  // ---------- tahap K4: kartu bawah layar Tambah pemain ----------

  private View.OnClickListener tapL(final int id) {
    return new View.OnClickListener() {
      @Override public void onClick(View x) { tap(id); }
    };
  }

  private LinearLayout plainCard() {
    LinearLayout card = new LinearLayout(act);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setBackground(shape(cCard, 16, cLine, 1));
    card.setPadding(px(15), px(15), px(15), px(15));
    return card;
  }

  /** Impor dari PESDB: kolom link + tombol Baca build. */
  private View impCard(JSONObject d) {
    LinearLayout card = plainCard();
    card.addView(text(d.optString("h"), 15, cTx, true), lpv(0));
    if (d.optString("nl").length() > 0) card.addView(text(d.optString("nl"), 12, cMut, false), lpv(px(10)));
    LinearLayout row = new LinearLayout(act);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    JSONObject in = d.optJSONObject("inp");
    if (in != null) row.addView(field(in), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    JSONObject bj = d.optJSONObject("btn");
    if (bj != null) {
      LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      bp.leftMargin = px(8);
      row.addView(button(bj, tapL(bj.optInt("id", 0)), false), bp);
    }
    card.addView(row, lpv(px(3)));
    if (d.optString("note").length() > 0) card.addView(text(d.optString("note"), 12, cMut, false), lpv(px(10)));
    return card;
  }

  private View counter(String label, String val, boolean over) {
    LinearLayout c = new LinearLayout(act);
    c.setOrientation(LinearLayout.VERTICAL);
    c.setBackground(shape(cBg2, 10, cLine, 1));
    c.setPadding(px(8), px(8), px(8), px(8));
    TextView l = text(label, 10, cMut, false);
    l.setLetterSpacing(0.06f);
    l.setGravity(Gravity.CENTER);
    TextView v = text(val, 22, over ? 0xFFFF6B6B : cTx, true);
    v.setGravity(Gravity.CENTER);
    c.addView(l, lpv(0));
    c.addView(v, lpv(0));
    return c;
  }

  /** Progresi / build: penghitung Used/Remaining, kontrol, petunjuk, kisi level, tombol Terapkan / Reset. */
  private View bldCard(JSONObject d) {
    JSONObject g = d.optJSONObject("grid");
    LinearLayout card = (LinearLayout) gridCard(g == null ? new JSONObject() : g);
    LinearLayout top = new LinearLayout(act);
    top.setOrientation(LinearLayout.HORIZONTAL);
    top.addView(counter("USED", d.optString("used"), false), cell(0));
    top.addView(counter("REMAINING", d.optString("rem"), d.optInt("over", 0) == 1), cell(px(8)));
    card.addView(top, 0, lpv(0));
    LinearLayout ctl = new LinearLayout(act);
    ctl.setOrientation(LinearLayout.HORIZONTAL);
    ctl.setGravity(Gravity.BOTTOM);
    JSONObject rb = d.optJSONObject("rb"), ps = d.optJSONObject("pos"), mx = d.optJSONObject("max");
    if (rb != null) {
      LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      bp.rightMargin = px(8);
      bp.bottomMargin = px(1);
      ctl.addView(button(rb, tapL(rb.optInt("id", 0)), false), bp);
    }
    if (ps != null) ctl.addView(field(ps), cell(0));
    if (mx != null) ctl.addView(field(mx), cell(px(8)));
    card.addView(ctl, 1, lpv(px(10)));
    int at = 2;
    if (d.optString("hint").length() > 0) {
      card.addView(text(d.optString("hint"), 12, cMut, false), at, lpv(px(10)));
      at++;
    }
    View fr = card.getChildAt(at);
    if (fr != null && fr.getLayoutParams() instanceof LinearLayout.LayoutParams) {
      ((LinearLayout.LayoutParams) fr.getLayoutParams()).topMargin = px(10);
    }
    JSONObject ab = d.optJSONObject("ab"), rl = d.optJSONObject("rl");
    if (ab != null || rl != null) {
      LinearLayout br = new LinearLayout(act);
      br.setOrientation(LinearLayout.HORIZONTAL);
      if (ab != null) {
        br.addView(button(ab, tapL(ab.optInt("id", 0)), false),
            new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      }
      if (rl != null) {
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.leftMargin = px(8);
        br.addView(button(rl, tapL(rl.optInt("id", 0)), false), rp);
      }
      card.addView(br, lpv(px(12)));
    }
    return card;
  }

  private static String norm(String s) {
    return s == null ? "" : s.toLowerCase().replaceAll("[^a-z0-9]", "");
  }

  /** Skill bawaan: kotak cari (chip yang tak cocok dipudarkan, tinggi kartu tetap) + chip centang. */
  private View askCard(JSONObject d) {
    LinearLayout card = plainCard();
    LinearLayout row = new LinearLayout(act);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    final EditText q = new EditText(act);
    JSONObject qj = d.optJSONObject("q");
    double fs = qj == null ? 14 : qj.optDouble("fs", 14);
    q.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(8f, px(fs)));
    q.setTextColor(qj == null ? cTx : visible(col(qj.optString("c"), cTx), cTx));
    q.setHint(d.optString("ph"));
    q.setHintTextColor((cMut & 0x00FFFFFF) | 0x99000000);
    q.setSingleLine(true);
    q.setIncludeFontPadding(false);
    q.setInputType(InputType.TYPE_CLASS_TEXT);
    q.setImeOptions(EditorInfo.IME_ACTION_DONE);
    q.setText(skQuery);
    q.setBackground(shape(qj == null ? cInp : col(qj.optString("f"), cInp), qj == null ? 9 : qj.optDouble("r", 9),
        qj == null ? cLine : visible(col(qj.optString("bc"), cLine), cLine), 1));
    q.setPadding(px(10), px(8), px(10), px(8));
    q.setMinHeight(px(qj == null ? 38 : qj.optDouble("hh", 38)));
    q.setGravity(Gravity.CENTER_VERTICAL);
    row.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    JSONObject cj = d.optJSONObject("clr");
    if (cj != null) {
      LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      bp.leftMargin = px(8);
      row.addView(button(cj, tapL(cj.optInt("id", 0)), false), bp);
    }
    card.addView(row, lpv(0));

    final Flow fl = new Flow(act, px(6), px(6));
    JSONArray cs = d.optJSONArray("chips");
    for (int i = 0; cs != null && i < cs.length(); i++) {
      JSONObject c = cs.optJSONObject(i);
      if (c == null) continue;
      final int cid = c.optInt("id", 0);
      boolean on = c.optInt("on", 0) == 1;
      TextView t = text(c.optString("t"), 12, on ? 0xFF06101F : visible(cTx, cTx), on);
      t.setBackground(shape(on ? cAc : cSf, 99, on ? cAc : cLine, 1));
      t.setPadding(px(10), px(6), px(10), px(6));
      t.setTag(norm(c.optString("t")));
      t.setClickable(true);
      t.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View x) {
          View f = box.findFocus();
          if (f != null) {
            hideKeyboard(f);
            f.clearFocus();
          }
          tap(cid);
        }
      });
      fl.addView(t);
    }
    card.addView(fl, lpv(px(12)));
    final Runnable filter = new Runnable() {
      @Override public void run() {
        String k = norm(skQuery);
        for (int i = 0; i < fl.getChildCount(); i++) {
          View c = fl.getChildAt(i);
          boolean hit = k.length() == 0 || String.valueOf(c.getTag()).contains(k);
          c.setAlpha(hit ? 1f : 0.25f);
        }
      }
    };
    filter.run();
    q.addTextChangedListener(new TextWatcher() {
      @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
      @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
      @Override public void afterTextChanged(Editable s) {
        skQuery = s.toString();
        filter.run();
      }
    });
    q.setOnFocusChangeListener(new View.OnFocusChangeListener() {
      @Override public void onFocusChange(View v, boolean has) {
        if (has) {
          editing = true;
        } else {
          editing = false;
          main.post(new Runnable() {
            @Override public void run() {
              if (editing || pending == null) return;
              String p = pending;
              pending = null;
              apply(p);
            }
          });
        }
      }
    });
    q.setOnEditorActionListener(new TextView.OnEditorActionListener() {
      @Override public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent ev) {
        if (actionId == EditorInfo.IME_ACTION_DONE) {
          hideKeyboard(v);
          v.clearFocus();
          return true;
        }
        return false;
      }
    });
    if (d.optString("hint").length() > 0) card.addView(text(d.optString("hint"), 12, cMut, false), lpv(px(10)));
    return card;
  }

  /** Kolom ketik: isi disalin ke kolom web tiap berubah, lalu disimpan saat fokus lepas / tombol Selesai. */
  private void bind(final EditText et, final int id) {
    et.setImeOptions(EditorInfo.IME_ACTION_DONE);
    et.addTextChangedListener(new TextWatcher() {
      @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
      @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
      @Override public void afterTextChanged(Editable s) {
        js("window.__nkDraft&&window.__nkDraft(" + id + "," + JSONObject.quote(s.toString()) + ")");
      }
    });
    et.setOnFocusChangeListener(new View.OnFocusChangeListener() {
      @Override public void onFocusChange(View v, boolean has) {
        if (has) {
          editing = true;
          final String reveal = "window.__nkReveal&&window.__nkReveal(" + id + ")";
          main.postDelayed(new Runnable() {
            @Override public void run() { if (et.hasFocus()) js(reveal); }
          }, 380);
        } else {
          commit(id);
        }
      }
    });
    et.setOnEditorActionListener(new TextView.OnEditorActionListener() {
      @Override public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent ev) {
        if (actionId == EditorInfo.IME_ACTION_DONE) {
          hideKeyboard(v);
          v.clearFocus();
          return true;
        }
        return false;
      }
    });
  }

  /** Fokus lepas: simpan lewat halaman, lalu pulihkan pembaruan tertunda bila tidak pindah ke kolom lain. */
  private void commit(int id) {
    editing = false;
    js("window.__nkCommit&&window.__nkCommit(" + id + ")");
    main.post(new Runnable() {
      @Override public void run() {
        if (editing || pending == null) return;
        String p = pending;
        pending = null;
        apply(p);
      }
    });
  }
}
