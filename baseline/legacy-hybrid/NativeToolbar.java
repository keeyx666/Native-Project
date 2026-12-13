package com.x.keeyx;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Toolbar Pemain (#tbBar) native, tahap B: kotak cari (EditText asli), tombol Tambah, pilihan urut, arah urut.
 *
 * Elemen di halaman tetap hidup sebagai sumber status & logika. native-toolbar.js mengirim posisi + gaya + isi
 * lewat AndroidToolbar.sync(); ketikan / ketukan dikirim balik ke window.__ntbType / __ntbAct / __ntbSort,
 * yang mengisi atau menekan elemen aslinya. Jadi logika cari / urut tidak ditulis ulang.
 * Gagal -> window.__ntbOff() mengembalikan toolbar web. View ditaruh tepat di atas WebView (di bawah panel native lain).
 */
public final class NativeToolbar {

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final float dp;

  private FrameLayout box;
  private EditText et;
  private TextView btnAdd, btnSel, btnDir;
  private GradientDrawable bgEt, bgAdd, bgSel, bgDir;
  private boolean dead = false, setting = false;
  private String actAdd = "addPlayer", actDir = "sortDir", curVal = "";
  private JSONArray opts = new JSONArray();

  NativeToolbar(Activity a, WebView w) {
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

  private void js(String code) {
    try { web.evaluateJavascript("(function(){try{" + code + "}catch(e){}})()", null); } catch (Throwable t) {}
  }

  // ---------- dari halaman ----------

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

      JSONObject q = o.getJSONObject("q"), add = o.getJSONObject("add"), sel = o.getJSONObject("sel"), dir = o.getJSONObject("dir");
      style(et, bgEt, q, sc, Gravity.CENTER_VERTICAL | Gravity.LEFT);
      style(btnAdd, bgAdd, add, sc, Gravity.CENTER);
      style(btnSel, bgSel, sel, sc, Gravity.CENTER_VERTICAL | Gravity.LEFT);
      style(btnDir, bgDir, dir, sc, Gravity.CENTER);
      et.setHint(q.optString("ph", ""));
      et.setHintTextColor((NativePanel.color(q.optString("c"), 0xFFFFFFFF) & 0x00FFFFFF) | 0x80000000);
      String val = q.optString("val", "");
      if (!et.hasFocus() && !et.getText().toString().equals(val)) {
        setting = true;
        et.setText(val);
        setting = false;
      }
      btnAdd.setText(add.optString("t", ""));
      btnSel.setText(sel.optString("t", "") + "  \u25BE");
      btnDir.setText(dir.optString("t", ""));
      actAdd = add.optString("a", actAdd);
      actDir = dir.optString("a", actDir);
      opts = sel.optJSONArray("opts") == null ? new JSONArray() : sel.optJSONArray("opts");
      curVal = sel.optString("cur", "");

      if (box.getVisibility() != View.VISIBLE) {
        box.animate().cancel();
        box.setAlpha(0f);
        box.setVisibility(View.VISIBLE);
        box.animate().alpha(1f).setDuration(ms(160)).start();
      }
    } catch (Throwable t) {
      fail();
    }
  }

  /** Gaya dari elemen halaman: posisi relatif ke #tbBar, warna, sudut, garis tepi, font. */
  private void style(TextView v, GradientDrawable g, JSONObject s, float sc, int gravity) {
    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
    int w = Math.round((float) s.optDouble("w") * sc), h = Math.round((float) s.optDouble("h") * sc);
    int x = Math.round((float) s.optDouble("x") * sc), y = Math.round((float) s.optDouble("y") * sc);
    if (lp.width != w || lp.height != h || lp.leftMargin != x || lp.topMargin != y) {
      lp.width = w;
      lp.height = h;
      lp.leftMargin = x;
      lp.topMargin = y;
      lp.gravity = Gravity.TOP | Gravity.LEFT;
      v.setLayoutParams(lp);
    }
    String f2 = s.optString("f2"), gg = s.optString("g");
    if (f2.length() > 0 && gg.length() > 0) {
      g.setOrientation(GradientDrawable.Orientation.TL_BR);
      g.setColors(new int[] { NativePanel.color(f2, 0xFF2F6FD6), NativePanel.color(gg, 0xFF5AA2FF) });
    } else {
      g.setColor(NativePanel.color(s.optString("f"), 0x00000000));
    }
    g.setCornerRadius(Math.max(0f, (float) s.optDouble("r", 10) * sc));
    float bw = (float) s.optDouble("bw", 0) * sc;
    String bc = s.optString("bc");
    if (bw > 0 && bc.length() > 0) g.setStroke(Math.max(1, Math.round(bw)), NativePanel.color(bc, 0x24FFFFFF));
    else g.setStroke(0, 0);
    v.setTextColor(NativePanel.color(s.optString("c"), 0xFFFFFFFF));
    v.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(8f, (float) s.optDouble("fs", 14) * sc));
    int pl = Math.round((float) s.optDouble("pl", 8) * sc);
    v.setPadding(pl, 0, pl, 0);
    v.setGravity(gravity);
  }

  private void ensure() {
    if (box != null) return;
    box = new FrameLayout(act);
    box.setClickable(false);
    box.setVisibility(View.GONE);
    bgEt = new GradientDrawable();
    bgAdd = new GradientDrawable();
    bgSel = new GradientDrawable();
    bgDir = new GradientDrawable();

    et = new EditText(act);
    et.setBackground(bgEt);
    et.setSingleLine(true);
    et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    et.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
    et.setIncludeFontPadding(false);
    et.addTextChangedListener(new TextWatcher() {
      @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
      @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
      @Override public void afterTextChanged(Editable e) {
        if (setting) return;
        js("window.__ntbType&&window.__ntbType(" + JSONObject.quote(e.toString()) + ")");
      }
    });
    et.setOnEditorActionListener(new TextView.OnEditorActionListener() {
      @Override public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent ev) {
        closeKeyboard();
        return true;
      }
    });

    btnAdd = button(bgAdd, true);
    btnAdd.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) {
        closeKeyboard();
        js("window.__ntbAct&&window.__ntbAct(" + JSONObject.quote(actAdd) + ")");
      }
    });
    btnDir = button(bgDir, true);
    btnDir.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) {
        closeKeyboard();
        js("window.__ntbAct&&window.__ntbAct(" + JSONObject.quote(actDir) + ")");
      }
    });
    btnSel = button(bgSel, false);
    btnSel.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) {
        closeKeyboard();
        pickSort();
      }
    });

    box.addView(et, new FrameLayout.LayoutParams(10, 10));
    box.addView(btnAdd, new FrameLayout.LayoutParams(10, 10));
    box.addView(btnSel, new FrameLayout.LayoutParams(10, 10));
    box.addView(btnDir, new FrameLayout.LayoutParams(10, 10));

    ViewGroup root = (ViewGroup) act.findViewById(android.R.id.content);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(10, 10, Gravity.TOP | Gravity.LEFT);
    // tepat di atas WebView, di bawah panel native lain (Pengaturan, popup, panel musik) yang ditambahkan belakangan
    if (root.getChildCount() >= 1) root.addView(box, 1, lp);
    else root.addView(box, lp);
  }

  private TextView button(GradientDrawable g, boolean bold) {
    TextView t = new TextView(act);
    t.setBackground(g);
    t.setSingleLine(true);
    t.setIncludeFontPadding(false);
    t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    t.setClickable(true);
    t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    return t;
  }

  private void pickSort() {
    try {
      final int n = opts.length();
      if (n == 0) return;
      CharSequence[] labels = new CharSequence[n];
      final String[] vals = new String[n];
      int checked = -1;
      for (int i = 0; i < n; i++) {
        JSONObject it = opts.getJSONObject(i);
        labels[i] = it.optString("l");
        vals[i] = it.optString("v");
        if (vals[i].equals(curVal)) checked = i;
      }
      new AlertDialog.Builder(act)
          .setSingleChoiceItems(labels, checked, new android.content.DialogInterface.OnClickListener() {
            @Override public void onClick(android.content.DialogInterface dlg, int which) {
              js("window.__ntbSort&&window.__ntbSort(" + JSONObject.quote(vals[which]) + ")");
              dlg.dismiss();
            }
          })
          .show();
    } catch (Throwable t) {}
  }

  private void closeKeyboard() {
    try {
      if (et == null) return;
      et.clearFocus();
      ((InputMethodManager) act.getSystemService(Context.INPUT_METHOD_SERVICE))
          .hideSoftInputFromWindow(et.getWindowToken(), 0);
    } catch (Throwable t) {}
  }

  private void hide() {
    if (box == null || box.getVisibility() != View.VISIBLE) return;
    closeKeyboard();
    box.animate().cancel();
    box.setVisibility(View.GONE);
  }

  /** Gagal: kembalikan toolbar web seperti semula. */
  private void fail() {
    dead = true;
    try { if (box != null) box.setVisibility(View.GONE); } catch (Throwable t) {}
    try { web.evaluateJavascript("window.__ntbOff&&window.__ntbOff()", null); } catch (Throwable t) {}
  }
}
