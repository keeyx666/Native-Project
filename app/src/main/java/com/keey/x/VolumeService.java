package com.keey.x;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.provider.Settings;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Tombol volume melayang (+ / -) di tepi layar, di atas semua aplikasi.
 * Warna: mode "app" = mengikuti tema KeeyX Editor (dikirim halaman lewat AndroidVolume.appColor),
 *        mode "custom" = warna pilihan bebas dari pengguna.
 */
public class VolumeService extends Service {
    static final String PREFS = "keeyx_volume";
    static final int DEF_C1 = 0xFF5AA2FF;     // --ac bawaan editor
    static final int DEF_C2 = 0xFF2F6FD6;     // --ac2 bawaan editor
    static final int DEF_CUSTOM = 0xFF1565C0;

    static VolumeService instance;

    private WindowManager wm;
    private AudioManager audio;
    private SharedPreferences prefs;
    private LinearLayout root, panel, headerRow, controlRow, actionRow;
    private View ball;
    private TextView up, down, musicButton, closeButton, muteButton, panelTitle, eqIndicator;
    private SeekBar volumeSlider;
    private WindowManager.LayoutParams lp;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable collapse = new Runnable() { public void run() { setOpen(false); } };
    private boolean open = false;
    private boolean ready = false;
    private int lastWidth = 0, lastHeight = 0;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener =
            new SharedPreferences.OnSharedPreferenceChangeListener() {
                public void onSharedPreferenceChanged(SharedPreferences p, String k) {
                    applyStyle();
                    if ("logo_src".equals(k) || "cmode".equals(k) || "dock_style".equals(k)) {
                        h.removeCallbacks(albumWatch);
                        if (!"album".equals(p.getString("logo_src", "club"))) albumShown = null;
                        if (ready) h.post(albumWatch);
                    }
                }
            };

    @Override public IBinder onBind(Intent intent) { return null; }

    private String lastAlbumColorUri = "";
    private int lastAlbumAccent = 0;

    /** Sinkronisasi artwork, accent dan status putar untuk dock Vinyl. */
    private final Runnable albumWatch = new Runnable() {
        public void run() {
            if (!ready || prefs == null) return;
            try {
                MusicNow.Snap snap = MusicNow.poll(VolumeService.this, false);
                boolean playing = MusicPlaybackService.isPlaying();
                if (ball instanceof DockView) {
                    ((DockView) ball).setTrack(snap == null ? null : snap.art, playing);
                    ((DockView) ball).setFallback(logo());
                }
                if ("album".equals(prefs.getString("cmode", "app"))) {
                    String uri = snap == null ? "" : snap.uri;
                    int accent = snap != null && snap.art != null && !snap.art.isRecycled()
                            ? KxArtworkPalette.accent(snap.art, 0xFFE6EAF0) : 0xFFE6EAF0;
                    if (!uri.equals(lastAlbumColorUri) || accent != lastAlbumAccent) {
                        lastAlbumColorUri = uri; lastAlbumAccent = accent;
                        if (ball instanceof DockView) ((DockView) ball).setAccent(accent);
                    }
                }
            } catch (Throwable ignored) { }
            if (ready) h.postDelayed(this, MusicPlaybackService.isPlaying() ? 350L : 1100L);
        }
    };

    /** Pengguna sudah menyalakan tombol DAN izin "tampil di atas aplikasi lain" masih ada? */
    static boolean wanted(Context c) {
        return c.getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("enabled", false)
                && Settings.canDrawOverlays(c) && VipStatus.active(c);
    }

    /** Matikan layanan tombol saat pengguna memilih keluar penuh. Penutupan Activity/task biasa tidak memanggil fungsi ini. */
    static void stopNow(Context c) {
        // Stop only the floating-volume service. Never touch MusicPlaybackService or its
        // MediaSession notification (ID 41 / channel keeyx_music_hidden).
        try { c.stopService(new Intent(c, VolumeService.class)); } catch (Throwable t) {}
    }

    /** Simpan gambar tombol (logo klub / gambar dari HP), diperkecil ke 256 px. */
    static boolean saveLogo(Context c, android.graphics.Bitmap b) {
        if (b == null) return false;
        try {
            int max = Math.max(b.getWidth(), b.getHeight());
            android.graphics.Bitmap sc = max > 256 ? android.graphics.Bitmap.createScaledBitmap(b,
                    Math.max(1, b.getWidth() * 256 / max), Math.max(1, b.getHeight() * 256 / max), true) : b;
            java.io.File f = new java.io.File(c.getFilesDir(), "vol_logo.webp");
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(f)) {
                sc.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
            }
            c.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putLong("logo_ts", System.currentTimeMillis()).apply();
            return true;
        } catch (Throwable t) { return false; }
    }

    /** Aman dipanggil berkali-kali; dipakai tiap aplikasi dibuka supaya tombol muncul lagi. */
    static void start(Context c) {
        try {
            if (instance == null && wanted(c)) c.startForegroundService(new Intent(c, VolumeService.class));
        } catch (Throwable t) {}
    }

    /** Sinkronkan logo tombol volume ke klub karier yang sedang aktif. Aman dipanggil saat layar dibangun. */
    static void syncActiveClubLogo(Context context, long clubId, String clubName) {
        if (clubId <= 0 || !VipStatus.active(context)) return;
        final Context app = context.getApplicationContext();
        final SharedPreferences vp = app.getSharedPreferences(PREFS, MODE_PRIVATE);
        if (!"club".equals(vp.getString("logo_src", "club"))) return;
        if (vp.getLong("logo_club", -1L) == clubId) return;
        // Jangan tampilkan lambang klub lama selama logo klub baru sedang dimuat.
        // Bagian yang terlihat (30–100%) tetap mengikuti preferensi pengguna.
        try {
            java.io.File old = new java.io.File(app.getFilesDir(), "vol_logo.webp");
            if (old.exists()) old.delete();
        } catch (Throwable ignored) { }
        vp.edit().remove("logo_club")
                .putLong("logo_ts", System.currentTimeMillis()).apply();
        ClubCrests.get(app).fetch(clubId, clubName, bitmap -> {
            if (bitmap == null) return;
            // Klub mungkin sudah berganti lagi ketika unduhan selesai; jangan pasang logo yang sudah usang.
            if (ClubCrests.activeClub != clubId) return;
            if (saveLogo(app, bitmap)) {
                vp.edit().putString("logo_src", "club").putBoolean("logo", true)
                        .putLong("logo_club", clubId)
                        .putLong("logo_ts", System.currentTimeMillis()).apply();
                if (instance != null) instance.refreshLogo();
            }
        });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            goForeground();
            if (!wanted(this)) {
                stopForeground(true);
                ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(74);
                stopSelf();
                return START_NOT_STICKY;
            }
            if (!ready) attach();
            instance = this;
        } catch (Throwable t) {
            try { stopForeground(true); } catch (Throwable ignored) {}
            try { ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(74); } catch (Throwable ignored) {}
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY; // aplikasi ditutup / proses dimatikan sistem: layanan dihidupkan lagi, tombol tetap ada
    }

    /** Segarkan gambar pada tombol setelah logo klub aktif selesai dimuat. */
    private void refreshLogo() {
        if (!ready) return;
        logoTs = -1L;
        logoBmp = null;
        applyStyle();
    }

    /** Sinkronkan visibilitas tombol tanpa menghentikan layanan atau musik. */
    void applyVisibility() {
        if (ready) applyStyle();
    }

    private void goForeground() {
        Lang.refresh(this);
        NotificationManager nm = getSystemService(NotificationManager.class);
        // Layanan HARUS berstatus foreground supaya tombol volume tetap hidup saat aplikasi ditutup, dan Android mewajibkan
        // notifikasi untuk itu. Dibuat sesenyap mungkin: kanal IMPORTANCE_MIN = tanpa ikon di bilah status, tanpa suara,
        // tanpa pop-up, ditaruh paling bawah. (IMPORTANCE_NONE sebelumnya diabaikan sebagian ROM sehingga tetap muncul.)
        final String channelId = "volume_min_v3";
        NotificationChannel ch = new NotificationChannel(channelId,
                !"id".equals(Lang.current()) ? "Volume buttons" : "Tombol volume",
                NotificationManager.IMPORTANCE_MIN);
        ch.setShowBadge(false);
        ch.setSound(null, null);
        ch.enableVibration(false);
        ch.enableLights(false);
        ch.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
        nm.createNotificationChannel(ch);
        Notification.Builder b = new Notification.Builder(this, channelId)
                .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
                // Keep the mandatory foreground-service notification minimal; do not expose
                // the "Tombol volume aktif" status text in the notification shade.
                .setContentTitle("")
                .setContentText("")
                .setOngoing(true)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_SECRET);
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_DEFERRED);
        Intent open = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (open != null) b.setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE));
        if (Build.VERSION.SDK_INT >= 34) startForeground(74, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(74, b.build());
    }

    private void attach() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        ball = new DockView(this);
        ball.setContentDescription("Dock KeeyX: ikon volume membuka kontrol, ikon musik membuka KeeyX Music Panel");
        ball.setOnTouchListener(new DockTouch());

        down = label("−");
        up = label("+");
        muteButton = label("◖×");
        musicButton = label("♫");
        musicButton.setContentDescription("Buka KeeyX Music Panel");
        closeButton = label("×");
        closeButton.setContentDescription("Tutup panel kontrol volume");
        panelTitle = label("KeeyX");
        eqIndicator = label("≋");
        volumeSlider = new SeekBar(this);
        volumeSlider.setMax(Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)));
        volumeSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && audio != null) {
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0);
                    if (progress > 0) prefs.edit().putInt("last_volume_before_mute", progress).apply();
                    updateVolumeControls();
                    armCollapse();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { h.removeCallbacks(collapse); }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { armCollapse(); }
        });

        closeButton.setOnClickListener(v -> setOpen(false));
        musicButton.setOnClickListener(v -> openMusicOverlay());
        muteButton.setOnClickListener(v -> toggleMute());
        down.setOnTouchListener(new Touch(true, new Runnable() {
            public void run() { adjust(AudioManager.ADJUST_LOWER); } }));
        up.setOnTouchListener(new Touch(true, new Runnable() {
            public void run() { adjust(AudioManager.ADJUST_RAISE); } }));

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setPadding(dp(12), dp(8), dp(12), dp(10));
        panel.setBackground(panelBackground());

        headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.addView(panelTitle, new LinearLayout.LayoutParams(0, dp(30), 1f));
        headerRow.addView(eqIndicator, new LinearLayout.LayoutParams(dp(34), dp(30)));
        headerRow.addView(closeButton, new LinearLayout.LayoutParams(dp(34), dp(30)));
        controlRow = new LinearLayout(this);
        controlRow.setOrientation(LinearLayout.HORIZONTAL);
        controlRow.setGravity(Gravity.CENTER_VERTICAL);
        controlRow.addView(down);
        controlRow.addView(volumeSlider, new LinearLayout.LayoutParams(0, dp(38), 1f));
        controlRow.addView(up);
        controlRow.addView(muteButton);
        actionRow = new LinearLayout(this);
        actionRow.setGravity(Gravity.CENTER);
        actionRow.addView(musicButton);

        panel.addView(headerRow);
        panel.addView(controlRow, new LinearLayout.LayoutParams(-1, dp(42)));
        LinearLayout.LayoutParams actionLp = new LinearLayout.LayoutParams(-1, dp(42));
        actionLp.topMargin = dp(2);
        panel.addView(actionRow, actionLp);
        root.addView(ball);
        root.addView(panel);

        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        lp.x = targetX();
        lp.y = initialY();
        lastWidth = screenWidth();
        lastHeight = screenHeight();
        wm.addView(root, lp);
        ready = true;
        prefs.registerOnSharedPreferenceChangeListener(listener);
        updateVolumeControls();
        applyStyle();
        h.postDelayed(albumWatch, 500L);
    }

    // ---------- warna ----------
    private boolean followApp() { return "app".equals(prefs.getString("cmode", "app")); }
    private boolean followAlbum() { return "album".equals(prefs.getString("cmode", "app")); }

    private int albumAccent() {
        // Ikuti artwork lagu yang sedang aktif. Jangan fallback ke biru saat cover putih/monokrom.
        try {
            MusicNow.Snap snap = MusicNow.poll(this, false);
            if (snap != null && snap.art != null && !snap.art.isRecycled())
                return KxArtworkPalette.accent(snap.art, 0xFFE6EAF0);
        } catch (Throwable ignored) { }
        return 0xFFE6EAF0;
    }

    private int colorA() {
        if (followAlbum()) return albumAccent();
        return followApp() ? prefs.getInt("c1", DEF_C1) : prefs.getInt("color", DEF_CUSTOM);
    }

    private int colorB() {
        if (followAlbum()) return KxUi.mix(albumAccent(), 0xFF090D18, 0.28f);
        return followApp() ? prefs.getInt("c2", DEF_C2) : prefs.getInt("color", DEF_CUSTOM);
    }

    /** Teks/cincin putih di warna gelap, gelap di warna terang (mis. tema abu-abu muda). */
    private int fg() {
        int a = colorA(), b = colorB();
        double l = (lum(a) + lum(b)) / 2.0;
        return l > 0.62 ? 0xFF111111 : Color.WHITE;
    }

    private static double lum(int c) {
        return (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0;
    }

    // ---------- 30 model: 6 bentuk x 5 gaya (model = bentuk * 5 + gaya) ----------
    private int model() { return Math.max(0, Math.min(29, prefs.getInt("model", 0))); }

    // ---------- logo klub di bulatan & tombol (dikirim dari halaman, disimpan sebagai berkas) ----------
    private android.graphics.Bitmap logoBmp;
    private long logoTs = -1;

    /**
     * Gambar di tombol: "logo_src" = club (logo klub / klub pilihan), image (gambar dari HP), album (sampul lagu
     * yang sedang diputar), none. Logo klub & gambar HP disimpan di vol_logo.webp oleh aplikasi.
     */
    private android.graphics.Bitmap albumShown;

    private android.graphics.Bitmap logo() {
        if (!prefs.getBoolean("logo", true)) return null;
        String src = prefs.getString("logo_src", "club");
        if ("none".equals(src)) return null;
        if ("album".equals(src)) {
            try {
                if (getSharedPreferences("keeyx_native_music", MODE_PRIVATE).getInt("ui_queue_size", 0) == 0) return null;
                return MusicNow.poll(this).art;
            } catch (Throwable t) { return null; }
        }
        long ts = prefs.getLong("logo_ts", 0);
        if (ts != logoTs) {
            logoTs = ts;
            logoBmp = null;
            try {
                java.io.File f = new java.io.File(getFilesDir(), "vol_logo.webp");
                if (f.exists()) logoBmp = android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath());
            } catch (Throwable t) {}
        }
        return logoBmp;
    }

    /** Latar tombol + gambar memenuhi SELURUH bentuk tombol (dipotong mengikuti bulatan/sudut, seperti foto profil). */
    private Drawable withLogo(GradientDrawable skin, int s, int hidden, float alpha) {
        final android.graphics.Bitmap bm = logo();
        if (bm == null) return skin;
        final float[] radii = skin.getCornerRadii() != null ? skin.getCornerRadii() : new float[]{s / 2f, s / 2f, s / 2f, s / 2f, s / 2f, s / 2f, s / 2f, s / 2f};
        final int a8 = Math.round(255f * alpha);
        final int ring = (model() % 5) < 2 ? dp(4) : dp(3); // sisakan bingkai warna tombol
        Drawable fill = new Drawable() {
            final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
            final android.graphics.Path path = new android.graphics.Path();
            @Override public void draw(android.graphics.Canvas c) {
                android.graphics.Rect bd = getBounds();
                float w = bd.width(), h = bd.height();
                if (w <= 0 || h <= 0) return;
                android.graphics.RectF r = new android.graphics.RectF(bd.left + ring, bd.top + ring, bd.right - ring, bd.bottom - ring);
                float k = Math.max(0f, 1f - ring / Math.max(1f, Math.min(w, h) / 2f));
                float[] rr = new float[8];
                for (int i = 0; i < 8; i++) rr[i] = radii[i] * k;
                path.reset();
                path.addRoundRect(r, rr, android.graphics.Path.Direction.CW);
                android.graphics.BitmapShader sh = new android.graphics.BitmapShader(bm, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP);
                android.graphics.Matrix m = new android.graphics.Matrix();
                float sc = Math.max(r.width() / bm.getWidth(), r.height() / bm.getHeight()); // isi penuh (center-crop)
                m.setScale(sc, sc);
                m.postTranslate(r.left + (r.width() - bm.getWidth() * sc) / 2f, r.top + (r.height() - bm.getHeight() * sc) / 2f);
                sh.setLocalMatrix(m);
                p.setShader(sh);
                p.setAlpha(a8);
                c.drawPath(path, p);
            }
            @Override public void setAlpha(int al) { }
            @Override public void setColorFilter(android.graphics.ColorFilter cf) { }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        };
        return new LayerDrawable(new Drawable[]{skin, fill});
    }

    /** part: 0 = bulatan, 1 = tombol +, 2 = tombol - */
    private GradientDrawable skin(int part) {
        int shape = model() / 5, style = model() % 5;
        float s = sizePx(), r = s / 2f, q = s * 0.1f;
        float tl = r, tr = r, br = r, bl = r;
        switch (shape) {
            case 1: tl = tr = br = bl = s * 0.3f; break;                    // squircle
            case 2: tl = tr = br = bl = q; break;                           // kotak
            case 3: tr = bl = q; break;                                     // daun
            case 4: br = q; break;                                          // tetes
            case 5: if (part == 1) br = bl = q; if (part == 2) tl = tr = q; break; // kapsul belah
            default: break;                                                 // bulat
        }
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadii(new float[]{tl, tl, tr, tr, br, br, bl, bl});
        int a = colorA(), b = colorB();
        switch (style) {
            case 1: g.setColor(a); break;                                                   // polos
            case 2: g.setColor(0x73000000); g.setStroke(dp(3), a); break;                   // garis
            case 3: g.setColor((a & 0x00FFFFFF) | 0x80000000); g.setStroke(dp(2), (a & 0x00FFFFFF) | 0xB3000000); break; // kaca: bingkai aksen, tanpa putih
            case 4: g.setColor(0xF0101420); g.setStroke(dp(3), a); break;                   // neon
            default:                                                                        // gradasi
                g.setOrientation(GradientDrawable.Orientation.TL_BR);
                g.setColors(new int[]{a, b});
        }
        if (part == 0 && style < 2) g.setStroke(dp(4), colorA()); // bingkai logo mengikuti aksen tema, bukan putih
        return g;
    }

    private int textColor() {
        int style = model() % 5;
        if (style < 2) return fg();
        return style == 4 ? colorA() : Color.WHITE;
    }

    /** Small native artwork dock. Volume and music are separate tap targets; vinyl arm parks when stopped. */
    private final class DockView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF rect = new RectF();
        private android.graphics.Bitmap artwork, fallbackArtwork;
        private boolean playing;
        private float armPosition;
        private ValueAnimator armAnimator;
        private int accent = DEF_C1;
        private String style = "vinyl";

        DockView(Context c) {
            super(c);
            setLayerType(View.LAYER_TYPE_HARDWARE, null);
            setClickable(true);
        }
        void setStyle(String value) { if (!style.equals(value)) { style = value; invalidate(); } }
        void setAccent(int value) { if (accent != value) { accent = value; invalidate(); } }
        void setFallback(android.graphics.Bitmap value) { if (fallbackArtwork != value) { fallbackArtwork = value; invalidate(); } }
        void setTrack(android.graphics.Bitmap value, boolean active) {
            android.graphics.Bitmap valid = value != null && !value.isRecycled() ? value : null;
            if (artwork != valid) { artwork = valid; invalidate(); }
            if (playing != active) {
                playing = active;
                if (armAnimator != null) armAnimator.cancel();
                armAnimator = ValueAnimator.ofFloat(armPosition, active ? 1f : 0f);
                armAnimator.setDuration(320L);
                armAnimator.addUpdateListener(animation -> {
                    armPosition = (Float) animation.getAnimatedValue();
                    invalidate();
                });
                armAnimator.start();
            }
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float d = getResources().getDisplayMetrics().density;
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            rect.set(1.5f*d, 1.5f*d, w-1.5f*d, h-1.5f*d);
            p.setStyle(Paint.Style.FILL);
            p.setColor("glass".equals(style) ? 0xA91B2D48 : "bar".equals(style) ? 0xE8142235 : 0xEF0A1222);
            p.setShadowLayer("neon".equals(style) ? 12*d : 6*d, 0, 0, KxUi.alpha(accent, 0x88));
            c.drawRoundRect(rect, h*.48f, h*.48f, p);
            p.clearShadowLayer();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth("neon".equals(style) ? 2.8f*d : 1.25f*d);
            p.setColor(KxUi.alpha(accent, 0xF0));
            c.drawRoundRect(rect, h*.48f, h*.48f, p);
            p.setStyle(Paint.Style.FILL);

            float side = Math.min(h*.27f, 18*d);
            float cy = h*.5f, left = h*.48f, right = w-left;
            drawSideIcon(c, left, cy, side, true, d);
            drawSideIcon(c, right, cy, side, false, d);

            if ("vinyl".equals(style)) drawVinyl(c, w*.5f, cy, Math.min(h*.4f, 25*d), d);
            else if ("mini".equals(style)) drawArtwork(c, w*.5f, cy, h*.31f, d, true);
            else if ("neon".equals(style)) drawNeonMark(c, w*.5f, cy, h*.30f, d);
            else if ("circles".equals(style)) drawCircleDots(c, w*.5f, cy, h*.15f, d);
            else if ("bar".equals(style)) drawFloatingBar(c, w*.5f, cy, h*.14f, d);
            else drawWave(c, w*.5f, cy, "wave".equals(style) ? h*.24f : h*.17f, d, "wave".equals(style));
            if (playing || KxMusicAnimationClock.isAnimating()) postInvalidateOnAnimation();
        }

        private void drawSideIcon(Canvas c, float x, float y, float r, boolean volume, float d) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xE6162438);
            c.drawCircle(x, y, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.1f*d);
            p.setColor(KxUi.alpha(accent, 0xD8));
            c.drawCircle(x, y, r, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.WHITE);
            if (volume) {
                Path path = new Path();
                path.moveTo(x-r*.62f,y-r*.24f); path.lineTo(x-r*.32f,y-r*.24f);
                path.lineTo(x+r*.04f,y-r*.52f); path.lineTo(x+r*.04f,y+r*.52f);
                path.lineTo(x-r*.32f,y+r*.24f); path.lineTo(x-r*.62f,y+r*.24f);
                path.close(); c.drawPath(path,p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.5f*d);
                c.drawArc(x-r*.12f,y-r*.42f,x+r*.55f,y+r*.42f,-55,110,false,p);
                p.setStyle(Paint.Style.FILL);
            } else {
                p.setTextAlign(Paint.Align.CENTER); p.setTypeface(Typeface.DEFAULT_BOLD);
                p.setTextSize(r*1.35f); c.drawText("♫",x,y+r*.43f,p);
            }
        }

        private void drawWave(Canvas c, float cx, float cy, float maxH, float d, boolean colorful) {
            int[] levels = {4,8,12,7,14,9,5};
            float bw=2.8f*d,gap=2*d,x=cx-(levels.length*bw+(levels.length-1)*gap)/2f;
            for(int i=0;i<levels.length;i++) {
                float pulse=playing?(float)(.55+.45*Math.abs(Math.sin(System.nanoTime()/230000000.0+i*.82))):.55f;
                float bh=maxH*levels[i]/14f*pulse;
                p.setColor(colorful&&i>4?0xFF9B73FF:accent);
                c.drawRoundRect(x,cy-bh/2f,x+bw,cy+bh/2f,bw,bw,p); x+=bw+gap;
            }
        }

        private void drawCircleDots(Canvas c, float cx, float cy, float r, float d) {
            for (int i = -2; i <= 2; i++) {
                float radius = (i == 0 ? r : r*.70f);
                p.setColor(KxUi.alpha(accent, (i == 0 ? 0xFF : 0xB8)));
                c.drawCircle(cx + i*r*1.65f, cy, radius, p);
            }
        }

        private void drawFloatingBar(Canvas c, float cx, float cy, float height, float d) {
            float half = Math.min(getWidth()*.17f, 22*d);
            float left = cx-half, right = cx+half;
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(3*d);
            p.setColor(0xFF344B67);
            c.drawLine(left,cy,right,cy,p);
            float ratio = .5f;
            if (audio != null) {
                int max = Math.max(1,audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                ratio = Math.max(0f,Math.min(1f,audio.getStreamVolume(AudioManager.STREAM_MUSIC)/(float)max));
            }
            p.setColor(accent);
            c.drawLine(left,cy,left+(right-left)*ratio,cy,p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.WHITE);
            c.drawCircle(left+(right-left)*ratio,cy,4*d,p);
        }

        private void drawNeonMark(Canvas c, float cx, float cy, float size, float d) {
            float r = size*.88f;
            rect.set(cx-r,cy-r,cx+r,cy+r);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2*d);
            p.setColor(KxUi.alpha(accent,0xE8));
            c.drawRoundRect(rect,5*d,5*d,p);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(size*1.15f);
            p.setColor(Color.WHITE);
            c.drawText("X",cx,cy+size*.4f,p);
            p.setStyle(Paint.Style.FILL);
        }

        private void drawArtwork(Canvas c, float cx, float cy, float radius, float d, boolean square) {
            android.graphics.Bitmap bm = artwork != null ? artwork : fallbackArtwork;
            rect.set(cx-radius,cy-radius,cx+radius,cy+radius);
            p.setColor(0xFF14243A); c.drawRoundRect(rect, square?5*d:radius, square?5*d:radius,p);
            if (bm != null && !bm.isRecycled()) {
                c.save();
                Path clip=new Path();
                if (square) clip.addRoundRect(rect,5*d,5*d,Path.Direction.CW);
                else clip.addCircle(cx,cy,radius,Path.Direction.CW);
                c.clipPath(clip);
                float scale=Math.max(rect.width()/bm.getWidth(),rect.height()/bm.getHeight());
                RectF dst=new RectF(cx-bm.getWidth()*scale/2f,cy-bm.getHeight()*scale/2f,
                        cx+bm.getWidth()*scale/2f,cy+bm.getHeight()*scale/2f);
                p.setColor(Color.WHITE); c.drawBitmap(bm,null,dst,p); c.restore();
            } else {
                p.setColor(accent); p.setTextAlign(Paint.Align.CENTER); p.setTypeface(Typeface.DEFAULT_BOLD);
                p.setTextSize(8*d); c.drawText("KEEYX",cx,cy+3*d,p);
            }
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1*d); p.setColor(KxUi.alpha(accent,0xE8));
            c.drawRoundRect(rect,square?5*d:radius,square?5*d:radius,p); p.setStyle(Paint.Style.FILL);
        }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }

        @Override protected void onDetachedFromWindow() {
            if (armAnimator != null) armAnimator.cancel();
            super.onDetachedFromWindow();
        }

        private void drawVinyl(Canvas c, float cx, float cy, float r, float d) {
            p.setColor(0xFF020711); c.drawCircle(cx,cy,r*1.13f,p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.2f*d);
            p.setColor(KxUi.alpha(accent,0xE8)); c.drawCircle(cx,cy,r*1.13f,p);
            p.setStyle(Paint.Style.FILL); p.setColor(0xFF05080F); c.drawCircle(cx,cy,r,p);
            c.save(); c.rotate(KxMusicAnimationClock.angleDegrees(),cx,cy); p.setStyle(Paint.Style.STROKE);
            for(int i=0;i<7;i++) {
                p.setStrokeWidth((i%2==0?.9f:.55f)*d);
                p.setColor(i%2==0?0x6678BFFF:0x334F729A);
                c.drawCircle(cx,cy,r*(.43f+i*.075f),p);
            }
            c.restore(); p.setStyle(Paint.Style.FILL);
            float labelRadius=r*.39f;
            android.graphics.Bitmap bm=artwork!=null?artwork:fallbackArtwork;
            p.setColor(0xFF17263B); c.drawCircle(cx,cy,labelRadius,p);
            if(bm!=null&&!bm.isRecycled()) {
                c.save(); Path clip=new Path(); clip.addCircle(cx,cy,labelRadius-1*d,Path.Direction.CW); c.clipPath(clip);
                float scale=Math.max(labelRadius*2/bm.getWidth(),labelRadius*2/bm.getHeight());
                RectF dst=new RectF(cx-bm.getWidth()*scale/2f,cy-bm.getHeight()*scale/2f,
                        cx+bm.getWidth()*scale/2f,cy+bm.getHeight()*scale/2f);
                p.setColor(Color.WHITE); c.drawBitmap(bm,null,dst,p); c.restore();
            } else {
                p.setColor(accent); p.setTextAlign(Paint.Align.CENTER); p.setTypeface(Typeface.DEFAULT_BOLD);
                p.setTextSize(8*d); c.drawText("KEEYX",cx,cy+3*d,p);
            }
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(.8f*d); p.setColor(0x99E7F4FF);
            c.drawCircle(cx,cy,labelRadius,p); p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF050A13); c.drawCircle(cx,cy,1.6f*d,p);

            float pivotX=cx+r*1.28f,pivotY=cy-r*.88f;
            float tipX=cx+r*1.18f+(cx+r*.64f-cx-r*1.18f)*armPosition;
            float tipY=cy+r*.72f+(cy+r*.62f-cy-r*.72f)*armPosition;
            p.setColor(0xFF080C14); c.drawCircle(pivotX,pivotY,4.1f*d,p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(2.7f*d); p.setColor(0xFFC3D0E0); c.drawLine(pivotX,pivotY,tipX,tipY,p);
            p.setStrokeWidth(.8f*d); p.setColor(0xFFF4F7FC); c.drawLine(pivotX-.5f*d,pivotY,tipX-.5f*d,tipY,p);
            p.setStyle(Paint.Style.FILL); p.setColor(0xFF5C6D83);
            c.drawCircle(pivotX,pivotY,3.2f*d,p); c.drawCircle(tipX,tipY,2*d,p);
        }
    }

    private TextView label(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(Color.WHITE);
        v.setIncludeFontPadding(false);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private void adjust(int dir) {
        if (audio != null) audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0);
        updateVolumeControls();
        armCollapse();
    }

    private void updateVolumeControls() {
        if (audio == null) return;
        int max = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        int current = Math.max(0, Math.min(max, audio.getStreamVolume(AudioManager.STREAM_MUSIC)));
        if (volumeSlider != null) {
            if (volumeSlider.getMax() != max) volumeSlider.setMax(max);
            if (volumeSlider.getProgress() != current) volumeSlider.setProgress(current);
        }
        if (muteButton != null) {
            muteButton.setText(current == 0 ? "◖×" : "◖))");
            muteButton.setContentDescription(current == 0 ? "Aktifkan suara" : "Bisukan suara");
        }
    }

    private void toggleMute() {
        if (audio == null) return;
        int current = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        if (current > 0) {
            prefs.edit().putInt("last_volume_before_mute", current).apply();
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
        } else {
            int restore = prefs.getInt("last_volume_before_mute", Math.max(1, max / 2));
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(1, Math.min(max, restore)), 0);
        }
        KxHaptics.tick(muteButton);
        updateVolumeControls();
        armCollapse();
    }

    // ---------- ukuran & posisi ----------
    private int sizePx() { return Math.max(dp(16), dp(Math.max(32, Math.min(96, prefs.getInt("size", 48))))); }
    /** Persentase tombol yang tetap terlihat saat menempel di tepi layar. */
    private float show() { return Math.max(30, Math.min(100, prefs.getInt("show", 100))) / 100f; }
    private boolean rightSide() { return "right".equals(prefs.getString("side", "right")); }

    private int screenWidth() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return wm.getCurrentWindowMetrics().getBounds().width();
        }
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        return m.widthPixels;
    }

    private int screenHeight() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return wm.getCurrentWindowMetrics().getBounds().height();
        }
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        return m.heightPixels;
    }

    private int dockWidth() {
        return Math.min(screenWidth(), Math.max(dp(176), sizePx() * 3 + dp(18)));
    }
    private int dockHeight() { return Math.max(dp(56), sizePx() + dp(12)); }

    private int targetX() {
        int w = screenWidth();
        return rightSide() ? Math.max(0, w - dockWidth()) : 0;
    }

    private boolean portraitLayout() { return screenHeight() >= screenWidth(); }

    private int stackHeight() {
        return open || !prefs.getBoolean("bubble", true) ? dp(154) : dockHeight();
    }

    private int expandedWidth() {
        int screen = screenWidth();
        int available = Math.max(1, screen - dp(12));
        int preferred = Math.max(dp(196), Math.round(screen * 0.68f));
        return Math.min(available, preferred);
    }

    private String dockStyle() {
        String style = prefs.getString("dock_style", "vinyl");
        String[] allowed = {"capsule", "circles", "glass", "wave", "vinyl", "neon", "bar", "mini"};
        for (String item : allowed) if (item.equals(style)) return style;
        return "vinyl";
    }

    private GradientDrawable panelBackground() {
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xF51A2940, 0xF10A1222, 0xF50A1020});
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), KxUi.alpha(colorA(), 0xE8));
        return bg;
    }

    private int initialY() {
        float ratio = prefs.getFloat("y_ratio", -1f);
        if (ratio >= 0f) return yFromRatio(ratio);
        return Math.max(0, prefs.getInt("y", screenHeight() / 3));
    }

    private int yFromRatio(float ratio) {
        int maxY = Math.max(0, screenHeight() - stackHeight());
        return (int) (Math.min(1f, Math.max(0f, ratio)) * maxY);
    }

    private float currentYRatio() {
        int maxY = Math.max(1, screenHeight() - stackHeight());
        return Math.min(1f, Math.max(0f, (float) lp.y / maxY));
    }

    private void applyStyle() {
        if (!ready) return;
        root.setVisibility(prefs.getBoolean("visible", true) ? View.VISIBLE : View.GONE);
        int width = screenWidth(), height = screenHeight();
        if (width != lastWidth || height != lastHeight) {
            lp.x = targetX();
            lp.y = yFromRatio(prefs.getFloat("y_ratio", 0.5f));
            lastWidth = width;
            lastHeight = height;
        }
        int s = sizePx();
        int button = Math.max(dp(32), Math.min(dp(42), s));
        boolean bubble = prefs.getBoolean("bubble", true);
        int hidden = Math.round(dockWidth() * (1f - show()));
        root.setAlpha((100 - prefs.getInt("transp", 0)) / 100f);
        if (ball instanceof DockView) {
            ((DockView) ball).setStyle(dockStyle());
            ((DockView) ball).setAccent(colorA());
        }
        ball.setLayoutParams(new LinearLayout.LayoutParams(dockWidth(), dockHeight()));
        panel.setBackground(panelBackground());
        panel.setLayoutParams(new LinearLayout.LayoutParams(expandedWidth(), -2));
        panelTitle.setTextColor(Color.WHITE);
        panelTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        eqIndicator.setTextColor(colorA());
        eqIndicator.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        closeButton.setBackground(skin(0));
        down.setBackground(skin(2));
        up.setBackground(skin(1));
        muteButton.setBackground(skin(0));
        musicButton.setBackground(skin(1));
        for (TextView t : new TextView[]{down, up, muteButton, closeButton, musicButton}) {
            t.setTextColor(Color.WHITE);
            t.setGravity(Gravity.CENTER);
            t.setIncludeFontPadding(false);
            t.setPadding(0, 0, 0, 0);
        }
        down.setLayoutParams(new LinearLayout.LayoutParams(button, button));
        up.setLayoutParams(new LinearLayout.LayoutParams(button, button));
        muteButton.setLayoutParams(new LinearLayout.LayoutParams(button, button));
        LinearLayout.LayoutParams seekLp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        seekLp.leftMargin = dp(6);
        seekLp.rightMargin = dp(6);
        volumeSlider.setLayoutParams(seekLp);
        volumeSlider.setProgressTintList(android.content.res.ColorStateList.valueOf(colorA()));
        volumeSlider.setThumbTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        closeButton.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(30)));
        musicButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        musicButton.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(40)));
        controlRow.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(42)));
        actionRow.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(42)));
        updateVolumeControls();
        ball.setVisibility(bubble && !open ? View.VISIBLE : View.GONE);
        panel.setVisibility(!bubble || open ? View.VISIBLE : View.GONE);
        if (open || !bubble) {
            lp.x = rightSide() ? Math.max(0, screenWidth() - expandedWidth()) : 0;
        } else {
            lp.x = rightSide() ? targetX() + hidden : targetX() - hidden;
        }
        lp.y = Math.min(Math.max(0, lp.y), Math.max(0, screenHeight() - stackHeight()));
        if (root.isAttachedToWindow()) wm.updateViewLayout(root, lp);
    }

    private void setOpen(boolean o) {
        open = o;
        applyStyle();
        if (o) {
            View[] items = {panel};
            for (int i = 0; i < items.length; i++) {
                View item = items[i];
                item.setAlpha(0f);
                item.setScaleX(0.92f);
                item.setScaleY(0.92f);
                item.animate().alpha(1f).scaleX(1f).scaleY(1f)
                        .setStartDelay((long) (i * 55L * animScale())).setDuration(animMs(220))
                        .setInterpolator(new OvershootInterpolator(1.25f)).start();
            }
        }
        armCollapse();
    }

    // Skala animasi sistem (Opsi pengembang): 0 = animasi mati, ikut juga di sini seperti popup musik
    private float animScale() {
        try { return Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f); }
        catch (Throwable t) { return 1f; }
    }

    private long animMs(long ms) { return (long) (ms * animScale()); }

    private void armCollapse() {
        h.removeCallbacks(collapse);
        if (open) h.postDelayed(collapse, 3000);
    }

    /** Tombol khusus membuka panel musik standalone tanpa membawa pengguna ke beranda KeeyX. */
    private void openMusicOverlay() {
        setOpen(false);
        try {
            startActivity(new Intent(this, KxMusicPanelActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException ignored) {
            android.widget.Toast.makeText(this,
                    Lang.t("Panel musik tidak dapat dibuka. Periksa izin overlay lalu coba lagi."),
                    android.widget.Toast.LENGTH_LONG).show();
        }
        h.postDelayed(() -> {
            if (!KxMusicPanelActivity.shown && ready) {
                android.widget.Toast.makeText(this,
                        Lang.t("Android menahan pembukaan panel. Buka KeeyX sekali, lalu coba lagi dari tombol volume."),
                        android.widget.Toast.LENGTH_LONG).show();
            }
        }, 1500L);
    }

    /** Ketuk kiri dock membuka volume, kanan membuka Music Panel; geser memindahkan dock. */
    private final class DockTouch implements View.OnTouchListener {
        private float sx, sy;
        private int px, py;
        private boolean moved;

        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    sx = e.getRawX();
                    sy = e.getRawY();
                    px = lp.x;
                    py = lp.y;
                    moved = false;
                    v.animate().cancel();
                    v.animate().scaleX(0.96f).scaleY(0.96f).alpha(0.88f)
                            .setStartDelay(0).setDuration(animMs(90)).start();
                    h.removeCallbacks(collapse);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - sx;
                    float dy = e.getRawY() - sy;
                    if (!moved && Math.abs(dx) + Math.abs(dy) > dp(10)) moved = true;
                    if (moved) {
                        lp.x = px + (int) dx;
                        lp.y = Math.min(Math.max(0, py + (int) dy),
                                Math.max(0, screenHeight() - stackHeight()));
                        try { wm.updateViewLayout(root, lp); } catch (RuntimeException ignored) { }
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().cancel();
                    v.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(0)
                            .setDuration(animMs(180))
                            .setInterpolator(new OvershootInterpolator(2.5f)).start();
                    if (moved) snap();
                    else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                        KxHaptics.tick(v);
                        float fraction = v.getWidth() <= 0 ? 0.5f : e.getX() / (float) v.getWidth();
                        if (fraction >= 0.67f) openMusicOverlay();
                        else if (fraction <= 0.33f) setOpen(true);
                        v.performClick();
                    }
                    armCollapse();
                    return true;
                default:
                    return true;
            }
        }
    }

    /** Sentuh: ketuk = aksi, tahan = ulang, geser = pindah lalu menempel ke tepi. */
    private class Touch implements View.OnTouchListener {
        private final boolean repeat;
        private final Runnable action;
        private float sx, sy;
        private int px, py;
        private boolean moved, held, fired;
        /** Aksi dijalankan sesaat setelah jari menyentuh (bukan menunggu jari diangkat). */
        private final Runnable first = new Runnable() {
            public void run() {
                if (moved || held || fired) return;
                fired = true;
                KxHaptics.tick(ball);
                action.run();
            }
        };
        private final Runnable rep = new Runnable() {
            public void run() {
                held = true;
                fired = true;
                action.run();
                KxHaptics.tick(ball);
                h.postDelayed(this, 120);
            }
        };

        Touch(boolean repeat, Runnable action) { this.repeat = repeat; this.action = action; }

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    sx = e.getRawX(); sy = e.getRawY();
                    px = lp.x; py = lp.y;
                    moved = false; held = false; fired = false;
                    v.animate().cancel();
                    v.animate().scaleX(0.86f).scaleY(0.86f).alpha(0.85f).setStartDelay(0).setDuration(animMs(90)).start();
                    h.removeCallbacks(collapse);
                    if (repeat) { h.postDelayed(first, 40); h.postDelayed(rep, 450); }
                    break;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - sx, dy = e.getRawY() - sy;
                    if (!moved && !held && Math.abs(dx) + Math.abs(dy) > dp(10)) {
                        moved = true;
                        h.removeCallbacks(first);
                        h.removeCallbacks(rep);
                    }
                    if (moved) {
                        lp.x = px + (int) dx;
                        lp.y = Math.min(Math.max(0, py + (int) dy), Math.max(0, screenHeight() - stackHeight()));
                        wm.updateViewLayout(root, lp);
                    }
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().cancel();
                    v.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(0).setDuration(animMs(180))
                            .setInterpolator(new OvershootInterpolator(2.5f)).start();
                    h.removeCallbacks(first);
                    h.removeCallbacks(rep);
                    if (moved) snap();
                    else if (!held && !fired && e.getActionMasked() == MotionEvent.ACTION_UP) {
                        fired = true;
                        KxHaptics.tick(v);
                        action.run();
                    }
                    armCollapse();
                    break;
            }
            return true;
        }
    }

    private void snap() {
        int w = screenWidth();
        String side = (lp.x + (open ? expandedWidth() : dockWidth()) / 2 < w / 2) ? "left" : "right";
        prefs.edit().putString("side", side).putFloat("y_ratio", currentYRatio()).putInt("y", lp.y).apply();
        // Pertahankan persentase tombol yang terlihat setelah drag.
        int hidden = Math.round(dockWidth() * (1f - show()));
        int from = lp.x;
        int to = (open || !prefs.getBoolean("bubble", true))
                ? ("right".equals(side) ? Math.max(0, w - expandedWidth()) : 0)
                : ("right".equals(side) ? Math.max(0, w - dockWidth()) + hidden : -hidden);
        lp.x = from;
        ValueAnimator a = ValueAnimator.ofInt(from, to);
        a.setDuration(animMs(200));
        a.setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0.8f, 0.2f, 1f));
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator va) {
                lp.x = (Integer) va.getAnimatedValue();
                if (root.isAttachedToWindow()) wm.updateViewLayout(root, lp);
            }
        });
        a.start();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (ready) {
            lastWidth = 0;
            lastHeight = 0;
            applyStyle();
        }
    }

    @Override
    public void onDestroy() {
        // Remove only this service's mandatory foreground notification.
        // The music media notification belongs to a different service/channel and stays intact.
        try { stopForeground(true); } catch (Throwable ignored) {}
        try { ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(74); } catch (Throwable ignored) {}
        instance = null;
        h.removeCallbacksAndMessages(null);
        if (ready) {
            prefs.unregisterOnSharedPreferenceChangeListener(listener);
            if (root.isAttachedToWindow()) wm.removeView(root);
            ready = false;
        }
        super.onDestroy();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
