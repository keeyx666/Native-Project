package com.x.keeyx;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * Pengaturan 100% native (tahap 1 menuju editor native penuh).
 *
 * Panel DOM #setPanel tetap hidup sebagai sumber status & logika (semua baris, saklar, penyimpanan),
 * tetapi dibuat tak terlihat. Halaman mengirim JSON lewat AndroidSettings.sync(); ketukan tombol dikirim
 * balik ke window.__nsAct(i) yang menekan tombol asli di baris itu. Jadi logika tidak ditulis ulang.
 * Bila ada yang gagal, window.__nsOff() mengembalikan panel web seperti semula.
 */
public final class SettingsPanel {

  private static final PathInterpolator IN = new PathInterpolator(0.34f, 1.35f, 0.64f, 1f);
  private static final PathInterpolator OUT = new PathInterpolator(0.4f, 0f, 1f, 1f);

  private final Activity act;
  private final WebView web;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final float dp;

  private FrameLayout overlay;
  private LinearLayout card;
  private TextView titleTv;
  private MaxScroll scroll;
  private LinearLayout list;
  private final ArrayList<Holder> holders = new ArrayList<Holder>();
  private String sig = "";
  private boolean shown = false, dead = false;

  private int tx = 0xFFFFFFFF, ac = 0xFF5AA2FF, ac2 = 0xFF2F6FD6, bg = 0xFF121A2E, mut = 0xB3FFFFFF;

  SettingsPanel(Activity a, WebView w) {
    act = a;
    web = w;
    dp = a.getResources().getDisplayMetrics().density;
  }

  private int d(float v) { return (int) (v * dp + .5f); }

  private long ms(long v) {
    try {
      float k = Settings.Global.getFloat(act.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
      return (long) (v * k); // ikut skala animasi HP (0 = mati)
    } catch (Throwable t) {
      return v;
    }
  }

  private ViewGroup root() { return (ViewGroup) act.findViewById(android.R.id.content); }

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
      JSONObject pal = o.optJSONObject("pal");
      if (pal != null) {
        tx = NativePanel.color(pal.optString("tx"), tx) | 0xFF000000;
        ac = NativePanel.color(pal.optString("ac"), ac) | 0xFF000000;
        ac2 = NativePanel.color(pal.optString("ac2"), ac2) | 0xFF000000;
        bg = NativePanel.color(pal.optString("bg"), bg) | 0xFF000000;
        mut = NativePanel.color(pal.optString("mut"), mut);
        // pengaman: bila latar & teks nyaris sama terangnya (warna gagal terbaca), pakai latar yang kontras
        if (Math.abs(lum(bg) - lum(tx)) < .35f) bg = lum(tx) > .5f ? 0xFF121A2E : 0xFFF4F6FB;
      }
      ensure();
      place();
      titleTv.setText(o.optString("title", "Settings"));

      JSONArray rows = o.optJSONArray("rows");
      if (rows == null) rows = new JSONArray();
      StringBuilder sb = new StringBuilder();
      for (int i = 0; i < rows.length(); i++) {
        JSONObject r = rows.optJSONObject(i);
        sb.append(r == null ? -1 : r.optInt("i", -1)).append('|');
      }
      if (!sb.toString().equals(sig)) {
        sig = sb.toString();
        rebuild(rows.length());
      }
      for (int i = 0; i < rows.length() && i < holders.size(); i++) {
        JSONObject r = rows.optJSONObject(i);
        if (r != null) holders.get(i).fill(r);
      }
      style();

      boolean covered = o.optInt("dlg", 0) != 0; // dialog web (konfirmasi, VIP) harus terlihat di atas
      if (!shown) {
        show(covered);
      } else {
        overlay.setVisibility(covered ? View.INVISIBLE : View.VISIBLE);
      }
    } catch (Throwable t) {
      fail();
    }
  }

  /** Gagal menggambar: pulihkan panel web seperti sebelumnya. */
  private void fail() {
    dead = true;
    try {
      if (overlay != null) overlay.setVisibility(View.GONE);
    } catch (Throwable t) {}
    js("window.__nsOff&&window.__nsOff()");
  }

  // ---------- view ----------

  private void ensure() {
    if (overlay != null) return;
    overlay = new FrameLayout(act);
    overlay.setVisibility(View.GONE);
    overlay.setClickable(true);
    overlay.setBackgroundColor(0x99000000);
    overlay.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) { close(); }
    });

    card = new LinearLayout(act);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setClickable(true); // ketukan di kartu tidak menutup
    card.setPadding(d(14), d(14), d(14), d(12));
    card.setElevation(d(16));

    titleTv = new TextView(act);
    titleTv.setTextSize(14f);
    titleTv.setTypeface(Typeface.DEFAULT_BOLD);
    titleTv.setAllCaps(true);
    titleTv.setLetterSpacing(0.02f);
    titleTv.setPadding(d(2), 0, 0, d(4));
    card.addView(titleTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    scroll = new MaxScroll(act);
    scroll.setVerticalScrollBarEnabled(false);
    list = new LinearLayout(act);
    list.setOrientation(LinearLayout.VERTICAL);
    scroll.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    card.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    overlay.addView(card, new FrameLayout.LayoutParams(d(380), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    root().addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
  }

  /** Lebar kartu & tinggi maksimum daftar mengikuti ukuran layar saat ini. */
  private void place() {
    DisplayMetrics dm = act.getResources().getDisplayMetrics();
    int rw = root().getWidth(), rh = root().getHeight();
    if (rw <= 0) rw = dm.widthPixels;
    if (rh <= 0) rh = dm.heightPixels;
    int w = Math.min(d(420), rw - d(32));
    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) card.getLayoutParams();
    if (lp.width != w) {
      lp.width = w;
      card.setLayoutParams(lp);
    }
    scroll.maxH = Math.max(d(120), rh - d(110));
  }

  private void rebuild(int n) {
    list.removeAllViews();
    holders.clear();
    for (int i = 0; i < n; i++) {
      Holder h = new Holder();
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.topMargin = d(8);
      list.addView(h.row, lp);
      holders.add(h);
    }
  }

  /** Kecerahan relatif 0..1 (untuk memeriksa kontras teks terhadap latar). */
  private static float lum(int c) {
    return (0.2126f * ((c >> 16) & 255) + 0.7152f * ((c >> 8) & 255) + 0.0722f * (c & 255)) / 255f;
  }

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

  private void style() {
    card.setBackground(rr((bg & 0x00FFFFFF) | 0xF7000000, 0x2EFFFFFF, 24));
    titleTv.setTextColor(mut);
    for (Holder h : holders) h.style();
  }

  private void show(boolean covered) {
    shown = true;
    overlay.bringToFront();
    overlay.animate().cancel();
    card.animate().cancel();
    overlay.setVisibility(covered ? View.INVISIBLE : View.VISIBLE);
    scroll.scrollTo(0, 0);
    overlay.setAlpha(0f);
    card.setScaleX(.92f);
    card.setScaleY(.92f);
    card.setTranslationY(d(12));
    overlay.animate().alpha(1f).setDuration(ms(220)).start();
    card.animate().scaleX(1f).scaleY(1f).translationY(0f).setDuration(ms(380)).setInterpolator(IN).start();
  }

  private void hide() {
    if (!shown || overlay == null) return;
    shown = false;
    overlay.animate().cancel();
    card.animate().cancel();
    if (overlay.getVisibility() != View.VISIBLE) {
      overlay.setVisibility(View.GONE);
      return;
    }
    card.animate().scaleX(.94f).scaleY(.94f).translationY(d(8)).setDuration(ms(220)).setInterpolator(OUT).start();
    overlay.animate().alpha(0f).setDuration(ms(200)).withEndAction(new Runnable() {
      @Override public void run() {
        if (!shown && overlay != null) overlay.setVisibility(View.GONE);
      }
    }).start();
  }

  /** Ketuk di luar kartu: tutup di sini, dan beri tahu halaman supaya panel webnya ikut tertutup. */
  private void close() {
    hide();
    js("window.__nsClose&&window.__nsClose()");
  }

  // ---------- satu baris ----------

  private final class Holder {
    final LinearLayout row = new LinearLayout(act);
    final TextView name = new TextView(act);
    final TextView state = new TextView(act);
    final TextView btn = new TextView(act);
    int idx;
    boolean pri, danger;
    int dot;

    Holder() {
      row.setOrientation(LinearLayout.HORIZONTAL);
      row.setGravity(Gravity.CENTER_VERTICAL);
      row.setMinimumHeight(d(58));
      row.setPadding(d(12), d(10), d(12), d(10));

      LinearLayout col = new LinearLayout(act);
      col.setOrientation(LinearLayout.VERTICAL);
      name.setTextSize(13.5f);
      name.setTypeface(Typeface.DEFAULT_BOLD);
      state.setTextSize(11.5f);
      col.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      sl.topMargin = d(2);
      col.addView(state, sl);
      row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

      btn.setTextSize(13f);
      btn.setTypeface(Typeface.DEFAULT_BOLD);
      btn.setGravity(Gravity.CENTER);
      btn.setMaxLines(1);
      btn.setMinWidth(d(80));
      btn.setPadding(d(12), 0, d(12), 0);
      LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, d(36));
      bl.leftMargin = d(14);
      row.addView(btn, bl);

      btn.setOnClickListener(new View.OnClickListener() {
        @Override public void onClick(View v) { js("window.__nsAct&&window.__nsAct(" + idx + ")"); }
      });
      btn.setOnTouchListener(new View.OnTouchListener() {
        @Override public boolean onTouch(View v, MotionEvent e) {
          int a = e.getActionMasked();
          if (a == MotionEvent.ACTION_DOWN) v.animate().scaleX(.96f).scaleY(.96f).alpha(.85f).setDuration(ms(80)).start();
          else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(ms(120)).start();
          return false; // klik tetap diproses
        }
      });
    }

    void fill(JSONObject r) {
      idx = r.optInt("i", 0);
      pri = r.optInt("p", 0) != 0;
      danger = r.optInt("d", 0) != 0;
      dot = NativePanel.color(r.optString("c", ""), 0);
      name.setText(r.optString("n"));
      String s = r.optString("s");
      if (dot != 0 && (dot >>> 24) != 0) {
        SpannableString sp = new SpannableString("● " + s);
        sp.setSpan(new ForegroundColorSpan(dot | 0xFF000000), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        state.setText(sp);
      } else {
        state.setText(s);
      }
      state.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
      btn.setText(r.optString("b"));
    }

    void style() {
      row.setBackground(rr(mix(bg, 0xFFFFFFFF, .06f), 0x1AFFFFFF, 12));
      name.setTextColor(tx);
      state.setTextColor(mut);
      if (pri) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] { ac, ac2 });
        g.setCornerRadius(d(10));
        btn.setBackground(g);
        btn.setTextColor(0xFFFFFFFF);
      } else if (danger) {
        btn.setBackground(rr(mix(bg, 0xFFB0293A, .22f), 0xFF7A3340, 10));
        btn.setTextColor(0xFFFFB3BB);
      } else {
        btn.setBackground(rr(mix(bg, 0xFFFFFFFF, .1f), 0x24FFFFFF, 10));
        btn.setTextColor(tx);
      }
    }
  }

  /** ScrollView dengan tinggi maksimum (kartu tidak melebihi layar). */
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
