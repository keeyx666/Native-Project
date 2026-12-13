package com.x.keeyx;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Daftar XI native (tahap J): daftar Substitutes / Reserves + bilah urutan di mode XI digambar View Android.
 * Lapangan (pitch) dan geser-tukar dari lapangan tetap web. Kolom daftar di halaman disembunyikan dan diberi tinggi
 * sama dengan tinggi daftar native; daftar native diikutkan ke posisi gulir halaman lewat pos().
 * Ketukan menekan elemen aslinya (window.__xiTap / __xiSel). Gagal -> window.__xiOff() mengembalikan tampilan web.
 */
public final class NativeXi {

  /** Contoh terakhir: dipakai lapangan native (NativePitch) untuk menjatuhkan pemain ke baris daftar. */
  static NativeXi last;

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());

  private FrameLayout box;
  private LinearLayout inner;
  private float sc = 1f;
  private boolean dead = false;
  private double rx, ry, cx, cy;
  private double lastH = -1;
  // tampil hanya setelah posisi gulir pertama diterima (mencegah kedipan di posisi salah)
  private boolean got = false, want = false;
  private int cTx = 0xFFEEF3FF, cAc = 0xFF5AA2FF, cAc2 = 0xFF2F6FD6, cLine = 0xFF2A3A5C, cSf = 0xFF223457,
      cMut = 0xFF93A4C6, cBg2 = 0xFF121A2E, cWarn = 0xFFFFC857, cCard = 0xFF18233B;

  NativeXi(Activity a, WebView w) {
    act = a;
    web = w;
    last = this;
  }

  private int px(double css) { return Math.max(0, Math.round((float) (css * sc))); }

  private void js(String code) {
    try { web.evaluateJavascript("(function(){try{" + code + "}catch(e){}})()", null); } catch (Throwable t) {}
  }

  private void tap(int id) {
    if (id > 0) js("window.__xiTap&&window.__xiTap(" + id + ")");
  }

  // ---------- dari halaman ----------

  @JavascriptInterface
  public void sync(final String json) {
    main.post(new Runnable() {
      @Override public void run() { apply(json); }
    });
  }

  /** Posisi kiri-atas kolom daftar (px CSS, relatif layar halaman); dipanggil tiap gulir. */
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
        cTx = NativePanel.color(th.optString("tx"), cTx);
        cAc = NativePanel.color(th.optString("ac"), cAc);
        cAc2 = NativePanel.color(th.optString("ac2"), cAc2);
        cLine = NativePanel.color(th.optString("line"), cLine);
        cSf = NativePanel.color(th.optString("sf"), cSf);
        cMut = NativePanel.color(th.optString("mut"), cMut);
        cBg2 = NativePanel.color(th.optString("bg2"), cBg2);
        cWarn = NativePanel.color(th.optString("warn"), cWarn);
        cCard = NativePanel.color(th.optString("card"), cCard);
      }
      int cw = Math.round((float) o.optDouble("w") * sc);
      inner.removeAllViews();
      FrameLayout.LayoutParams ip = (FrameLayout.LayoutParams) inner.getLayoutParams();
      ip.width = cw;
      ip.gravity = Gravity.TOP | Gravity.LEFT;
      inner.setLayoutParams(ip);

      JSONObject sort = o.optJSONObject("sort");
      if (sort != null) inner.addView(sortBar(sort), lpv(0));
      JSONArray ls = o.optJSONArray("lists");
      if (ls != null) for (int i = 0; i < ls.length(); i++) {
        inner.addView(list(ls.getJSONObject(i)), lpv(inner.getChildCount() == 0 ? 0 : px(12)));
      }
      // tinggi daftar native dilaporkan ke halaman supaya kolom web yang disembunyikan setinggi itu
      inner.measure(View.MeasureSpec.makeMeasureSpec(cw, View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
      double hCss = inner.getMeasuredHeight() / (double) sc;
      if (Math.abs(hCss - lastH) > 0.5) {
        lastH = hCss;
        js("window.__xiH&&window.__xiH(" + hCss + ")");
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
    box = new ScrollPass(act);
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

  /**
   * Ketukan tetap ditangani baris native, tetapi geseran diteruskan ke WebView supaya halaman XI bisa digulir
   * walau jari mulai di atas daftar.
   */
  private final class ScrollPass extends FrameLayout {
    private final int slop;
    private float sx, sy;
    private long downTime;
    private boolean fwd = false;

    ScrollPass(android.content.Context c) {
      super(c);
      slop = android.view.ViewConfiguration.get(c).getScaledTouchSlop();
    }

    private void toWeb(android.view.MotionEvent src, int action, float rawX, float rawY) {
      int[] a = new int[2];
      web.getLocationOnScreen(a);
      android.view.MotionEvent m = android.view.MotionEvent.obtain(downTime, src.getEventTime(), action, rawX - a[0], rawY - a[1], 0);
      web.dispatchTouchEvent(m);
      m.recycle();
    }

    @Override
    public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
      int am = e.getActionMasked();
      if (am == android.view.MotionEvent.ACTION_DOWN) {
        sx = e.getRawX();
        sy = e.getRawY();
        downTime = e.getDownTime();
        fwd = false;
        return false;
      }
      if (am == android.view.MotionEvent.ACTION_MOVE && !fwd
          && Math.abs(e.getRawY() - sy) > slop && Math.abs(e.getRawY() - sy) > Math.abs(e.getRawX() - sx)) {
        fwd = true;
        toWeb(e, android.view.MotionEvent.ACTION_DOWN, sx, sy);
        toWeb(e, android.view.MotionEvent.ACTION_MOVE, e.getRawX(), e.getRawY());
        return true;
      }
      return fwd;
    }

    @Override
    public boolean onTouchEvent(android.view.MotionEvent e) {
      if (!fwd) return false;
      int am = e.getActionMasked();
      toWeb(e, am, e.getRawX(), e.getRawY());
      if (am == android.view.MotionEvent.ACTION_UP || am == android.view.MotionEvent.ACTION_CANCEL) fwd = false;
      return true;
    }
  }

  private void hide() {
    lastH = -1;
    got = false;
    want = false;
    if (box == null || box.getVisibility() != View.VISIBLE) return;
    box.setVisibility(View.GONE);
  }

  private void fail() {
    dead = true;
    try { if (box != null) box.setVisibility(View.GONE); } catch (Throwable t) {}
    try { web.evaluateJavascript("window.__xiOff&&window.__xiOff()", null); } catch (Throwable t) {}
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

  private GradientDrawable shape(int fill, double rCss, int stroke, double swCss) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(fill);
    g.setCornerRadius(px(rCss));
    if (stroke != 0 && swCss > 0) g.setStroke(Math.max(1, px(swCss)), stroke);
    return g;
  }

  private LinearLayout.LayoutParams lpv(int top) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    p.topMargin = top;
    return p;
  }

  private TextView pill(String label) {
    TextView t = text(label, 14, cTx, false);
    t.setGravity(Gravity.CENTER_VERTICAL);
    t.setBackground(shape(cSf, 10, cLine, 1));
    t.setPadding(px(12), px(10), px(12), px(10));
    t.setMinHeight(px(42));
    t.setClickable(true);
    return t;
  }

  /** Bilah urutan: pilihan "Urut: ..." + tombol arah. */
  private View sortBar(JSONObject s) throws Exception {
    LinearLayout row = new LinearLayout(act);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setPadding(0, 0, 0, px(10));
    final int sid = s.optInt("id", 0);
    final JSONArray opts = s.optJSONArray("opts");
    final String cur = s.optString("cur");
    TextView sel = pill(s.optString("t") + "  ▾");
    sel.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) { pick(sid, opts, cur); }
    });
    row.addView(sel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    JSONObject d = s.optJSONObject("dir");
    if (d != null) {
      TextView b = pill(d.optString("x"));
      b.setGravity(Gravity.CENTER);
      final int did = d.optInt("id", 0);
      b.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View v) { tap(did); }
      });
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      p.leftMargin = px(8);
      row.addView(b, p);
    }
    return row;
  }

  private void pick(final int id, JSONArray opts, String cur) {
    try {
      if (opts == null || opts.length() == 0) return;
      final String[] vals = new String[opts.length()];
      CharSequence[] labs = new CharSequence[opts.length()];
      int at = 0;
      for (int i = 0; i < opts.length(); i++) {
        JSONObject o = opts.getJSONObject(i);
        vals[i] = o.optString("v");
        labs[i] = o.optString("l");
        if (vals[i].equals(cur)) at = i;
      }
      new AlertDialog.Builder(act).setSingleChoiceItems(labs, at, new DialogInterface.OnClickListener() {
        @Override public void onClick(DialogInterface d, int w) {
          js("window.__xiSel&&window.__xiSel(" + id + "," + JSONObject.quote(vals[w]) + ")");
          d.dismiss();
        }
      }).show();
    } catch (Throwable t) {}
  }

  /** Satu kartu daftar: judul + jumlah, kepala kolom, baris pemain. */
  private View list(JSONObject n) throws Exception {
    LinearLayout card = new LinearLayout(act);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setBackground(shape(cCard, 12, cLine, 1));
    card.setClipToOutline(true);

    LinearLayout h3 = new LinearLayout(act);
    h3.setOrientation(LinearLayout.HORIZONTAL);
    h3.setBackgroundColor(cBg2);
    h3.setPadding(px(14), px(10), px(14), px(10));
    TextView t = text(n.optString("t"), 13, cMut, true);
    t.setLetterSpacing(0.08f);
    h3.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    TextView c = text(n.optString("c"), 13, cTx, false);
    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    cp.leftMargin = px(6);
    h3.addView(c, cp);
    card.addView(h3, lpv(0));
    card.addView(line(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

    JSONArray rows = n.optJSONArray("rows");
    if (rows == null || rows.length() == 0) {
      TextView p = text(n.optString("hint"), 12.5, cMut, false);
      p.setPadding(px(12), px(12), px(12), px(12));
      card.addView(p, lpv(0));
      return card;
    }
    LinearLayout head = cells(px(12), px(7));
    TextView[] hs = new TextView[] {
      text(n.optString("h0", "POS"), 11, cMut, false), text(n.optString("h1", "PEMAIN"), 11, cMut, false),
      text(n.optString("h2", "STATUS"), 11, cMut, false), text(n.optString("h3", "LELAH"), 11, cMut, false) };
    addCells(head, hs[0], hs[1], hs[2], hs[3]);
    card.addView(head, lpv(0));
    card.addView(line(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
    for (int i = 0; i < rows.length(); i++) {
      card.addView(row(rows.getJSONObject(i)), lpv(0));
      if (i < rows.length() - 1) card.addView(line(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
    }
    return card;
  }

  private View line() {
    View v = new View(act);
    v.setBackgroundColor((cLine & 0x00FFFFFF) | 0x80000000);
    return v;
  }

  private LinearLayout cells(int padH, int padV) {
    LinearLayout l = new LinearLayout(act);
    l.setOrientation(LinearLayout.HORIZONTAL);
    l.setGravity(Gravity.CENTER_VERTICAL);
    l.setPadding(padH, padV, padH, padV);
    return l;
  }

  /** Empat kolom: POS (44), PEMAIN (sisa), STATUS (52), LELAH (44), sama dengan grid di halaman. */
  private void addCells(LinearLayout l, View a, View b, View c, View d) {
    if (a instanceof TextView) ((TextView) a).setGravity(Gravity.CENTER);
    if (c instanceof TextView) ((TextView) c).setGravity(Gravity.CENTER);
    if (d instanceof TextView) ((TextView) d).setGravity(Gravity.CENTER);
    l.addView(a, new LinearLayout.LayoutParams(px(44), ViewGroup.LayoutParams.WRAP_CONTENT));
    LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    bp.leftMargin = px(8);
    l.addView(b, bp);
    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(px(52), ViewGroup.LayoutParams.WRAP_CONTENT);
    cp.leftMargin = px(8);
    l.addView(c, cp);
    LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(px(44), ViewGroup.LayoutParams.WRAP_CONTENT);
    dp.leftMargin = px(8);
    l.addView(d, dp);
  }

  // ---------- jatuhkan dari lapangan native ----------

  private View hoverRow;

  /** Id baris (id elemen web) di titik layar (px fisik), 0 = tidak ada baris di sana. */
  int rowAt(int rawX, int rawY) {
    try {
      if (box == null || box.getVisibility() != View.VISIBLE || inner == null) return 0;
      Rect vis = new Rect();
      if (!box.getGlobalVisibleRect(vis) || !vis.contains(rawX, rawY)) return 0;
      View v = findRow(inner, rawX, rawY);
      return v == null ? 0 : ((Integer) v.getTag()).intValue();
    } catch (Throwable t) {
      return 0;
    }
  }

  private View findRow(View v, int x, int y) {
    if (v.getTag() instanceof Integer && v.isClickable()) {
      int[] l = new int[2];
      v.getLocationOnScreen(l);
      return (x >= l[0] && x < l[0] + v.getWidth() && y >= l[1] && y < l[1] + v.getHeight()) ? v : null;
    }
    if (v instanceof ViewGroup) {
      ViewGroup g = (ViewGroup) v;
      for (int i = 0; i < g.getChildCount(); i++) {
        View r = findRow(g.getChildAt(i), x, y);
        if (r != null) return r;
      }
    }
    return null;
  }

  /** Beri sorotan pada baris dengan id tersebut (0 = hapus sorotan). */
  void hover(int id) {
    try {
      if (hoverRow != null) {
        hoverRow.setForeground(null);
        hoverRow = null;
      }
      if (id <= 0 || inner == null) return;
      View f = findById(inner, id);
      if (f != null) {
        f.setForeground(new ColorDrawable((cAc & 0x00FFFFFF) | 0x55000000));
        hoverRow = f;
      }
    } catch (Throwable t) {}
  }

  private View findById(View v, int id) {
    if (v.getTag() instanceof Integer && ((Integer) v.getTag()).intValue() == id && v.isClickable()) return v;
    if (v instanceof ViewGroup) {
      ViewGroup g = (ViewGroup) v;
      for (int i = 0; i < g.getChildCount(); i++) {
        View r = findById(g.getChildAt(i), id);
        if (r != null) return r;
      }
    }
    return null;
  }

  private View row(JSONObject o) {
    final int id = o.optInt("id", 0);
    boolean emp = o.optInt("emp", 0) == 1;
    int rc = col(o.optString("rc"), 0xFF4A90E2);
    LinearLayout r = cells(px(12), px(7));
    if (o.optInt("sel", 0) == 1) r.setBackgroundColor(cAc2);
    if (emp) r.setAlpha(0.55f);

    TextView chip = text(o.optString("chip"), 12, 0xFF06101F, true);
    chip.setBackground(shape(rc, 5, 0, 0));
    chip.setPadding(0, px(3), 0, px(3));

    LinearLayout who = new LinearLayout(act);
    who.setOrientation(LinearLayout.HORIZONTAL);
    who.setGravity(Gravity.CENTER_VERTICAL);
    FrameLayout face = new FrameLayout(act);
    GradientDrawable fg = shape(cSf, 20, rc, 2);
    fg.setShape(GradientDrawable.OVAL);
    face.setBackground(fg);
    face.setClipToOutline(true);
    String src = o.optString("img");
    String ini = o.optString("ini");
    TextView it = text(ini, 14, cMut, true);
    face.addView(it, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    if (src.length() > 0 && NativeList.last != null) {
      ImageView iv = new ImageView(act);
      iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
      face.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
      NativeList.last.load(iv, src);
    }
    who.addView(face, new LinearLayout.LayoutParams(px(40), px(40)));
    TextView nm = text(o.optString("name"), 14, cTx, true);
    nm.setSingleLine(true);
    nm.setEllipsize(TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    np.leftMargin = px(9);
    who.addView(nm, np);

    TextView st = text(o.optString("st"), 14, col(o.optString("stc"), cMut), true);
    LinearLayout fa = new LinearLayout(act);
    fa.setOrientation(LinearLayout.VERTICAL);
    fa.setGravity(Gravity.CENTER_HORIZONTAL);
    TextView fv = text(o.optString("fa"), 13, o.optInt("hi", 0) == 1 ? cWarn : cTx, o.optInt("hi", 0) == 1);
    fa.addView(fv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    if (o.optInt("inj", 0) == 1) {
      TextView ij = text(MusicService.en ? "injured" : "cedera", 9, cWarn, false);
      fa.addView(ij, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }
    addCells(r, chip, who, st, fa);
    r.setTag(Integer.valueOf(id));
    r.setClickable(true);
    r.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) { tap(id); }
    });
    return r;
  }
}
