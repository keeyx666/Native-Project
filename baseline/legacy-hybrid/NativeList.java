package com.x.keeyx;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Base64;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Daftar native (tahap H + I): tab Ringkasan, Pemain, Keuangan, Pelatih, dan Sejarah digambar ListView Android.
 *
 * Isi #view tetap dibuat halaman (sumber data & logika). native-list.js membacanya, mengirim JSON lewat
 * AndroidList.sync(), dan menyembunyikan #scr. Ketukan di sini menekan elemen aslinya lewat window.__nlTap /
 * window.__nlSel, jadi logika (edit, hapus, ganti klub, tambah dana, dst.) tidak ditulis ulang.
 * Gagal -> window.__nlOff() mengembalikan tampilan web. View ditaruh tepat di atas WebView, di bawah panel native lain.
 */
public final class NativeList {

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final ExecutorService pool = Executors.newFixedThreadPool(3);
  private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
    @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
  };

  private FrameLayout box;
  private ListView lv;
  private Adp ad;
  private JSONArray items = new JSONArray();
  private float sc = 1f;
  private boolean dead = false;
  // Slider sedang digeser: jangan bangun ulang daftar (slider yang sedang disentuh akan terlepas). JSON terbaru disimpan, dipasang saat lepas.
  private boolean drag = false;
  private String pending = null;
  private String kind = "", clubLogo = "", ua = "";
  private int cTx = 0xFFEEF3FF, cAc = 0xFF5AA2FF, cAc2 = 0xFF2F6FD6, cLine = 0xFF2A3A5C, cSf = 0xFF223457,
      cMut = 0xFF93A4C6, cBg2 = 0xFF121A2E, cWarn = 0xFFFFC857, cCard = 0xFF18233B;

  /** Dipakai NativeXi untuk memuat gambar lewat cache yang sama. */
  static NativeList last;

  NativeList(Activity a, WebView w) {
    last = this;
    act = a;
    web = w;
    try { ua = w.getSettings().getUserAgentString(); } catch (Throwable t) {}
  }

  private int px(double css) { return Math.max(0, Math.round((float) (css * sc))); }

  private long ms(long v) {
    try {
      float k = Settings.Global.getFloat(act.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
      return (long) (v * k);
    } catch (Throwable t) {
      return v;
    }
  }

  private void js(String code) {
    try { web.evaluateJavascript("(function(){try{" + code + "}catch(e){}})()", null); } catch (Throwable t) {}
  }

  private void tap(int id) {
    if (id > 0) js("window.__nlTap&&window.__nlTap(" + id + ")");
  }

  // ---------- dari halaman ----------

  @JavascriptInterface
  public void sync(final String json) {
    main.post(new Runnable() {
      @Override public void run() { apply(json); }
    });
  }

  private void flush() {
    if (pending == null) return;
    String p = pending;
    pending = null;
    apply(p);
  }

  private void apply(String json) {
    if (dead) return;
    if (drag) {
      pending = json;
      return;
    }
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
      FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) box.getLayoutParams();
      int w = Math.round((float) o.optDouble("w") * sc), h = Math.round((float) o.optDouble("h") * sc);
      int x = ox + Math.round((float) o.optDouble("x") * sc), y = oy + Math.round((float) o.optDouble("y") * sc);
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
      clubLogo = o.optString("cl", "");
      String k = o.optString("kind", "");
      boolean newKind = !k.equals(kind);
      kind = k;
      JSONArray it = o.optJSONArray("items");
      items = it == null ? new JSONArray() : it;
      lv.setPadding(0, px(8), 0, px(28));
      ad.notifyDataSetChanged();
      if (newKind) lv.setSelection(0);

      if (box.getVisibility() != View.VISIBLE) {
        box.animate().cancel();
        box.setAlpha(0f);
        box.setVisibility(View.VISIBLE);
        box.animate().alpha(1f).setDuration(ms(140)).start();
      }
    } catch (Throwable t) {
      fail();
    }
  }

  private void ensure() {
    if (box != null) return;
    box = new FrameLayout(act);
    box.setVisibility(View.GONE);
    lv = new ListView(act);
    lv.setDivider(null);
    lv.setDividerHeight(0);
    lv.setClipToPadding(false);
    lv.setVerticalScrollBarEnabled(false);
    lv.setOverScrollMode(View.OVER_SCROLL_NEVER);
    lv.setSelector(android.R.color.transparent);
    lv.setCacheColorHint(0);
    ad = new Adp();
    lv.setAdapter(ad);
    box.addView(lv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    ViewGroup root = (ViewGroup) act.findViewById(android.R.id.content);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(10, 10, Gravity.TOP | Gravity.LEFT);
    // tepat di atas WebView, di bawah panel native lain (Pengaturan, popup, panel musik) yang ditambahkan belakangan
    if (root.getChildCount() >= 1) root.addView(box, 1, lp);
    else root.addView(box, lp);
  }

  private void hide() {
    if (box == null || box.getVisibility() != View.VISIBLE) return;
    box.animate().cancel();
    box.setVisibility(View.GONE);
  }

  /** Gagal: kembalikan tampilan web seperti semula. */
  private void fail() {
    dead = true;
    try { if (box != null) box.setVisibility(View.GONE); } catch (Throwable t) {}
    try { web.evaluateJavascript("window.__nlOff&&window.__nlOff()", null); } catch (Throwable t) {}
  }

  // ---------- adapter ----------

  private final class Adp extends BaseAdapter {
    @Override public int getCount() { return items.length(); }
    @Override public Object getItem(int i) { return null; }
    @Override public long getItemId(int i) { return i; }
    @Override public int getViewTypeCount() { return 3; }
    @Override public boolean isEnabled(int i) { return false; } // ketukan ditangani view di dalam item
    @Override public int getItemViewType(int i) {
      String k = items.optJSONObject(i) == null ? "" : items.optJSONObject(i).optString("k");
      return k.equals("pl") ? 1 : k.equals("sec") ? 2 : 0;
    }
    @Override public View getView(int i, View cv, ViewGroup parent) {
      JSONObject o = items.optJSONObject(i);
      if (o == null) return new View(act);
      try {
        String k = o.optString("k");
        if (k.equals("pl")) {
          PH h = cv != null && cv.getTag() instanceof PH ? (PH) cv.getTag() : newPlayer();
          bindPlayer(h, o);
          return h.root;
        }
        if (k.equals("sec")) {
          TextView t = text(o.optString("x"), 15, cAc2, true);
          t.setPadding(px(14), px(10), px(14), px(2));
          return t;
        }
        FrameLayout w = new FrameLayout(act);
        w.setPadding(px(12), 0, px(12), px(8));
        w.addView(node(o), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return w;
      } catch (Throwable t) {
        return new View(act);
      }
    }
  }

  // ---------- pembangun view umum ----------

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

  private int col(String s, int def) { return NativePanel.color(s, def); }

  /** Latar dari gaya halaman: gradasi f2->g kalau ada, kalau tidak warna isi. */
  private GradientDrawable bgOf(JSONObject s, int defFill, double defR) {
    GradientDrawable g = new GradientDrawable();
    String f2 = s.optString("f2"), gg = s.optString("g");
    int f = col(s.optString("f"), 0);
    if (f2.length() > 0 && gg.length() > 0 && (f >>> 24) < 40) {
      g.setOrientation(GradientDrawable.Orientation.TL_BR);
      g.setColors(new int[] { col(f2, defFill), col(gg, defFill) });
    } else {
      g.setColor((f >>> 24) < 8 ? defFill : f);
    }
    g.setCornerRadius(px(s.optDouble("r", defR)));
    double bw = s.optDouble("bw", 0);
    String bc = s.optString("bc");
    if (bw > 0 && bc.length() > 0) g.setStroke(Math.max(1, px(bw)), col(bc, cLine));
    return g;
  }

  private TextView button(JSONObject n, int gravity, boolean arrow) {
    TextView t = new TextView(act);
    boolean sm = n.optInt("sm", 0) == 1;
    String label = n.optString(arrow ? "t" : "x");
    t.setText(arrow ? label + "  \u25BE" : label);
    t.setGravity(gravity);
    t.setIncludeFontPadding(false);
    t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    t.setTextColor(col(n.optString("c"), cTx));
    t.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(9f, px(n.optDouble("fs", 14))));
    t.setBackground(bgOf(n, cSf, 10));
    t.setPadding(px(12), px(sm ? 6 : 10), px(12), px(sm ? 6 : 10));
    t.setMinHeight(px(sm ? 32 : 42));
    if (n.optInt("dis", 0) == 1) {
      t.setAlpha(0.45f);
    } else {
      t.setClickable(true);
      final int id = n.optInt("id", 0);
      if (arrow) {
        final JSONObject nn = n;
        t.setOnClickListener(new View.OnClickListener() {
          @Override public void onClick(View v) { pick(id, nn); }
        });
      } else {
        t.setOnClickListener(new View.OnClickListener() {
          @Override public void onClick(View v) { tap(id); }
        });
      }
    }
    return t;
  }

  private LinearLayout vbox() {
    LinearLayout l = new LinearLayout(act);
    l.setOrientation(LinearLayout.VERTICAL);
    return l;
  }

  private LinearLayout.LayoutParams lpv(int top) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    p.topMargin = top;
    return p;
  }

  private void addKids(LinearLayout parent, JSONArray ks, int gap) throws Exception {
    if (ks == null) return;
    for (int i = 0; i < ks.length(); i++) {
      JSONObject c = ks.getJSONObject(i);
      View v = node(c);
      if (v != null) parent.addView(v, lpv(parent.getChildCount() == 0 ? 0 : gap));
    }
  }

  /** Satu simpul JSON -> View. */
  private View node(JSONObject n) throws Exception {
    String k = n.optString("k");
    if (k.equals("card")) return card(n);
    if (k.equals("box")) {
      LinearLayout l = vbox();
      addKids(l, n.optJSONArray("kids"), px(8));
      return l;
    }
    if (k.equals("chip")) {
      TextView t = text(n.optString("x"), n.optDouble("fs", 13), col(n.optString("c"), cAc), false);
      t.setLetterSpacing(0.18f);
      t.setPadding(px(16), px(3), px(16), px(3));
      GradientDrawable g = shape(col(n.optString("f"), 0x00000000), 99, col(n.optString("bc"), cAc), 1.5);
      t.setBackground(g);
      LinearLayout w = new LinearLayout(act);
      w.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      return w;
    }
    if (k.equals("h2")) return text(n.optString("x"), n.optInt("s", 0) == 1 ? 15 : 17, cTx, true);
    if (k.equals("lbl")) return text(n.optString("x"), 12, cMut, false);
    if (k.equals("p")) {
      boolean hint = n.optInt("h", 0) == 1, warn = n.optInt("w", 0) == 1;
      TextView t = text(n.optString("x"), hint ? 12.5 : 14, warn ? cWarn : hint ? cMut : cTx, false);
      t.setLineSpacing(0, 1.15f);
      return t;
    }
    if (k.equals("grid")) {
      LinearLayout l = vbox();
      JSONArray ks = n.optJSONArray("kids");
      int cols = Math.max(1, Math.min(4, n.optInt("cols", 2)));
      if (ks != null) {
        LinearLayout row = null;
        for (int i = 0; i < ks.length(); i++) {
          if (i % cols == 0) {
            row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            l.addView(row, lpv(i == 0 ? 0 : px(10)));
          }
          View c = node(ks.getJSONObject(i));
          LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
          if (i % cols != 0) p.leftMargin = px(10);
          row.addView(c, p);
        }
        int rest = ks.length() % cols;
        if (rest != 0 && row != null) {
          for (int j = rest; j < cols; j++) {
            View sp = new View(act);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, 1, 1f);
            p.leftMargin = px(10);
            row.addView(sp, p);
          }
        }
      }
      return l;
    }
    if (k.equals("stat")) {
      LinearLayout l = vbox();
      JSONObject st = n.optJSONObject("st");
      l.setBackground(bgOf(st == null ? new JSONObject() : st, cBg2, 12));
      l.setPadding(px(12), px(10), px(12), px(10));
      TextView a = text(n.optString("l"), 11, cMut, false);
      TextView b = text(n.optString("v"), 17, cTx, true);
      b.setSingleLine(false);
      l.addView(a, lpv(0));
      l.addView(b, lpv(px(2)));
      addKids(l, n.optJSONArray("kids"), px(8));
      return l;
    }
    if (k.equals("row")) {
      LinearLayout l = new LinearLayout(act);
      l.setOrientation(LinearLayout.HORIZONTAL);
      l.setGravity(Gravity.CENTER_VERTICAL);
      JSONArray ks = n.optJSONArray("kids");
      boolean hasInp = false;
      if (ks != null) for (int i = 0; i < ks.length(); i++) if ("inp".equals(ks.getJSONObject(i).optString("k"))) hasInp = true;
      if (ks != null) for (int i = 0; i < ks.length(); i++) {
        JSONObject kn = ks.getJSONObject(i);
        View c = node(kn);
        if (c == null) continue;
        boolean fit = hasInp && "btn".equals(kn.optString("k"));
        LinearLayout.LayoutParams p = fit
            ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            : new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (l.getChildCount() > 0) p.leftMargin = px(8);
        l.addView(c, p);
      }
      return l;
    }
    if (k.equals("qa")) {
      LinearLayout l = vbox();
      JSONArray ks = n.optJSONArray("kids");
      if (ks != null) for (int i = 0; i < ks.length(); i++) {
        JSONObject b = ks.getJSONObject(i);
        TextView t = button(b, Gravity.CENTER_VERTICAL | Gravity.LEFT, false);
        t.setSingleLine(false);
        t.setMinHeight(px(46));
        l.addView(t, lpv(i == 0 ? 0 : px(8)));
      }
      return l;
    }
    if (k.equals("val")) {
      TextView t = text(n.optString("x"), 15, cTx, true);
      t.setGravity(Gravity.RIGHT);
      return t;
    }
    if (k.equals("inp")) return input(n);
    if (k.equals("rng")) return slider(n);
    if (k.equals("tbl")) return table(n);
    if (k.equals("btn")) return button(n, Gravity.CENTER, false);
    if (k.equals("sel")) return button(n, Gravity.CENTER_VERTICAL | Gravity.LEFT, true);
    return null;
  }

  /** Kolom angka / teks: tampil seperti kolom isian, ketuk -> dialog keyboard. */
  private View input(JSONObject n) {
    final int id = n.optInt("id", 0);
    final String ty = n.optString("ty", "text");
    final String v = n.optString("v", "");
    final String lb = n.optString("lb", "");
    TextView t = new TextView(act);
    t.setText(v);
    t.setSingleLine(true);
    t.setEllipsize(TextUtils.TruncateAt.END);
    t.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
    t.setIncludeFontPadding(false);
    t.setTextColor(col(n.optString("c"), cTx));
    t.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(9f, px(n.optDouble("fs", 14))));
    t.setBackground(bgOf(n, cBg2, 10));
    t.setPadding(px(12), px(10), px(12), px(10));
    t.setMinHeight(px(42));
    t.setClickable(true);
    t.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View x) { edit(id, lb, v, ty); }
    });
    return t;
  }

  /** Slider (nilai 0..90 dst.): judul + angka di atas, geser langsung mengubah slider asli di halaman. */
  private View slider(JSONObject n) {
    final int id = n.optInt("id", 0);
    final int mn = n.optInt("mn", 0), mx = Math.max(mn + 1, n.optInt("mx", 100));
    int cur = mn;
    try { cur = (int) Math.round(Double.parseDouble(n.optString("v", "0"))); } catch (Throwable t) {}
    LinearLayout l = vbox();
    LinearLayout head = new LinearLayout(act);
    head.setOrientation(LinearLayout.HORIZONTAL);
    TextView name = text(n.optString("l"), 14, cTx, false);
    final TextView val = text(String.valueOf(cur), 15, cTx, true);
    val.setGravity(Gravity.RIGHT);
    head.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    head.addView(val, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    l.addView(head, lpv(0));
    SeekBar sb = new SeekBar(act);
    sb.setMax(mx - mn);
    sb.setProgress(Math.max(0, Math.min(mx - mn, cur - mn)));
    sb.setProgressTintList(ColorStateList.valueOf(cAc2));
    sb.setThumbTintList(ColorStateList.valueOf(cAc));
    sb.setSecondaryProgressTintList(ColorStateList.valueOf(cLine));
    sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
        val.setText(String.valueOf(p + mn));
        if (user) setVal(id, String.valueOf(p + mn));
      }
      @Override public void onStartTrackingTouch(SeekBar s) {
        drag = true;
        try { s.getParent().requestDisallowInterceptTouchEvent(true); } catch (Throwable t) {}
      }
      @Override public void onStopTrackingTouch(SeekBar s) {
        drag = false;
        main.postDelayed(new Runnable() {
          @Override public void run() { if (!drag) flush(); }
        }, 120);
      }
    });
    l.addView(sb, lpv(px(4)));
    return l;
  }

  /** Tabel riwayat: lebar kolom dibagi menurut isi; slot trofi digambar kotak berwarna (redup = tidak aktif). */
  private View table(JSONObject n) throws Exception {
    JSONArray rows = n.optJSONArray("rows");
    LinearLayout t = vbox();
    if (rows == null || rows.length() == 0) return t;
    int cols = 0;
    for (int i = 0; i < rows.length(); i++) cols = Math.max(cols, rows.getJSONArray(i).length());
    float[] wt = new float[cols];
    for (int i = 0; i < rows.length(); i++) {
      JSONArray r = rows.getJSONArray(i);
      for (int j = 0; j < r.length(); j++) {
        JSONObject c = r.getJSONObject(j);
        JSONArray sl = c.optJSONArray("sl");
        float w = sl != null ? sl.length() * 1.5f : Math.min(14, c.optString("x").length()) * 0.75f;
        wt[j] = Math.max(wt[j], Math.max(2.4f, w));
      }
    }
    for (int i = 0; i < rows.length(); i++) {
      JSONArray r = rows.getJSONArray(i);
      LinearLayout row = new LinearLayout(act);
      row.setOrientation(LinearLayout.HORIZONTAL);
      row.setGravity(Gravity.CENTER_VERTICAL);
      row.setPadding(0, px(7), 0, px(7));
      for (int j = 0; j < r.length(); j++) {
        JSONObject c = r.getJSONObject(j);
        JSONArray sl = c.optJSONArray("sl");
        View cell;
        if (sl != null) {
          LinearLayout g = new LinearLayout(act);
          g.setOrientation(LinearLayout.HORIZONTAL);
          for (int q = 0; q < sl.length(); q++) {
            JSONObject o = sl.getJSONObject(q);
            View d = new View(act);
            boolean on = o.optInt("on", 0) == 1;
            d.setBackground(shape(on ? col(o.optString("c"), cAc) : cLine, 3, 0, 0));
            d.setAlpha(on ? 1f : 0.45f);
            LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(px(10), px(10));
            if (q > 0) dp.leftMargin = px(3);
            g.addView(d, dp);
          }
          cell = g;
        } else {
          boolean th = c.optInt("th", 0) == 1;
          TextView tv = text(c.optString("x"), th ? 11 : 12, th ? cMut : cTx, th);
          tv.setMaxLines(2);
          tv.setEllipsize(TextUtils.TruncateAt.END);
          cell = tv;
        }
        row.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, wt[j]));
      }
      t.addView(row, lpv(0));
      View ln = new View(act);
      ln.setBackgroundColor(cLine);
      t.addView(ln, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
    }
    return t;
  }

  private View card(JSONObject n) throws Exception {
    JSONObject st = n.optJSONObject("st");
    if (st == null) st = new JSONObject();
    final FrameLayout f = new FrameLayout(act);
    GradientDrawable bg = bgOf(st, cCard, 14);
    f.setBackground(bg);
    f.setClipToOutline(true);
    String logo = n.optString("logo", "");
    if (logo.length() > 0) {
      ImageView iv = new ImageView(act);
      iv.setAlpha(0.3f);
      iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
      FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(px(190), px(190), Gravity.TOP | Gravity.RIGHT);
      lp.rightMargin = -px(36);
      lp.topMargin = -px(16);
      f.addView(iv, lp);
      load(iv, logo);
    }
    LinearLayout in = vbox();
    in.setPadding(px(14), px(14), px(14), px(14));
    addKids(in, n.optJSONArray("kids"), px(10));
    f.addView(in, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    if (st.optDouble("bw", 0) >= 2.5) { // garis aksen tebal di atas kartu klub
      View bar = new View(act);
      bar.setBackgroundColor(col(st.optString("bc"), cAc));
      f.addView(bar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(2, px(st.optDouble("bw", 3))), Gravity.TOP));
    }
    return f;
  }

  // ---------- baris pemain ----------

  private static final class PH {
    FrameLayout root;
    LinearLayout card, tags, ps, stats, info;
    FrameLayout thumbBox;
    ImageView thumb, club;
    TextView ini, name, pos, meta, shirt, foot, frm, del, infoL, infoR, infoC;
  }

  private PH newPlayer() {
    PH h = new PH();
    h.root = new FrameLayout(act);
    h.root.setPadding(px(12), 0, px(12), px(8));
    h.card = vbox();
    h.card.setBackground(shape(cCard, 12, cLine, 1));
    h.card.setPadding(px(12), px(11), px(12), px(11));
    h.card.setClickable(true);

    LinearLayout top = new LinearLayout(act);
    top.setOrientation(LinearLayout.HORIZONTAL);
    top.setGravity(Gravity.CENTER_VERTICAL);

    h.thumbBox = new FrameLayout(act);
    h.thumbBox.setBackground(shape(cSf, 9, 0, 0));
    h.thumbBox.setClipToOutline(true);
    h.thumb = new ImageView(act);
    h.thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
    h.thumbBox.addView(h.thumb, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    h.ini = text("", 20, cMut, true);
    h.thumbBox.addView(h.ini, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    top.addView(h.thumbBox, new LinearLayout.LayoutParams(px(66), px(90)));

    LinearLayout mid = vbox();
    h.name = text("", 15.5, cTx, true);
    h.name.setSingleLine(true);
    h.name.setEllipsize(TextUtils.TruncateAt.END);
    mid.addView(h.name, lpv(0));
    LinearLayout l1 = new LinearLayout(act);
    l1.setOrientation(LinearLayout.HORIZONTAL);
    l1.setGravity(Gravity.CENTER_VERTICAL);
    h.club = new ImageView(act);
    h.club.setScaleType(ImageView.ScaleType.FIT_CENTER);
    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(px(18), px(18));
    cp.rightMargin = px(5);
    l1.addView(h.club, cp);
    h.pos = text("", 11, 0xFF06101F, true);
    h.pos.setPadding(px(6), px(1), px(6), px(1));
    l1.addView(h.pos, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    h.meta = text("", 12, cMut, false);
    h.meta.setSingleLine(true);
    h.meta.setEllipsize(TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    mp.leftMargin = px(6);
    l1.addView(h.meta, mp);
    mid.addView(l1, lpv(px(3)));
    h.tags = new LinearLayout(act);
    h.tags.setOrientation(LinearLayout.HORIZONTAL);
    mid.addView(h.tags, lpv(px(3)));
    h.ps = new LinearLayout(act);
    h.ps.setOrientation(LinearLayout.HORIZONTAL);
    mid.addView(h.ps, lpv(px(3)));
    h.stats = new LinearLayout(act);
    h.stats.setOrientation(LinearLayout.HORIZONTAL);
    mid.addView(h.stats, lpv(px(3)));
    LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    mlp.leftMargin = px(12);
    top.addView(mid, mlp);

    LinearLayout side = vbox();
    side.setGravity(Gravity.CENTER_HORIZONTAL);
    h.shirt = text("", 34, cTx, true);
    h.shirt.setGravity(Gravity.CENTER);
    h.shirt.setMinWidth(px(56));
    side.addView(h.shirt, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    h.foot = text("", 10, cMut, true);
    h.foot.setLetterSpacing(0.12f);
    side.addView(h.foot, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    h.frm = text("", 15, cTx, true);
    h.frm.setGravity(Gravity.CENTER);
    LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(px(30), px(30));
    fp.topMargin = px(6);
    side.addView(h.frm, fp);
    h.del = text("", 13, 0xFFFFB3BB, false);
    h.del.setGravity(Gravity.CENTER);
    h.del.setPadding(px(10), px(6), px(10), px(6));
    h.del.setBackground(shape(0x00000000, 10, 0xFF7A3340, 1));
    LinearLayout.LayoutParams dp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    dp2.topMargin = px(6);
    side.addView(h.del, dp2);
    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    slp.leftMargin = px(8);
    top.addView(side, slp);
    h.card.addView(top, lpv(0));

    h.info = new LinearLayout(act);
    h.info.setOrientation(LinearLayout.HORIZONTAL);
    h.info.setGravity(Gravity.CENTER_VERTICAL);
    h.info.setBackground(shape(cBg2, 10, cLine, 1));
    h.info.setPadding(px(12), px(8), px(12), px(8));
    h.infoL = text("", 13, cTx, true);
    h.info.addView(h.infoL, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    h.infoR = text("", 12, cMut, false);
    h.infoR.setGravity(Gravity.RIGHT);
    h.infoR.setSingleLine(true);
    h.infoR.setEllipsize(TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams irp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    irp.leftMargin = px(8);
    h.info.addView(h.infoR, irp);
    h.infoC = text("", 16, cMut, false);
    LinearLayout.LayoutParams icp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    icp.leftMargin = px(8);
    h.info.addView(h.infoC, icp);
    h.card.addView(h.info, lpv(px(8)));

    h.root.addView(h.card, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    h.root.setTag(h);
    return h;
  }

  private void clickId(View v, final int id) {
    if (id > 0) {
      v.setClickable(true);
      v.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View x) { tap(id); }
      });
    } else {
      v.setOnClickListener(null);
      v.setClickable(false);
    }
  }

  private CharSequence stat(String l, String v) {
    SpannableStringBuilder sb = new SpannableStringBuilder();
    sb.append(l).append(' ');
    int s = sb.length();
    sb.append(v);
    sb.setSpan(new ForegroundColorSpan(cTx), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    sb.setSpan(new StyleSpan(Typeface.BOLD), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    return sb;
  }

  private void bindPlayer(PH h, JSONObject o) {
    h.card.setBackground(shape(cCard, 12, cLine, 1));
    h.name.setText(o.optString("n"));
    h.name.setTextColor(cTx);
    String img = o.optString("img", "");
    h.ini.setText(o.optString("ini", ""));
    h.ini.setVisibility(img.length() == 0 ? View.VISIBLE : View.GONE);
    load(h.thumb, img);
    load(h.club, clubLogo);
    h.club.setVisibility(clubLogo.length() == 0 ? View.GONE : View.VISIBLE);

    h.pos.setText(o.optString("pos"));
    h.pos.setBackground(shape(col(o.optString("pbg"), 0xFF7C8499), 5, 0, 0));
    SpannableStringBuilder m = new SpannableStringBuilder();
    String age = o.optString("age");
    m.append(age);
    if (o.optInt("ar", 0) == 1 && age.length() > 0) {
      int e = age.indexOf(' ') > 0 ? age.indexOf(' ') : age.length();
      m.setSpan(new ForegroundColorSpan(0xFFFF6B6B), 0, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
      m.setSpan(new StyleSpan(Typeface.BOLD), 0, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
    String nat = o.optString("nat");
    if (nat.length() > 0) m.append(age.length() > 0 ? "  \u00B7  " : "").append(nat);
    h.meta.setText(m);
    h.meta.setTextColor(cMut);

    h.tags.removeAllViews();
    JSONArray tg = o.optJSONArray("tags");
    h.tags.setVisibility(tg == null || tg.length() == 0 ? View.GONE : View.VISIBLE);
    if (tg != null) for (int i = 0; i < tg.length(); i++) {
      JSONObject t = tg.optJSONObject(i);
      if (t == null) continue;
      TextView v = text(t.optString("x"), 11, col(t.optString("c"), 0xFFFFFFFF), true);
      v.setPadding(px(7), px(2), px(7), px(2));
      v.setBackground(shape(col(t.optString("f"), 0xFF4B5563), 6, 0, 0));
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      if (i > 0) p.leftMargin = px(4);
      h.tags.addView(v, p);
    }

    h.ps.removeAllViews();
    JSONArray ps = o.optJSONArray("ps");
    if (ps != null) for (int i = 0; i < ps.length(); i++) {
      JSONObject t = ps.optJSONObject(i);
      if (t == null) continue;
      TextView v = text(t.optString("x"), 12, cMut, false);
      v.setSingleLine(true);
      v.setEllipsize(TextUtils.TruncateAt.END);
      v.setPadding(px(8), px(1), px(8), px(1));
      v.setBackground(shape(cBg2, 99, cLine, 1));
      if (t.optInt("none", 0) == 1) v.setAlpha(0.5f);
      clickId(v, t.optInt("id", 0));
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
      if (i > 0) p.leftMargin = px(4);
      h.ps.addView(v, p);
    }

    h.stats.removeAllViews();
    JSONArray st = o.optJSONArray("st");
    if (st != null) for (int i = 0; i < st.length(); i++) {
      JSONObject t = st.optJSONObject(i);
      if (t == null) continue;
      TextView v = text(stat(t.optString("l"), t.optString("v")), 12, cMut, false);
      v.setSingleLine(true);
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      if (i > 0) p.leftMargin = px(12);
      h.stats.addView(v, p);
    }

    String sn = o.optString("sn");
    h.shirt.setText(sn);
    h.shirt.setTextColor(cTx);
    h.shirt.setVisibility(sn.length() == 0 ? View.GONE : View.VISIBLE);
    h.foot.setText(o.optString("ft"));
    h.foot.setTextColor(cMut);
    clickId(h.shirt, o.optInt("sid", 0));

    String fr = o.optString("frm");
    h.frm.setVisibility(fr.length() == 0 ? View.GONE : View.VISIBLE);
    if (fr.length() > 0) {
      int fc = col(o.optString("fc"), cTx);
      h.frm.setText(fr);
      h.frm.setTextColor(fc);
      h.frm.setBackground(shape(cBg2, 15, fc, 2));
    }
    clickId(h.frm, o.optInt("fid", 0));

    String del = o.optString("del");
    h.del.setText(del);
    h.del.setVisibility(del.length() == 0 || o.optInt("did", 0) == 0 ? View.GONE : View.VISIBLE);
    clickId(h.del, o.optInt("did", 0));

    h.info.setBackground(shape(cBg2, 10, cLine, 1));
    h.infoL.setText(o.optString("il"));
    h.infoL.setTextColor(cTx);
    h.infoR.setText(o.optString("ir"));
    h.infoR.setTextColor(cMut);
    h.infoC.setText(o.optString("ic"));
    h.infoC.setTextColor(cMut);
    clickId(h.card, o.optInt("iid", 0));
    clickId(h.info, o.optInt("iid", 0));
  }

  private void setVal(int id, String v) {
    if (id > 0) js("window.__nlSet&&window.__nlSet(" + id + "," + JSONObject.quote(v) + ")");
  }

  /** Ubah isi kolom angka / teks lewat dialog dengan keyboard. Nilai dikirim ke kolom asli di halaman. */
  private void edit(final int id, String title, String cur, String ty) {
    try {
      final boolean en = MusicService.en;
      final EditText et = new EditText(act);
      et.setSingleLine(true);
      et.setInputType(ty.equals("number")
          ? (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED)
          : InputType.TYPE_CLASS_TEXT);
      et.setText(cur);
      et.setSelectAllOnFocus(true);
      FrameLayout wrap = new FrameLayout(act);
      wrap.setPadding(px(20), px(8), px(20), 0);
      wrap.addView(et, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      AlertDialog.Builder b = new AlertDialog.Builder(act).setView(wrap)
          .setPositiveButton("OK", new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int w) { setVal(id, et.getText().toString().trim()); }
          })
          .setNegativeButton(en ? "Cancel" : "Batal", null);
      if (title != null && title.length() > 0) b.setTitle(title);
      AlertDialog dlg = b.create();
      try { dlg.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE); } catch (Throwable t) {}
      dlg.show();
      et.requestFocus();
    } catch (Throwable t) {}
  }

  // ---------- pilihan (select) ----------

  private void pick(final int id, JSONObject n) {
    try {
      JSONArray op = n.optJSONArray("opts");
      if (op == null || op.length() == 0) return;
      final ArrayList<String[]> rows = new ArrayList<String[]>(); // {jenis: h=judul grup, o=pilihan, d=nonaktif, label, nilai}
      String lastG = null;
      final String cur = n.optString("cur");
      int at = 0;
      for (int i = 0; i < op.length(); i++) {
        JSONObject it = op.getJSONObject(i);
        String g = it.optString("g");
        if (g.length() > 0 && !g.equals(lastG)) {
          rows.add(new String[] { "h", g, "" });
          lastG = g;
        }
        if (it.optString("v").equals(cur)) at = rows.size();
        rows.add(new String[] { it.optInt("d", 0) == 1 ? "d" : "o", it.optString("l"), it.optString("v") });
      }
      final ListView l = new ListView(act);
      l.setAdapter(new BaseAdapter() {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int i) { return rows.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public boolean isEnabled(int i) { return rows.get(i)[0].equals("o"); }
        @Override public View getView(int i, View cv, ViewGroup p) {
          String[] r = rows.get(i);
          TextView t = new TextView(act);
          t.setText(r[1]);
          t.setPadding(px(18), px(r[0].equals("h") ? 14 : 12), px(18), px(r[0].equals("h") ? 6 : 12));
          t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(r[0].equals("h") ? 13 : 15));
          if (r[0].equals("h")) {
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setTextColor(cAc);
          } else if (r[0].equals("d")) {
            t.setTextColor(0xFF8A94A8);
          } else {
            t.setTextColor(r[2].equals(cur) ? cAc : 0xFF222222);
          }
          return t;
        }
      });
      final AlertDialog dlg = new AlertDialog.Builder(act).setView(l).create();
      l.setOnItemClickListener(new AdapterView.OnItemClickListener() {
        @Override public void onItemClick(AdapterView<?> p, View v, int pos, long rid) {
          String[] r = rows.get(pos);
          if (!r[0].equals("o")) return;
          js("window.__nlSel&&window.__nlSel(" + id + "," + JSONObject.quote(r[2]) + ")");
          dlg.dismiss();
        }
      });
      dlg.show();
      l.setSelection(Math.max(0, at - 2));
    } catch (Throwable t) {}
  }

  // ---------- gambar ----------

  void load(final ImageView iv, final String src) {
    iv.setTag(src);
    if (src == null || src.length() == 0) {
      iv.setImageDrawable(null);
      return;
    }
    Bitmap b = cache.get(src);
    if (b != null) {
      iv.setImageBitmap(b);
      return;
    }
    iv.setImageDrawable(null);
    pool.execute(new Runnable() {
      @Override public void run() {
        final Bitmap bm = decode(src);
        if (bm == null) return;
        cache.put(src, bm);
        main.post(new Runnable() {
          @Override public void run() {
            if (src.equals(iv.getTag())) iv.setImageBitmap(bm);
          }
        });
      }
    });
  }

  private byte[] readAll(InputStream in) throws Exception {
    try {
      ByteArrayOutputStream bo = new ByteArrayOutputStream();
      byte[] buf = new byte[16384];
      int n;
      while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
      return bo.toByteArray();
    } finally {
      in.close();
    }
  }

  /** Sama dengan cache ImgCacheClient di MainActivity (kunci MD5 dari URL), jadi foto yang sudah diunduh dipakai bersama. */
  private File fetch(String url) throws Exception {
    File dir = new File(act.getFilesDir(), "img_cache");
    dir.mkdirs();
    byte[] d = MessageDigest.getInstance("MD5").digest(url.getBytes());
    StringBuilder sb = new StringBuilder();
    for (byte b : d) sb.append(String.format("%02x", b));
    File f = new File(dir, sb.toString());
    if (f.exists() && f.length() > 300) return f;
    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    c.setConnectTimeout(10000);
    c.setReadTimeout(15000);
    if (ua != null && ua.length() > 0) c.setRequestProperty("User-Agent", ua);
    if (c.getResponseCode() != 200) return null;
    File tmp = new File(dir, sb.toString() + ".tmp");
    InputStream in = c.getInputStream();
    OutputStream out = new FileOutputStream(tmp);
    try {
      byte[] buf = new byte[8192];
      int n;
      while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
    } finally {
      out.close();
      in.close();
    }
    if (!(tmp.length() > 300 && tmp.renameTo(f))) {
      tmp.delete();
      return null;
    }
    return f;
  }

  private Bitmap decodeFrom(byte[] d, File f, BitmapFactory.Options o) {
    if (d != null) return BitmapFactory.decodeByteArray(d, 0, d.length, o);
    return BitmapFactory.decodeFile(f.getPath(), o);
  }

  /** Muat gambar kecil (logo di daftar panjang): didekode ~target px supaya hemat memori; cache terpisah dari ukuran penuh. */
  void loadSmall(final ImageView iv, final String src, final int target) {
    final String key = src + "#s" + target;
    iv.setTag(key);
    if (src == null || src.length() == 0) {
      iv.setImageDrawable(null);
      return;
    }
    Bitmap b = cache.get(key);
    if (b != null) {
      iv.setImageBitmap(b);
      return;
    }
    iv.setImageDrawable(null);
    pool.execute(new Runnable() {
      @Override public void run() {
        final Bitmap bm = decode(src, Math.max(32, target));
        if (bm == null) return;
        cache.put(key, bm);
        main.post(new Runnable() {
          @Override public void run() {
            if (key.equals(iv.getTag())) iv.setImageBitmap(bm);
          }
        });
      }
    });
  }

  private Bitmap decode(String src) { return decode(src, 400); }

  private Bitmap decode(String src, int lim) {
    try {
      byte[] data = null;
      File f = null;
      if (src.startsWith("data:")) {
        int c = src.indexOf(',');
        data = Base64.decode(src.substring(c + 1), Base64.DEFAULT);
      } else if (src.startsWith("http")) {
        f = fetch(src);
        if (f == null) return null;
      } else {
        String p = src.startsWith("./") ? src.substring(2) : src;
        data = readAll(act.getAssets().open("public/" + p));
      }
      BitmapFactory.Options o = new BitmapFactory.Options();
      o.inJustDecodeBounds = true;
      decodeFrom(data, f, o);
      int m = Math.max(o.outWidth, o.outHeight), s = 1;
      while (m / (s * 2) >= lim) s *= 2;
      BitmapFactory.Options o2 = new BitmapFactory.Options();
      o2.inSampleSize = s;
      return decodeFrom(data, f, o2);
    } catch (Throwable t) {
      return null;
    }
  }
}
