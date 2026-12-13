package com.x.keeyx;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.animation.PathInterpolator;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Tahap 12: empat lapisan web terakhir yang tersisa menjadi View Android.
 *  - menu tekan-lama pemain (#lpSheet)   -> menu(json)   lembar dari bawah: judul + tombol
 *  - bar pilih banyak (#lpBar)           -> bar(json)    bar melayang di atas menu bawah
 *  - overlay memuat (#busyOv)            -> busy(json)   penutup + spinner + teks
 *  - dialog isian (.uidlg + input)       -> prompt(json) kartu tengah: pesan + EditText + Batal/OK
 * Elemen web tetap hidup sebagai sumber logika (disembunyikan lewat visibility). Ketukan native memanggil balik
 * window.__nmTap(jenis, indeks) / window.__nmPrompt(nilai|null) yang menekan elemen aslinya. Ada yang gagal ->
 * window.__nmOff() mengembalikan tampilan web. Tiap jenis dikirim v:0 untuk disembunyikan.
 */
public final class NativeMenu {

  private static final PathInterpolator IN = new PathInterpolator(0.2f, 0.8f, 0.2f, 1f);
  private static final PathInterpolator OUT = new PathInterpolator(0.4f, 0f, 1f, 1f);

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final float dp;
  private boolean dead = false;

  // menu
  private FrameLayout menuOv;
  private LinearLayout menuCard;
  private String menuSig = "";
  // bar
  private LinearLayout bar;
  private String barSig = "";
  // busy
  private FrameLayout busyOv;
  private TextView busyTx;
  private ProgressBar busyPb;
  // prompt
  private FrameLayout promptOv;
  private LinearLayout promptCard;
  private TextView promptMsg;
  private EditText promptEt;
  private TextView promptNo, promptYes;
  private String promptSig = "";

  NativeMenu(Activity a, WebView w) {
    act = a;
    web = w;
    dp = a.getResources().getDisplayMetrics().density;
  }

  // ---------- util ----------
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

  private static int col(JSONObject o, String k, int def) {
    return NativePanel.color(o.optString(k), def) | 0xFF000000;
  }

  private GradientDrawable rr(int fill, int stroke, float rad) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(fill);
    g.setCornerRadius(d(rad));
    if (stroke != 0) g.setStroke(Math.max(1, d(1)), stroke);
    return g;
  }

  private static int alpha(int c, int a) { return (c & 0x00FFFFFF) | (a << 24); }

  private int navInset() {
    try {
      android.view.WindowInsets wi = root().getRootWindowInsets();
      if (wi != null) return wi.getSystemWindowInsetBottom();
    } catch (Throwable t) {}
    return 0;
  }

  private void js(final String code) {
    main.post(new Runnable() {
      @Override public void run() {
        try { web.evaluateJavascript(code, null); } catch (Throwable t) {}
      }
    });
  }

  private void tap(String kind, int idx) { js("window.__nmTap&&window.__nmTap('" + kind + "'," + idx + ")"); }

  private TextView label(float sp, boolean bold, int color) {
    TextView t = new TextView(act);
    t.setTextSize(sp);
    t.setTextColor(color);
    if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
    return t;
  }

  private void fail() {
    dead = true;
    try { hideAll(); } catch (Throwable t) {}
    js("window.__nmOff&&window.__nmOff()");
  }

  private void hideAll() {
    if (menuOv != null) menuOv.setVisibility(View.GONE);
    if (bar != null) bar.setVisibility(View.GONE);
    if (busyOv != null) busyOv.setVisibility(View.GONE);
    if (promptOv != null) promptOv.setVisibility(View.GONE);
  }

  // ---------- jembatan JS ----------
  @JavascriptInterface
  public void menu(final String json) {
    main.post(new Runnable() { @Override public void run() { try { doMenu(json); } catch (Throwable t) { fail(); } } });
  }

  @JavascriptInterface
  public void bar(final String json) {
    main.post(new Runnable() { @Override public void run() { try { doBar(json); } catch (Throwable t) { fail(); } } });
  }

  @JavascriptInterface
  public void busy(final String json) {
    main.post(new Runnable() { @Override public void run() { try { doBusy(json); } catch (Throwable t) { fail(); } } });
  }

  @JavascriptInterface
  public void prompt(final String json) {
    main.post(new Runnable() { @Override public void run() { try { doPrompt(json); } catch (Throwable t) { fail(); } } });
  }

  // ---------- menu tekan-lama ----------
  /** json: {v, t:judul, th:{bg,tx,line,bad,ac}, b:[{x:teks, dng:0/1}]} */
  private void doMenu(String json) throws Exception {
    if (dead) return;
    JSONObject o = new JSONObject(json);
    if (o.optInt("v", 0) == 0) {
      menuSig = "";
      closeOverlay(menuOv, menuCard, true);
      return;
    }
    if (json.equals(menuSig) && menuOv != null && menuOv.getVisibility() == View.VISIBLE) return;
    menuSig = json;
    JSONObject th = o.optJSONObject("th");
    if (th == null) th = new JSONObject();
    int bg = col(th, "bg", 0xFF2A2220), tx = col(th, "tx", 0xFFFFFFFF), line = col(th, "line", 0xFF444444),
        bad = col(th, "bad", 0xFFFF8A8A);

    if (menuOv == null) {
      menuOv = new FrameLayout(act);
      menuOv.setVisibility(View.GONE);
      menuOv.setClickable(true);
      menuOv.setElevation(d(30));
      menuOv.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View v) { tap("m", -1); }
      });
      menuCard = new LinearLayout(act);
      menuCard.setOrientation(LinearLayout.VERTICAL);
      menuCard.setClickable(true); // ketukan di kartu tidak menutup
      FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
          Math.min(d(520), act.getResources().getDisplayMetrics().widthPixels),
          ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
      menuOv.addView(menuCard, lp);
      root().addView(menuOv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT));
    }
    menuOv.setBackgroundColor(0x8C000000);
    float r = d(22);
    GradientDrawable g = rr(bg, line, 0);
    g.setCornerRadii(new float[] { r, r, r, r, 0, 0, 0, 0 });
    menuCard.setBackground(g);
    menuCard.setPadding(d(14), d(10), d(14), d(14) + navInset());
    menuCard.removeAllViews();

    TextView h = label(16f, true, tx);
    h.setText(o.optString("t"));
    h.setGravity(Gravity.CENTER);
    h.setSingleLine(true);
    h.setEllipsize(android.text.TextUtils.TruncateAt.END);
    h.setPadding(d(6), d(8), d(6), d(10));
    menuCard.addView(h, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT));

    JSONArray bs = o.optJSONArray("b");
    for (int i = 0; bs != null && i < bs.length(); i++) {
      JSONObject b = bs.optJSONObject(i);
      if (b == null) continue;
      final int k = i;
      TextView t = label(15f, true, b.optInt("dng", 0) == 1 ? bad : tx);
      t.setText(b.optString("x"));
      t.setGravity(Gravity.CENTER_VERTICAL);
      t.setPadding(d(12), d(14), d(12), d(14));
      t.setBackground(rr(alpha(0xFFFFFFFF, 13), alpha(line, 0xFF), 14));
      t.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View v) { tap("m", k); }
      });
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.bottomMargin = d(6);
      menuCard.addView(t, lp);
    }
    openOverlay(menuOv, menuCard, true);
  }

  // ---------- bar pilih banyak ----------
  /** json: {v, c:teks jumlah, bot:jarak bawah (px CSS), iw:lebar halaman (px CSS), th, b:[{x, dng}]} */
  private void doBar(String json) throws Exception {
    if (dead) return;
    JSONObject o = new JSONObject(json);
    if (o.optInt("v", 0) == 0) {
      barSig = "";
      if (bar != null && bar.getVisibility() == View.VISIBLE) {
        final LinearLayout b = bar;
        b.animate().cancel();
        b.animate().alpha(0f).translationY(d(16)).setDuration(ms(160)).setInterpolator(OUT)
            .withEndAction(new Runnable() {
              @Override public void run() { if (barSig.length() == 0) b.setVisibility(View.GONE); }
            }).start();
      }
      return;
    }
    if (json.equals(barSig) && bar != null && bar.getVisibility() == View.VISIBLE) return;
    barSig = json;
    JSONObject th = o.optJSONObject("th");
    if (th == null) th = new JSONObject();
    int bg = col(th, "bg", 0xFF2A2220), tx = col(th, "tx", 0xFFFFFFFF), line = col(th, "line", 0xFF444444),
        bad = col(th, "bad", 0xFFFF8A8A);
    double iw = o.optDouble("iw", 0), bot = o.optDouble("bot", 80);
    float scale = (iw > 0 && web.getWidth() > 0) ? (float) (web.getWidth() / iw) : dp;

    boolean fresh = bar == null;
    if (bar == null) {
      bar = new LinearLayout(act);
      bar.setOrientation(LinearLayout.HORIZONTAL);
      bar.setGravity(Gravity.CENTER_VERTICAL);
      bar.setClickable(true);
      bar.setElevation(d(20));
      bar.setVisibility(View.GONE);
      FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
      root().addView(bar, lp);
    }
    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bar.getLayoutParams();
    lp.leftMargin = d(10);
    lp.rightMargin = d(10);
    lp.bottomMargin = Math.round((float) bot * scale);
    bar.setLayoutParams(lp);
    bar.setBackground(rr(bg, line, 18));
    bar.setPadding(d(8), d(8), d(8), d(8));
    bar.removeAllViews();

    TextView c = label(14f, true, tx);
    c.setText(o.optString("c"));
    c.setPadding(d(6), 0, d(4), 0);
    c.setSingleLine(true);
    bar.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    JSONArray bs = o.optJSONArray("b");
    for (int i = 0; bs != null && i < bs.length(); i++) {
      JSONObject b = bs.optJSONObject(i);
      if (b == null) continue;
      final int k = i;
      TextView t = label(13f, true, b.optInt("dng", 0) == 1 ? bad : tx);
      t.setText(b.optString("x"));
      t.setGravity(Gravity.CENTER);
      t.setSingleLine(true);
      t.setPadding(d(12), d(9), d(12), d(9));
      t.setBackground(rr(alpha(0xFFFFFFFF, 15), line, 12));
      t.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View v) { tap("b", k); }
      });
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
          ViewGroup.LayoutParams.WRAP_CONTENT);
      p.leftMargin = d(6);
      bar.addView(t, p);
    }
    if (bar.getVisibility() != View.VISIBLE) {
      bar.setVisibility(View.VISIBLE);
      bar.animate().cancel();
      bar.setAlpha(0f);
      bar.setTranslationY(d(16));
      bar.animate().alpha(1f).translationY(0f).setDuration(ms(220)).setInterpolator(IN).start();
    } else {
      bar.animate().cancel();
      bar.setAlpha(1f);
      bar.setTranslationY(0f);
    }
  }

  // ---------- overlay memuat ----------
  /** json: {v, x:teks, th:{bg,tx,ac}} */
  private void doBusy(String json) throws Exception {
    if (dead) return;
    JSONObject o = new JSONObject(json);
    if (o.optInt("v", 0) == 0) {
      if (busyOv != null && busyOv.getVisibility() == View.VISIBLE) {
        final FrameLayout b = busyOv;
        b.animate().cancel();
        b.animate().alpha(0f).setDuration(ms(140)).withEndAction(new Runnable() {
          @Override public void run() { b.setVisibility(View.GONE); }
        }).start();
      }
      return;
    }
    JSONObject th = o.optJSONObject("th");
    if (th == null) th = new JSONObject();
    int bg = col(th, "bg", 0xFF0B1020), tx = col(th, "tx", 0xFFFFFFFF), ac = col(th, "ac", 0xFF5AA2FF);
    if (busyOv == null) {
      busyOv = new FrameLayout(act);
      busyOv.setClickable(true); // menelan sentuhan selama memuat
      busyOv.setElevation(d(40));
      busyOv.setVisibility(View.GONE);
      LinearLayout col = new LinearLayout(act);
      col.setOrientation(LinearLayout.VERTICAL);
      col.setGravity(Gravity.CENTER_HORIZONTAL);
      busyPb = new ProgressBar(act);
      busyPb.setIndeterminate(true);
      col.addView(busyPb, new LinearLayout.LayoutParams(d(44), d(44)));
      busyTx = label(14f, false, tx);
      busyTx.setGravity(Gravity.CENTER);
      LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
          ViewGroup.LayoutParams.WRAP_CONTENT);
      tl.topMargin = d(18);
      col.addView(busyTx, tl);
      busyOv.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
          ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
      root().addView(busyOv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT));
    }
    busyOv.setBackgroundColor(alpha(bg, 0xE6));
    busyTx.setTextColor(tx);
    busyTx.setText(o.optString("x"));
    busyTx.setVisibility(o.optString("x").length() == 0 ? View.GONE : View.VISIBLE);
    try { busyPb.getIndeterminateDrawable().setColorFilter(ac, android.graphics.PorterDuff.Mode.SRC_IN); } catch (Throwable t) {}
    if (busyOv.getVisibility() != View.VISIBLE) {
      busyOv.setVisibility(View.VISIBLE);
      busyOv.animate().cancel();
      busyOv.setAlpha(0f);
      busyOv.animate().alpha(1f).setDuration(ms(160)).start();
    }
  }

  // ---------- dialog isian ----------
  /** json: {v, m:pesan, val:isi awal, ok:teks, no:teks ('' = tanpa Batal), th:{bg,tx,line,ac,mut}} */
  private void doPrompt(String json) throws Exception {
    if (dead) return;
    JSONObject o = new JSONObject(json);
    if (o.optInt("v", 0) == 0) {
      promptSig = "";
      if (promptOv != null && promptOv.getVisibility() == View.VISIBLE) {
        hideKeyboard();
        closeOverlay(promptOv, promptCard, false);
      }
      return;
    }
    if (json.equals(promptSig) && promptOv != null && promptOv.getVisibility() == View.VISIBLE) return;
    promptSig = json;
    JSONObject th = o.optJSONObject("th");
    if (th == null) th = new JSONObject();
    int bg = col(th, "bg", 0xFF18233B), tx = col(th, "tx", 0xFFFFFFFF), line = col(th, "line", 0xFF444444),
        ac = col(th, "ac", 0xFF5AA2FF), mut = col(th, "mut", 0xFF9AA4B2);

    if (promptOv == null) {
      promptOv = new FrameLayout(act);
      promptOv.setClickable(true); // seperti dialog web: ketukan di luar kartu tidak menutup
      promptOv.setElevation(d(50));
      promptOv.setVisibility(View.GONE);
      promptCard = new LinearLayout(act);
      promptCard.setOrientation(LinearLayout.VERTICAL);
      promptCard.setClickable(true);
      promptMsg = label(15f, false, tx);
      promptMsg.setLineSpacing(0, 1.12f);
      promptCard.addView(promptMsg, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.WRAP_CONTENT));
      promptEt = new EditText(act);
      promptEt.setSingleLine(true);
      promptEt.setTextSize(15f);
      promptEt.setImeOptions(EditorInfo.IME_ACTION_DONE);
      promptEt.setInputType(InputType.TYPE_CLASS_TEXT);
      promptEt.setPadding(d(14), d(10), d(14), d(10));
      LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.WRAP_CONTENT);
      ep.topMargin = d(12);
      promptCard.addView(promptEt, ep);
      LinearLayout row = new LinearLayout(act);
      row.setOrientation(LinearLayout.HORIZONTAL);
      row.setGravity(Gravity.END);
      promptNo = label(15f, true, tx);
      promptYes = label(15f, true, 0xFFFFFFFF);
      for (TextView t : new TextView[] { promptNo, promptYes }) {
        t.setGravity(Gravity.CENTER);
        t.setPadding(d(18), d(10), d(18), d(10));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        p.leftMargin = d(8);
        row.addView(t, p);
      }
      promptNo.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View v) { submit(false); }
      });
      promptYes.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View v) { submit(true); }
      });
      promptEt.setOnEditorActionListener(new TextView.OnEditorActionListener() {
        @Override public boolean onEditorAction(TextView v, int id, KeyEvent e) {
          if (id == EditorInfo.IME_ACTION_DONE || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
            submit(true);
            return true;
          }
          return false;
        }
      });
      LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.WRAP_CONTENT);
      rp.topMargin = d(14);
      promptCard.addView(row, rp);
      FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(
          Math.min(d(380), act.getResources().getDisplayMetrics().widthPixels - d(40)),
          ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
      cp.topMargin = Math.max(d(40), (int) (act.getResources().getDisplayMetrics().heightPixels * 0.14f));
      promptOv.addView(promptCard, cp);
      root().addView(promptOv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT));
    }
    promptOv.setBackgroundColor(0xA6000000);
    promptCard.setBackground(rr(alpha(bg, 0xF7), alpha(0xFFFFFFFF, 0x2E), 20));
    promptCard.setPadding(d(18), d(18), d(18), d(14));
    promptMsg.setTextColor(tx);
    promptMsg.setText(o.optString("m"));
    promptEt.setText(o.optString("val"));
    promptEt.setSelection(promptEt.getText().length());
    promptEt.setTextColor(tx);
    promptEt.setHintTextColor(mut);
    promptEt.setBackground(rr(alpha(0xFFFFFFFF, 15), alpha(line, 0xFF), 12));
    String no = o.optString("no");
    promptNo.setText(no);
    promptNo.setTextColor(tx);
    promptNo.setBackground(rr(alpha(0xFFFFFFFF, 15), alpha(line, 0xFF), 12));
    promptNo.setVisibility(no.length() == 0 ? View.GONE : View.VISIBLE);
    promptYes.setText(o.optString("ok", "OK"));
    promptYes.setBackground(rr(ac, 0, 12));
    openOverlay(promptOv, promptCard, false);
    promptEt.requestFocus();
    main.postDelayed(new Runnable() {
      @Override public void run() {
        try {
          InputMethodManager im = (InputMethodManager) act.getSystemService(Activity.INPUT_METHOD_SERVICE);
          if (im != null && promptEt != null) im.showSoftInput(promptEt, InputMethodManager.SHOW_IMPLICIT);
        } catch (Throwable t) {}
      }
    }, ms(260));
  }

  private void submit(boolean ok) {
    String v = promptEt == null ? "" : promptEt.getText().toString();
    hideKeyboard();
    if (ok) js("window.__nmPrompt&&window.__nmPrompt(" + JSONObject.quote(v) + ")");
    else js("window.__nmPrompt&&window.__nmPrompt(null)");
  }

  private void hideKeyboard() {
    try {
      InputMethodManager im = (InputMethodManager) act.getSystemService(Activity.INPUT_METHOD_SERVICE);
      if (im != null && promptEt != null) im.hideSoftInputFromWindow(promptEt.getWindowToken(), 0);
    } catch (Throwable t) {}
  }

  // ---------- animasi buka / tutup ----------
  private void openOverlay(final FrameLayout ov, final View card, boolean fromBottom) {
    if (ov.getVisibility() == View.VISIBLE) return;
    ov.setVisibility(View.VISIBLE);
    ov.animate().cancel();
    card.animate().cancel();
    ov.setAlpha(0f);
    card.setAlpha(fromBottom ? 1f : 0f);
    card.setTranslationY(fromBottom ? d(260) : d(18));
    ov.animate().alpha(1f).setDuration(ms(200)).start();
    card.animate().alpha(1f).translationY(0f).setDuration(ms(fromBottom ? 280 : 240)).setInterpolator(IN).start();
  }

  private void closeOverlay(final FrameLayout ov, View card, boolean toBottom) {
    if (ov == null || ov.getVisibility() != View.VISIBLE) return;
    ov.animate().cancel();
    card.animate().cancel();
    card.animate().alpha(toBottom ? 1f : 0f).translationY(toBottom ? d(260) : d(18))
        .setDuration(ms(toBottom ? 200 : 150)).setInterpolator(OUT).start();
    ov.animate().alpha(0f).setDuration(ms(toBottom ? 200 : 150)).withEndAction(new Runnable() {
      @Override public void run() { ov.setVisibility(View.GONE); }
    }).start();
  }
}
