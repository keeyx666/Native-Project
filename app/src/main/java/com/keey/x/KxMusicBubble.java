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
    private int artworkAccent = 0xFF5AA2FF;
    private int discSize, discHide; // ukuran piringan dan bagian yang menyelip keluar layar (px)
    private final SharedPreferences.OnSharedPreferenceChangeListener lookListener;
    private final SharedPreferences.OnSharedPreferenceChangeListener volumeModeListener;

    /** Ukuran (60–160%) dan bagian terlihat (30–100%) dari Pengaturan › Tombol musik, sama dengan di dalam aplikasi. */
    private void readLook() {
        SharedPreferences sp = c.getSharedPreferences(KxMusicOverlay.POS, 0);
        int sizePct = Math.max(60, Math.min(160, sp.getInt("size", 100)));
        int showPct = Math.max(30, Math.min(100, sp.getInt("show", 88)));
        discSize = Math.round(dp(44) * sizePct / 100f);
        discHide = Math.round(discSize * (1f - showPct / 100f));
    }

    /** x piringan yang menempel di tepi kiri/kanan; sebagian menyelip keluar bila Bagian yang terlihat < 100%. */
    private int dockX(boolean right, int screenW) {
        return MusicOverlayPositionPolicy.dockX(screenW, discSize, discHide, right);
    }


    private static int clamp(int v, int max) { return Math.max(0, Math.min(Math.max(0, max), v)); }

    private KxMusicBubble(Context c) {
        this.c = c.getApplicationContext();
        wm = (WindowManager) this.c.getSystemService(Context.WINDOW_SERVICE);
        lookListener = (prefs, key) -> {
            if ("size".equals(key) || "show".equals(key)) {
                h.post(this::applyLook);
                return;
            }
            if (KxMusicModelView.PREF_KEY.equals(key)) {
                h.post(() -> refresh());
                return;
            }
            if ("mu_disc".equals(key) || "mu_eqr".equals(key) || "mu_eq".equals(key)) {
                h.post(() -> { if (disc != null) disc.invalidate(); });
            }
        };
        volumeModeListener = (prefs, key) -> {
            if ("enabled".equals(key)) update(this.c);
        };
        this.c.getSharedPreferences(VolumeService.PREFS, 0)
                .registerOnSharedPreferenceChangeListener(volumeModeListener);
    }

    /** Terapkan perubahan ukuran/posisi terlihat tanpa menutup panel atau memulai ulang musik. */
    private void applyLook() {
        if (root == null || disc == null || lp == null) return;
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        float yRatio = lp.y / (float) Math.max(1, dm.heightPixels);
        boolean right = c.getSharedPreferences(PREF, 0).getBoolean("right", true);
        readLook();
        android.view.ViewGroup.LayoutParams raw = disc.getLayoutParams();
        if (raw instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams size = (LinearLayout.LayoutParams) raw;
            size.width = discSize;
            size.height = discSize;
            disc.setLayoutParams(size);
        }
        discX = dockX(right, dm.widthPixels);
        lp.x = discX;
        lp.y = clamp(Math.round(yRatio * dm.heightPixels), dm.heightPixels - discSize);
        try { wm.updateViewLayout(root, lp); } catch (RuntimeException ignored) { }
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
            // Jangan pernah cancelAll(): itu dapat menghapus notifikasi aplikasi lain.
            // MusicPlaybackService.ACTION_STOP sudah menghapus notifikasi media milik KeeyX.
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
            // When the combined volume orb is enabled, it owns the one visible floating control.
            // Hide the separate music bubble until that global volume control is disabled again.
            boolean want = VipStatus.active(c) && KxMusicOverlay.installed(c)
                    && KxMusicOverlay.discShown(c) && !mainAppVisible && !musicPanelVisible
                    && !shutting && enabled(c) && permitted(c) && !VolumeService.wanted(c);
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

    private int accent() { return artworkAccent; }

    private void show() {
        if (root != null) { refresh(); return; }
        SharedPreferences p = c.getSharedPreferences(PREF, 0);
        readLook();
        int size = discSize;
        root = new LinearLayout(c);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER_VERTICAL);
        disc = new KxMusicOverlay.Disc(c);
        disc.setAccent(accent());
        root.addView(disc, new LinearLayout.LayoutParams(size, size));
        disc.setOnTouchListener(new Drag());

        lp = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        // Jangan kunci overlay ke FPS pilihan game. Biarkan Android memilih mode layar aktif
        // dan menjadwalkan postOnAnimation() pada VSYNC/refresh rate sistem.
        lp.preferredDisplayModeId = 0;
        lp.preferredRefreshRate = 0;
        // posisi bebas: x/y = sudut kiri-atas piringan
        boolean right = p.getBoolean("right", true); // posisi awal dari versi lama
        lp.gravity = Gravity.TOP | Gravity.START;
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        discX = dockX(right, dm.widthPixels);
        lp.x = discX;
        lp.y = clamp(Math.round(dm.heightPixels * p.getFloat("y", 0.62f)), dm.heightPixels - size);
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
            long refreshMs = panel != null ? 250L : (MusicPlaybackService.isPlaying() ? 1000L : 4000L);
            h.postDelayed(this, refreshMs);
        }
    };

    private void refresh() {
        if (disc == null) return;
        MusicNow.Snap now = null;
        try { now = MusicNow.poll(c, panel != null); } catch (Throwable ignored) { }
        boolean playing = MusicPlaybackService.isPlaying();
        // Overlay luar aplikasi memakai palet artwork yang sama dengan panel utama.
        artworkAccent = now != null && now.art != null && !now.art.isRecycled()
                ? KxArtworkPalette.accent(now.art, 0xFFE6EAF0) : 0xFFE6EAF0;
        disc.setAccent(accent());
        disc.setModel(c.getSharedPreferences(KxMusicOverlay.POS, 0).getString(KxMusicModelView.PREF_KEY, "vinyl"));
        disc.setArt(now == null ? null : now.art);
        disc.setPlaying(playing);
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
    /** Buka panel "KeeyX Musik" yang sama dengan di dalam aplikasi; tidak ada panel mini alternatif. */
    private void openPanel() {
        boolean launched = false;
        try {
            c.startActivity(new Intent(c, KxMusicPanelActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            launched = true;
        } catch (Throwable ignored) { }
        if (!launched) {
            android.widget.Toast.makeText(c,
                    Lang.t("Panel musik tidak dapat dibuka. Periksa izin tampil di atas aplikasi lain dan coba lagi."),
                    android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        h.postDelayed(() -> {
            if (KxMusicPanelActivity.shown || root == null) return;
            android.widget.Toast.makeText(c,
                    Lang.t("Android menahan pembukaan panel. Buka KeeyX sekali, lalu coba lagi dari floating."),
                    android.widget.Toast.LENGTH_LONG).show();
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
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{KxUi.mix(accent(), 0xFF18233B, 0.34f), 0xF50B1020});
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), KxUi.alpha(accent(), 0.72f));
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
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            progress.setProgressTintList(android.content.res.ColorStateList.valueOf(accent()));
            progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(KxUi.alpha(accent(), 0.18f)));
        }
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

    private KxUi sharedUi() {
        KxUi current = KxUi.current();
        return current;
    }

    private TextView line(float sp, int color) {
        KxUi ui = sharedUi();
        if (ui != null) return ui.text("", sp, color, false);
        TextView text = new TextView(c);
        text.setTextSize(sp);
        text.setTextColor(color);
        text.setSingleLine(true);
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return text;
    }

    private View ibtn(String icon, Runnable r) {
        android.widget.FrameLayout frame = new android.widget.FrameLayout(c);
        KxUi ui = sharedUi();
        if (ui != null) {
            frame.setBackground(ui.rect(ui.PANEL2, KxDesignSystem.CONTROL_RADIUS, ui.LINE));
        } else {
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFF18233B);
            bg.setCornerRadius(dp(11));
            bg.setStroke(Math.max(1, dp(1)), 0xFF2A3A5C);
            frame.setBackground(bg);
        }
        KxIconView iconView = new KxIconView(c, icon, accent());
        frame.addView(iconView, new android.widget.FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        frame.setTag(iconView);
        frame.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        frame.setOnClickListener(v -> { r.run(); h.postDelayed(this::refresh, 300); });
        return frame;
    }

    private TextView btn(String label, Runnable r) {
        KxUi ui = sharedUi();
        TextView button;
        if (ui != null) {
            button = ui.design().textButton(label, true);
            button.setTextColor(accent());
        } else {
            button = new TextView(c);
            button.setText(label);
            button.setTextColor(accent());
            button.setTextSize(18);
            button.setTypeface(Typeface.DEFAULT_BOLD);
            button.setGravity(Gravity.CENTER);
        }
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        button.setOnClickListener(v -> {
            r.run();
            h.postDelayed(this::refresh, 300);
        });
        return button;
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
                        discX = Math.max(-discHide, Math.min(m.widthPixels - disc.getWidth() + discHide, px + Math.round(dx)));
                        lp.x = discX;
                        lp.y = clamp(py + Math.round(dy), m.heightPixels - disc.getHeight());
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
                        boolean right = discX + disc.getWidth() / 2f > dm.widthPixels / 2f;
                        discX = dockX(right, dm.widthPixels);
                        lp.x = discX;
                        lp.y = clamp(lp.y, dm.heightPixels - disc.getHeight());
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
                if (playing || KxMusicAnimationClock.isAnimating()) postOnAnimation(this);
                else spinning = false;
            }
        };

        private void syncSpin() {
            boolean shouldRun = (playing || KxMusicAnimationClock.isAnimating())
                    && isAttachedToWindow() && isShown();
            if (shouldRun && !spinning) {
                spinning = true;
                setRotation(KxMusicAnimationClock.angleDegrees());
                postOnAnimation(spinTick);
            } else if (!shouldRun && spinning) {
                spinning = false;
                removeCallbacks(spinTick);
                setRotation(KxMusicAnimationClock.angleDegrees());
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
            // Artwork (mis. emblem putih) harus tetap warna aslinya; aksen ring terpisah.
            int tone = accent;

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
            p.setColor(0xFFF2F4F8);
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
