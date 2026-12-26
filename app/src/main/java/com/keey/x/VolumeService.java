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
import android.widget.FrameLayout;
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
    static final String EXTRA_OPEN_MUSIC_PANEL = "com.keey.x.extra.OPEN_MUSIC_PANEL";
    static final int DEF_C1 = 0xFF5AA2FF;     // --ac bawaan editor
    static final int DEF_C2 = 0xFF2F6FD6;     // --ac2 bawaan editor
    static final int DEF_CUSTOM = 0xFF1565C0;

    static VolumeService instance;

    private WindowManager wm;
    private AudioManager audio;
    private SharedPreferences prefs;
    private LinearLayout root;
    private KxMusicOverlay.Disc ball;
    private FrameLayout up, down;
    private WindowManager.LayoutParams lp;
    private FrameLayout volumePanel;
    private WindowManager.LayoutParams volumePanelLp;
    private SeekBar volumeSeek;
    private KxIconView muteIcon;
    private TextView volumeValue;
    private View volumeMusicButton;
    private boolean mutedBeforePanel;
    // Declare state before callbacks that read it to avoid Java's illegal forward-reference rule.
    private boolean open = false;
    private boolean ready = false;
    /** One compact orb expands to all three controls on tap. */
    private boolean expanded = false;
    private final Runnable playbackDockSync = () -> { if (ready) updateMusicDock(); };
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable collapse = new Runnable() { public void run() { setOpen(false); } };
    private int lastWidth = 0, lastHeight = 0;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener =
            new SharedPreferences.OnSharedPreferenceChangeListener() {
                public void onSharedPreferenceChanged(SharedPreferences p, String k) {
                    if ("tap_to_expand".equals(k)) {
                        expanded = !p.getBoolean("tap_to_expand", false);
                    }
                    if ("dock_size".equals(k) || "dock_gap".equals(k)
                            || "tap_to_expand".equals(k)) closeVolumePanel();
                    if ("panel_style".equals(k) || "panel_opacity".equals(k)) {
                        applyVolumePanelStyle();
                    }
                    applyStyle();
                    if ("logo_src".equals(k) || "cmode".equals(k)) {
                        h.removeCallbacks(albumWatch);
                        if (("album".equals(p.getString("logo_src", "club"))
                                || "album".equals(p.getString("cmode", "app"))) && ready)
                            h.postDelayed(albumWatch, 1200);
                        else albumShown = null;
                    }
                }
            };

    @Override public IBinder onBind(Intent intent) { return null; }

    private String lastAlbumColorUri = "";
    private int lastAlbumAccent = 0;

    /** Refresh only when the active track changes; avoid rebuilding the overlay every poll. */
    private final Runnable albumWatch = new Runnable() {
        public void run() {
            if (!ready || prefs == null) return;
            boolean watchLogo = "album".equals(prefs.getString("logo_src", "club"));
            boolean watchColor = "album".equals(prefs.getString("cmode", "app"));
            if (!watchLogo && !watchColor) return;
            try {
                MusicNow.Snap snap = MusicNow.poll(VolumeService.this, false);
                boolean changed = false;
                if (watchColor) {
                    String uri = snap == null ? "" : snap.uri;
                    int accent = snap != null && snap.art != null && !snap.art.isRecycled()
                            ? KxArtworkPalette.accent(snap.art, 0xFFE6EAF0) : 0xFFE6EAF0;
                    if (!uri.equals(lastAlbumColorUri) || accent != lastAlbumAccent) {
                        lastAlbumColorUri = uri;
                        lastAlbumAccent = accent;
                        changed = true;
                    }
                }
                if (watchLogo) {
                    android.graphics.Bitmap now = logo();
                    if (now != albumShown) { albumShown = now; changed = true; }
                }
                if (changed) applyStyle();
            } catch (Throwable ignored) { }
            if (ready && ("album".equals(prefs.getString("logo_src", "club"))
                    || "album".equals(prefs.getString("cmode", "app"))))
                h.postDelayed(this, 1500);
        }
    };

    /** Pengguna sudah menyalakan tombol DAN izin "tampil di atas aplikasi lain" masih ada? */
    static boolean wanted(Context c) {
        return c.getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("enabled", false)
                && Settings.canDrawOverlays(c) && VipStatus.active(c);
    }

    /** Matikan layanan tombol. TIDAK dipanggil otomatis saat aplikasi berhenti/ditutup: tombol tetap hidup sampai dimatikan dari Pengaturan. */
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
        // Default compact: tap the floating orb to reveal Volume, Vinyl and Music.
        expanded = !prefs.getBoolean("tap_to_expand", false);

        // One horizontal dock: volume / playable turntable / full music panel.
        ball = new KxMusicOverlay.Disc(this);
        ball.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        ball.setClickable(true);
        ball.setContentDescription("KeeyX vinyl. Ketuk untuk putar atau jeda, tahan untuk membuka panel musik, geser untuk memindahkan dock");
        ball.setOnClickListener(v -> {
            if (prefs.getBoolean("tap_to_expand", false) && !expanded) {
                setDockExpanded(true);
            } else {
                toggleDockPlayback();
            }
        });
        ball.setOnTouchListener(new CombinedTouch());

        up = dockButton("vol", "Buka kontrol volume", this::showVolumePanel);
        down = dockButton("music", "Buka panel musik KeeyX", this::launchMusicPanel);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER);
        root.setClipChildren(false);
        root.setClipToPadding(false);
        root.setPadding(dp(5), dp(5), dp(5), dp(5));
        root.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                if (expanded && prefs.getBoolean("tap_to_expand", false)) {
                    setDockExpanded(false);
                }
                return true;
            }
            return false;
        });
        root.addView(up);
        LinearLayout.LayoutParams vinylLp = new LinearLayout.LayoutParams(-2, -2);
        vinylLp.leftMargin = dp(dockGap());
        vinylLp.rightMargin = 0;
        root.addView(ball, vinylLp);
        root.addView(down);

        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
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
        MusicPlaybackService.addPlaybackStateListener(playbackDockSync);
        getSharedPreferences(KxMusicOverlay.POS, MODE_PRIVATE)
                .registerOnSharedPreferenceChangeListener(musicModelListener);
        updateMusicDock();
        applyStyle();
        if ("album".equals(prefs.getString("logo_src", "club")) || "album".equals(prefs.getString("cmode", "app")))
            h.postDelayed(albumWatch, 1200);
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

    private TextView label(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(Color.WHITE);
        v.setIncludeFontPadding(false);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    /** Ketuk tombol gabungan meminta panel volume Android tanpa mengubah level audio. */
    private FrameLayout dockButton(String iconName, String description, Runnable action) {
        FrameLayout button = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{KxUi.mix(colorA(), 0xFF18243A, 0.48f), 0xFF0A101C});
        bg.setShape(GradientDrawable.OVAL);
        bg.setStroke(Math.max(1, dp(1)), KxUi.alpha(colorA(), 0.82f));
        button.setBackground(bg);
        button.setElevation(dp(5));
        KxIconView icon = new KxIconView(this, iconName, 0xFFF1F6FF);
        button.addView(icon, new FrameLayout.LayoutParams(-1, -1));
        button.setContentDescription(description);
        button.setFocusable(true);
        button.setClickable(true);
        button.setOnClickListener(v -> { KxHaptics.tick(v); action.run(); });
        return button;
    }

    private final SharedPreferences.OnSharedPreferenceChangeListener musicModelListener =
            (shared, key) -> { if (KxMusicModelView.PREF_KEY.equals(key)) updateMusicDock(); };

    private int dockGap() { return Math.max(2, Math.min(12, prefs == null ? 4 : prefs.getInt("dock_gap", 4))); }
    private int dockWidth() {
        int s = sizePx();
        // Expanded layout has exactly one configured gap between the three buttons.
        return expanded ? s * 3 + dp(dockGap()) + dp(10) : s + dp(10);
    }

    private void updateMusicDock() {
        if (ball == null || !ready) return;
        try {
            SharedPreferences modelPrefs = getSharedPreferences(KxMusicOverlay.POS, MODE_PRIVATE);
            String model = modelPrefs.getString(KxMusicModelView.PREF_KEY, "vinyl");
            ball.setModel(model == null || model.trim().isEmpty() ? "vinyl" : model);
            ball.setAccent(colorA());
            MusicNow.Snap snap = MusicNow.poll(this, false);
            ball.setArt(snap == null ? null : snap.art);
            ball.setPlaying(MusicPlaybackService.isPlaying());
        } catch (RuntimeException ignored) {
            ball.setPlaying(MusicPlaybackService.isPlaying());
        }
    }

    private void toggleDockPlayback() {
        boolean playing = MusicPlaybackService.isPlaying();
        MusicPlaybackService.command(this,
                playing ? MusicPlaybackService.ACTION_PAUSE : MusicPlaybackService.ACTION_PLAY);
        h.postDelayed(playbackDockSync, 180);
    }

    private void adjust(int dir) {
        if (audio == null) return;
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0);
        updateVolumePanel();
    }

    private boolean streamMuted() {
        if (audio == null) return false;
        if (Build.VERSION.SDK_INT >= 23) {
            try { return audio.isStreamMute(AudioManager.STREAM_MUSIC); }
            catch (RuntimeException ignored) { }
        }
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC) <= 0;
    }

    private void toggleMute() {
        if (audio == null) return;
        int stream = AudioManager.STREAM_MUSIC;
        int current = audio.getStreamVolume(stream);
        if (!streamMuted()) {
            if (current > 0) prefs.edit().putInt("last_unmuted_volume", current).apply();
            if (Build.VERSION.SDK_INT >= 23) {
                try { audio.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, 0); }
                catch (RuntimeException ignored) { audio.setStreamVolume(stream, 0, 0); }
            } else audio.setStreamVolume(stream, 0, 0);
        } else {
            int restore = Math.max(1, Math.min(audio.getStreamMaxVolume(stream),
                    prefs.getInt("last_unmuted_volume", Math.max(1, audio.getStreamMaxVolume(stream) * 2 / 3))));
            if (Build.VERSION.SDK_INT >= 23) {
                try { audio.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0); }
                catch (RuntimeException ignored) { }
            }
            if (audio.getStreamVolume(stream) == 0) audio.setStreamVolume(stream, restore, 0);
        }
        updateVolumePanel();
    }

    private void showVolumePanel() {
        if (!ready || wm == null) return;
        if (volumePanel != null) { closeVolumePanel(); return; }
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(volumePanelBackground());
        frame.setAlpha(Math.max(40, Math.min(100, prefs.getInt("panel_opacity", 96))) / 100f);
        frame.setElevation(dp(14));
        frame.setPadding(dp(12), dp(10), dp(12), dp(10));

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label("KeeyX");
        title.setTextSize(14f);
        title.setTextColor(0xFFF2F6FF);
        heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView wave = label("▥");
        wave.setTextSize(17f);
        wave.setTextColor(colorA());
        wave.setGravity(Gravity.CENTER);
        heading.addView(wave, new LinearLayout.LayoutParams(dp(28), dp(26)));
        TextView close = label("×");
        close.setTextSize(22f);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Tutup kontrol volume");
        close.setOnClickListener(v -> closeVolumePanel());
        heading.addView(close, new LinearLayout.LayoutParams(dp(30), dp(28)));
        column.addView(heading);

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setPadding(0, dp(7), 0, 0);
        TextView minus = label("−");
        minus.setTextSize(21f);
        minus.setGravity(Gravity.CENTER);
        minus.setOnClickListener(v -> adjust(AudioManager.ADJUST_LOWER));
        controls.addView(minus, new LinearLayout.LayoutParams(dp(30), dp(38)));
        volumeSeek = new SeekBar(this);
        volumeSeek.setMax(Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)));
        volumeSeek.setProgress(audio.getStreamVolume(AudioManager.STREAM_MUSIC));
        volumeSeek.setProgressTintList(android.content.res.ColorStateList.valueOf(colorA()));
        volumeSeek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x665B6A80));
        volumeSeek.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFFF3F7FF));
        controls.addView(volumeSeek, new LinearLayout.LayoutParams(0, dp(38), 1f));
        TextView plus = label("+");
        plus.setTextSize(20f);
        plus.setGravity(Gravity.CENTER);
        plus.setOnClickListener(v -> adjust(AudioManager.ADJUST_RAISE));
        controls.addView(plus, new LinearLayout.LayoutParams(dp(30), dp(38)));
        muteIcon = new KxIconView(this, streamMuted() ? "volmute" : "vol", 0xFFF3F7FF);
        FrameLayout mute = new FrameLayout(this);
        mute.setBackground(dockButtonBackground());
        mute.addView(muteIcon, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        mute.setContentDescription("Mute atau nyalakan suara");
        mute.setOnClickListener(v -> toggleMute());
        LinearLayout.LayoutParams muteLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        muteLp.leftMargin = dp(5);
        controls.addView(mute, muteLp);
        column.addView(controls);

        volumeValue = label("");
        volumeValue.setTextSize(10f);
        volumeValue.setTextColor(0xFFB9C7D9);
        volumeValue.setGravity(Gravity.END);
        column.addView(volumeValue);

        // The expanded panel has one clear action into the full music player.
        // Playback on the vinyl remains play/pause; this button opens the dedicated player UI.
        FrameLayout openMusic = new FrameLayout(this);
        GradientDrawable musicBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{KxUi.mix(colorA(), 0xFF0A1830, 0.28f), 0xFF0B1528});
        musicBg.setCornerRadius(dp(11));
        musicBg.setStroke(Math.max(1, dp(1)), KxUi.alpha(colorA(), 0.92f));
        openMusic.setBackground(musicBg);
        openMusic.setElevation(dp(3));
        LinearLayout musicAction = new LinearLayout(this);
        musicAction.setGravity(Gravity.CENTER);
        musicAction.setOrientation(LinearLayout.HORIZONTAL);
        KxIconView musicIcon = new KxIconView(this, "music", 0xFFF2F7FF);
        musicAction.addView(musicIcon, new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView musicText = label("BUKA PANEL MUSIK");
        musicText.setTextSize(11f);
        musicText.setTextColor(0xFFF2F7FF);
        LinearLayout.LayoutParams musicTextLp = new LinearLayout.LayoutParams(-2, -2);
        musicTextLp.leftMargin = dp(8);
        musicAction.addView(musicText, musicTextLp);
        openMusic.addView(musicAction, new FrameLayout.LayoutParams(-1, -1));
        openMusic.setContentDescription("Buka panel pemutar musik KeeyX");
        openMusic.setOnClickListener(v -> {
            KxHaptics.tick(v);
            closeVolumePanel();
            launchMusicPanel();
        });
        LinearLayout.LayoutParams musicActionLp = new LinearLayout.LayoutParams(-1, dp(38));
        musicActionLp.topMargin = dp(9);
        column.addView(openMusic, musicActionLp);
        volumeMusicButton = openMusic;

        volumeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seek, int value, boolean fromUser) {
                if (fromUser && audio != null) {
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0);
                    refreshVolumeLabels();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seek) { }
            @Override public void onStopTrackingTouch(SeekBar seek) { }
        });
        frame.addView(column, new FrameLayout.LayoutParams(-1, -2));
        frame.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                closeVolumePanel();
                return true;
            }
            return false;
        });
        volumePanel = frame;
        int width = Math.max(dp(160), Math.min(dp(276), screenWidth() - dp(16)));
        int height = dp(162);
        volumePanelLp = new WindowManager.LayoutParams(width, height,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT);
        volumePanelLp.gravity = Gravity.TOP | Gravity.START;
        int maxX = Math.max(0, screenWidth() - width - dp(8));
        volumePanelLp.x = Math.min(maxX, Math.max(0, lp.x + dockWidth() / 2 - width / 2));
        int above = lp.y - height - dp(10);
        volumePanelLp.y = above > dp(8) ? above : Math.min(screenHeight() - height - dp(8), lp.y + sizePx() + dp(10));
        try {
            wm.addView(volumePanel, volumePanelLp);
            open = true;
            updateVolumePanel();
        } catch (RuntimeException denied) {
            volumePanel = null;
            volumePanelLp = null;
            open = false;
        }
    }

    private GradientDrawable dockButtonBackground() {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(KxUi.alpha(colorA(), 0.18f));
        bg.setStroke(Math.max(1, dp(1)), KxUi.alpha(colorA(), 0.8f));
        return bg;
    }

    private void updateVolumePanel() {
        if (volumePanel == null || audio == null) return;
        int max = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        int current = Math.max(0, audio.getStreamVolume(AudioManager.STREAM_MUSIC));
        if (volumeSeek != null) {
            volumeSeek.setMax(max);
            volumeSeek.setProgress(current);
        }
        if (muteIcon != null) muteIcon.setIcon(streamMuted() ? "volmute" : "vol");
        refreshVolumeLabels();
    }

    private void refreshVolumeLabels() {
        if (volumeValue == null || audio == null) return;
        int max = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        int current = Math.max(0, audio.getStreamVolume(AudioManager.STREAM_MUSIC));
        volumeValue.setText(streamMuted() ? "Muted" : Math.round(current * 100f / max) + "%");
    }

    private void closeVolumePanel() {
        if (volumePanel != null) {
            try { if (volumePanel.getParent() != null) wm.removeView(volumePanel); }
            catch (RuntimeException ignored) { }
        }
        volumePanel = null;
        volumePanelLp = null;
        volumeSeek = null;
        muteIcon = null;
        volumeValue = null;
        volumeMusicButton = null;
        open = false;
    }

    private GradientDrawable volumePanelBackground() {
        int style = Math.max(0, Math.min(3, prefs == null ? 0 : prefs.getInt("panel_style", 0)));
        int accent = colorA();
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(style == 3 ? 8 : 14));
        switch (style) {
            case 1: // Glass
                bg.setOrientation(GradientDrawable.Orientation.TL_BR);
                bg.setColors(new int[]{0xCC24364D, 0xC90D1728});
                bg.setStroke(Math.max(1, dp(1)), KxUi.alpha(0xFFDDEBFF, 0.46f));
                break;
            case 2: // Neon Frame
                bg.setOrientation(GradientDrawable.Orientation.TL_BR);
                bg.setColors(new int[]{0xF51A2B46, 0xF5071020});
                bg.setStroke(dp(2), KxUi.alpha(accent, 0.98f));
                break;
            case 3: // Minimal
                bg.setColor(0xF5101724);
                bg.setStroke(Math.max(1, dp(1)), 0x995E7898);
                break;
            default: // Modern
                bg.setOrientation(GradientDrawable.Orientation.TL_BR);
                bg.setColors(new int[]{0xF51B3150, 0xF5091426});
                bg.setStroke(Math.max(1, dp(1)), KxUi.alpha(accent, 0.86f));
                break;
        }
        return bg;
    }

    private void applyVolumePanelStyle() {
        if (volumePanel == null) return;
        volumePanel.setBackground(volumePanelBackground());
        int opacity = Math.max(40, Math.min(100, prefs == null ? 96 : prefs.getInt("panel_opacity", 96)));
        volumePanel.setAlpha(opacity / 100f);
        if (volumeMusicButton != null) {
            int accent = colorA();
            GradientDrawable buttonBg = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{KxUi.mix(accent, 0xFF0A1830, 0.28f), 0xFF0B1528});
            buttonBg.setCornerRadius(dp(11));
            buttonBg.setStroke(Math.max(1, dp(1)), KxUi.alpha(accent, 0.92f));
            volumeMusicButton.setBackground(buttonBg);
        }
    }

    // ---------- bar volume sendiri (tidak bisa disentuh, jadi tidak menghalangi layar di bawahnya) ----------
    private VolumeBar bar;
    private WindowManager.LayoutParams barLp;
    private final Runnable hideBar = new Runnable() { public void run() { removeBar(); } };

    private void showBar() {
        try {
            int s = sizePx(), w = dp(34), height = dp(170), space = dp(10);
            int shown = s;
            if (bar == null) {
                bar = new VolumeBar(this);
                barLp = new WindowManager.LayoutParams(w, height,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                        PixelFormat.TRANSLUCENT);
                barLp.gravity = Gravity.TOP | Gravity.START;
                barLp.alpha = 0.8f; // Android 12+: di atas 0.8, sentuhan di bawah jendela ini diblokir
            }
            barLp.x = rightSide() ? screenWidth() - shown - space - w : shown + space;
            barLp.y = Math.min(Math.max(0, lp.y + (stackHeight() - height) / 2), Math.max(0, screenHeight() - height));
            bar.level = MusicPlaybackService.getVolumePercent(this) / 100f;
            bar.color = colorA();
            bar.invalidate();
            if (bar.getParent() == null) wm.addView(bar, barLp);
            else wm.updateViewLayout(bar, barLp);
            h.removeCallbacks(hideBar);
            h.postDelayed(hideBar, 2000);
        } catch (Throwable t) {}
    }

    private void removeBar() {
        h.removeCallbacks(hideBar);
        try { if (bar != null && bar.getParent() != null) wm.removeViewImmediate(bar); } catch (Throwable t) {}
    }

    private static class VolumeBar extends View {
        float level;
        int color;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        VolumeBar(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = w / 2f;
            Path clip = new Path();
            clip.addRoundRect(new RectF(0, 0, w, h), r, r, Path.Direction.CW);
            c.clipPath(clip);
            p.setColor(0xF0202024);
            c.drawRect(0, 0, w, h, p);
            p.setColor(color);
            c.drawRect(0, h * (1f - level), w, h, p);
            p.setColor(Color.WHITE);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(w * 0.34f);
            p.setShadowLayer(4f, 0f, 1f, 0xCC000000);
            c.drawText(Math.round(level * 100) + "%", w / 2f, w * 0.8f, p);
            p.clearShadowLayer();
        }
    }

    // ---------- ukuran & posisi ----------
    private int sizePx() {
        // Fine-grained user setting in dp; retain existing saved sizes from earlier versions.
        int size = prefs == null ? 48 : prefs.getInt("size", 48);
        return dp(Math.max(32, Math.min(80, size)));
    }
    /** Persentase dock yang tetap terlihat saat menempel di tepi layar. */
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

    private int targetX() {
        int w = screenWidth();
        return rightSide() ? Math.max(0, w - dockWidth()) : 0;
    }

    private int stackHeight() {
        return sizePx() + dp(10);
    }

    private String orientationPositionKey() {
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE
                ? "y_ratio_landscape" : "y_ratio_portrait";
    }

    private float savedYRatio() {
        String key = orientationPositionKey();
        if (prefs.contains(key)) return prefs.getFloat(key, 0.72f);
        // Migrate the old shared position once, then keep portrait and landscape independent.
        return prefs.getFloat("y_ratio", 0.72f);
    }

    private int initialY() {
        if (!prefs.getBoolean("remember_position", true))
            return Math.max(dp(8), Math.round(screenHeight() * 0.72f));
        float ratio = savedYRatio();
        if (ratio >= 0f) return yFromRatio(ratio);
        return Math.max(0, prefs.getInt("y", Math.round(screenHeight() * 0.72f)));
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
        if (!ready || root == null) return;
        root.setVisibility(prefs.getBoolean("visible", true) ? View.VISIBLE : View.GONE);
        int width = screenWidth(), height = screenHeight();
        if (width != lastWidth || height != lastHeight) {
            lp.x = targetX();
            lp.y = prefs.getBoolean("remember_position", true)
                    ? yFromRatio(savedYRatio()) : initialY();
            lastWidth = width;
            lastHeight = height;
        }
        int s = sizePx();
        int gap = dp(dockGap());
        int opacity = Math.max(20, Math.min(100, prefs.getInt("opacity", 80)));
        int hidden = Math.round(dockWidth() * (1f - show()));
        root.setAlpha(opacity / 100f);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setPadding(dp(5), dp(5), dp(5), dp(5));
        root.setBackgroundColor(0x00000000);

        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(s, s);
        up.setLayoutParams(iconLp);
        LinearLayout.LayoutParams vinylLp = new LinearLayout.LayoutParams(s, s);
        vinylLp.leftMargin = expanded ? gap : 0;
        ball.setLayoutParams(vinylLp);
        LinearLayout.LayoutParams musicLp = new LinearLayout.LayoutParams(s, s);
        down.setLayoutParams(musicLp);
        up.setVisibility(expanded ? View.VISIBLE : View.GONE);
        down.setVisibility(expanded ? View.VISIBLE : View.GONE);
        ball.setVisibility(View.VISIBLE);
        up.setAlpha(expanded ? 1f : 0f);
        down.setAlpha(expanded ? 1f : 0f);
        ball.setContentDescription(expanded
                ? "KeeyX vinyl. Ketuk untuk putar atau jeda, tahan untuk membuka pemutar musik"
                : "KeeyX floating control. Ketuk untuk menampilkan semua kontrol, tahan untuk membuka pemutar musik, geser untuk memindahkan");
        setDockButtonStyle(up);
        setDockButtonStyle(down);
        ball.setAccent(colorA());
        ball.setModel(getSharedPreferences(KxMusicOverlay.POS, MODE_PRIVATE)
                .getString(KxMusicModelView.PREF_KEY, "vinyl"));
        updateMusicDock();

        // Recompute edge offset and clamp on every orientation/size change. This keeps the
        // dock reachable on narrow portrait screens and prevents it drifting off landscape bounds.
        int maxX = Math.max(0, screenWidth() - dockWidth());
        int edgeX = rightSide() ? maxX : 0;
        lp.x = rightSide() ? edgeX + hidden : edgeX - hidden;
        lp.x = Math.max(-dockWidth() + dp(12), Math.min(screenWidth() - dp(12), lp.x));
        lp.y = Math.min(Math.max(0, lp.y), Math.max(0, screenHeight() - stackHeight()));
        if (root.isAttachedToWindow()) {
            try { wm.updateViewLayout(root, lp); } catch (RuntimeException ignored) { }
        }
    }

    private void setDockButtonStyle(FrameLayout button) {
        int accent = colorA();
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{KxUi.mix(accent, 0xFF14213A, 0.50f), 0xFF080E18});
        bg.setShape(GradientDrawable.OVAL);
        bg.setStroke(Math.max(1, dp(1)), KxUi.alpha(accent, 0.78f));
        button.setBackground(bg);
        button.setElevation(dp(5));
        if (button.getChildAt(0) instanceof KxIconView)
            ((KxIconView) button.getChildAt(0)).setColor(0xFFF1F6FF);
    }

    private void setOpen(boolean o) {
        open = o;
        if (!o) closeVolumePanel();
    }

    private void setDockExpanded(boolean value) {
        boolean canExpand = prefs != null && prefs.getBoolean("tap_to_expand", false);
        boolean target = canExpand ? value : true;
        if (expanded == target) return;
        expanded = target;
        applyStyle();
        if (root != null) {
            root.animate().cancel();
            root.setScaleX(target ? 0.96f : 1f);
            root.setScaleY(target ? 0.96f : 1f);
            root.animate().scaleX(1f).scaleY(1f).setDuration(animMs(150)).start();
        }
    }

    // Skala animasi sistem (Opsi pengembang): 0 = animasi mati, ikut juga di sini seperti popup musik
    private float animScale() {
        try { return Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f); }
        catch (Throwable t) { return 1f; }
    }

    private long animMs(long ms) { return (long) (ms * animScale()); }

    private void armCollapse() {
        // The expanded slider is deliberately persistent until the user closes it.
        h.removeCallbacks(collapse);
    }

    /** Kontrol gabungan: ketuk membuka volume, tahan membuka player, geser memindahkan tombol. */
    private void launchMusicPanel() {
        setOpen(false);
        // Open the dedicated player Activity directly. Launching the package's launcher
        // Intent first would bring MainActivity/game UI to the foreground before music.
        Intent launch = new Intent().setClassName(this,
                MusicDockLaunchPolicy.targetActivityClassName());
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try { startActivity(launch); } catch (RuntimeException ignored) { }
    }

    private final class CombinedTouch implements View.OnTouchListener {
        private float sx, sy;
        private int px, py;
        private boolean moved, held;
        private final Runnable longPress = new Runnable() {
            @Override public void run() {
                if (moved || held || !ready) return;
                held = true;
                KxHaptics.tick(ball);
                launchMusicPanel();
            }
        };

        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    sx = e.getRawX();
                    sy = e.getRawY();
                    px = lp.x;
                    py = lp.y;
                    moved = false;
                    held = false;
                    v.animate().cancel();
                    v.animate().scaleX(0.86f).scaleY(0.86f).alpha(0.85f)
                            .setStartDelay(0).setDuration(animMs(90)).start();
                    h.removeCallbacks(collapse);
                    h.removeCallbacks(longPress);
                    h.postDelayed(longPress, Math.max(450L, android.view.ViewConfiguration.getLongPressTimeout()));
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - sx;
                    float dy = e.getRawY() - sy;
                    if (!moved && !held && Math.abs(dx) + Math.abs(dy) > dp(10)) {
                        moved = true;
                        h.removeCallbacks(longPress);
                    }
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
                    h.removeCallbacks(longPress);
                    v.animate().cancel();
                    v.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(0)
                            .setDuration(animMs(180))
                            .setInterpolator(new OvershootInterpolator(2.5f)).start();
                    if (moved) snap();
                    else if (!held && e.getActionMasked() == MotionEvent.ACTION_UP) {
                        KxHaptics.tick(v);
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
        String side = (lp.x + dockWidth() / 2 < w / 2) ? "left" : "right";
        if (prefs.getBoolean("remember_position", true)) {
            prefs.edit().putString("side", side)
                    .putFloat(orientationPositionKey(), currentYRatio())
                    .putFloat("y_ratio", currentYRatio())
                    .putInt("y", lp.y).apply();
        }
        int hidden = Math.round(dockWidth() * (1f - show()));
        int from = lp.x;
        int to = "right".equals(side) ? targetX() + hidden : targetX() - hidden;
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
        removeBar();
        closeVolumePanel();
        h.removeCallbacksAndMessages(null);
        if (ready) {
            prefs.unregisterOnSharedPreferenceChangeListener(listener);
            getSharedPreferences(KxMusicOverlay.POS, MODE_PRIVATE)
                    .unregisterOnSharedPreferenceChangeListener(musicModelListener);
            MusicPlaybackService.removePlaybackStateListener(playbackDockSync);
            if (root.isAttachedToWindow()) wm.removeView(root);
            ready = false;
        }
        super.onDestroy();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
