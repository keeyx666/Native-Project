package com.x.keeyx;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Popup pengaturan native (tahap 2): Warna aksen dan Tombol volume.
 * Sama seperti SettingsPanel: DOM popup di halaman tetap hidup (sumber status & logika) tapi tak terlihat.
 * Halaman mengirim daftar item (judul, label, segmen, swatch, model tombol, slider, tombol) lewat AndroidPop.sync();
 * ketukan/geseran dikirim balik ke window.__nsPop(), yang meniru klik / input pada elemen aslinya.
 * Tahap I: popup "Mode tampilan" (kind "gl") memakai mesin yang sama tapi tidak modal: tanpa latar gelap, ketukan di luar kartu
 * diteruskan ke halaman (supaya efek transparansi terlihat langsung), kartu menempel di bawah header ("top" dari halaman).
 * Tahap J: dialog konfirmasi / peringatan web (.uidlg tanpa kolom isian) juga memakai mesin ini (kind "dlg"): pesan + tombol,
 * tombol silang opsional ("xk"), lebar "w", dan ketukan di luar kartu tidak menutup ( "tc":0 ), sama seperti dialog web.
 * Tahap L: lembar pilihan pendek (<select> tanpa kolom cari / logo) memakai mode "sheet":1: lembar dari bawah, baris penuh
 * ("row": teks + radio, "grp": judul grup), menggulir ke baris terpilih.
 * Tahap M: lembar yang punya kolom cari ("search":1) memakai EditText native; daftar disaring di native dan lembar naik di atas keyboard.
 * Kalau kolom cari gagal dibuat, halaman diberi tahu (window.__nsNoSrch) dan lembar berkolom cari kembali ke web.
 */
public final class PopPanel {

  private static final PathInterpolator IN = new PathInterpolator(0.34f, 1.35f, 0.64f, 1f);
  private static final PathInterpolator OUT = new PathInterpolator(0.4f, 0f, 1f, 1f);
  private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final float dp;

  private FrameLayout overlay;
  private LinearLayout card;
  private TextView titleTv;
  private MaxScroll scroll;
  private LinearLayout list;
  private final ArrayList<Item> items = new ArrayList<Item>();
  private String sig = "";
  private boolean shown = false, dead = false;
  private int cardW = 0;
  private boolean modal = true, tapClose = true, sheet = false;
  private int topCss = -1, closeK = -1, cssW = 0;
  private LinearLayout head;
  private EditText searchEt;
  private boolean searchOn = false;
  private int curKb = 0;
  private TextView closeTv;
  private final ConcurrentHashMap<String, Bitmap> imgs = new ConcurrentHashMap<String, Bitmap>();

  private int tx = 0xFFFFFFFF, ac = 0xFF5AA2FF, ac2 = 0xFF2F6FD6, bg = 0xFF121A2E, mut = 0xB3FFFFFF;

  PopPanel(Activity a, WebView w) {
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

  private ViewGroup root() { return (ViewGroup) act.findViewById(android.R.id.content); }

  private void js(String code) {
    try { web.evaluateJavascript("(function(){try{" + code + "}catch(e){}})()", null); } catch (Throwable t) {}
  }

  private void act(int k) { js("window.__nsPop&&window.__nsPop('c'," + k + ")"); }

  // ---------- dari halaman ----------

  @JavascriptInterface
  public void sync(final String json) {
    main.post(new Runnable() {
      @Override public void run() { apply(json); }
    });
  }

  /** Gambar kecil (PNG/WebP data URL) untuk model piringan / equalizer; dirender halaman dari SVG-nya. */
  @JavascriptInterface
  public void img(final String key, final String url) {
    try {
      int k = url.indexOf(',');
      byte[] b = android.util.Base64.decode(k >= 0 ? url.substring(k + 1) : url, android.util.Base64.DEFAULT);
      Bitmap bm = BitmapFactory.decodeByteArray(b, 0, b.length);
      if (bm == null) return;
      if (imgs.size() > 200) imgs.clear();
      imgs.put(key, bm);
      main.post(new Runnable() {
        @Override public void run() {
          for (Item m : items) if (m instanceof ImgItem) ((ImgItem) m).refresh();
        }
      });
    } catch (Throwable t) {}
  }

  private void apply(String json) {
    if (dead) return;
    try {
      JSONObject o = new JSONObject(json);
      if (o.optInt("v", 0) == 0) {
        hide();
        return;
      }
      JSONObject pal = o.optJSONObject("pal");
      if (pal != null) {
        tx = NativePanel.color(pal.optString("tx"), tx) | 0xFF000000;
        ac = NativePanel.color(pal.optString("ac"), ac) | 0xFF000000;
        ac2 = NativePanel.color(pal.optString("ac2"), ac2) | 0xFF000000;
        bg = NativePanel.color(pal.optString("bg"), bg) | 0xFF000000;
        mut = NativePanel.color(pal.optString("mut"), mut);
      }
      modal = o.optInt("modal", 1) != 0;
      topCss = o.optInt("top", -1);
      tapClose = o.optInt("tc", 1) != 0;
      closeK = o.optInt("xk", -1);
      cssW = o.optInt("w", 0);
      sheet = o.optInt("sheet", 0) != 0;
      ensure();
      searchOn = sheet && o.optInt("search", 0) != 0 && searchEt != null;
      place();
      String ti = o.optString("title");
      titleTv.setText(ti);
      titleTv.setVisibility(ti.length() == 0 ? View.GONE : View.VISIBLE);
      closeTv.setVisibility(closeK >= 0 ? View.VISIBLE : View.GONE);
      closeTv.setTextColor(mut);
      head.setVisibility(ti.length() == 0 && closeK < 0 ? View.GONE : View.VISIBLE);
      if (searchEt != null) {
        searchEt.setVisibility(searchOn ? View.VISIBLE : View.GONE);
        if (searchOn) styleSearch(o.optString("ph", ""));
      }
      JSONArray arr = o.optJSONArray("items");
      if (arr == null) arr = new JSONArray();

      StringBuilder sb = new StringBuilder(o.optString("kind")).append('#');
      for (int i = 0; i < arr.length(); i++) {
        JSONObject it = arr.optJSONObject(i);
        if (it == null) { sb.append("?;"); continue; }
        JSONArray op = it.optJSONArray("o");
        sb.append(it.optString("t")).append(op == null ? 0 : op.length()).append(';');
      }
      if (!sb.toString().equals(sig)) {
        sig = sb.toString();
        rebuild(arr);
      }
      for (int i = 0; i < arr.length() && i < items.size(); i++) {
        JSONObject it = arr.optJSONObject(i);
        if (it != null) items.get(i).u(it);
      }
      if (sheet) {
        GradientDrawable sg = new GradientDrawable();
        sg.setColor((bg & 0x00FFFFFF) | 0xFF000000);
        float rd = d(22);
        sg.setCornerRadii(new float[] { rd, rd, rd, rd, 0, 0, 0, 0 });
        sg.setStroke(Math.max(1, d(1)), 0x2EFFFFFF);
        card.setBackground(sg);
        titleTv.setTextColor(mut);
      } else {
        card.setBackground(rr((bg & 0x00FFFFFF) | 0xF7000000, 0x2EFFFFFF, 24));
        titleTv.setTextColor(tx);
      }
      if (searchOn) filter();
      if (!shown) show();
    } catch (Throwable t) {
      fail();
    }
  }

  private void fail() {
    dead = true;
    try {
      if (overlay != null) overlay.setVisibility(View.GONE);
    } catch (Throwable t) {}
    js("window.__nsOff&&window.__nsOff()");
  }

  // ---------- kerangka ----------

  private void ensure() {
    if (overlay != null) return;
    overlay = new FrameLayout(act);
    overlay.setVisibility(View.GONE);
    overlay.setClickable(true);
    overlay.setBackgroundColor(0x99000000);
    overlay.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) {
        if (!tapClose) return;
        hide();
        js("window.__nsPopClose&&window.__nsPopClose()");
      }
    });

    card = new LinearLayout(act);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setClickable(true);
    card.setPadding(d(16), d(16), d(16), d(14));
    card.setElevation(d(16));

    titleTv = new TextView(act);
    titleTv.setTextSize(17f);
    titleTv.setTypeface(Typeface.DEFAULT_BOLD);
    titleTv.setPadding(d(2), 0, 0, d(6));
    head = new LinearLayout(act);
    head.setOrientation(LinearLayout.HORIZONTAL);
    head.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
    head.addView(titleTv, new LinearLayout.LayoutParams(0, WRAP, 1f));
    closeTv = tv(16f, true);
    closeTv.setText("\u2715");
    closeTv.setGravity(Gravity.CENTER);
    closeTv.setPadding(d(10), d(4), d(4), d(4));
    closeTv.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) { if (closeK >= 0) act(closeK); }
    });
    head.addView(closeTv, new LinearLayout.LayoutParams(WRAP, WRAP));
    card.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

    try {
      searchEt = new EditText(act);
      searchEt.setSingleLine(true);
      searchEt.setTextSize(15f);
      searchEt.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
      searchEt.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
      searchEt.setPadding(d(14), d(10), d(14), d(10));
      searchEt.setVisibility(View.GONE);
      searchEt.addTextChangedListener(new android.text.TextWatcher() {
        @Override public void beforeTextChanged(CharSequence c, int a, int b, int n) {}
        @Override public void onTextChanged(CharSequence c, int a, int b, int n) {}
        @Override public void afterTextChanged(android.text.Editable e) { filter(); }
      });
      LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(MATCH, WRAP);
      sp.setMargins(d(14), d(6), d(14), d(8));
      card.addView(searchEt, sp);
    } catch (Throwable t) {
      searchEt = null;
      js("window.__nsNoSrch=1");
    }

    scroll = new MaxScroll(act);
    scroll.setVerticalScrollBarEnabled(false);
    list = new LinearLayout(act);
    list.setOrientation(LinearLayout.VERTICAL);
    scroll.addView(list, new ViewGroup.LayoutParams(MATCH, WRAP));
    card.addView(scroll, new LinearLayout.LayoutParams(MATCH, WRAP));

    overlay.addView(card, new FrameLayout.LayoutParams(d(380), WRAP, Gravity.CENTER));
    root().addView(overlay, new FrameLayout.LayoutParams(MATCH, MATCH));
  }

  private int sheetMax(int rh) {
    int base = (int) (rh * .82f);
    if (searchOn) base = Math.min(base, rh - curKb - d(24));
    return Math.max(d(120), base - d(64) - (searchOn ? d(56) : 0));
  }

  private void styleSearch(String ph) {
    try {
      searchEt.setHint(ph.length() == 0 ? "Cari\u2026" : ph);
      searchEt.setTextColor(tx);
      searchEt.setHintTextColor(mut);
      searchEt.setBackground(rr(mix(bg, 0xFFFFFFFF, .06f), 0x24FFFFFF, 12));
    } catch (Throwable t) {}
  }

  /** Saring baris lembar pilihan menurut isi kolom cari; judul grup disembunyikan bila tak ada baris yang cocok. */
  private void filter() {
    try {
      if (searchEt == null || !searchOn) return;
      String q = searchEt.getText().toString().trim().toLowerCase();
      GrpItem g = null;
      int gv = 0;
      for (Item m : items) {
        if (m instanceof GrpItem) {
          if (g != null) g.v.setVisibility(gv > 0 || q.length() == 0 ? View.VISIBLE : View.GONE);
          g = (GrpItem) m;
          gv = 0;
        } else if (m instanceof RowItem) {
          boolean hit = q.length() == 0 || ((RowItem) m).key.contains(q);
          m.v.setVisibility(hit ? View.VISIBLE : View.GONE);
          if (hit) gv++;
        }
      }
      if (g != null) g.v.setVisibility(gv > 0 || q.length() == 0 ? View.VISIBLE : View.GONE);
    } catch (Throwable t) {}
  }

  /** Naikkan lembar di atas keyboard: selisih dasar area isi dan area terlihat (di luar bar navigasi). */
  private void applyKb() {
    try {
      Rect fr = new Rect();
      root().getWindowVisibleDisplayFrame(fr);
      int[] loc = new int[2];
      root().getLocationOnScreen(loc);
      int over = Math.max(0, loc[1] + root().getHeight() - fr.bottom);
      int kb = Math.max(0, over - navOverlap());
      if (kb < d(80)) kb = 0; // selisih kecil = bukan keyboard
      if (kb == curKb) return;
      curKb = kb;
      place();
      scroll.requestLayout();
    } catch (Throwable t) {}
  }

  private final Runnable kbPoll = new Runnable() {
    @Override public void run() {
      if (!shown || !sheet || !searchOn) return;
      applyKb();
      main.postDelayed(this, 120);
    }
  };

  /** Tinggi bar navigasi yang menutupi dasar layar (aplikasi tampil layar penuh); 0 bila isi sudah di atasnya. */
  private int navOverlap() {
    try {
      android.view.WindowInsets wi = root().getRootWindowInsets();
      if (wi == null) return 0;
      int nav = wi.getStableInsetBottom();
      if (nav <= 0) return 0;
      int[] loc = new int[2];
      root().getLocationOnScreen(loc);
      DisplayMetrics real = new DisplayMetrics();
      act.getWindowManager().getDefaultDisplay().getRealMetrics(real);
      return Math.max(0, Math.min(nav, loc[1] + root().getHeight() - (real.heightPixels - nav)));
    } catch (Throwable t) {
      return 0;
    }
  }

  private void place() {
    DisplayMetrics dm = act.getResources().getDisplayMetrics();
    int rw = root().getWidth(), rh = root().getHeight();
    if (rw <= 0) rw = dm.widthPixels;
    if (rh <= 0) rh = dm.heightPixels;
    boolean free = !modal;   // popup tidak modal (Mode tampilan): lebih sempit, menempel di bawah header
    int w = sheet ? Math.min(d(520), rw) : free ? Math.min(d(300), rw - d(24)) : Math.min(d(cssW > 0 ? cssW : 420), rw - d(cssW > 0 ? 40 : 32));
    cardW = w - (sheet ? 0 : d(32));
    int g = sheet ? (Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL) : free ? (Gravity.TOP | Gravity.CENTER_HORIZONTAL) : Gravity.CENTER;
    int tm = free ? Math.max(d(8), d(Math.max(0, topCss))) : 0;
    overlay.setClickable(!free);
    overlay.setBackgroundColor(free ? 0 : sheet ? 0x9E000000 : 0x99000000);
    if (sheet) {
      card.setPadding(0, 0, 0, d(8) + (curKb > 0 ? 0 : navOverlap()));
      titleTv.setTextSize(15f);
      titleTv.setPadding(d(20), d(8), 0, d(8));
      head.setPadding(0, d(4), d(10), 0);
    } else {
      card.setPadding(d(16), d(16), d(16), d(14));
      titleTv.setTextSize(17f);
      titleTv.setPadding(d(2), 0, 0, d(6));
      head.setPadding(0, 0, 0, 0);
    }
    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) card.getLayoutParams();
    int bm = sheet ? curKb : 0;
    if (lp.width != w || lp.gravity != g || lp.topMargin != tm || lp.bottomMargin != bm) {
      lp.width = w;
      lp.gravity = g;
      lp.topMargin = tm;
      lp.bottomMargin = bm;
      card.setLayoutParams(lp);
    }
    scroll.maxH = sheet ? sheetMax(rh) : free ? Math.max(d(120), rh - tm - d(84)) : Math.max(d(120), rh - d(110));
  }

  private void rebuild(JSONArray arr) {
    list.removeAllViews();
    items.clear();
    for (int i = 0; i < arr.length(); i++) {
      JSONObject it = arr.optJSONObject(i);
      Item m = it == null ? new TextItem() : build(it);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
      lp.topMargin = d(m.gap);
      list.addView(m.v, lp);
      items.add(m);
    }
  }

  private Item build(JSONObject it) {
    String t = it.optString("t");
    JSONArray op = it.optJSONArray("o");
    int n = op == null ? 0 : op.length();
    if ("seg".equals(t)) return new SegItem(n);
    if ("sw".equals(t)) return new SwItem(n);
    if ("md".equals(t)) return new MdItem(n);
    if ("rng".equals(t)) return new RngItem();
    if ("opt".equals(t)) return new OptItem();
    if ("btns".equals(t)) return new BtnsItem(n);
    if ("img".equals(t)) return new ImgItem(n);
    if ("chk".equals(t)) return new ChkItem();
    if ("msg".equals(t)) return new MsgItem();
    if ("row".equals(t)) return new RowItem();
    if ("grp".equals(t)) return new GrpItem();
    if ("l".equals(t)) return new LabelItem();
    return new TextItem();
  }

  private void show() {
    shown = true;
    overlay.bringToFront();
    overlay.animate().cancel();
    card.animate().cancel();
    overlay.setVisibility(View.VISIBLE);
    scroll.scrollTo(0, 0);
    overlay.setAlpha(0f);
    if (sheet) {
      card.setScaleX(1f);
      card.setScaleY(1f);
      card.setTranslationY(Math.max(d(300), root().getHeight() * .5f));
      overlay.animate().alpha(1f).setDuration(ms(220)).start();
      card.animate().scaleX(1f).scaleY(1f).translationY(0f).setDuration(ms(320)).setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
      curKb = 0;
      if (searchOn) {
        try { searchEt.setText(""); } catch (Throwable t) {}
        main.removeCallbacks(kbPoll);
        main.postDelayed(kbPoll, 120);
      }
      focusRow();
      return;
    }
    card.setScaleX(.92f);
    card.setScaleY(.92f);
    card.setTranslationY(d(12));
    overlay.animate().alpha(1f).setDuration(ms(220)).start();
    card.animate().scaleX(1f).scaleY(1f).translationY(0f).setDuration(ms(380)).setInterpolator(IN).start();
  }

  /** Lembar pilihan: gulir ke baris terpilih (setelah tata letak selesai). */
  private void focusRow() {
    scroll.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
      @Override public void onGlobalLayout() {
        scroll.getViewTreeObserver().removeOnGlobalLayoutListener(this);
        for (Item m : items) {
          if (m instanceof RowItem && ((RowItem) m).focus) {
            int y = m.v.getTop() - (scroll.getHeight() - m.v.getHeight()) / 2;
            scroll.scrollTo(0, Math.max(0, y));
            break;
          }
        }
      }
    });
  }

  private void hide() {
    if (!shown || overlay == null) return;
    shown = false;
    overlay.animate().cancel();
    card.animate().cancel();
    if (searchEt != null) {
      try {
        searchEt.clearFocus();
        ((android.view.inputmethod.InputMethodManager) act.getSystemService(Activity.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(searchEt.getWindowToken(), 0);
      } catch (Throwable t) {}
    }
    curKb = 0;
    if (sheet) card.animate().translationY(Math.max(d(300), root().getHeight() * .5f)).setDuration(ms(220)).setInterpolator(OUT).start();
    else card.animate().scaleX(.94f).scaleY(.94f).translationY(d(8)).setDuration(ms(220)).setInterpolator(OUT).start();
    overlay.animate().alpha(0f).setDuration(ms(200)).withEndAction(new Runnable() {
      @Override public void run() {
        if (!shown && overlay != null) overlay.setVisibility(View.GONE);
      }
    }).start();
  }

  // ---------- util gambar ----------

  private static int mix(int base, int over, float a) {
    int r = Math.round(((base >> 16) & 255) * (1 - a) + ((over >> 16) & 255) * a);
    int g = Math.round(((base >> 8) & 255) * (1 - a) + ((over >> 8) & 255) * a);
    int b = Math.round((base & 255) * (1 - a) + (over & 255) * a);
    return 0xFF000000 | (r << 16) | (g << 8) | b;
  }

  private GradientDrawable rr(int fill, int stroke, float radiusDp) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(fill);
    g.setCornerRadius(d(radiusDp));
    g.setStroke(Math.max(1, d(1)), stroke);
    return g;
  }

  private TextView tv(float sp, boolean bold) {
    TextView t = new TextView(act);
    t.setTextSize(sp);
    if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
    return t;
  }

  private static int col(String s, int def) {
    int c = NativePanel.color(s, def);
    return c == 0 ? def : c;
  }

  /** Grid n sel, `cols` kolom; sel dibuat lewat cell(i). */
  private LinearLayout grid(int n, int cols, View[] cells, int gapDp) {
    LinearLayout g = new LinearLayout(act);
    g.setOrientation(LinearLayout.VERTICAL);
    for (int r = 0; r * cols < n; r++) {
      LinearLayout row = new LinearLayout(act);
      row.setOrientation(LinearLayout.HORIZONTAL);
      for (int c = 0; c < cols; c++) {
        int i = r * cols + c;
        View v = i < n ? cells[i] : new View(act);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        lp.leftMargin = c == 0 ? 0 : d(gapDp);
        row.addView(v, lp);
      }
      LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(MATCH, WRAP);
      rl.topMargin = r == 0 ? 0 : d(gapDp);
      g.addView(row, rl);
    }
    return g;
  }

  // ---------- item ----------

  private abstract class Item {
    View v;
    int gap = 8;
    abstract void u(JSONObject it);
  }

  private final class TextItem extends Item {
    final TextView t = tv(11.5f, false);
    TextItem() { v = t; gap = 8; }
    @Override void u(JSONObject it) {
      t.setText(it.optString("x"));
      t.setTextColor(mut);
    }
  }

  /** Isi pesan dialog konfirmasi / peringatan (teks biasa, boleh panjang; kartu bisa digulir). */
  private final class MsgItem extends Item {
    final TextView t = tv(14.5f, false);
    MsgItem() { v = t; gap = 4; t.setLineSpacing(0f, 1.15f); }
    @Override void u(JSONObject it) {
      t.setText(it.optString("x"));
      t.setTextColor(tx);
    }
  }

  /** Baris lembar pilihan: teks + penanda radio, garis pemisah; "on" terpilih, "cu" nilai saat ini, "dis" nonaktif. */
  private final class RowItem extends Item {
    final LinearLayout box = new LinearLayout(act), row = new LinearLayout(act);
    final TextView a = tv(15f, false);
    final Radio rd = new Radio(act);
    final View line = new View(act);
    /** Tempat logo klub (hanya untuk pilihan klub): kosong bila baris tidak punya logo. */
    final FrameLayout logoBox = new FrameLayout(act);
    String logoSig = "\u0000";
    int k;
    String key = "";
    boolean focus = false;
    RowItem() {
      v = box;
      gap = 0;
      box.setOrientation(LinearLayout.VERTICAL);
      row.setOrientation(LinearLayout.HORIZONTAL);
      row.setGravity(Gravity.CENTER_VERTICAL);
      row.setPadding(d(20), d(13), d(20), d(13));
      row.setMinimumHeight(d(52));
      LinearLayout.LayoutParams lbp = new LinearLayout.LayoutParams(d(34), d(34));
      lbp.rightMargin = d(12);
      logoBox.setVisibility(View.GONE);
      row.addView(logoBox, lbp);
      row.addView(a, new LinearLayout.LayoutParams(0, WRAP, 1f));
      row.addView(rd, new LinearLayout.LayoutParams(d(20), d(20)));
      box.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
      box.addView(line, new LinearLayout.LayoutParams(MATCH, Math.max(1, d(1))));
      row.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View x) { act(k); }
      });
    }
    @Override void u(JSONObject it) {
      k = it.optInt("k");
      a.setText(it.optString("x"));
      key = it.optString("x").toLowerCase();
      a.setTextColor(tx);
      setLogo(it.optJSONObject("lg"));
      boolean on = it.optInt("on") != 0, cu = it.optInt("cu") != 0, dis = it.optInt("dis") != 0;
      focus = on || cu;
      rd.on = on || cu;
      rd.invalidate();
      row.setBackgroundColor(cu ? mix(bg, ac, .16f) : on ? mix(bg, ac, .12f) : 0);
      line.setBackgroundColor(0x24FFFFFF);
      row.setEnabled(!dis);
      row.setClickable(!dis);
      box.setAlpha(dis && !cu ? .38f : 1f);
    }
    void setLogo(JSONObject lg) {
      String sig = lg == null ? "" : lg.toString();
      if (sig.equals(logoSig)) return;
      logoSig = sig;
      if (lg == null) {
        logoBox.removeAllViews();
        logoBox.setVisibility(View.GONE);
        return;
      }
      logoBox.setVisibility(View.VISIBLE);
      setLogoOn(logoBox, lg);
    }
  }

  /** Logo baris pilihan klub: gambar (dekode kecil) bila ada, selain itu perisai cadangan; {} = ruang kosong (klub tanpa logo). */
  private void setLogoOn(FrameLayout box, JSONObject lg) {
    String img = lg.optString("img");
    box.removeAllViews();
    if (img.length() > 0 && NativeList.last != null) {
      ImageView iv = new ImageView(act);
      iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
      box.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
      NativeList.last.loadSmall(iv, img, d(34));
    } else if (lg.has("f1") || lg.has("ini")) {
      box.addView(new NativeCards.Shield(act, col(lg.optString("f1"), 0xFF2F6FD6), col(lg.optString("f2"), 0xFF5AA2FF), lg.optString("ini")),
          new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }
  }

  private final class Radio extends View {
    boolean on = false;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    Radio(Activity a) { super(a); }
    @Override protected void onDraw(Canvas cv) {
      float c = getWidth() / 2f, r = c - d(1.5f);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(d(2));
      p.setColor(on ? ac : 0x66FFFFFF);
      cv.drawCircle(c, c, r, p);
      if (on) {
        p.setStyle(Paint.Style.FILL);
        cv.drawCircle(c, c, r * .5f, p);
      }
    }
  }

  private final class GrpItem extends Item {
    final TextView t = tv(12f, false);
    GrpItem() {
      v = t;
      gap = 0;
      t.setAllCaps(true);
      t.setLetterSpacing(.04f);
      t.setPadding(d(20), d(8), d(20), d(8));
    }
    @Override void u(JSONObject it) {
      t.setText(it.optString("x"));
      t.setTextColor(mut);
      t.setBackgroundColor(mix(bg, 0xFFFFFFFF, .05f));
    }
  }

  private final class LabelItem extends Item {
    final LinearLayout h = new LinearLayout(act);
    final TextView a = tv(13f, false), b = tv(13f, true);
    LabelItem() {
      v = h;
      gap = 14;
      h.setOrientation(LinearLayout.HORIZONTAL);
      h.addView(a, new LinearLayout.LayoutParams(0, WRAP, 1f));
      h.addView(b, new LinearLayout.LayoutParams(WRAP, WRAP));
    }
    @Override void u(JSONObject it) {
      a.setText(it.optString("x"));
      b.setText(it.optString("v"));
      a.setTextColor(mut);
      b.setTextColor(ac);
      h.setAlpha(it.optInt("off") != 0 ? .4f : 1f);
    }
  }

  private final class SegItem extends Item {
    final LinearLayout h = new LinearLayout(act);
    final TextView[] tvs;
    final int[] ks;
    SegItem(int n) {
      v = h;
      gap = 8;
      tvs = new TextView[n];
      ks = new int[n];
      h.setOrientation(LinearLayout.HORIZONTAL);
      h.setPadding(d(4), d(4), d(4), d(4));
      for (int i = 0; i < n; i++) {
        final int idx = i;
        TextView t = tv(13f, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(d(6), d(9), d(6), d(9));
        t.setOnClickListener(new View.OnClickListener() {
          @Override public void onClick(View x) { act(ks[idx]); }
        });
        tvs[i] = t;
        h.addView(t, new LinearLayout.LayoutParams(0, WRAP, 1f));
      }
    }
    @Override void u(JSONObject it) {
      h.setBackground(rr(mix(bg, 0xFFFFFFFF, .08f), 0, 99));
      ((GradientDrawable) h.getBackground()).setStroke(0, 0);
      JSONArray op = it.optJSONArray("o");
      for (int i = 0; i < tvs.length && op != null; i++) {
        JSONObject o = op.optJSONObject(i);
        if (o == null) continue;
        ks[i] = o.optInt("k");
        tvs[i].setText(o.optString("x"));
        if (o.optInt("on") != 0) {
          GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] { ac, ac2 });
          g.setCornerRadius(d(99));
          tvs[i].setBackground(g);
          tvs[i].setTextColor(0xFFFFFFFF);
        } else {
          tvs[i].setBackground(null);
          tvs[i].setTextColor(mut);
        }
      }
    }
  }

  private static class Square extends View {
    Square(Activity a) { super(a); }
    @Override protected void onMeasure(int w, int h) {
      int s = MeasureSpec.getSize(w);
      setMeasuredDimension(s, s);
    }
  }

  private final class Dot extends Square {
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    int c = 0xFF888888;
    boolean on = false;
    Dot(Activity a) {
      super(a);
      p.setTextAlign(Paint.Align.CENTER);
    }
    @Override protected void onDraw(Canvas cv) {
      float w = getWidth(), cx = w / 2f, r = w / 2f - d(3);
      p.setStyle(Paint.Style.FILL);
      p.setColor(c | 0xFF000000);
      cv.drawCircle(cx, cx, r, p);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(d(2));
      p.setColor(on ? 0xFFFFFFFF : 0x29FFFFFF);
      cv.drawCircle(cx, cx, r, p);
      if (on) {
        p.setStrokeWidth(d(1.5f));
        p.setColor((c & 0x00FFFFFF) | 0x73000000);
        cv.drawCircle(cx, cx, r + d(2.5f), p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        p.setTextSize(w * .42f);
        p.setFakeBoldText(true);
        cv.drawText("✓", cx, cx + w * .15f, p);
      }
    }
  }

  private final class SwItem extends Item {
    final Dot[] dots;
    final int[] ks;
    SwItem(int n) {
      gap = 10;
      dots = new Dot[n];
      ks = new int[n];
      for (int i = 0; i < n; i++) {
        final int idx = i;
        dots[i] = new Dot(act);
        dots[i].setOnClickListener(new View.OnClickListener() {
          @Override public void onClick(View x) { act(ks[idx]); }
        });
      }
      v = grid(n, 8, dots, 4);
    }
    @Override void u(JSONObject it) {
      JSONArray op = it.optJSONArray("o");
      for (int i = 0; i < dots.length && op != null; i++) {
        JSONObject o = op.optJSONObject(i);
        if (o == null) continue;
        ks[i] = o.optInt("k");
        dots[i].c = col(o.optString("c"), 0xFF888888);
        dots[i].on = o.optInt("on") != 0;
        dots[i].invalidate();
      }
    }
  }

  /** Model tombol volume: 6 bentuk (kolom) x 5 gaya (baris), digambar sama seperti CSS .vmd. */
  private final class Mdl extends Square {
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path = new Path();
    final RectF rf = new RectF();
    int b = 0, y = 0, p1 = 0xFF5AA2FF, p2 = 0xFF2F6FD6;
    boolean on = false;
    Mdl(Activity a) {
      super(a);
      p.setTextAlign(Paint.Align.CENTER);
    }
    private float[] radii(float s) {
      float a = .5f * s, c = .1f * s, e = .3f * s;
      switch (b) {
        case 1: return new float[] { e, e, e, e, e, e, e, e };
        case 2: return new float[] { c, c, c, c, c, c, c, c };
        case 3: return new float[] { a, a, c, c, a, a, c, c };
        case 4: return new float[] { a, a, a, a, c, c, a, a };
        case 5: return new float[] { a, a, a, a, c, c, c, c };
        default: return new float[] { a, a, a, a, a, a, a, a };
      }
    }
    @Override protected void onDraw(Canvas cv) {
      float w = getWidth(), cx = w / 2f;
      if (on) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(d(2));
        p.setShader(null);
        p.setColor(ac);
        cv.drawCircle(cx, cx, w / 2f - d(1), p);
      }
      float s = w * .72f, o = (w - s) / 2f;
      rf.set(o, o, o + s, o + s);
      path.reset();
      path.addRoundRect(rf, radii(s), Path.Direction.CW);
      p.setStyle(Paint.Style.FILL);
      p.setShader(null);
      int txc = 0xFFFFFFFF;
      switch (y) {
        case 0:
          p.setShader(new LinearGradient(o, o, o + s, o + s, p1, p2, Shader.TileMode.CLAMP));
          break;
        case 1:
          p.setColor(p1);
          break;
        case 2:
          p.setColor(0x73000000);
          break;
        case 3:
          p.setColor((p1 & 0x00FFFFFF) | 0x80000000);
          break;
        default:
          p.setColor(0xFF101420);
          txc = p1;
      }
      cv.drawPath(path, p);
      p.setShader(null);
      if (y >= 2) {
        float sw = y == 3 ? d(2) : d(3);
        rf.set(o + sw / 2, o + sw / 2, o + s - sw / 2, o + s - sw / 2);
        path.reset();
        path.addRoundRect(rf, radii(s - sw), Path.Direction.CW);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(sw);
        p.setColor(y == 3 ? 0xB3FFFFFF : p1);
        cv.drawPath(path, p);
      }
      p.setStyle(Paint.Style.FILL);
      p.setColor(txc);
      p.setFakeBoldText(true);
      p.setTextSize(s * .42f);
      cv.drawText("+", cx, cx + s * .15f, p);
    }
  }

  private final class MdItem extends Item {
    final Mdl[] cells;
    final int[] ks;
    MdItem(int n) {
      gap = 6;
      cells = new Mdl[n];
      ks = new int[n];
      for (int i = 0; i < n; i++) {
        final int idx = i;
        cells[i] = new Mdl(act);
        cells[i].setOnClickListener(new View.OnClickListener() {
          @Override public void onClick(View x) { act(ks[idx]); }
        });
      }
      v = grid(n, 6, cells, 6);
    }
    @Override void u(JSONObject it) {
      int p1 = col(it.optString("p1"), ac), p2 = col(it.optString("p2"), ac2);
      JSONArray op = it.optJSONArray("o");
      for (int i = 0; i < cells.length && op != null; i++) {
        JSONObject o = op.optJSONObject(i);
        if (o == null) continue;
        ks[i] = o.optInt("k");
        cells[i].b = o.optInt("b");
        cells[i].y = o.optInt("y");
        cells[i].p1 = p1 | 0xFF000000;
        cells[i].p2 = p2 | 0xFF000000;
        cells[i].on = o.optInt("on") != 0;
        cells[i].invalidate();
      }
    }
  }

  private final class ImgCell extends Square {
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rf = new RectF();
    String key = "";
    boolean on = false;
    ImgCell(Activity a) { super(a); }
    @Override protected void onDraw(Canvas cv) {
      float w = getWidth(), pad = d(4);
      Bitmap bm = imgs.get(key);
      rf.set(pad, pad, w - pad, w - pad);
      if (bm != null) {
        p.setFilterBitmap(true);
        cv.drawBitmap(bm, null, rf, p);
      } else {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x1FFFFFFF);
        cv.drawCircle(w / 2f, w / 2f, w / 2f - pad, p);
      }
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(d(2));
      p.setColor(on ? ac : 0x00000000);
      if (on) cv.drawCircle(w / 2f, w / 2f, w / 2f - d(1), p);
    }
  }

  private final class ImgItem extends Item {
    final ImgCell[] cells;
    final int[] ks;
    ImgItem(int n) {
      gap = 6;
      cells = new ImgCell[n];
      ks = new int[n];
      for (int i = 0; i < n; i++) {
        final int idx = i;
        cells[i] = new ImgCell(act);
        cells[i].setOnClickListener(new View.OnClickListener() {
          @Override public void onClick(View x) { act(ks[idx]); }
        });
      }
      v = grid(n, 6, cells, 6);
    }
    void refresh() { for (ImgCell c : cells) c.invalidate(); }
    @Override void u(JSONObject it) {
      JSONArray op = it.optJSONArray("o");
      for (int i = 0; i < cells.length && op != null; i++) {
        JSONObject o = op.optJSONObject(i);
        if (o == null) continue;
        ks[i] = o.optInt("k");
        cells[i].key = o.optString("im");
        cells[i].on = o.optInt("on") != 0;
        cells[i].invalidate();
      }
    }
  }

  private final class ChkItem extends Item {
    final LinearLayout h = new LinearLayout(act);
    final TextView a = tv(13f, false);
    final Switch sw = new Switch(act);
    int k;
    ChkItem() {
      v = h;
      gap = 12;
      h.setOrientation(LinearLayout.HORIZONTAL);
      h.setGravity(Gravity.CENTER_VERTICAL);
      h.addView(a, new LinearLayout.LayoutParams(0, WRAP, 1f));
      h.addView(sw, new LinearLayout.LayoutParams(WRAP, WRAP));
      sw.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View x) { act(k); }
      });
    }
    @Override void u(JSONObject it) {
      k = it.optInt("k");
      a.setText(it.optString("x"));
      a.setTextColor(mut);
      sw.setChecked(it.optInt("on") != 0);
      sw.setThumbTintList(new ColorStateList(new int[][] { new int[] { android.R.attr.state_checked }, new int[0] }, new int[] { ac, 0xFFB8C0D0 }));
      sw.setTrackTintList(new ColorStateList(new int[][] { new int[] { android.R.attr.state_checked }, new int[0] }, new int[] { (ac & 0x00FFFFFF) | 0x66000000, 0x55FFFFFF }));
    }
  }

  private final class RngItem extends Item {
    final LinearLayout h = new LinearLayout(act);
    final TextView lab = tv(12.5f, false);
    final SeekBar sb = new SeekBar(act);
    int k, min = 0, step = 1;
    boolean drag = false;
    long lastSend = 0;
    RngItem() {
      v = h;
      gap = 6;
      h.setOrientation(LinearLayout.VERTICAL);
      h.addView(lab, new LinearLayout.LayoutParams(MATCH, WRAP));
      h.addView(sb, new LinearLayout.LayoutParams(MATCH, d(34)));
      sb.setPadding(d(14), 0, d(14), 0);
      sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
        @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
          if (!user) return;
          long now = System.currentTimeMillis();
          if (now - lastSend < 40) return;
          lastSend = now;
          send(p);
        }
        @Override public void onStartTrackingTouch(SeekBar s) {
          drag = true;
          s.getParent().requestDisallowInterceptTouchEvent(true);
        }
        @Override public void onStopTrackingTouch(SeekBar s) {
          drag = false;
          send(s.getProgress()); // nilai akhir pasti terkirim
        }
      });
    }
    void send(int p) { js("window.__nsPop&&window.__nsPop('r'," + k + "," + (min + p * step) + ")"); }
    @Override void u(JSONObject it) {
      k = it.optInt("k");
      min = it.optInt("min", 0);
      int max = it.optInt("max", 100);
      step = Math.max(1, it.optInt("step", 1));
      String x = it.optString("x");
      lab.setText(x);
      lab.setVisibility(x.length() == 0 ? View.GONE : View.VISIBLE);
      lab.setTextColor(mut);
      sb.setMax(Math.max(1, (max - min) / step));
      if (!drag) sb.setProgress(Math.round((it.optInt("val", min) - min) / (float) step));
      ColorStateList cs = ColorStateList.valueOf(ac);
      sb.setProgressTintList(cs);
      sb.setThumbTintList(cs);
      sb.setProgressBackgroundTintList(ColorStateList.valueOf(0x40FFFFFF));
      boolean off = it.optInt("off") != 0;   // mode Biasa: slider redup dan tidak bisa digeser
      sb.setEnabled(!off);
      h.setAlpha(off ? .4f : 1f);
    }
  }

  private final class OptItem extends Item {
    final LinearLayout h = new LinearLayout(act);
    final TextView a = tv(13.5f, true), b = tv(11.5f, false);
    int k;
    OptItem() {
      v = h;
      gap = 10;
      h.setOrientation(LinearLayout.VERTICAL);
      h.setPadding(d(14), d(11), d(14), d(11));
      h.addView(a, new LinearLayout.LayoutParams(MATCH, WRAP));
      h.addView(b, new LinearLayout.LayoutParams(MATCH, WRAP));
      h.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View x) { act(k); }
      });
    }
    @Override void u(JSONObject it) {
      k = it.optInt("k");
      a.setText(it.optString("x"));
      String s = it.optString("sub");
      b.setText(s);
      b.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
      boolean on = it.optInt("on") != 0;
      a.setTextColor(tx);
      b.setTextColor(mut);
      GradientDrawable g = rr(on ? mix(bg, ac, .14f) : mix(bg, 0xFFFFFFFF, .06f), on ? ac : 0x24FFFFFF, 14);
      g.setStroke(Math.max(1, d(on ? 1.5f : 1)), on ? ac : 0x24FFFFFF);
      h.setBackground(g);
    }
  }

  private final class BtnsItem extends Item {
    final LinearLayout h = new LinearLayout(act);
    final TextView[] bs;
    final int[] ks;
    BtnsItem(int n) {
      v = h;
      gap = 16;
      h.setOrientation(LinearLayout.HORIZONTAL);
      bs = new TextView[n];
      ks = new int[n];
      for (int i = 0; i < n; i++) {
        final int idx = i;
        TextView t = tv(13.5f, true);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setPadding(d(8), 0, d(8), 0);
        t.setOnClickListener(new View.OnClickListener() {
          @Override public void onClick(View x) { act(ks[idx]); }
        });
        bs[i] = t;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, d(46), 1f);
        lp.leftMargin = i == 0 ? 0 : d(10);
        h.addView(t, lp);
      }
    }
    @Override void u(JSONObject it) {
      JSONArray op = it.optJSONArray("o");
      for (int i = 0; i < bs.length && op != null; i++) {
        JSONObject o = op.optJSONObject(i);
        if (o == null) continue;
        ks[i] = o.optInt("k");
        bs[i].setText(o.optString("x"));
        if (o.optInt("p") != 0) {
          GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] { ac, ac2 });
          g.setCornerRadius(d(14));
          bs[i].setBackground(g);
          bs[i].setTextColor(0xFFFFFFFF);
        } else if (o.optInt("d") != 0) {
          bs[i].setBackground(rr(mix(bg, 0xFFB0293A, .22f), 0xFF7A3340, 14));
          bs[i].setTextColor(0xFFFFB3BB);
        } else {
          bs[i].setBackground(rr(mix(bg, 0xFFFFFFFF, .1f), 0x24FFFFFF, 14));
          bs[i].setTextColor(tx);
        }
      }
    }
  }

  private static final class MaxScroll extends ScrollView {
    int maxH = 0;

    MaxScroll(Activity a) { super(a); }

    @Override
    protected void onMeasure(int w, int h) {
      if (maxH > 0) h = MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST);
      super.onMeasure(w, h);
    }
  }
}
