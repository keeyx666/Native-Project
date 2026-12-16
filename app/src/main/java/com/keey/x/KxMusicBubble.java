package com.keey.x;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Tombol musik di LUAR aplikasi: piringan bergambar album yang melayang di atas aplikasi lain selama musik
 * KeeyX aktif dan KeeyX tidak sedang terbuka (di dalam KeeyX sudah ada KxMusicOverlay).
 * Ketuk = munculkan ⏮ ⏯ ⏭ (hilang sendiri), geser = pindah, tahan = buka KeeyX.
 * Dipasang oleh MusicPlaybackService (layanan foreground yang sudah berjalan saat musik diputar), jadi
 * tidak perlu layanan / notifikasi tambahan. Izin yang dipakai sama dengan tombol volume ("tampil di atas aplikasi lain").
 */
public final class KxMusicBubble {
    static final String PREF = "kx_mu_bubble";
    private static volatile boolean appVisible = true;
    private static KxMusicBubble inst;

    private final Context c;
    private final WindowManager wm;
    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private Disc disc;
    private LinearLayout ctl;
    private TextView pp;
    private WindowManager.LayoutParams lp;
    private boolean expanded;

    private KxMusicBubble(Context c) {
        this.c = c.getApplicationContext();
        wm = (WindowManager) this.c.getSystemService(Context.WINDOW_SERVICE);
    }

    public static boolean enabled(Context c) {
        return c.getSharedPreferences(PREF, 0).getBoolean("enabled", true);
    }

    public static void setEnabled(Context c, boolean on) {
        c.getSharedPreferences(PREF, 0).edit().putBoolean("enabled", on).apply();
        update(c);
    }

    public static boolean permitted(Context c) {
        return Settings.canDrawOverlays(c);
    }

    /** Dipanggil MainActivity onResume (true) / onPause (false). */
    public static void setAppVisible(Context c, boolean visible) {
        appVisible = visible;
        update(c);
    }

    /** Tampilkan / sembunyikan sesuai keadaan sekarang. Aman dipanggil dari mana saja (thread apa pun). */
    public static void update(Context ctx) {
        final Context c = ctx.getApplicationContext();
        new Handler(Looper.getMainLooper()).post(() -> {
            boolean want = !appVisible && MusicPlaybackService.isRunning() && enabled(c) && permitted(c);
            try {
                if (want) {
                    if (inst == null) inst = new KxMusicBubble(c);
                    inst.show();
                } else if (inst != null) {
                    inst.hide();
                }
            } catch (Throwable ignored) {
                // izin dicabut di tengah jalan / jendela ditolak: jangan sampai musik ikut berhenti
            }
        });
    }

    private int dp(float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    private int accent() {
        KxUi u = KxUi.current();
        return u != null ? (u.ACCENT | 0xFF000000) : 0xFF5AA2FF;
    }

    private void show() {
        if (root != null) { refresh(); return; }
        SharedPreferences p = c.getSharedPreferences(PREF, 0);
        int size = dp(56);
        root = new LinearLayout(c);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER_VERTICAL);
        disc = new Disc(c, accent());
        ctl = new LinearLayout(c);
        ctl.setOrientation(LinearLayout.HORIZONTAL);
        ctl.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF0121A2E);
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(1), 0x552A3A5C);
        ctl.setBackground(bg);
        ctl.setPadding(dp(4), dp(2), dp(4), dp(2));
        ctl.addView(btn("⏮\uFE0E", () -> MusicPlaybackService.command(c, MusicPlaybackService.ACTION_PREV)));
        pp = btn("⏯\uFE0E", () -> MusicPlaybackService.command(c,
                MusicPlaybackService.isPlaying() ? MusicPlaybackService.ACTION_PAUSE : MusicPlaybackService.ACTION_PLAY));
        ctl.addView(pp);
        ctl.addView(btn("⏭\uFE0E", () -> MusicPlaybackService.command(c, MusicPlaybackService.ACTION_NEXT)));
        ctl.setVisibility(View.GONE);
        boolean right = p.getBoolean("right", true);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, dp(48));
        if (right) { cl.rightMargin = dp(6); root.addView(ctl, cl); root.addView(disc, new LinearLayout.LayoutParams(size, size)); }
        else { cl.leftMargin = dp(6); root.addView(disc, new LinearLayout.LayoutParams(size, size)); root.addView(ctl, cl); }
        disc.setOnTouchListener(new Drag());

        lp = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | (right ? Gravity.END : Gravity.START);
        lp.x = 0;
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        lp.y = Math.round(dm.heightPixels * p.getFloat("y", 0.62f));
        wm.addView(root, lp);
        refresh();
        tick.run();
    }

    private void hide() {
        h.removeCallbacksAndMessages(null);
        if (root != null) {
            try { wm.removeView(root); } catch (Throwable ignored) { }
        }
        root = null;
        disc = null;
        expanded = false;
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (root == null) return;
            refresh();
            h.postDelayed(this, 1000);
        }
    };

    private final Runnable collapse = () -> setExpanded(false);

    private void refresh() {
        if (disc == null) return;
        Bitmap art = null;
        try { art = MusicNow.poll(c).art; } catch (Throwable ignored) { }
        disc.set(art, accent(), MusicPlaybackService.isPlaying());
        if (pp != null) pp.setText(MusicPlaybackService.isPlaying() ? "⏸\uFE0E" : "▶\uFE0E");
    }

    private void setExpanded(boolean e) {
        expanded = e;
        if (ctl != null) ctl.setVisibility(e ? View.VISIBLE : View.GONE);
        h.removeCallbacks(collapse);
        if (e) h.postDelayed(collapse, 4000);
    }

    private TextView btn(String t, Runnable r) {
        TextView v = new TextView(c);
        v.setText(t);
        v.setTextColor(Color.WHITE);
        v.setTextSize(18);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setGravity(Gravity.CENTER);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        v.setOnClickListener(x -> {
            r.run();
            h.postDelayed(this::refresh, 300);
            h.removeCallbacks(collapse);
            h.postDelayed(collapse, 4000);
        });
        return v;
    }

    private void openApp() {
        try {
            Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            c.startActivity(i);
        } catch (Throwable ignored) { }
    }

    /** Geser naik-turun & pindah sisi; ketuk = kontrol; tahan = buka KeeyX. */
    private final class Drag implements View.OnTouchListener {
        float sy, sx; int py; boolean moved, longFired;
        final Runnable longPress = () -> { longFired = true; openApp(); };
        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    sx = e.getRawX(); sy = e.getRawY(); py = lp.y; moved = false; longFired = false;
                    h.postDelayed(longPress, 600);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dy = e.getRawY() - sy, dx = e.getRawX() - sx;
                    if (!moved && Math.hypot(dx, dy) > dp(8)) { moved = true; h.removeCallbacks(longPress); }
                    if (moved) {
                        lp.y = Math.max(0, py + Math.round(dy));
                        try { wm.updateViewLayout(root, lp); } catch (Throwable ignored) { }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    h.removeCallbacks(longPress);
                    if (longFired) return true;
                    DisplayMetrics dm = c.getResources().getDisplayMetrics();
                    if (moved) {
                        boolean right = e.getRawX() > dm.widthPixels / 2f;
                        SharedPreferences.Editor ed = c.getSharedPreferences(PREF, 0).edit()
                                .putFloat("y", lp.y / (float) Math.max(1, dm.heightPixels));
                        boolean was = c.getSharedPreferences(PREF, 0).getBoolean("right", true);
                        ed.putBoolean("right", right).apply();
                        if (was != right) { hide(); show(); }
                    } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                        setExpanded(!expanded);
                    }
                    return true;
                default:
                    return false;
            }
        }
    }

    /** Piringan: sampul album bulat berputar saat lagu jalan, atau piringan hitam berlabel aksen. */
    private static final class Disc extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private Bitmap art;
        private int accent;
        private boolean playing;
        private float angle;
        private long last;

        Disc(Context c, int accent) { super(c); this.accent = accent; }

        void set(Bitmap art, int accent, boolean playing) {
            boolean changed = art != this.art || accent != this.accent || playing != this.playing;
            this.art = art; this.accent = accent; this.playing = playing;
            if (changed) invalidate();
        }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), r = w / 2f;
            long now = System.nanoTime();
            if (playing && last != 0) angle = (angle + (now - last) / 1e9f * 40f) % 360f;
            last = playing ? now : 0;
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF0B1020);
            cv.drawCircle(r, r, r, p);
            cv.save();
            cv.rotate(angle, r, r);
            if (art != null) {
                BitmapShader sh = new BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                Matrix m = new Matrix();
                float s = w / Math.min(art.getWidth(), art.getHeight());
                m.setScale(s, s);
                m.postTranslate((w - art.getWidth() * s) / 2f, (w - art.getHeight() * s) / 2f);
                sh.setLocalMatrix(m);
                p.setShader(sh);
                cv.drawCircle(r, r, r - 2, p);
                p.setShader(null);
            } else {
                p.setColor(0xFF161616);
                cv.drawCircle(r, r, r - 2, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1);
                p.setColor(0x33FFFFFF);
                for (float g = r * 0.5f; g < r - 3; g += r * 0.12f) cv.drawCircle(r, r, g, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(accent);
                cv.drawCircle(r, r, r * 0.34f, p);
            }
            p.setColor(0xFF0B1020);
            cv.drawCircle(r, r, r * 0.08f, p);
            cv.restore();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.5f);
            p.setColor(accent);
            cv.drawCircle(r, r, r - 1.5f, p);
            p.setStyle(Paint.Style.FILL);
            if (playing) postInvalidateOnAnimation();
        }
    }
}
