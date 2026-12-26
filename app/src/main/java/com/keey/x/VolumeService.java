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
import android.content.res.ColorStateList;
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
import android.view.ViewConfiguration;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Kontrol musik/volume vertikal di tepi layar: + / ikon musik / −.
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
    private LinearLayout root;
    private View ball;
    private TextView up, down, musicGlyph;
    private TextView musicButton, muteButton, closeButton;
    private LinearLayout controlRow, actionRow;
    private VolumeMeterView volumeMeter;
    private SeekBar volumeSlider;
    private int lastAudibleVolume = -1;
    private WindowManager.LayoutParams lp;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable collapse = new Runnable() { public void run() { setOpen(false); } };
    private final Runnable hideVolumeMeter = new Runnable() {
        @Override public void run() {
            if (volumeMeter == null || volumeMeter.getVisibility() != View.VISIBLE) return;
            volumeMeter.animate().cancel();
            volumeMeter.animate().alpha(0f).setDuration(animMs(180)).withEndAction(() -> {
                if (volumeMeter != null) volumeMeter.setVisibility(View.GONE);
            }).start();
        }
    };
    private boolean open = false;
    private boolean ready = false;
    private static volatile boolean accessibilitySuppressed = false;
    private int lastWidth = 0, lastHeight = 0;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener =
            new SharedPreferences.OnSharedPreferenceChangeListener() {
                public void onSharedPreferenceChanged(SharedPreferences p, String k) {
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

    /** Apply optional dialog suppression without overriding the user's visibility preference. */
    static void setAccessibilitySuppressed(boolean suppressed) {
        accessibilitySuppressed = suppressed;
        VolumeService current = instance;
        if (current != null && current.ready) current.applyStyle();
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

        // The center music glyph remains the primary trigger and follows the active accent.
        // A temporary visual meter sits inside the orb, so it never changes overlay geometry.
        android.widget.FrameLayout orb = new android.widget.FrameLayout(this);
        ball = orb;
        ball.setClickable(true);
        ball.setContentDescription("Kontrol musik KeeyX: ketuk untuk menampilkan volume, ketuk dua kali untuk membuka panel musik, geser untuk memindahkan tombol");
        musicGlyph = label("♫");
        musicGlyph.setTextColor(colorA());
        musicGlyph.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        musicGlyph.setGravity(Gravity.CENTER);
        musicGlyph.setContentDescription("Ikon musik KeeyX");
        orb.addView(musicGlyph, new android.widget.FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        volumeMeter = new VolumeMeterView(this);
        volumeMeter.setContentDescription("Indikator level volume media");
        volumeMeter.setAccent(colorA());
        volumeMeter.setVisibility(View.GONE);
        android.widget.FrameLayout.LayoutParams meterLp =
                new android.widget.FrameLayout.LayoutParams(
                        Math.max(dp(28), Math.round(controlSizePx() * 0.58f)), dp(4),
                        Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        meterLp.bottomMargin = Math.max(dp(7), Math.round(controlSizePx() * 0.13f));
        orb.addView(volumeMeter, meterLp);
        ball.setOnClickListener(v -> setOpen(!open));
        ball.setOnTouchListener(new CombinedTouch());

        up = label("+");
        down = label("−");
        up.setContentDescription("Naikkan volume media");
        down.setContentDescription("Turunkan volume media");
        up.setGravity(Gravity.CENTER);
        down.setGravity(Gravity.CENTER);
        up.setOnTouchListener(new Touch(true, new Runnable() {
            @Override public void run() { adjust(AudioManager.ADJUST_RAISE); }
        }));
        down.setOnTouchListener(new Touch(true, new Runnable() {
            @Override public void run() { adjust(AudioManager.ADJUST_LOWER); }
        }));

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(up);
        root.addView(ball);
        root.addView(down);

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
        applyStyle();
        prefs.registerOnSharedPreferenceChangeListener(listener);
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
        float s = controlSizePx(), r = s / 2f, q = s * 0.1f;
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

    /** Sinkronkan slider ke stream media tanpa menampilkan rasio angka. */
    private void updateVolumeSlider() {
        if (volumeSlider == null) return;
        int max = audio == null ? 1 : Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        int current = audio == null ? 0 : Math.max(0, audio.getStreamVolume(AudioManager.STREAM_MUSIC));
        if (current > 0) lastAudibleVolume = current;
        int safeCurrent = Math.min(max, current);
        volumeSlider.setMax(max);
        volumeSlider.setProgress(safeCurrent);
        int accent = colorA();
        volumeSlider.setProgressTintList(ColorStateList.valueOf(accent));
        volumeSlider.setThumbTintList(ColorStateList.valueOf(accent));
        volumeSlider.setProgressBackgroundTintList(ColorStateList.valueOf(KxUi.mix(accent, 0xFF0B1220, 0.76f)));
    }

    private void updateMuteAppearance() {
        if (muteButton == null) return;
        boolean muted = audio == null || audio.getStreamVolume(AudioManager.STREAM_MUSIC) <= 0;
        muteButton.setText(muted ? "×" : "◖))");
        muteButton.setTextColor(muted ? 0xFFFF8A8A : textColor());
        muteButton.setContentDescription(muted ? "Nyalakan suara media" : "Bisukan audio media");
    }

    private void toggleMute() {
        if (audio == null) return;
        int current = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        if (current > 0) {
            lastAudibleVolume = current;
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
        } else {
            int restore = lastAudibleVolume > 0 ? lastAudibleVolume : Math.max(1, max / 2);
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.min(max, restore), 0);
        }
        updateVolumeSlider();
        updateMuteAppearance();
    }

    private void adjust(int dir) {
        // Floating +/- controls Android's shared media stream, just like hardware keys.
        if (audio != null) audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0);
        updateVolumeSlider();
        updateMuteAppearance();
        showVolumeMeter();
        armCollapse();
    }

    /** Show the current Android media-stream level as a temporary bar, never as text. */
    private void showVolumeMeter() {
        if (!ready || volumeMeter == null || audio == null) return;
        int max = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        int current = Math.max(0, audio.getStreamVolume(AudioManager.STREAM_MUSIC));
        boolean alreadyVisible = volumeMeter.getVisibility() == View.VISIBLE;
        volumeMeter.setLevel(current, max);
        volumeMeter.setAccent(colorA());
        h.removeCallbacks(hideVolumeMeter);
        volumeMeter.animate().cancel();
        if (!alreadyVisible) {
            volumeMeter.setAlpha(0f);
            volumeMeter.setVisibility(View.VISIBLE);
            volumeMeter.animate().alpha(1f).setStartDelay(0).setDuration(animMs(140)).start();
        } else {
            volumeMeter.setAlpha(1f);
        }
        h.postDelayed(hideVolumeMeter, 1800L);
    }

    /** Rounded, artwork-accented progress bar embedded in the floating music button. */
    private final class VolumeMeterView extends View {
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bounds = new RectF();
        private float level = 0f;
        private int accent = DEF_C1;

        VolumeMeterView(Context context) { super(context); }

        void setLevel(int current, int max) {
            level = max <= 0 ? 0f : Math.max(0f, Math.min(1f, current / (float) max));
            invalidate();
        }

        void setAccent(int color) {
            accent = color;
            fillPaint.setColor(accent);
            trackPaint.setColor(KxUi.mix(accent, 0xFF0B1220, 0.78f));
            trackPaint.setAlpha(210);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth();
            float height = getHeight();
            if (width <= 0f || height <= 0f) return;
            float radius = height * 0.5f;
            bounds.set(0f, 0f, width, height);
            canvas.drawRoundRect(bounds, radius, radius, trackPaint);
            float filled = width * level;
            if (filled > 0f) {
                bounds.set(0f, 0f, Math.max(height, filled), height);
                canvas.drawRoundRect(bounds, radius, radius, fillPaint);
            }
        }
    }

    // ---------- ukuran & posisi ----------
    private int sizePx() { return Math.max(dp(16), dp(Math.max(32, Math.min(96, prefs.getInt("size", 48))))); }

    /**
     * Keep the expanded controls inside the actual display width. On narrow portrait
     * devices the preferred button size yields gracefully to a readable slider track.
     */
    private int controlSizePx() { return sizePx(); }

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

    private int targetX() {
        int s = controlSizePx();
        int w = screenWidth();
        return rightSide() ? Math.max(0, w - s) : 0;
    }

    private boolean portraitLayout() { return screenHeight() >= screenWidth(); }

    private boolean controlsExpanded() { return open || !prefs.getBoolean("bubble", true); }

    private int stackHeight() {
        int s = controlSizePx(), gap = dp(Math.max(4, Math.min(24, prefs.getInt("gap", 12))));
        return portraitLayout() && controlsExpanded() ? s * 3 + gap * 2 : s;
    }

    private int expandedWidth() {
        int s = controlSizePx(), gap = dp(Math.max(4, Math.min(24, prefs.getInt("gap", 12))));
        return !portraitLayout() && controlsExpanded() ? s * 3 + gap * 2 : s;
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
        root.setVisibility(prefs.getBoolean("visible", true) && !accessibilitySuppressed ? View.VISIBLE : View.GONE);
        int width = screenWidth(), height = screenHeight();
        if (width != lastWidth || height != lastHeight) {
            lp.x = rightSide() ? Math.max(0, width - expandedWidth()) : 0;
            lp.y = yFromRatio(prefs.getFloat("y_ratio", 0.5f));
            lastWidth = width;
            lastHeight = height;
        }

        int s = controlSizePx();
        int gap = dp(Math.max(4, Math.min(24, prefs.getInt("gap", 12))));
        int hidden = Math.round(s * (1f - show()));
        boolean expanded = controlsExpanded();
        boolean portrait = portraitLayout();

        root.setAlpha((100 - prefs.getInt("transp", 0)) / 100f);
        ball.setBackground(withLogo(skin(0), s, hidden, 0.95f));
        up.setBackground(skin(1));
        down.setBackground(skin(2));
        up.setTextColor(Color.WHITE);
        down.setTextColor(Color.WHITE);
        up.setGravity(Gravity.CENTER);
        down.setGravity(Gravity.CENTER);
        up.setTextSize(TypedValue.COMPLEX_UNIT_PX, s * 0.48f);
        down.setTextSize(TypedValue.COMPLEX_UNIT_PX, s * 0.48f);
        // Music glyph follows the active artwork/theme accent; the glyph is not forced white.
        musicGlyph.setTextColor(colorA());
        musicGlyph.setTextSize(TypedValue.COMPLEX_UNIT_PX, s * 0.46f);
        musicGlyph.setGravity(Gravity.CENTER);
        if (volumeMeter != null) {
            volumeMeter.setAccent(colorA());
            android.widget.FrameLayout.LayoutParams meterLp =
                    (android.widget.FrameLayout.LayoutParams) volumeMeter.getLayoutParams();
            meterLp.width = Math.max(dp(28), Math.round(s * 0.58f));
            meterLp.height = dp(4);
            meterLp.bottomMargin = Math.max(dp(7), Math.round(s * 0.13f));
            volumeMeter.setLayoutParams(meterLp);
        }

        root.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        root.setGravity(portrait ? Gravity.CENTER_HORIZONTAL : Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams upLp = new LinearLayout.LayoutParams(s, s);
        LinearLayout.LayoutParams ballLp = new LinearLayout.LayoutParams(s, s);
        LinearLayout.LayoutParams downLp = new LinearLayout.LayoutParams(s, s);
        if (portrait) {
            upLp.bottomMargin = gap;
            downLp.topMargin = gap;
        } else {
            upLp.rightMargin = gap;
            downLp.leftMargin = gap;
        }
        up.setLayoutParams(upLp);
        ball.setLayoutParams(ballLp);
        down.setLayoutParams(downLp);
        up.setVisibility(expanded ? View.VISIBLE : View.GONE);
        down.setVisibility(expanded ? View.VISIBLE : View.GONE);
        ball.setVisibility(View.VISIBLE);
        // root is attached to WindowManager, so only WindowManager.LayoutParams may size it.
        lp.width = expandedWidth();
        lp.height = stackHeight();
        boolean expandedNow = controlsExpanded();
        lp.x = rightSide()
                ? Math.max(0, screenWidth() - expandedWidth() + (expandedNow ? 0 : hidden))
                : (expandedNow ? 0 : -hidden);
        lp.y = Math.min(Math.max(0, lp.y), Math.max(0, screenHeight() - stackHeight()));
        if (root.isAttachedToWindow()) wm.updateViewLayout(root, lp);
    }

    private void setOpen(boolean o) {
        open = o;
        applyStyle();
        if (controlsExpanded()) {
            View[] items = {up, down};
            for (int i = 0; i < items.length; i++) {
                View item = items[i];
                if (item.getVisibility() != View.VISIBLE) continue;
                item.setAlpha(0f);
                item.setScaleX(0.88f);
                item.setScaleY(0.88f);
                item.animate().alpha(1f).scaleX(1f).scaleY(1f)
                        .setStartDelay((long) (i * 45L * animScale())).setDuration(animMs(180))
                        .setInterpolator(new OvershootInterpolator(1.15f)).start();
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

    /** Single tap toggles volume controls; double tap opens the music panel; drag repositions. */
    private long lastTapAt = 0L;
    private final Runnable delayedSingleTap = () -> {
        if (!ready || ball == null) return;
        ball.performClick();
    };

    private final class CombinedTouch implements View.OnTouchListener {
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
                    v.animate().scaleX(0.92f).scaleY(0.92f).alpha(0.88f)
                            .setStartDelay(0).setDuration(animMs(80)).start();
                    h.removeCallbacks(collapse);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - sx;
                    float dy = e.getRawY() - sy;
                    if (!moved && Math.abs(dx) + Math.abs(dy) > dp(10)) {
                        moved = true;
                        lastTapAt = 0L;
                        h.removeCallbacks(delayedSingleTap);
                    }
                    if (moved) {
                        h.removeCallbacks(delayedSingleTap);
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
                            .setDuration(animMs(160))
                            .setInterpolator(new OvershootInterpolator(1.6f)).start();
                    if (moved) {
                        h.removeCallbacks(delayedSingleTap);
                        snap();
                    } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                        long now = android.os.SystemClock.uptimeMillis();
                        if (now - lastTapAt <= ViewConfiguration.getDoubleTapTimeout()) {
                            h.removeCallbacks(delayedSingleTap);
                            lastTapAt = 0L;
                            KxHaptics.tick(v);
                            openMusicOverlay();
                        } else {
                            lastTapAt = now;
                            h.postDelayed(delayedSingleTap, ViewConfiguration.getDoubleTapTimeout());
                        }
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
        boolean expanded = controlsExpanded();
        String side = (lp.x + (expanded ? expandedWidth() : controlSizePx()) / 2 < w / 2) ? "left" : "right";
        prefs.edit().putString("side", side).putFloat("y_ratio", currentYRatio()).putInt("y", lp.y).apply();
        // Pertahankan persentase tombol yang terlihat setelah drag.
        int hidden = Math.round(controlSizePx() * (1f - show()));
        int from = lp.x;
        int to = expanded
                ? ("right".equals(side) ? Math.max(0, w - expandedWidth()) : 0)
                : ("right".equals(side) ? targetX() + hidden : targetX() - hidden);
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
