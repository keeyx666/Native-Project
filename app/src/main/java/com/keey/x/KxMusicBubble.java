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
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.view.animation.LinearInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Tombol musik di LUAR aplikasi: piringan bergambar album yang melayang di atas aplikasi lain selama musik
 * KeeyX aktif dan KeeyX tidak sedang terbuka (di dalam KeeyX sudah ada KxMusicOverlay).
 * Ketuk = panel pemutar melayang, geser = pindah, tahan = buka KeeyX.
 * Dipasang oleh MusicPlaybackService (layanan foreground yang sudah berjalan saat musik diputar), jadi
 * tidak perlu layanan / notifikasi tambahan. Izin yang dipakai sama dengan tombol volume ("tampil di atas aplikasi lain").
 */
public final class KxMusicBubble {
    static final String PREF = "kx_mu_bubble";
    private static volatile boolean mainAppVisible = false;
    private static volatile boolean musicPanelVisible = false;
    private static KxMusicBubble inst;
    private static volatile boolean shutting;

    private final Context c;
    private final WindowManager wm;
    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private KxMusicOverlay.Disc disc;
    private LinearLayout panel;
    private View pp;
    private KxIconView ppIcon;
    private TextView title, artist;
    private android.widget.ProgressBar progress;
    private ImageView cover;
    private WindowManager.LayoutParams lp;
    private int discX;
    private int capsuleWidth, capsuleHide; // lebar kapsul aktual dan bagian yang diselipkan keluar layar (px)
    private final SharedPreferences.OnSharedPreferenceChangeListener lookListener;



    /** Ukuran (60–160%) dan bagian terlihat (30–100%) dari Pengaturan › Tombol musik, sama dengan di dalam aplikasi. */
    private void readLook() {
        SharedPreferences sp = c.getSharedPreferences(KxMusicOverlay.POS, 0);
        int sizePct = Math.max(60, Math.min(160, sp.getInt("size", 100)));
        int showPct = Math.max(30, Math.min(100, sp.getInt("show", 100)));
        float scale = sizePct / 100f;
        // Lebar root = 48dp piringan + padding kiri/kanan 21dp.
        capsuleWidth = Math.round(dp(90) * scale);
        capsuleHide = Math.round(capsuleWidth * (1f - showPct / 100f));
    }

    /** x kapsul yang menempel di tepi layar; persentase terlihat dihitung dari seluruh kapsul. */
    private int dockX(boolean right, int screenW) {
        int inset = capsuleHide > 0 ? 0 : dp(4);
        return right ? screenW - capsuleWidth + capsuleHide - inset : -capsuleHide + inset;
    }


    private static int clamp(int v, int max) { return Math.max(0, Math.min(Math.max(0, max), v)); }

    private KxMusicBubble(Context c) {
        this.c = c.getApplicationContext();
        wm = (WindowManager) this.c.getSystemService(Context.WINDOW_SERVICE);
        lookListener = (prefs, key) -> {
            if (!"size".equals(key) && !"show".equals(key)) return;
            h.post(() -> {
                if (root == null) return;
                // Terapkan ukuran dan bagian terlihat secara langsung tanpa mengubah status musik.
                boolean right = this.c.getSharedPreferences(PREF, 0).getBoolean("right", true);
                float yRatio = lp == null ? 0.62f : lp.y / (float) Math.max(1,
                        this.c.getResources().getDisplayMetrics().heightPixels);
                hide();
                this.c.getSharedPreferences(PREF, 0).edit().putBoolean("right", right)
                        .putFloat("y", yRatio).apply();
                show();
            });
        };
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

    /** Tombol power: matikan musik, hapus notifikasi, tutup layar, lalu hentikan proses (kecuali tombol volume aktif). */
    public static void shutdownAll(Context ctx) {
        final Context c = ctx.getApplicationContext();
        shutting = true;
        try { MusicPlaybackService.command(c, MusicPlaybackService.ACTION_STOP); } catch (Throwable ignored) { }
        try { if (inst != null) inst.hide(); } catch (Throwable ignored) { }
        if (ctx instanceof android.app.Activity) {
            try { ((android.app.Activity) ctx).finishAndRemoveTask(); } catch (Throwable ignored) { }
        }
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                android.app.NotificationManager nm = (android.app.NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.cancelAll();
            } catch (Throwable ignored) { }
            if (VolumeService.instance != null) { shutting = false; return; } // tombol volume masih hidup: proses jangan dibunuh
            android.os.Process.killProcess(android.os.Process.myPid());
            System.exit(0);
        }, 900);
    }

    /** Visibilitas dua pemilik UI dipisah agar lifecycle Activity tidak saling menimpa. */
    public static void setMainAppVisible(Context c, boolean visible) {
        mainAppVisible = visible;
        update(c);
    }

    public static void setPanelVisible(Context c, boolean visible) {
        musicPanelVisible = visible;
        update(c);
    }

    /** Tampilkan / sembunyikan sesuai keadaan sekarang. Aman dipanggil dari mana saja (thread apa pun). */
    public static void update(Context ctx) {
        final Context c = ctx.getApplicationContext();
        new Handler(Looper.getMainLooper()).post(() -> {
            boolean want = VipStatus.active(c) && !mainAppVisible && !musicPanelVisible && !shutting && enabled(c) && permitted(c); // VIP saja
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

    /** Kapsul horizontal seperti media notification; hanya berisi tombol kaset. */
    private GradientDrawable capsuleBackground(int tint) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setColor(0xF0141B27);
        bg.setCornerRadius(dp(32));
        bg.setStroke(dp(1), (tint & 0x00FFFFFF) | 0xCC000000);
        return bg;
    }

    /** Warna rata-rata sampul sebagai aksen; fallback ke aksen UI KeeyX. */
    private int artworkAccent(Bitmap art) {
        if (art == null || art.isRecycled() || art.getWidth() == 0 || art.getHeight() == 0) return accent();
        try {
            int w = Math.min(24, art.getWidth()), hh = Math.min(24, art.getHeight());
            int[] pixels = new int[w * hh];
            Bitmap sample = Bitmap.createScaledBitmap(art, w, hh, true);
            sample.getPixels(pixels, 0, w, 0, 0, w, hh);
            long rr = 0, gg = 0, bb = 0, count = 0;
            for (int color : pixels) {
                if (Color.alpha(color) < 100) continue;
                if (Math.max(Color.red(color), Math.max(Color.green(color), Color.blue(color))) < 28) continue;
                rr += Color.red(color); gg += Color.green(color); bb += Color.blue(color); count++;
            }
            if (sample != art && !sample.isRecycled()) sample.recycle();
            if (count == 0) return accent();
            return Color.rgb((int)(rr / count), (int)(gg / count), (int)(bb / count));
        } catch (Throwable ignored) { return accent(); }
    }

    private void show() {
        if (root != null) { refresh(); return; }
        SharedPreferences p = c.getSharedPreferences(PREF, 0);
        readLook();
        float sizeScale = Math.max(60, Math.min(160, p.getInt("size", 100))) / 100f;
        int capsuleHeight = Math.round(dp(58) * sizeScale);
        root = new LinearLayout(c);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(Math.round(dp(21) * sizeScale), Math.round(dp(5) * sizeScale),
                Math.round(dp(21) * sizeScale), Math.round(dp(5) * sizeScale));
        root.setBackground(capsuleBackground(accent()));
        root.setElevation(dp(8));
        disc = new KxMusicOverlay.Disc(c);
        disc.setAccent(accent());
        int discSide = Math.round(dp(48) * sizeScale);
        root.addView(disc, new LinearLayout.LayoutParams(discSide, discSide));
        disc.setOnTouchListener(new Drag());

        lp = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        // Jangan kunci overlay ke FPS pilihan game. Biarkan Android memilih mode layar aktif
        // dan menjadwalkan postOnAnimation() pada VSYNC/refresh rate sistem.
        lp.preferredDisplayModeId = 0;
        lp.preferredRefreshRate = 0;
        // posisi bebas: x/y = sudut kiri-atas kapsul
        boolean right = p.getBoolean("right", true); // posisi awal dari versi lama
        lp.gravity = Gravity.TOP | Gravity.START;
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        discX = dockX(right, dm.widthPixels);
        lp.x = discX;
        lp.y = clamp(Math.round(dm.heightPixels * p.getFloat("y", 0.62f)), dm.heightPixels - capsuleHeight);
        wm.addView(root, lp);
        c.getSharedPreferences(KxMusicOverlay.POS, 0).registerOnSharedPreferenceChangeListener(lookListener);
        refresh();
        tick.run();
    }

    private void hide() {
        c.getSharedPreferences(KxMusicOverlay.POS, 0).unregisterOnSharedPreferenceChangeListener(lookListener);
        h.removeCallbacksAndMessages(null);
        if (root != null) {
            try { wm.removeView(root); } catch (Throwable ignored) { }
        }
        root = null;
        disc = null;
        closePanel();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (root == null) return;
            refresh();
            // hemat baterai: sering diperbarui hanya saat musik jalan atau panel terbuka
            h.postDelayed(this, (panel != null || MusicPlaybackService.isPlaying()) ? 1000 : 4000);
        }
    };

    private void refresh() {
        if (disc == null) return;
        MusicNow.Snap now = null;
        try { now = MusicNow.poll(c, panel != null); } catch (Throwable ignored) { }
        boolean playing = MusicPlaybackService.isPlaying();
        int tint = artworkAccent(now == null ? null : now.art);
        disc.setAccent(tint);
        disc.setArt(now == null ? null : now.art);
        disc.setPlaying(playing);
        if (root != null) root.setBackground(capsuleBackground(tint));
        if (panel == null) return;
        ppIcon.setIcon(playing ? "pause" : "play");
        if (now == null) return;
        title.setText(now.title.length() > 0 ? now.title : "KeeyX Musik");
        artist.setText(now.artist);
        cover.setImageBitmap(now.art);
        cover.setVisibility(now.art == null ? View.GONE : View.VISIBLE);
        progress.setProgress(MusicPlaybackService.progressPermille());
    }

    /** Panel pemutar di atas aplikasi lain; ketuk di luar panel atau ✕ untuk menutup. */
    /** Buka panel "KeeyX Musik" yang sama dengan di dalam aplikasi; panel kecil hanya bila diblokir sistem. */
    private void openPanel() {
        try {
            c.startActivity(new Intent(c, KxMusicPanelActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable ignored) { }
        h.postDelayed(() -> {
            if (KxMusicPanelActivity.shown || root == null) return;
            android.widget.Toast.makeText(c, Lang.t("Izinkan KeeyX menampilkan jendela pop-up di latar belakang untuk panel lengkap."),
                    android.widget.Toast.LENGTH_LONG).show();
            openMiniPanel();
        }, 1500);
    }

    private void openMiniPanel() {
        closePanel();
        panel = new LinearLayout(c) {
            @Override public boolean onTouchEvent(MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) { closePanel(); return true; }
                return super.onTouchEvent(e);
            }
        };
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(14), dp(16), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF5121A2E);
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), accent());
        panel.setBackground(bg);

        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        cover = new ImageView(c);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(56), dp(56));
        il.rightMargin = dp(12);
        top.addView(cover, il);
        LinearLayout names = new LinearLayout(c);
        names.setOrientation(LinearLayout.VERTICAL);
        title = line(15, Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        artist = line(12, 0xFF9AA3C4);
        names.addView(title);
        names.addView(artist);
        top.addView(names, new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(ibtn("close", this::closePanel));
        panel.addView(top);

        progress = new android.widget.ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        panel.addView(progress, new LinearLayout.LayoutParams(-1, dp(12)));

        LinearLayout ctl = new LinearLayout(c);
        ctl.setGravity(Gravity.CENTER);
        ctl.addView(ibtn("prev", () -> MusicPlaybackService.command(c, MusicPlaybackService.ACTION_PREV)));
        pp = ibtn("play", () -> MusicPlaybackService.command(c,
                MusicPlaybackService.isPlaying() ? MusicPlaybackService.ACTION_PAUSE : MusicPlaybackService.ACTION_PLAY));
        ppIcon = (KxIconView) pp.getTag();
        ctl.addView(pp);
        ctl.addView(ibtn("next", () -> MusicPlaybackService.command(c, MusicPlaybackService.ACTION_NEXT)));
        panel.addView(ctl);

        TextView open = line(13, accent());
        open.setText(Lang.t("Buka KeeyX"));
        open.setGravity(Gravity.CENTER);
        open.setPadding(0, dp(8), 0, dp(4));
        open.setOnClickListener(v -> { closePanel(); openApp(); });
        panel.addView(open);

        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                Math.min(dp(320), dm.widthPixels - dp(24)), -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.CENTER;
        try { wm.addView(panel, p); } catch (Throwable t) { panel = null; return; }
        refresh();
    }

    private void closePanel() {
        if (panel == null) return;
        try { wm.removeView(panel); } catch (Throwable ignored) { }
        panel = null;
    }

    private TextView line(float sp, int color) {
        TextView t = new TextView(c);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    private View ibtn(String icon, Runnable r) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(c);
        KxIconView v = new KxIconView(c, icon, Color.WHITE);
        f.addView(v, new android.widget.FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        f.setTag(v);
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        f.setOnClickListener(x -> { r.run(); h.postDelayed(this::refresh, 300); });
        return f;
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
        });
        return v;
    }

    private void openApp() {
        try {
            Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            c.startActivity(i);
        } catch (Throwable ignored) { }
    }

    /** Geser bebas ke mana saja; ketuk = panel pemutar; tahan = buka KeeyX. */
    private final class Drag implements View.OnTouchListener {
        float sy, sx; int px, py; boolean moved, longFired;
        final Runnable longPress = () -> { longFired = true; openApp(); };
        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    sx = e.getRawX(); sy = e.getRawY(); px = discX; py = lp.y; moved = false; longFired = false;
                    h.postDelayed(longPress, 600);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dy = e.getRawY() - sy, dx = e.getRawX() - sx;
                    if (!moved && Math.hypot(dx, dy) > dp(8)) { moved = true; h.removeCallbacks(longPress); closePanel(); }
                    if (moved) {
                        DisplayMetrics m = c.getResources().getDisplayMetrics();
                        int hidden = Math.round(root.getWidth() * (1f - Math.max(30, Math.min(100,
                                c.getSharedPreferences(KxMusicOverlay.POS, 0).getInt("show", 100))) / 100f));
                        discX = Math.max(-hidden, Math.min(m.widthPixels - root.getWidth() + hidden, px + Math.round(dx)));
                        lp.x = discX;
                        lp.y = clamp(py + Math.round(dy), m.heightPixels - root.getHeight());
                        try { wm.updateViewLayout(root, lp); } catch (Throwable ignored) { }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    h.removeCallbacks(longPress);
                    if (longFired) return true;
                    DisplayMetrics dm = c.getResources().getDisplayMetrics();
                    if (moved) {
                        // Setelah digeser, kembalikan tombol ke tepi kiri/kanan terdekat.
                        // Posisi vertikal tetap mengikuti lokasi terakhir pengguna.
                        boolean right = discX + root.getWidth() / 2f > dm.widthPixels / 2f;
                        discX = dockX(right, dm.widthPixels);
                        lp.x = discX;
                        lp.y = clamp(lp.y, dm.heightPixels - root.getHeight());
                        try { wm.updateViewLayout(root, lp); } catch (Throwable ignored) { }
                        SharedPreferences.Editor ed = c.getSharedPreferences(PREF, 0).edit()
                                .putFloat("x", discX / (float) Math.max(1, dm.widthPixels))
                                .putFloat("y", lp.y / (float) Math.max(1, dm.heightPixels));
                        ed.putBoolean("right", right).apply();
                    } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                        if (panel == null) openPanel(); else closePanel();
                    }
                    return true;
                default:
                    return false;
            }
        }
    }

    /** Piringan: sampul album bulat berputar saat lagu jalan, atau piringan hitam berlabel aksen. */
    /** Piringan seragam dengan Disc di KxMusicOverlay: cover, alur, label, dan putaran 6 detik. */
    private static final class Disc extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint artP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Matrix matrix = new Matrix();
        private Bitmap art;
        private BitmapShader artShader;
        private int accent;
        private boolean playing;
        private float angle;

        Disc(Context c, int accent) { super(c); this.accent = accent; }

        void set(Bitmap art, int accent, boolean playing) {
            boolean artChanged = art != this.art;
            boolean changed = artChanged || accent != this.accent || playing != this.playing;
            this.art = art;
            this.accent = accent;
            this.playing = playing;
            if (artChanged) {
                artShader = art != null && !art.isRecycled()
                        ? new BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) : null;
                artP.setShader(artShader);
            }
            syncSpin();
            if (changed) invalidate();
        }

        // Putaran per frame, tidak ikut skala animasi sistem (seperti CSS di index).
        private boolean spinning;
        private final Runnable spinTick = new Runnable() {
            @Override public void run() {
                if (!spinning) return;
                // Fase sama dengan kaset dan piringan di dalam aplikasi.
                setRotation(KxMusicAnimationClock.angleDegrees());
                postOnAnimation(this);
            }
        };

        private void syncSpin() {
            boolean shouldRun = playing && isAttachedToWindow() && isShown();
            if (shouldRun && !spinning) {
                spinning = true;
                setRotation(KxMusicAnimationClock.angleDegrees());
                postOnAnimation(spinTick);
            } else if (!shouldRun && spinning) {
                spinning = false;
                removeCallbacks(spinTick);
                setRotation(0f);
            }
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            syncSpin();
        }

        @Override protected void onDetachedFromWindow() {
            spinning = false;
            removeCallbacks(spinTick);
            super.onDetachedFromWindow();
        }

        @Override protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            syncSpin();
        }

        public float getDiscAngle() { return angle; }
        public void setDiscAngle(float value) { angle = value % 360f; invalidate(); }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float radius = Math.min(w, h) / 2f - 1f;
            int tone = accent;
            if (art != null && !art.isRecycled() && art.getWidth() > 0 && art.getHeight() > 0)
                tone = art.getPixel(art.getWidth() / 2, art.getHeight() / 2);

            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF05070C);
            canvas.drawCircle(cx, cy, radius, p);
            canvas.save();
            canvas.rotate(angle, cx, cy);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, radius * 0.012f));
            for (float k = 0.96f; k > 0.40f; k -= 0.055f) {
                p.setColor(k > 0.68f ? 0x35FFFFFF : 0x20FFFFFF);
                canvas.drawCircle(cx, cy, radius * k, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(KxUi.alpha(tone, 0xB8));
            canvas.drawCircle(cx, cy, radius * 0.385f, p);
            if (art != null && !art.isRecycled() && artShader != null) {
                float cr = radius * 0.34f;
                float scale = 2f * cr / Math.min(art.getWidth(), art.getHeight());
                matrix.reset();
                matrix.setScale(scale, scale);
                matrix.postTranslate(cx - art.getWidth() * scale / 2f, cy - art.getHeight() * scale / 2f);
                artShader.setLocalMatrix(matrix);
                canvas.drawCircle(cx, cy, cr, artP);
            } else {
                p.setColor(0xFFEEF3FF);
                p.setTextAlign(Paint.Align.CENTER);
                p.setFakeBoldText(true);
                p.setTextSize(radius * 0.20f);
                canvas.drawText("KeeyX", cx, cy + radius * 0.07f, p);
                p.setFakeBoldText(false);
            }
            p.setColor(0xFF05070C);
            canvas.drawCircle(cx, cy, radius * 0.055f, p);
            canvas.restore();

            // Tonearm turntable sesuai referensi notifikasi; tanpa floating bar.
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(Math.max(2f, radius * 0.075f));
            p.setColor(KxUi.alpha(tone, 0xF0));
            float ax = cx + radius * 0.62f, ay = cy - radius * 0.72f;
            canvas.drawLine(ax, ay, cx + radius * 0.40f, cy - radius * 0.18f, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFBFC5D4);
            canvas.drawCircle(ax, ay, radius * 0.10f, p);
            canvas.drawCircle(cx + radius * 0.40f, cy - radius * 0.18f, radius * 0.075f, p);
        }    }
}
