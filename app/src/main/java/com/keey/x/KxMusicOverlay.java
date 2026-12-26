package com.keey.x;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Overlay musik seperti index.html (#btnMusic + #muPanel), ditambah sampul album dan lirik.
 *
 * Tombol: piringan di tepi layar (bisa digeser bebas ke mana saja). Saat lagu punya sampul album,
 * artwork tampil pada label tengah piringan vinyl yang berputar. Panel: "KeeyX Musik", sampul + judul + artis, lirik,
 * bilah waktu, ⏮ ▶ ⏭ ⏹ mode, volume, Playlist (cari, Timer, daftar lagu, Tambah lagu dari HP, Kosongkan).
 * Lanskap: playlist di kolom kanan. Logo klub samar di pojok panel (VIP, seperti index).
 * Tetap di dalam jendela aplikasi (tanpa izin overlay sistem).
 */
public final class KxMusicOverlay {
    private static final String PREF = "keeyx_native_music";
    static final String POS = "kx_mu_pos";

    public interface Host {
        void addSongs();
    }

    private final Activity a;
    private final Host host;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final float den;
    private Disc disc;
    private LinearLayout dockRoot;
    private FrameLayout dockVolumeButton, dockMusicButton, inlineDockPanel;
    private View inlineDockCard;
    private Disc panelDisc;
    private KxCassetteView panelCassette;
    private KxMusicModelView playerModelView;
    private RingSeekView ringSeek;
    private KxCassetteView centerCassetteView;
    private FrameLayout playerArtStage;
    private TextView playerModelButton;
    private String activeTab = "playlist";
    private final java.util.HashMap<String, Boolean> favoriteState = new java.util.HashMap<>();
    private FrameLayout scrim;
    private boolean open;
    private boolean standalone;
    private boolean compactPanel;
    private Runnable onClose; // panel dibuka dari luar aplikasi
    private KxUi ui;

    // panel
    private ImageView art;
    private ImageView panelWallpaper;
    private View panelWallpaperShade;
    private Bitmap panelWallpaperArt;
    private TextView title, artist, lyrPrev, lyrCur, lyrNext, lyrPlain, tCur, tDur, count, timerBtn;
    private KxIconView muteIcon;
    private FrameLayout muteButton;

    /** Ikon dan tombol volume mengikuti warna artwork aktif; merah tetap menandai kondisi bisu. */
    private void syncMute() {
        if (muteIcon == null) return;
        boolean m = MusicPlaybackService.isMuted(a);
        int color = m ? 0xFFFF8A8A : artworkAccent;
        muteIcon.setIcon(m ? "volmute" : "vol");
        muteIcon.setColor(color);
        if (muteButton != null) {
            muteButton.setContentDescription(m ? "Suarakan musik" : "Bisukan musik");
            if (ui != null) muteButton.setBackground(ui.rect(KxUi.alpha(color, 0.12f), 10,
                    KxUi.alpha(color, 0.38f)));
        }
    }
    private KxIconView outIcon, batIcon;
    private TextView outLabel, outMeta, batLabel;
    private LinearLayout deviceBattery;
    private long outAt;
    private View playBtn, modeBtn; // tombol ikon putih (KxIconView di dalam)
    private ScrollView lyrPlainScroll;
    private SeekBar seek, vol;
    private LinearLayout list;
    private EditText search;
    private ScrollView playlistScroll;
    private String listKey = "", artKey = "";
    private String lastRenderedQueueSource = "";
    private boolean seeking;
    private int artworkAccent = 0xFF5AA2FF;
    // keyboard (cari lagu): panel naik ke atas keyboard, bagian atas dilipat supaya playlist tetap terlihat
    private FrameLayout cardView;
    private View lyricsSurface;
    private int lastPanelArtworkAccent;
    private View topPart;
    private View panelBody;
    private boolean panelLandscape;
    private int lastImeDecorHeight = -1, lastImeDecorWidth = -1;
    private boolean restorePanelAfterRotation;
    private String restorePanelQuery = "";
    private boolean restorePanelFocus, restorePanelIme;
    private int restorePanelScrollY;
    private int imeShown = -1;
    private ViewGroup installedDecor;
    private final View.OnLayoutChangeListener decorLayoutListener = (v, l, t, r, b, ol, ot, or, ob) -> {
        if (r - l != or - ol || b - t != ob - ot) {
            closeInlineDockPanel();
            place();
            // adjustResize changes the decor bounds when the keyboard opens/closes.
            // Keep the music panel alive and let checkIme resize it instead of closing it.
            if (open) v.post(this::checkIme);
        }
    };
    private SharedPreferences registeredPosPrefs;
    private SharedPreferences registeredVolumePrefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener volumeModeListener;

    private void observeVolumeMode() {
        if (registeredVolumePrefs != null) return;
        registeredVolumePrefs = a.getSharedPreferences(VolumeService.PREFS, 0);
        registeredVolumePrefs.registerOnSharedPreferenceChangeListener(volumeModeListener);
    }
    private boolean installed;
    private boolean active = true;
    private final android.view.ViewTreeObserver.OnGlobalLayoutListener imeWatch = this::checkIme;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!MusicOverlayUpdatePolicy.shouldRun(active, installed, open,
                    a.isFinishing() || a.isDestroyed())) return;
            try { update(); } catch (RuntimeException ignored) { }
            long delay = open ? 400L : (MusicPlaybackService.isPlaying() ? 1200L : 4000L);
            h.postDelayed(this, delay);
        }
    };

    private final Runnable playbackStateListener = this::refreshAfterPlaybackStateChanged;

    private void refreshAfterPlaybackStateChanged() {
        if (!MusicOverlayUpdatePolicy.shouldRun(active, installed, open,
                    a.isFinishing() || a.isDestroyed())) return;
        h.removeCallbacks(tick);
        h.post(tick);
    }

    /** UI polling hanya berjalan saat Activity terlihat; saat pindah aplikasi, bubble/service mengambil alih. */
    public void setActive(boolean value) {
        if (active == value) return;
        active = value;
        h.removeCallbacks(tick);
        if (active && (installed || open)) {
            MusicPlaybackService.addPlaybackStateListener(playbackStateListener);
            h.post(tick);
        } else {
            MusicPlaybackService.removePlaybackStateListener(playbackStateListener);
        }
    }



    public KxMusicOverlay(Activity a, Host host) {
        this.a = a;
        this.host = host;
        this.den = a.getResources().getDisplayMetrics().density;
        this.volumeModeListener = (sp, key) -> {
            if ("enabled".equals(key)) {
                if (VolumeService.wanted(this.a)) installPanelOnly();
                else install();
                return;
            }
            if ("panel_style".equals(key) || "panel_opacity".equals(key))
                h.post(this::applyInlineDockPanelStyle);
        };
    }

    private int dp(float v) { return Math.round(v * den); }

    private ViewGroup decor() { return (ViewGroup) a.getWindow().getDecorView(); }

    public View button() { return dockRoot; }

    /** Keep the full player panel installed while the single system overlay owns the visible button. */
    public void installPanelOnly() {
        closeInlineDockPanel();
        ViewGroup target = decor();
        if (installedDecor == target && disc == null) return;
        if (installedDecor != null) installedDecor.removeOnLayoutChangeListener(decorLayoutListener);
        if (dockRoot != null && dockRoot.getParent() instanceof ViewGroup) {
            ((ViewGroup) dockRoot.getParent()).removeView(dockRoot);
        }
        installedDecor = target;
        dockRoot = null;
        disc = null;
        dockVolumeButton = null;
        dockMusicButton = null;
        target.addOnLayoutChangeListener(decorLayoutListener);
        if (registeredPosPrefs == null) {
            registeredPosPrefs = a.getSharedPreferences(POS, 0);
            registeredPosPrefs.registerOnSharedPreferenceChangeListener(posListener);
        }
        observeVolumeMode();
        installed = true;
        h.removeCallbacks(tick);
        if (active) {
            MusicPlaybackService.addPlaybackStateListener(playbackStateListener);
            h.post(tick);
        }
    }

    /** index.html ⚙: "Pemutar musik" (off = dicopot) dan "Piringan musik" (hidden = disembunyikan sampai musik diputar). */
    public static boolean installed(android.content.Context c) { return !c.getSharedPreferences(POS, 0).getBoolean("off", false); }
    public static boolean discShown(android.content.Context c) { return !c.getSharedPreferences(POS, 0).getBoolean("hidden", false); }
    public static void setInstalled(android.content.Context c, boolean on) {
        c.getSharedPreferences(POS, 0).edit().putBoolean("off", !on).apply();
        KxMusicBubble.update(c);
    }
    public static void setDiscShown(android.content.Context c, boolean on) {
        c.getSharedPreferences(POS, 0).edit().putBoolean("hidden", !on).apply();
        KxMusicBubble.update(c);
    }

    private boolean discWanted() {
        SharedPreferences p = a.getSharedPreferences(POS, 0);
        if (p.getBoolean("off", false)) return false;
        if (p.getBoolean("hidden", false)) {
            // Sama dengan index.html: piringan dimunculkan kembali oleh pemutar yang benar-benar aktif.
            if (MusicPlaybackService.isPlaying()) { p.edit().putBoolean("hidden", false).apply(); return true; }
            return false;
        }
        return true;
    }

    /** Ukuran / bagian terlihat diubah di Pengaturan › Musik: langsung diterapkan. */
    private final SharedPreferences.OnSharedPreferenceChangeListener posListener = (sp, key) -> {
        if ("size".equals(key) || "show".equals(key) || "hidden".equals(key) || "off".equals(key)) h.post(this::place);
        if (KxMusicModelView.PREF_KEY.equals(key)) h.post(this::update);
        if (KxMusicModelView.PREF_KEY.equals(key) || "hidden".equals(key) || "off".equals(key)) refreshBubbleForSettings();
    };

    private void refreshBubbleForSettings() {
        KxMusicBubble.update(a);
    }

    // ================================================================== piringan

    public void install() {
        ViewGroup target = decor();
        if (dockRoot != null && dockRoot.getParent() == target) { place(); return; }
        if (installedDecor != null) installedDecor.removeOnLayoutChangeListener(decorLayoutListener);
        if (dockRoot != null && dockRoot.getParent() instanceof ViewGroup) {
            ((ViewGroup) dockRoot.getParent()).removeView(dockRoot);
        }
        installedDecor = target;

        // The in-app compact dock matches the system floating dock: volume / vinyl / music.
        dockRoot = new LinearLayout(a);
        dockRoot.setOrientation(LinearLayout.HORIZONTAL);
        dockRoot.setGravity(Gravity.CENTER_VERTICAL);
        dockRoot.setClipChildren(false);
        dockRoot.setClipToPadding(false);
        dockRoot.setBackgroundColor(Color.TRANSPARENT);

        dockVolumeButton = dockActionButton("vol", "Buka kontrol volume", this::toggleInlineDockPanel);
        disc = new Disc(a);
        disc.setElevation(dp(8));
        disc.setContentDescription("Vinyl KeeyX. Ketuk untuk putar atau jeda, tahan untuk membuka pemutar musik, geser untuk memindahkan dock.");
        dockMusicButton = dockActionButton("music", "Buka panel musik KeeyX", () -> {
            closeInlineDockPanel();
            showFullPlayer();
        });

        dockRoot.addView(dockVolumeButton, new LinearLayout.LayoutParams(dp(34), dp(34)));
        LinearLayout.LayoutParams vinylLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        vinylLp.leftMargin = dp(6);
        vinylLp.rightMargin = dp(6);
        dockRoot.addView(disc, vinylLp);
        dockRoot.addView(dockMusicButton, new LinearLayout.LayoutParams(dp(34), dp(34)));

        disc.setOnClickListener(v -> toggleDockPlayback());
        disc.setOnTouchListener(new DragTouch());
        target.addView(dockRoot, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        target.addOnLayoutChangeListener(decorLayoutListener);
        dockRoot.post(this::place);
        if (registeredPosPrefs == null) {
            registeredPosPrefs = a.getSharedPreferences(POS, 0);
            registeredPosPrefs.registerOnSharedPreferenceChangeListener(posListener);
        }
        observeVolumeMode();
        installed = true;
        h.removeCallbacks(tick);
        if (active) {
            MusicPlaybackService.addPlaybackStateListener(playbackStateListener);
            h.post(tick);
        }
    }

    private FrameLayout dockActionButton(String icon, String description, Runnable click) {
        FrameLayout button = new FrameLayout(a);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{KxUi.mix(artworkAccent, 0xFF17243A, 0.42f), 0xFF07101E});
        bg.setShape(GradientDrawable.OVAL);
        bg.setStroke(Math.max(1, dp(1)), KxUi.alpha(artworkAccent, 0.82f));
        button.setBackground(bg);
        button.setElevation(dp(5));
        KxIconView glyph = new KxIconView(a, icon, 0xFFF2F7FF);
        button.addView(glyph, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        button.setContentDescription(description);
        button.setClickable(true);
        button.setFocusable(true);
        button.setOnClickListener(v -> { KxHaptics.tick(v); click.run(); });
        return button;
    }

    private int[] insets() {
        int l = 0, t = 0, r = 0, b = 0;
        try {
            android.view.WindowInsets in = decor().getRootWindowInsets();
            if (in != null) {
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets i = in.getInsetsIgnoringVisibility(
                            android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                    l = i.left; t = i.top; r = i.right; b = i.bottom;
                } else {
                    l = in.getStableInsetLeft(); t = in.getStableInsetTop(); r = in.getStableInsetRight(); b = in.getStableInsetBottom();
                }
            }
        } catch (RuntimeException ignored) { }
        return new int[]{l, t, r, b};
    }

    /** Taruh piringan sesuai posisi tersimpan (sisi + tinggi relatif), di luar bilah sistem dan menu KeeyX. */
    public void place() {
        if (dockRoot == null || disc == null) return;
        ViewGroup d = decor();
        int w = d.getWidth(), hgt = d.getHeight();
        if (w <= 0 || hgt <= 0) { dockRoot.post(this::place); return; }
        boolean land = w > hgt;
        int[] in = insets();
        SharedPreferences p = a.getSharedPreferences(POS, 0);
        boolean right = p.getBoolean("right", false);
        int sizePct = Math.max(60, Math.min(160, p.getInt("size", 100)));
        int showPct = Math.max(30, Math.min(100, p.getInt("show", 88)));
        int size = Math.round(dp(44) * sizePct / 100f);
        int side = Math.round(dp(34) * sizePct / 100f);
        int gap = dp(6);
        int dockWidth = side * 2 + size + gap * 2;
        int hide = MusicOverlayPositionPolicy.hiddenPixels(dockWidth, showPct);
        int x = MusicOverlayPositionPolicy.dockX(w, dockWidth, hide, right);
        int finalY;
        if (p.contains("y")) {
            int top = in[1] + dp(land ? 60 : 70);
            int bottom = hgt - in[3] - size - dp(84);
            float frac = Math.max(0f, Math.min(1f, p.getFloat("y", 0.72f)));
            finalY = MusicOverlayPositionPolicy.clampTop(
                    Math.round(top + (bottom - top) * frac), hgt, size);
        } else {
            finalY = MusicOverlayPositionPolicy.clampTop(
                    MusicOverlayPositionPolicy.defaultTop(hgt, dp(22)), hgt, size);
        }
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) dockRoot.getLayoutParams();
        if (p.contains("fx")) {
            x = Math.max(-hide, Math.min(w - dockWidth + hide, Math.round(w * p.getFloat("fx", 0f))));
            finalY = MusicOverlayPositionPolicy.clampTop(
                    Math.round(hgt * p.getFloat("fy", 0.72f)), hgt, size);
        }
        lp.width = dockWidth;
        lp.height = size;
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.leftMargin = x;
        lp.topMargin = finalY;
        dockRoot.setTranslationX(0);
        dockRoot.setTranslationY(0);
        dockRoot.setLayoutParams(lp);

        LinearLayout.LayoutParams left = (LinearLayout.LayoutParams) dockVolumeButton.getLayoutParams();
        left.width = side; left.height = side; dockVolumeButton.setLayoutParams(left);
        LinearLayout.LayoutParams center = (LinearLayout.LayoutParams) disc.getLayoutParams();
        center.width = size; center.height = size; center.leftMargin = gap; center.rightMargin = gap;
        disc.setLayoutParams(center);
        LinearLayout.LayoutParams rightLp = (LinearLayout.LayoutParams) dockMusicButton.getLayoutParams();
        rightLp.width = side; rightLp.height = side; dockMusicButton.setLayoutParams(rightLp);

        boolean visible = discWanted();
        dockRoot.setVisibility(visible ? View.VISIBLE : View.GONE);
        dockRoot.bringToFront();
    }

    private final class DragTouch implements View.OnTouchListener {
        float dx, dy, sx, sy;
        boolean dragging, held;
        final int slop = ViewConfiguration.get(a).getScaledTouchSlop();
        final Runnable longPress = () -> {
            if (dragging) return;
            held = true;
            KxHaptics.tick(disc);
            closeInlineDockPanel();
            showFullPlayer();
        };

        @Override public boolean onTouch(View v, MotionEvent e) {
            View target = dockRoot == null ? v : dockRoot;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    sx = e.getRawX(); sy = e.getRawY();
                    dx = target.getX() - sx; dy = target.getY() - sy;
                    dragging = false;
                    held = false;
                    h.removeCallbacks(longPress);
                    h.postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
                    v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!dragging && !held && Math.hypot(e.getRawX() - sx, e.getRawY() - sy) > slop) {
                        dragging = true;
                        h.removeCallbacks(longPress);
                    }
                    if (dragging) {
                        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) target.getLayoutParams();
                        target.setTranslationX(e.getRawX() + dx - lp.leftMargin);
                        target.setTranslationY(e.getRawY() + dy - lp.topMargin);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    h.removeCallbacks(longPress);
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                    if (dragging) {
                        ViewGroup d = decor();
                        a.getSharedPreferences(POS, 0).edit()
                                .putBoolean("right", target.getX() + target.getWidth() / 2f > d.getWidth() / 2f)
                                .putFloat("fx", target.getX() / Math.max(1, d.getWidth()))
                                .putFloat("fy", target.getY() / Math.max(1, d.getHeight())).apply();
                        place();
                    } else if (!held && e.getActionMasked() == MotionEvent.ACTION_UP) {
                        v.performClick();
                    }
                    return true;
                default:
                    return false;
            }
        }
    }

    /** Piringan hitam realistis dengan alur vinyl dan artwork album pada label tengah. */
    static final class Disc extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint artP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Matrix m = new Matrix();
        private Bitmap art;
        private int accent = 0xFF5AA2FF;
        private int artworkTone = 0xFF555555;
        private boolean playing;
        private String model = "vinyl";

        Disc(Context c) { super(c); setClickable(true); }

        void setAccent(int c) { if (c != accent) { accent = c; invalidate(); } }
        void setModel(String id) { if (id == null) id = "vinyl"; if (!model.equals(id)) { model = id; syncSpin(); invalidate(); } }

        void setArt(Bitmap b) {
            if (b == art) return;
            art = b;
            artworkTone = b != null && !b.isRecycled() && b.getWidth() > 0 && b.getHeight() > 0
                    ? KxArtworkPalette.accent(b, accent) : accent;
            if (b != null) artP.setShader(new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            else artP.setShader(null);
            invalidate();
        }

        void setPlaying(boolean on) {
            playing = on;
            syncSpin(); // dipanggil tiap refresh: memulihkan putaran bila view baru terpasang/terlihat
        }

        // Putaran digerakkan per frame (postOnAnimation), jadi tetap jalan walau skala animasi sistem/hemat daya = 0,
        // sama seperti CSS animation di index. Hanya aktif saat view terpasang dan terlihat.
        private boolean spinning;
        private float spinAngle;
        private final Runnable spinTick = new Runnable() {
            @Override public void run() {
                if (!spinning) return;
                // Fase bersama hanya memutar mekanisme piringan; View dan artwork tidak diputar.
                spinAngle = KxMusicAnimationClock.angleDegrees();
                invalidate();
                if (playing || KxMusicAnimationClock.isAnimating()) postOnAnimation(this);
                else spinning = false;
            }
        };

        private void syncSpin() {
            boolean shouldRun = (playing || KxMusicAnimationClock.isAnimating())
                    && VipStatus.active(getContext()) && isAttachedToWindow() && isShown()
                    && ("vinyl".equals(model) || "cd".equals(model)
                    || "deck".equals(model) || "reel".equals(model)
                    || "cassette".equals(model));
            if (shouldRun && !spinning) {
                spinning = true;
                spinAngle = KxMusicAnimationClock.angleDegrees();
                postOnAnimation(spinTick);
            } else if (!shouldRun && spinning) {
                spinning = false;
                removeCallbacks(spinTick);
                spinAngle = KxMusicAnimationClock.angleDegrees();
                invalidate();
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

        private void drawMechanicalReel(Canvas c, float x, float y, float radius, boolean animate, int spokes, int reelAccent) {
            p.setStyle(Paint.Style.FILL); p.setColor(0xFF080B12); c.drawCircle(x,y,radius,p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1f,radius*.12f));
            p.setColor(reelAccent); c.drawCircle(x,y,radius*.94f,p); p.setStyle(Paint.Style.FILL);
            int save=c.save();
            if(animate) c.rotate(KxMusicAnimationClock.angleDegrees(),x,y);
            p.setColor(0xFFE6EAF4); p.setStrokeWidth(Math.max(1f,radius*.10f));
            for(int i=0;i<spokes;i++){
                double a=i*Math.PI*2/spokes;
                c.drawLine(x,y,x+(float)Math.cos(a)*radius*.72f,y+(float)Math.sin(a)*radius*.72f,p);
            }
            c.restoreToCount(save);
            p.setColor(0xFF151C29); c.drawCircle(x,y,radius*.18f,p);
        }

        private void drawAlternateModel(Canvas c, float cx, float cy, float r) {
            boolean cassette = "cassette".equals(model);
            boolean hasCassetteArt = cassette && art != null && !art.isRecycled();
            int cassetteAccent = hasCassetteArt
                    ? KxUi.mix(artworkTone, 0xFF090D18, 0.34f) : accent;
            p.setShader(new LinearGradient(cx-r,cy-r,cx+r,cy+r,
                    new int[]{0xFF252C3A,0xFF090D18,0xFF1B2232},null,Shader.TileMode.CLAMP));
            p.setStyle(Paint.Style.FILL); c.drawCircle(cx,cy,r,p); p.setShader(null);
            p.setColor(cassette ? cassetteAccent : accent); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1f,r*.035f));
            c.drawCircle(cx,cy,r*.94f,p); p.setStyle(Paint.Style.FILL);

            if ("cassette".equals(model)) {
                RectF frame = new RectF(cx-r*.76f,cy-r*.52f,cx+r*.76f,cy+r*.52f);
                p.setColor(hasCassetteArt ? KxUi.mix(0xFF30394B, artworkTone, 0.40f) : 0xFF30394B); c.drawRoundRect(frame,r*.12f,r*.12f,p);
                p.setColor(cassetteAccent); p.setStyle(Paint.Style.STROKE); c.drawRoundRect(frame,r*.12f,r*.12f,p); p.setStyle(Paint.Style.FILL);
                drawModelArtwork(c,new RectF(cx-r*.58f,cy-r*.39f,cx+r*.58f,cy-r*.08f));
                RectF window = new RectF(cx-r*.60f,cy+r*.01f,cx+r*.60f,cy+r*.39f);
                p.setColor(0xFF070B13); c.drawRoundRect(window,r*.08f,r*.08f,p);
                boolean animateCassette = VipStatus.active(getContext());
                drawMechanicalReel(c,cx-r*.31f,cy+r*.20f,r*.13f,animateCassette,6,cassetteAccent);
                drawMechanicalReel(c,cx+r*.31f,cy+r*.20f,r*.13f,animateCassette,6,cassetteAccent);
            } else if ("deck".equals(model)) {
                RectF frame = new RectF(cx-r*.76f,cy-r*.52f,cx+r*.76f,cy+r*.52f);
                p.setColor(0xFF313B4E); c.drawRoundRect(frame,r*.12f,r*.12f,p);
                p.setColor(accent); p.setStyle(Paint.Style.STROKE); c.drawRoundRect(frame,r*.12f,r*.12f,p); p.setStyle(Paint.Style.FILL);
                drawModelArtwork(c,new RectF(cx-r*.59f,cy-r*.38f,cx+r*.59f,cy-r*.08f));
                boolean animateDeck = VipStatus.active(getContext());
                drawMechanicalReel(c,cx-r*.34f,cy+r*.24f,r*.17f,animateDeck,6,accent);
                drawMechanicalReel(c,cx+r*.34f,cy+r*.24f,r*.17f,animateDeck,6,accent);
            } else if ("reel".equals(model)) {
                boolean animateReel = VipStatus.active(getContext());
                drawMechanicalReel(c,cx-r*.36f,cy,r*.29f,animateReel,6,accent);
                drawMechanicalReel(c,cx+r*.36f,cy,r*.29f,animateReel,6,accent);
                p.setColor(accent); c.drawRect(cx-r*.08f,cy-r*.035f,cx+r*.08f,cy+r*.035f,p);
            } else if ("cd".equals(model)) {
                p.setColor(0xFFB9C7DA); c.drawCircle(cx,cy,r*.72f,p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(r*.025f);
                for(int n=1;n<7;n++){p.setColor(0x88717F98);c.drawCircle(cx,cy,r*.72f*n/7f,p);}
                p.setStyle(Paint.Style.FILL); p.setColor(0xFF080D18); c.drawCircle(cx,cy,r*.20f,p);
                p.setColor(accent); c.drawCircle(cx,cy,r*.035f,p);
            } else if ("minimal".equals(model)) {
                p.setColor(0xFF07090D); c.drawCircle(cx,cy,r*.80f,p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1f,r*.035f));
                p.setColor(0xFFC5C9CE); c.drawCircle(cx,cy,r*.80f,p); p.setStyle(Paint.Style.FILL);
                drawModelArtwork(c,new RectF(cx-r*.55f,cy-r*.55f,cx+r*.55f,cy+r*.55f));
                p.setColor(0xFFD6AD58); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1f,r*.025f));
                c.drawCircle(cx,cy,r*.94f,p); p.setStyle(Paint.Style.FILL);
            } else if ("spectrum".equals(model)) {
                drawModelArtwork(c,new RectF(cx-r*.65f,cy-r*.54f,cx+r*.65f,cy+r*.54f));
                int[] bars={3,7,11,6,13,9,5,12,8,4};
                float bw=r*.09f,gap=r*.045f,x=cx-r*.58f;
                p.setColor(accent);
                for(int v:bars){float bh=r*.62f*v/13f;c.drawRoundRect(x,cy+r*.68f-bh,x+bw,cy+r*.68f,r*.025f,r*.025f,p);x+=bw+gap;}
            }
        }

        private void drawModelArtwork(Canvas c, RectF dst) {
            if (art != null && !art.isRecycled() && artP.getShader() != null) {
                float scale=2f*Math.max(dst.width(),dst.height())/Math.min(art.getWidth(),art.getHeight());
                m.reset(); m.setScale(scale,scale);
                m.postTranslate(dst.centerX()-art.getWidth()*scale/2f,dst.centerY()-art.getHeight()*scale/2f);
                artP.getShader().setLocalMatrix(m); p.setShader(artP.getShader());
                c.save(); c.clipRect(dst); c.drawRect(dst,p); c.restore(); p.setShader(null);
            } else {
                p.setColor(accent); p.setTextAlign(Paint.Align.CENTER); p.setFakeBoldText(true);
                p.setTextSize(Math.max(8f,dst.height()*.38f)); c.drawText("KEEYX",dst.centerX(),dst.centerY()+p.getTextSize()*.35f,p); p.setFakeBoldText(false);
            }
        }

        private static final int[] INDEX_DISC_COLORS = {
                0xFF7F8792,0xFF19DFFF,0xFFD6B45C,0xFFE34A5A,0xFF4E91F2,0xFFB06CFF,
                0xFFB8C5D8,0xFFDFE7F0,0xFF9565E8,0xFFE7EAF0,0xFFF39AB9,0xFF35B7E8,
                0xFFFFA45B,0xFF3FAE6A,0xFF858B96,0xFFC69A65,0xFFD6D9E5,0xFFFF713C,
                0xFF7CCBE8,0xFF2AA37A,0xFF8A6BD6,0xFFA8642B,0xFFFFB3CF,0xFFFFC928,
                0xFFE9EEF8,0xFF65C85B,0xFFB388FF,0xFFFF9A36,0xFF7EF0EA,0xFFB0245E
        };
        private static final int[] INDEX_EQ_COUNT = {
                44,60,36,24,72,48,40,32,56,28,64,20,52,80,16,44,36,30,84,12,
                48,60,24,68,32,40,56,20,44,100
        };
        private static final float[] INDEX_EQ_WIDTH = {
                1.8f,1.2f,2.4f,3f,1f,2f,2.2f,2.8f,1.4f,3.4f,1f,4f,1.6f,.9f,5f,1.4f,1.8f,2.6f,1.1f,6f,
                3f,1.6f,2f,.8f,2f,3.6f,2.2f,1.2f,2.8f,.8f
        };
        private static final float[] INDEX_EQ_LENGTH = {
                6,5,7,8,4,6,2.2f,2.8f,9,4,2,10,3,5,7,10,3.5f,12,3,9,
                3,7,14,6,2,5,8,11,4,2.5f
        };

        /** Finish visual settings from index.html; shared by in-app disc and outside-app bubble. */
        private void drawIndexFinish(Canvas canvas, float cx, float cy, float radius) {
            android.content.SharedPreferences prefs = getContext().getSharedPreferences(POS, Context.MODE_PRIVATE);
            int discStyle = Math.max(0, Math.min(INDEX_DISC_COLORS.length - 1, prefs.getInt("mu_disc", 0)));
            int tone = INDEX_DISC_COLORS[discStyle];
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, radius * .018f));
            p.setColor(discStyle == 0 ? 0x667F8792 : tone);
            canvas.drawCircle(cx, cy, radius * .975f, p);
            p.setStyle(Paint.Style.FILL);

            if (!prefs.getBoolean("mu_eq", true)) return;
            int eqStyle = Math.max(0, Math.min(INDEX_EQ_COUNT.length - 1, prefs.getInt("mu_eqr", 0)));
            int count = INDEX_EQ_COUNT[eqStyle];
            float width = Math.max(1f, radius * INDEX_EQ_WIDTH[eqStyle] / 40f);
            float length = radius * INDEX_EQ_LENGTH[eqStyle] / 100f;
            float phase = playing ? (float) Math.toRadians(KxMusicAnimationClock.angleDegrees()) : 0f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(width);
            for (int i = 0; i < count; i++) {
                float angle = (float) (Math.PI * 2d * i / count) - (float) Math.PI / 2f;
                float wave = playing ? (float) Math.abs(Math.sin(phase + i * .71f + eqStyle * .23f)) : .48f;
                float inner = radius * .885f;
                float outer = inner + length * (.30f + .70f * wave);
                float x1 = cx + (float) Math.cos(angle) * inner;
                float y1 = cy + (float) Math.sin(angle) * inner;
                float x2 = cx + (float) Math.cos(angle) * outer;
                float y2 = cy + (float) Math.sin(angle) * outer;
                p.setColor((i % 5 == 0) ? 0xDFFFFFFF : tone);
                canvas.drawLine(x1, y1, x2, y2, p);
            }
            p.setStyle(Paint.Style.FILL);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f;
            float r = Math.min(w, h) / 2f - 1f;
            int save = c.save();
            if (!"vinyl".equals(model)) {
                drawAlternateModel(c, cx, cy, r);
                drawIndexFinish(c, cx, cy, r);
                c.restoreToCount(save);
                return;
            }
            p.setShader(new LinearGradient(cx-r, cy-r, cx+r, cy+r,
                    new int[]{0xFF34383E, 0xFF090B0F, 0xFF20242A, 0xFF08090C},
                    null, Shader.TileMode.CLAMP));
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(cx, cy, r, p);
            p.setShader(null);

            // Hanya platter/alur vinyl yang berputar. Label artwork digambar setelah restore,
            // sehingga foto album tetap tegak dan diam saat musik berjalan.
            int recordSave = c.save();
            c.rotate(spinAngle, cx, cy);
            p.setStyle(Paint.Style.STROKE);
            for (float k = 0.96f; k > 0.43f; k -= 0.018f) {
                p.setStrokeWidth(Math.max(0.55f, r * 0.006f));
                p.setColor(((int)(k * 100) % 2 == 0) ? 0x26FFFFFF : 0x18000000);
                c.drawCircle(cx, cy, r * k, p);
            }
            p.setStrokeWidth(Math.max(1f, r * 0.012f));
            p.setColor(0x667F8792);
            c.drawCircle(cx, cy, r * 0.985f, p);
            p.setStyle(Paint.Style.FILL);

            // Kilau permukaan ikut platter; artwork label tidak ikut diputar.
            p.setShader(new LinearGradient(cx-r*0.72f, cy-r*0.75f, cx+r*0.65f, cy+r*0.8f,
                    new int[]{0x20FFFFFF, 0x04FFFFFF, 0x00000000}, null, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r * 0.94f, p);
            p.setShader(null);
            c.restoreToCount(recordSave);

            // Artwork hanya mengisi label tengah; bukan menutupi alur vinyl.
            float labelR = r * 0.385f;
            p.setColor(0xFF090B0E);
            c.drawCircle(cx, cy, labelR + r*0.025f, p);
            if (art != null && !art.isRecycled()) {
                float s = 2f * labelR / Math.min(art.getWidth(), art.getHeight());
                m.reset();
                m.setScale(s, s);
                m.postTranslate(cx - art.getWidth()*s/2f, cy - art.getHeight()*s/2f);
                Shader shader = artP.getShader();
                if (shader != null) {
                    shader.setLocalMatrix(m);
                    p.setShader(shader);
                    c.drawCircle(cx, cy, labelR, p);
                    p.setShader(null);
                }
            } else {
                p.setColor(0xFF242A33);
                c.drawCircle(cx, cy, labelR, p);
                p.setColor(accent);
                p.setTextAlign(Paint.Align.CENTER);
                p.setFakeBoldText(true);
                p.setTextSize(r * 0.20f);
                c.drawText("KeeyX", cx, cy + r*0.07f, p);
                p.setFakeBoldText(false);
            }

            // Bibir label dan lubang spindle.
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(0.8f, r*0.012f));
            p.setColor(0x66FFFFFF);
            c.drawCircle(cx, cy, labelR, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF050608);
            c.drawCircle(cx, cy, Math.max(1.5f, r*0.035f), p);
            p.setColor(0x887F8792);
            c.drawCircle(cx, cy, Math.max(2f, r*0.045f), p);
            drawIndexFinish(c, cx, cy, r);
            c.restoreToCount(save);
        }
    }

    // ================================================================== panel

    public void toggle() { if (open) close(); else show(); }

    /** Open the Audio Studio from the compact dock, keeping index.html #muPanel sizing. */
    public void showFullPlayer() {
        show();
    }

    /** Open the music panel without toggling it closed when the request is repeated. */
    public void show() {
        if (!open) openPanel();
    }

    public void close() {
        open = false;
        closeInlineDockPanel();
        try { decor().getViewTreeObserver().removeOnGlobalLayoutListener(imeWatch); } catch (RuntimeException ignored) { }
        try {
            if (search != null) {
                android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (im != null) im.hideSoftInputFromWindow(search.getWindowToken(), 0);
            }
        } catch (RuntimeException ignored) { }
        cardView = null; lyricsSurface = null; muteButton = null; topPart = null;
        panelWallpaper = null; panelWallpaperShade = null; panelWallpaperArt = null; ringSeek = null;
        panelCassette = null; playerModelView = null; centerCassetteView = null; playerArtStage = null;
        if (scrim != null && scrim.getParent() instanceof ViewGroup) ((ViewGroup) scrim.getParent()).removeView(scrim);
        scrim = null;
        art = null; list = null; search = null;
        listKey = ""; artKey = "";
        if (dockRoot != null) {
            dockRoot.setVisibility(discWanted() ? View.VISIBLE : View.GONE);
            place();
        }
        if (onClose != null) onClose.run();
    }

    private void refreshDockButtons() {
        for (FrameLayout button : new FrameLayout[]{dockVolumeButton, dockMusicButton}) {
            if (button == null) continue;
            GradientDrawable bg = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{KxUi.mix(dockAccent(), 0xFF17243A, 0.42f), 0xFF07101E});
            bg.setShape(GradientDrawable.OVAL);
            bg.setStroke(Math.max(1, dp(1)), KxUi.alpha(dockAccent(), 0.82f));
            button.setBackground(bg);
            if (button.getChildAt(0) instanceof KxIconView)
                ((KxIconView) button.getChildAt(0)).setColor(0xFFF2F7FF);
        }
    }

    private void toggleDockPlayback() {
        if (activeQueueSize() <= 0) {
            if ("online".equals(prefs().getString("queue_source", "local"))) showOnlineMusic();
            else host.addSongs();
            return;
        }
        boolean playing = MusicPlaybackService.isPlaying();
        MusicPlaybackService.command(a, playing
                ? MusicPlaybackService.ACTION_PAUSE : MusicPlaybackService.ACTION_PLAY);
        h.postDelayed(this::update, 180L);
    }

    private int dockAccent() {
        return artworkAccent == 0 ? (ui == null ? 0xFF5AA2FF : ui.ACCENT) : artworkAccent;
    }

    private GradientDrawable expandedDockPanelBackground() {
        SharedPreferences sp = a.getSharedPreferences(VolumeService.PREFS, Context.MODE_PRIVATE);
        int style = Math.max(0, Math.min(3, sp.getInt("panel_style", 0)));
        int accent = dockAccent();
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

    private void toggleInlineDockPanel() {
        if (inlineDockPanel != null) closeInlineDockPanel();
        else openInlineDockPanel();
    }

    /** Compact dock's expanded control panel: minus / system volume / plus / mute + full player action. */
    private void openInlineDockPanel() {
        if (dockRoot == null || dockRoot.getParent() == null || open) return;
        closeInlineDockPanel();

        final android.media.AudioManager audio =
                (android.media.AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
        if (audio == null) return;
        final int stream = android.media.AudioManager.STREAM_MUSIC;
        final SharedPreferences volumePrefs =
                a.getSharedPreferences(VolumeService.PREFS, Context.MODE_PRIVATE);

        FrameLayout layer = new FrameLayout(a);
        layer.setClickable(true);
        layer.setFocusable(false);
        layer.setBackgroundColor(Color.TRANSPARENT);
        layer.setOnClickListener(v -> closeInlineDockPanel());

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackground(expandedDockPanelBackground());
        card.setAlpha(Math.max(40, Math.min(100,
                volumePrefs.getInt("panel_opacity", 96))) / 100f);
        card.setElevation(dp(14));
        card.setOnClickListener(v -> { /* consume taps inside the expanded panel */ });

        LinearLayout heading = new LinearLayout(a);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand = new TextView(a);
        brand.setText("KeeyX");
        brand.setTextColor(0xFFF2F7FF);
        brand.setTextSize(14);
        brand.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        heading.addView(brand, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView wave = new TextView(a);
        wave.setText("▥");
        wave.setTextColor(dockAccent());
        wave.setTextSize(18);
        wave.setGravity(Gravity.CENTER);
        heading.addView(wave, new LinearLayout.LayoutParams(dp(28), dp(28)));
        TextView close = new TextView(a);
        close.setText("×");
        close.setTextColor(0xFFF2F7FF);
        close.setTextSize(23);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Tutup kontrol volume dan musik");
        close.setOnClickListener(v -> closeInlineDockPanel());
        heading.addView(close, new LinearLayout.LayoutParams(dp(30), dp(28)));
        card.addView(heading);

        LinearLayout controlsRow = new LinearLayout(a);
        controlsRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView minus = new TextView(a);
        minus.setText("−");
        minus.setTextColor(0xFFF2F7FF);
        minus.setTextSize(22);
        minus.setGravity(Gravity.CENTER);
        controlsRow.addView(minus, new LinearLayout.LayoutParams(dp(34), dp(42)));
        android.widget.SeekBar slider = new android.widget.SeekBar(a);
        int maxVolume = Math.max(1, audio.getStreamMaxVolume(stream));
        slider.setMax(maxVolume);
        slider.setProgress(audio.getStreamVolume(stream));
        android.content.res.ColorStateList accentTint =
                android.content.res.ColorStateList.valueOf(dockAccent());
        slider.setProgressTintList(accentTint);
        slider.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFFF3F7FF));
        slider.setProgressBackgroundTintList(
                android.content.res.ColorStateList.valueOf(KxUi.alpha(dockAccent(), 0.28f)));
        controlsRow.addView(slider, new LinearLayout.LayoutParams(0, dp(42), 1f));
        TextView plus = new TextView(a);
        plus.setText("+");
        plus.setTextColor(0xFFF2F7FF);
        plus.setTextSize(21);
        plus.setGravity(Gravity.CENTER);
        controlsRow.addView(plus, new LinearLayout.LayoutParams(dp(34), dp(42)));

        FrameLayout mute = new FrameLayout(a);
        GradientDrawable muteBg = new GradientDrawable();
        muteBg.setShape(GradientDrawable.RECTANGLE);
        muteBg.setCornerRadius(dp(9));
        muteBg.setColor(KxUi.alpha(dockAccent(), 0.15f));
        muteBg.setStroke(Math.max(1, dp(1)), KxUi.alpha(dockAccent(), 0.75f));
        mute.setBackground(muteBg);
        KxIconView muteGlyph = new KxIconView(a,
                audio.isStreamMute(stream) || audio.getStreamVolume(stream) == 0 ? "volmute" : "vol",
                0xFFF2F7FF);
        mute.addView(muteGlyph, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        mute.setContentDescription("Mute atau nyalakan suara");
        LinearLayout.LayoutParams muteLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        muteLp.leftMargin = dp(5);
        controlsRow.addView(mute, muteLp);
        card.addView(controlsRow, new LinearLayout.LayoutParams(-1, dp(42)));

        TextView value = new TextView(a);
        value.setTextColor(0xFFB9C7D9);
        value.setTextSize(10);
        value.setGravity(Gravity.END);
        card.addView(value);
        Runnable updateValue = () -> {
            int current = audio.getStreamVolume(stream);
            boolean muted = android.os.Build.VERSION.SDK_INT >= 23
                    ? audio.isStreamMute(stream) : current == 0;
            value.setText(muted ? "Muted" : Math.round(current * 100f / maxVolume) + "%");
            muteGlyph.setIcon(muted ? "volmute" : "vol");
            muteGlyph.setColor(muted ? 0xFFFF8A8A : 0xFFF2F7FF);
            mute.setContentDescription(muted ? "Suarakan suara" : "Bisukan suara");
        };
        minus.setOnClickListener(v -> {
            audio.adjustStreamVolume(stream, android.media.AudioManager.ADJUST_LOWER, 0);
            slider.setProgress(audio.getStreamVolume(stream));
            updateValue.run();
        });
        plus.setOnClickListener(v -> {
            audio.adjustStreamVolume(stream, android.media.AudioManager.ADJUST_RAISE, 0);
            slider.setProgress(audio.getStreamVolume(stream));
            updateValue.run();
        });
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seek, int progress, boolean fromUser) {
                if (!fromUser) return;
                audio.setStreamVolume(stream, progress, 0);
                updateValue.run();
            }
            @Override public void onStartTrackingTouch(SeekBar seek) { }
            @Override public void onStopTrackingTouch(SeekBar seek) { }
        });
        mute.setOnClickListener(v -> {
            int current = audio.getStreamVolume(stream);
            boolean muted = android.os.Build.VERSION.SDK_INT >= 23
                    ? audio.isStreamMute(stream) : current == 0;
            if (!muted) {
                if (current > 0) volumePrefs.edit().putInt("last_unmuted_volume", current).apply();
                if (android.os.Build.VERSION.SDK_INT >= 23) {
                    try { audio.adjustStreamVolume(stream, android.media.AudioManager.ADJUST_MUTE, 0); }
                    catch (RuntimeException ignored) { audio.setStreamVolume(stream, 0, 0); }
                } else audio.setStreamVolume(stream, 0, 0);
            } else {
                int restore = Math.max(1, Math.min(maxVolume,
                        volumePrefs.getInt("last_unmuted_volume", Math.max(1, maxVolume * 2 / 3))));
                if (android.os.Build.VERSION.SDK_INT >= 23) {
                    try { audio.adjustStreamVolume(stream, android.media.AudioManager.ADJUST_UNMUTE, 0); }
                    catch (RuntimeException ignored) { }
                }
                if (audio.getStreamVolume(stream) == 0) audio.setStreamVolume(stream, restore, 0);
            }
            slider.setProgress(audio.getStreamVolume(stream));
            updateValue.run();
        });
        updateValue.run();

        FrameLayout openMusic = new FrameLayout(a);
        GradientDrawable ctaBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{KxUi.mix(dockAccent(), 0xFF0A1830, 0.28f), 0xFF0B1528});
        ctaBg.setCornerRadius(dp(11));
        ctaBg.setStroke(Math.max(1, dp(1)), KxUi.alpha(dockAccent(), 0.92f));
        openMusic.setBackground(ctaBg);
        LinearLayout cta = new LinearLayout(a);
        cta.setGravity(Gravity.CENTER);
        KxIconView musicGlyph = new KxIconView(a, "music", 0xFFF2F7FF);
        cta.addView(musicGlyph, new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView ctaText = new TextView(a);
        ctaText.setText("BUKA PANEL MUSIK");
        ctaText.setTextColor(0xFFF2F7FF);
        ctaText.setTextSize(11);
        ctaText.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams ctaTextLp = new LinearLayout.LayoutParams(-2, -2);
        ctaTextLp.leftMargin = dp(8);
        cta.addView(ctaText, ctaTextLp);
        openMusic.addView(cta, new FrameLayout.LayoutParams(-1, -1));
        openMusic.setOnClickListener(v -> {
            closeInlineDockPanel();
            show();
        });
        LinearLayout.LayoutParams ctaLp = new LinearLayout.LayoutParams(-1, dp(42));
        ctaLp.topMargin = dp(8);
        card.addView(openMusic, ctaLp);

        ViewGroup d = decor();
        int layerW = Math.max(dp(1), d.getWidth());
        int cardW = Math.max(dp(180), Math.min(dp(320), layerW - dp(24)));
        layer.addView(card, new FrameLayout.LayoutParams(cardW, -2));
        d.addView(layer, new ViewGroup.LayoutParams(-1, -1));
        inlineDockPanel = layer;
        inlineDockCard = card;
        card.post(() -> {
            if (inlineDockPanel != layer || dockRoot == null) return;
            int[] dockPos = new int[2];
            int[] decorPos = new int[2];
            dockRoot.getLocationOnScreen(dockPos);
            d.getLocationOnScreen(decorPos);
            int layerH = d.getHeight();
            int cardH = card.getMeasuredHeight();
            FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(cardW, -2);
            boolean right = a.getSharedPreferences(POS, 0).getBoolean("right", false);
            cp.gravity = Gravity.TOP | (right ? Gravity.RIGHT : Gravity.LEFT);
            cp.leftMargin = right ? 0 : dp(12);
            cp.rightMargin = right ? dp(12) : 0;
            int dockTop = dockPos[1] - decorPos[1];
            int above = dockTop - cardH - dp(10);
            int below = dockTop + dockRoot.getHeight() + dp(10);
            cp.topMargin = above >= dp(8) ? above
                    : Math.min(Math.max(dp(8), below), Math.max(dp(8), layerH - cardH - dp(8)));
            card.setLayoutParams(cp);
        });
        return;
    }

    private void applyInlineDockPanelStyle() {
        View card = inlineDockCard;
        if (card == null) return;
        SharedPreferences sp = a.getSharedPreferences(VolumeService.PREFS, Context.MODE_PRIVATE);
        card.setBackground(expandedDockPanelBackground());
        card.setAlpha(Math.max(40, Math.min(100, sp.getInt("panel_opacity", 96))) / 100f);
    }

    private void closeInlineDockPanel() {
        FrameLayout panel = inlineDockPanel;
        inlineDockPanel = null;
        inlineDockCard = null;
        if (panel != null && panel.getParent() instanceof ViewGroup) {
            try { ((ViewGroup) panel.getParent()).removeView(panel); }
            catch (RuntimeException ignored) { }
        }
    }

    /** Panel yang sama tanpa piringan, untuk KxMusicPanelActivity. */
    void openStandalone(Runnable closed) {
        standalone = true;
        decor().post(() -> {
            if (a.isFinishing() || open) return;
            onClose = closed;
            openPanel();
            if (!open) closed.run();
        });
    }

    void dispose() {
        onClose = null;
        closeInlineDockPanel();
        if (open) close();
        h.removeCallbacksAndMessages(null);
        MusicPlaybackService.removePlaybackStateListener(playbackStateListener);
        if (registeredPosPrefs != null) {
            registeredPosPrefs.unregisterOnSharedPreferenceChangeListener(posListener);
            registeredPosPrefs = null;
        }
        if (registeredVolumePrefs != null) {
            registeredVolumePrefs.unregisterOnSharedPreferenceChangeListener(volumeModeListener);
            registeredVolumePrefs = null;
        }
        closeInlineDockPanel();
        if (installedDecor != null) {
            installedDecor.removeOnLayoutChangeListener(decorLayoutListener);
            if (dockRoot != null && dockRoot.getParent() == installedDecor) installedDecor.removeView(dockRoot);
        }
        installedDecor = null;
        dockRoot = null;
        dockVolumeButton = null;
        dockMusicButton = null;
        disc = null;
        installed = false;
    }

    /** Tombol Kembali Android menutup panel dulu. */
    public boolean handleBack() {
        if (inlineDockPanel != null) { closeInlineDockPanel(); return true; }
        if (open) { close(); return true; }
        return false;
    }

    private void openPanel() {
        ui = KxUi.current();
        if (ui == null) return;
        ViewGroup d = decor();
        int w = d.getWidth(), hgt = d.getHeight();
        boolean land = MusicPanelLayoutPolicy.useLandscapeColumns(w, hgt, den);
        // Match index.html #muPanel: 320dp max width, viewport height minus 160dp,
        // 12dp side offset and 136dp bottom offset. Never expand this panel to full screen.
        boolean fullScreenPlayer = false;
        int[] in = insets();

        scrim = new FrameLayout(a);
        scrim.setBackgroundColor(0x00000000);
        scrim.setClickable(true);
        scrim.setOnClickListener(v -> close());

        FrameLayout card = new FrameLayout(a);
        // Kartu panel harus menjadi batas sentuh: ketukan pada ruang kosong panel
        // tidak boleh diteruskan ke scrim (yang menutup panel). Child controls tetap
        // menerima event sentuh masing-masing.
        card.setClickable(true);
        card.setOnClickListener(v -> { /* consume tap inside music panel */ });
        card.setFocusable(false);
        // Struktur panel mengikuti index.html, tetapi visual Native tetap memakai palet
        // KeeyX yang solid. Jangan biarkan wallpaper/home screen menembus permukaan panel.
        // Music panel selalu solid, termasuk saat tema aplikasi memakai glass.
        // Pertahankan warna tema aktif, tetapi paksa alpha penuh agar home screen tidak tembus.
        final int panelSolid = 0xFF000000 | (ui.PANEL & 0x00FFFFFF);
        final int panelDeep = 0xFF000000 | (ui.BG & 0x00FFFFFF);
        card.setBackground(ui.rect(panelSolid, 14, ui.LINE));
        cardView = card;
        // Artwork menjadi wallpaper lembut; lapisan warna mengikuti tema aktif (termasuk tema VIP).
        panelWallpaper = new ImageView(a);
        panelWallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);
        // Artwork hanya menjadi tekstur atmosfer yang sangat halus; bukan lapisan transparan
        // yang membuat ikon/home screen di belakang panel terlihat mengganggu.
        panelWallpaper.setAlpha(0.48f);
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            panelWallpaper.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(
                    dp(24), dp(24), android.graphics.Shader.TileMode.CLAMP));
        }
        card.addView(panelWallpaper, new FrameLayout.LayoutParams(-1, -1));
        panelWallpaperShade = new View(a);
        android.graphics.drawable.GradientDrawable wallpaperShade =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{panelSolid,
                                KxUi.mix(panelSolid, panelDeep, 0.34f) | 0xFF000000,
                                panelDeep});
        wallpaperShade.setCornerRadius(dp(14));
        wallpaperShade.setGradientType(android.graphics.drawable.GradientDrawable.LINEAR_GRADIENT);
        wallpaperShade.setGradientRadius(dp(280));
        wallpaperShade.setAlpha(198);
        wallpaperShade.setTintList(null);
        panelWallpaperShade.setBackground(wallpaperShade);
        card.addView(panelWallpaperShade, new FrameLayout.LayoutParams(-1, -1));
        // Glow tepi artwork tetap tipis; isi panel kini memakai wallpaper blur.
        card.setForeground(new ArtworkCornerGlowDrawable(dp(14), 0x00000000, artworkAccent));
        // Paksa sinkronisasi awal: panel baru harus ikut warna artwork meski lagunya belum berganti.
        lastPanelArtworkAccent = ~artworkAccent;
        card.setElevation(dp(12));
        card.setClipToOutline(true);

        // Panel mandiri dari tombol luar juga memakai layout penuh seperti referensi mobile.
        // Tombol mini tetap hanya piringan; panel yang dibuka harus menampilkan cassette, lirik,
        // kontrol lengkap, dan playlist tanpa dipersempit menjadi kartu 248dp.
        compactPanel = false;
        LinearLayout main = col();
        main.setPadding(dp(compactPanel ? 10 : 14), dp(compactPanel ? 10 : 14),
                dp(compactPanel ? 10 : 14), dp(compactPanel ? 9 : 12));
        main.addView(headerRow());
        // Urutan panel mengikuti index.html: judul, seekbar, kontrol, volume, playlist.
        // Online, timer, lirik, EQ, dan model tetap tersedia melalui tombol dan Pengaturan.
        LinearLayout top = col();
        // The artwork and transport controls sit side-by-side only when the viewport
        // can give each a real minimum width. Compact screens keep the readable stack.
        if (land) {
            LinearLayout hero = row();
            hero.setGravity(Gravity.CENTER_VERTICAL);
            int artSize = fullScreenPlayer ? 232 : 196;
            hero.addView(playerArtwork(), new LinearLayout.LayoutParams(dp(artSize), dp(artSize)));

            View separator = new View(a);
            separator.setBackgroundColor(KxUi.alpha(artworkAccent, 0.40f));
            hero.addView(separator, lp(Math.max(1, dp(1)), dp(artSize - 18), 12, 0, 12, 0));

            LinearLayout playerControls = col();
            playerControls.addView(nowRow(fullScreenPlayer), lp(-1, -2, 0, 0, 0, 5));
            playerControls.addView(playerModelPicker(), lp(-1, -2, 0, 0, 0, 6));
            if (fullScreenPlayer) playerControls.addView(quickActionStrip(), lp(-1, dp(66), 0, 0, 0, 7));
            playerControls.addView(seekRow(), lp(-1, -2, 0, 0, 0, 4));
            playerControls.addView(controls(), lp(-1, dp(56), 0, 0, 0, 2));
            playerControls.addView(volumeRow(), lp(-1, -2, 0, 2, 0, 0));
            hero.addView(playerControls, new LinearLayout.LayoutParams(0, -2, 1f));
            top.addView(hero, lp(-1, -2, 0, 4, 0, 8));
            top.addView(outputStatusRow(), lp(-1, -2, 0, 0, 0, 7));
            top.addView(lyricsBox(), lp(-1, -2, 0, 2, 0, 0));
        } else {
            top.addView(playerArtwork(), lp(-1, dp(fullScreenPlayer ? 238 : 164), 0, 4, 0, 8));
            top.addView(nowRow(fullScreenPlayer), lp(-1, -2, 0, 0, 0, 6));
            top.addView(playerModelPicker(), lp(-1, -2, 0, 0, 0, 7));
            if (fullScreenPlayer) top.addView(quickActionStrip(), lp(-1, dp(66), 0, 0, 0, 8));
            top.addView(seekRow(), lp(-1, -2, 0, 0, 0, 4));
            top.addView(controls(), lp(-1, dp(56), 0, 0, 0, 4));
            top.addView(volumeRow(), lp(-1, -2, 0, 0, 0, 5));
            top.addView(outputStatusRow(), lp(-1, -2, 0, 0, 0, 7));
            top.addView(lyricsBox(), lp(-1, -2, 0, 2, 0, 0));
        }
        main.addView(top);
        // The playback controls are the collapsible section in both orientations.
        // In landscape the playlist/search column remains visible while the keyboard is open.
        topPart = top;

        LinearLayout pl = playlist(land);
        if (!compactPanel) pl.addView(navigationTabs(), 0, lp(-1, dp(42), 0, 0, 0, 8));
        // The dedicated panel uses the safe screen area. Compact landscape phones stay stacked.
        int maxH = Math.max(dp(180), hgt - in[1] - in[3] - dp(fullScreenPlayer ? 24 : 160));
        int availableWidth = Math.max(dp(220), w - in[0] - in[2] - dp(24));
        int cw;
        if (land) {
            cw = fullScreenPlayer
                    ? Math.min(dp(1180), availableWidth)
                    : Math.min(dp(680), w - in[0] - in[2] - dp(120));
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            ScrollView ls = new ScrollView(a);
            ls.setVerticalScrollBarEnabled(false);
            ls.addView(main);
            row.addView(ls, new LinearLayout.LayoutParams(0, -1, 1.55f));
            View div = new View(a);
            div.setBackgroundColor(ui.LINE);
            row.addView(div, new LinearLayout.LayoutParams(Math.max(1, dp(1)), -1));
            pl.setPadding(dp(14), dp(14), dp(14), dp(12));
            row.addView(pl, new LinearLayout.LayoutParams(0, -1, 1f));
            card.addView(row, new FrameLayout.LayoutParams(-1, maxH));
            panelBody = row;
        } else {
            // Panel floating dibuat lebih ramping agar tidak menutupi seluruh layar.
            cw = fullScreenPlayer
                    ? Math.min(dp(520), availableWidth)
                    : Math.min(dp(320), w - in[0] - in[2] - dp(24));
            View sep = new View(a);
            sep.setBackgroundColor(ui.LINE);
            main.addView(sep, lp(-1, Math.max(1, dp(1)), 0, 12, 0, 10));
            main.addView(pl);
            if (compactPanel) {
                LinearLayout credit = row();
                credit.setGravity(Gravity.CENTER);
                credit.addView(ui.single("Designed by ", 9, ui.MUTED, false));
                credit.addView(ui.single("Keey", 9, ui.TEXT, true));
                KxBoltX bolt = new KxBoltX(a, 9, ui.ACCENT, true);
                credit.addView(bolt, bolt.tight(credit));
                main.addView(credit, lp(-1, -2, 0, 5, 0, 0));
            }
            ScrollView sv = new ScrollView(a);
            sv.setVerticalScrollBarEnabled(false);
            sv.setFillViewport(fullScreenPlayer);
            sv.addView(main);
            card.addView(sv, new FrameLayout.LayoutParams(-1, fullScreenPlayer ? -1 : -2));
            panelBody = sv;
        }
        boolean right = a.getSharedPreferences(POS, 0).getBoolean("right", false);
        FrameLayout.LayoutParams cl;
        if (fullScreenPlayer) {
            // Full-screen player: controls and playlist remain inside a bounded, scrollable card.
            cl = new FrameLayout.LayoutParams(cw, maxH, Gravity.CENTER);
            cl.leftMargin = in[0] + dp(12);
            cl.rightMargin = in[2] + dp(12);
            cl.topMargin = in[1] + dp(12);
            cl.bottomMargin = in[3] + dp(12);
        } else {
            int panelGravity = land
                    ? ((right ? Gravity.END : Gravity.START) | Gravity.CENTER_VERTICAL)
                    : (Gravity.START | Gravity.BOTTOM);
            cl = new FrameLayout.LayoutParams(cw, land ? maxH : -2, panelGravity);
            int side = land ? dp(104) : dp(12);
            if (land) {
                if (right) cl.rightMargin = in[2] + dp(16);
                else cl.leftMargin = in[0] + side;
            } else {
                cl.leftMargin = in[0] + dp(12);
                cl.rightMargin = in[2] + dp(12);
            }
            cl.topMargin = in[1] + dp(10);
            cl.bottomMargin = in[3] + dp(136);
        }
        scrim.addView(card, cl);
        if (!land && !fullScreenPlayer) card.post(() -> {
            if (card.getHeight() > maxH) { cl.height = maxH; card.setLayoutParams(cl); }
        });
        d.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
        // Jangan biarkan tombol piringan ikut tampil di atas panel penuh.
        if (dockRoot != null) dockRoot.setVisibility(View.GONE);
        cardView = card;
        panelLandscape = land;
        imeShown = -1;
        lastImeDecorHeight = lastImeDecorWidth = -1;
        d.getViewTreeObserver().addOnGlobalLayoutListener(imeWatch);
        open = true;
        // Standalone panel (dari piringan di luar app) juga harus menerima perubahan playback.
        if (active) MusicPlaybackService.addPlaybackStateListener(playbackStateListener);
        if (restorePanelAfterRotation && search != null) {
            search.setText(restorePanelQuery);
            search.setSelection(search.length());
            final int restoreY = restorePanelScrollY;
            if (playlistScroll != null) playlistScroll.post(() -> playlistScroll.scrollTo(0, restoreY));
            final boolean focus = restorePanelFocus, showIme = restorePanelIme;
            if (focus) search.requestFocus();
            if (showIme && focus) search.post(() -> {
                android.view.inputmethod.InputMethodManager im =
                        (android.view.inputmethod.InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (im != null) im.showSoftInput(search, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            });
        }
        restorePanelAfterRotation = false;
        animateOpen(card, main, top, pl);
        h.removeCallbacks(tick);
        h.post(tick);
    }

    // ---- Animasi buka panel, mengikuti index.html (mpDown / mpIn / mpInL, kurva .2,.8,.2,1) ----
    private boolean animRows;

    private void animateOpen(View card, ViewGroup main, ViewGroup top, View pl) {
        final android.view.animation.Interpolator eo = new android.view.animation.PathInterpolator(0.2f, 0.8f, 0.2f, 1f);
        // Panel turun dari atas sambil muncul (0,6 dtk).
        card.setAlpha(0f);
        card.setTranslationY(-dp(120));
        card.animate().alpha(1f).translationY(0f).setDuration(600).setInterpolator(eo).start();
        // Tiap bagian naik 12 dp + membesar dari 97%, bergantian (jeda 0,12 dtk lalu +0,05 dtk, lama 0,45 dtk).
        java.util.ArrayList<View> secs = new java.util.ArrayList<>();
        if (main.getChildCount() > 0) secs.add(main.getChildAt(0)); // judul
        for (int i = 0; i < top.getChildCount(); i++) {
            View c = top.getChildAt(i);
            if (c.getVisibility() != View.GONE) secs.add(c);
        }
        secs.add(pl);
        int k = 0;
        for (View v : secs) {
            v.setAlpha(0f);
            v.setTranslationY(dp(12));
            v.setScaleX(0.97f);
            v.setScaleY(0.97f);
            v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                    .setStartDelay(120L + 50L * Math.min(k, 6)).setDuration(450).setInterpolator(eo).start();
            k++;
        }
        animRows = true; // baris lagu pertama masuk dari kiri setelah daftar dibangun
    }

    /** 5 baris lagu pertama masuk dari kiri berurutan (mpInL). */
    private void animateRowsIn() {
        final android.view.animation.Interpolator eo = new android.view.animation.PathInterpolator(0.2f, 0.8f, 0.2f, 1f);
        int n = Math.min(5, list.getChildCount());
        for (int k = 0; k < n; k++) {
            View rv = list.getChildAt(k);
            rv.setAlpha(0f);
            rv.setTranslationX(-dp(14));
            rv.animate().alpha(1f).translationX(0f).setStartDelay(150L + 50L * k).setDuration(400).setInterpolator(eo).start();
        }
    }

    /**
     * Keyboard terbuka? Tinggi keyboard dihitung dari area jendela yang terlihat. Saat terbuka: panel ditaruh tepat
     * di atas keyboard, piringan disembunyikan, dan bagian sampul/lirik/kontrol dilipat (seperti .typing di index), baik potret maupun lanskap.
     */
    private void checkIme() {
        if (!open || cardView == null) return;
        ViewGroup d = decor();
        boolean land = MusicPanelLayoutPolicy.useLandscapeColumns(
                d.getWidth(), d.getHeight(), den);
        // The panel is composed differently in portrait and landscape. Rebuild only the
        // view tree on rotation, preserving the query, scroll position and keyboard state.
        if (land != panelLandscape) {
            rebuildPanelForRotation();
            return;
        }
        android.graphics.Rect r = new android.graphics.Rect();
        d.getWindowVisibleDisplayFrame(r);
        int[] in = insets();
        int[] decorOnScreen = new int[2];
        d.getLocationOnScreen(decorOnScreen);
        int visibleBottom = r.bottom - decorOnScreen[1];
        int visibleGap = Math.max(0, d.getHeight() - visibleBottom - in[3]);
        int ime = visibleGap;
        boolean imeVisible = ime >= dp(80);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            try {
                android.view.WindowInsets wi = d.getRootWindowInsets();
                if (wi != null) {
                    boolean platformVisible = wi.isVisible(android.view.WindowInsets.Type.ime());
                    android.graphics.Insets platformIme = wi.getInsets(android.view.WindowInsets.Type.ime());
                    imeVisible = platformVisible && platformIme.bottom >= dp(80);
                    // With adjustResize the decor is already shortened: leave only a small gap.
                    if (imeVisible && visibleGap < dp(80)) ime = dp(8);
                    else if (!imeVisible) ime = 0;
                }
            } catch (RuntimeException ignored) { }
        }
        if (!imeVisible || ime < dp(1)) ime = 0;
        int decorH = d.getHeight(), decorW = d.getWidth();
        if (ime == imeShown && decorH == lastImeDecorHeight && decorW == lastImeDecorWidth) return;
        imeShown = ime;
        lastImeDecorHeight = decorH;
        lastImeDecorWidth = decorW;

        FrameLayout.LayoutParams cl = (FrameLayout.LayoutParams) cardView.getLayoutParams();
        int hor = cl.gravity & Gravity.HORIZONTAL_GRAVITY_MASK;
        if (ime > 0) {
            cl.gravity = hor | Gravity.BOTTOM;
            cl.bottomMargin = ime + in[3] + dp(8);
            int avail = Math.max(dp(120), d.getHeight() - cl.bottomMargin - in[1] - dp(8));
            cl.height = avail;
            if (panelBody != null) {
                ViewGroup.LayoutParams body = panelBody.getLayoutParams();
                body.height = ViewGroup.LayoutParams.MATCH_PARENT;
                panelBody.setLayoutParams(body);
                if (panelBody instanceof ScrollView) ((ScrollView) panelBody).setFillViewport(true);
            }
            if (playlistScroll != null) {
                ViewGroup.LayoutParams lp = playlistScroll.getLayoutParams();
                lp.height = 0;
                if (lp instanceof LinearLayout.LayoutParams) ((LinearLayout.LayoutParams) lp).weight = 1f;
                playlistScroll.setLayoutParams(lp);
            }
            if (topPart != null) topPart.setVisibility(View.GONE);
            if (dockRoot != null) dockRoot.setVisibility(View.INVISIBLE);
        } else {
            cl.gravity = hor | (land ? Gravity.CENTER_VERTICAL : Gravity.BOTTOM);
            cl.bottomMargin = in[3] + dp(land ? 10 : 28);
            int normalHeight = d.getHeight() - in[1] - in[3] - dp(land ? 20 : 40);
            cl.height = land ? Math.max(dp(120), normalHeight) : ViewGroup.LayoutParams.WRAP_CONTENT;
            if (panelBody != null) {
                ViewGroup.LayoutParams body = panelBody.getLayoutParams();
                body.height = land ? Math.max(dp(120), normalHeight) : ViewGroup.LayoutParams.WRAP_CONTENT;
                panelBody.setLayoutParams(body);
                if (panelBody instanceof ScrollView) ((ScrollView) panelBody).setFillViewport(land);
            }
            if (playlistScroll != null) {
                ViewGroup.LayoutParams lp = playlistScroll.getLayoutParams();
                if (land) {
                    lp.height = 0;
                    if (lp instanceof LinearLayout.LayoutParams) ((LinearLayout.LayoutParams) lp).weight = 1f;
                } else {
                    lp.height = dp(compactPanel ? 132 : 200);
                    if (lp instanceof LinearLayout.LayoutParams) ((LinearLayout.LayoutParams) lp).weight = 0f;
                }
                playlistScroll.setLayoutParams(lp);
            }
            if (topPart != null) topPart.setVisibility(View.VISIBLE);
            if (dockRoot != null) dockRoot.setVisibility(View.VISIBLE);
        }
        cardView.setLayoutParams(cl);
    }

    private void rebuildPanelForRotation() {
        if (!open || cardView == null) return;
        restorePanelAfterRotation = true;
        restorePanelQuery = search == null ? "" : search.getText().toString();
        restorePanelFocus = search != null && search.hasFocus();
        restorePanelIme = imeShown > 0;
        restorePanelScrollY = playlistScroll == null ? 0 : playlistScroll.getScrollY();

        try { decor().getViewTreeObserver().removeOnGlobalLayoutListener(imeWatch); }
        catch (RuntimeException ignored) { }
        if (scrim != null && scrim.getParent() instanceof ViewGroup) {
            ((ViewGroup) scrim.getParent()).removeView(scrim);
        }
        scrim = null;
        cardView = null;
        panelBody = null;
        topPart = null;
        art = null;
        list = null;
        search = null;
        playlistScroll = null;
        title = artist = lyrPrev = lyrCur = lyrNext = lyrPlain = tCur = tDur = count = timerBtn = null;
        open = false;
        imeShown = -1;
        lastImeDecorHeight = lastImeDecorWidth = -1;
        openPanel();
    }

    private View navigationTabs() {
        android.widget.HorizontalScrollView viewport = new android.widget.HorizontalScrollView(a);
        viewport.setHorizontalScrollBarEnabled(false);
        LinearLayout tabs = row();
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        String[] ids = {"playlist", "favorites", "online", "lyrics", "timer", "settings"};
        String[] labels = {"♫ Koleksi", "♡ Favorit", "⌕ Online", "Aa Lirik", "◷ Timer", "⚙ Studio"};
        for (int i = 0; i < ids.length; i++) {
            final String id = ids[i];
            LinearLayout tile = col();
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(dp(7), dp(5), dp(7), dp(5));
            boolean active = id.equals(activeTab);
            tile.setBackground(ui.rect(active ? KxUi.alpha(artworkAccent, .18f) : ui.PANEL2,
                    10, active ? artworkAccent : ui.LINE));
            TextView tab = ui.single(labels[i], 10, active ? artworkAccent : ui.TEXT, true);
            tab.setGravity(Gravity.CENTER);
            tab.setMaxLines(1);
            tab.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tile.addView(tab, new LinearLayout.LayoutParams(-1, -2));
            tile.setOnClickListener(v -> {
                activeTab = id;
                for (int k = 0; k < tabs.getChildCount(); k++) {
                    LinearLayout child = (LinearLayout) tabs.getChildAt(k);
                    TextView text = (TextView) child.getChildAt(0);
                    boolean selected = ids[k].equals(activeTab);
                    text.setTextColor(selected ? artworkAccent : ui.TEXT);
                    child.setBackground(ui.rect(selected ? KxUi.alpha(artworkAccent, .18f) : ui.PANEL2,
                            10, selected ? artworkAccent : ui.LINE));
                }
                if ("playlist".equals(id) || "favorites".equals(id)) {
                    listKey = "";
                    update();
                    if ("playlist".equals(id) && playlistScroll != null)
                        playlistScroll.post(() -> playlistScroll.fullScroll(View.FOCUS_DOWN));
                } else if ("online".equals(id)) {
                    showOnlineMusic();
                } else if ("lyrics".equals(id)) {
                    boolean enabled = !MusicNow.lyricsOn(a);
                    MusicNow.setLyricsOn(a, enabled);
                    KxToast.make(a, enabled ? "Lirik diaktifkan" : "Lirik dinonaktifkan",
                            android.widget.Toast.LENGTH_SHORT).show();
                    update();
                } else if ("timer".equals(id)) {
                    timer();
                } else if ("settings".equals(id)) {
                    showMusicSettings();
                }
            });
            LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(dp(88), -1);
            if (i > 0) tileLp.leftMargin = dp(6);
            tabs.addView(tile, tileLp);
        }
        viewport.addView(tabs, new android.widget.HorizontalScrollView.LayoutParams(-2, -1));
        return viewport;
    }

    /** Pengaturan native mengikuti kelompok opsi Musik pada index.html. */
    private void showMusicSettings() {
        SharedPreferences sp = a.getSharedPreferences(POS, 0);
        SharedPreferences musicPrefs = prefs();
        String[] options = {
                "Pemutar musik · " + (installed(a) ? "Aktif" : "Mati"),
                "Piringan musik · " + (discShown(a) ? "Tampil" : "Tersembunyi"),
                "Putar otomatis saat app dibuka · " + (musicPrefs.getBoolean("auto_play_on_launch", true) ? "Aktif" : "Mati"),
                "Tombol musik · ukuran & bagian terlihat",
                "Model pemutar",
                "Lirik · " + (MusicNow.lyricsOn(a) ? "Aktif" : "Mati"),
                "Equalizer musik",
                "Timer tidur",
                "Volume pemutar"
        };
        new KxDialog(a).setTitle("Pengaturan Musik")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        boolean installed = installed(a);
                        if (!installed) {
                            setInstalled(a, true);
                            if (disc != null) disc.setVisibility(View.VISIBLE);
                            KxToast.make(a, "Pemutar musik diaktifkan", android.widget.Toast.LENGTH_SHORT).show();
                        } else {
                            new KxDialog(a).setTitle("Pemutar musik")
                                    .setMessage("Menonaktifkan pemutar dan tombol musik? Playlist dan file lagu di HP tidak dihapus.")
                                    .setNegativeButton("Batal", null)
                                    .setPositiveButton("Nonaktifkan", (d, w) -> {
                                        setInstalled(a, false);
                                        if (disc != null) disc.setVisibility(View.GONE);
                                        KxMusicBubble.update(a);
                                        close();
                                    }).show();
                        }
                    } else if (which == 1) {
                        boolean shown = discShown(a);
                        setDiscShown(a, !shown);
                        if (disc != null) disc.setVisibility(!shown ? View.VISIBLE : View.GONE);
                        KxMusicBubble.update(a);
                    } else if (which == 2) {
                        boolean enabled = musicPrefs.getBoolean("auto_play_on_launch", true);
                        musicPrefs.edit().putBoolean("auto_play_on_launch", !enabled).apply();
                        KxToast.make(a, !enabled ? "Putar otomatis saat app dibuka: aktif"
                                : "Putar otomatis saat app dibuka: mati",
                                android.widget.Toast.LENGTH_SHORT).show();
                    } else if (which == 3) {
                        showMusicButtonSettings();
                    } else if (which == 4) {
                        String[] labels = KxMusicModelView.LABELS;
                        new KxDialog(a).setTitle("Model pemutar")
                                .setItems(labels, (d, selected) -> {
                                    String id = KxMusicModelView.IDS[selected];
                                    sp.edit().putString(KxMusicModelView.PREF_KEY, id).apply();
                                    applyCenterPlayerModel(id);
                                    if (playerModelButton != null) {
                                        playerModelButton.setText(labels[selected] + "  ▾");
                                        playerModelButton.setTextColor(artworkAccent);
                                    }
                                    update();
                                }).show();
                    } else if (which == 5) {
                        boolean enabled = !MusicNow.lyricsOn(a);
                        MusicNow.setLyricsOn(a, enabled);
                        KxToast.make(a, enabled ? "Lirik diaktifkan" : "Lirik dinonaktifkan",
                                android.widget.Toast.LENGTH_SHORT).show();
                        update();
                    } else if (which == 6) showEqualizerDialog();
                    else if (which == 7) timer();
                    else if (which == 8 && vol != null) {
                        vol.requestFocus();
                        KxToast.make(a, "Atur volume melalui slider di panel musik",
                                android.widget.Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    /** Pengaturan tombol musik mengikuti index.html: ukuran, area terlihat, 30 piringan, dan 30 ring EQ. */
    private void showMusicButtonSettings() {
        SharedPreferences sp = a.getSharedPreferences(POS, 0);
        LinearLayout content = col();
        content.setPadding(dp(18), dp(8), dp(18), dp(8));

        TextView sizeLabel = ui.text("Ukuran tombol musik · " + sp.getInt("size", 100) + "%", 12, ui.TEXT, true);
        content.addView(sizeLabel);
        SeekBar size = new SeekBar(a);
        size.setMax(100);
        size.setProgress(Math.max(0, Math.min(100, sp.getInt("size", 100) - 60)));
        content.addView(size, lp(-1, dp(36), 0, 2, 0, 8));

        TextView visibleLabel = ui.text("Bagian yang terlihat · " + sp.getInt("show", 88) + "%", 12, ui.TEXT, true);
        content.addView(visibleLabel);
        SeekBar visible = new SeekBar(a);
        visible.setMax(70);
        visible.setProgress(Math.max(0, Math.min(70, sp.getInt("show", 88) - 30)));
        content.addView(visible, lp(-1, dp(36), 0, 2, 0, 8));

        final String[] discStyles = {
                "Klasik", "Neon", "Emas", "Merah", "Biru", "Pelangi", "CD", "Bola", "Galaksi", "Putih",
                "Sakura", "Lautan", "Senja", "Hutan", "Karbon", "Retro", "Pastel", "Api", "Es", "Mint",
                "Lavender", "Gurun", "Bunga", "Matahari", "Bulan", "Hijau", "Ungu", "Oranye", "Toska", "Anggur"
        };
        String[] eqStyles = new String[30];
        for (int i = 0; i < eqStyles.length; i++) eqStyles[i] = String.format(java.util.Locale.ROOT, "Gaya %02d", i + 1);

        TextView discLabel = ui.text("Model piringan", 12, ui.TEXT, true);
        content.addView(discLabel, lp(-1, -2, 0, 8, 0, 3));
        android.widget.Button discChoice = ui.button(discStyles[Math.max(0, Math.min(29, sp.getInt("mu_disc", 0)))], false);
        content.addView(discChoice, lp(-1, -2, 0, 2, 0, 8));
        discChoice.setOnClickListener(v -> new KxDialog(a).setTitle("MODEL PIRINGAN")
                .setItems(discStyles, (d, which) -> {
                    sp.edit().putInt("mu_disc", which).apply();
                    discChoice.setText(discStyles[which]);
                    if (disc != null) disc.invalidate();
                    if (panelDisc != null) panelDisc.invalidate();
                    KxMusicBubble.update(a);
                }).show());

        TextView eqLabel = ui.text("Gaya equalizer melingkar", 12, ui.TEXT, true);
        content.addView(eqLabel, lp(-1, -2, 0, 4, 0, 3));
        android.widget.Button eqChoice = ui.button(eqStyles[Math.max(0, Math.min(29, sp.getInt("mu_eqr", 0)))], false);
        content.addView(eqChoice, lp(-1, -2, 0, 2, 0, 8));
        eqChoice.setOnClickListener(v -> new KxDialog(a).setTitle("GAYA EQUALIZER")
                .setItems(eqStyles, (d, which) -> {
                    sp.edit().putInt("mu_eqr", which).apply();
                    eqChoice.setText(eqStyles[which]);
                    if (disc != null) disc.invalidate();
                    if (panelDisc != null) panelDisc.invalidate();
                    KxMusicBubble.update(a);
                }).show());

        CheckBox ringEq = new CheckBox(a);
        ringEq.setText("Tampilkan equalizer melingkar");
        ringEq.setTextColor(ui.TEXT);
        ringEq.setTextSize(13);
        ringEq.setChecked(sp.getBoolean("mu_eq", true));
        content.addView(ringEq, lp(-1, -2, 0, 4, 0, 2));

        size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser) sizeLabel.setText("Ukuran tombol musik · " + (value + 60) + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        visible.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser) visibleLabel.setText("Bagian yang terlihat · " + (value + 30) + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });

        new KxDialog(a).setTitle("TOMBOL MUSIK")
                .setView(content)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Terapkan", (d, w) -> {
                    sp.edit().putInt("size", size.getProgress() + 60)
                            .putInt("show", visible.getProgress() + 30)
                            .putBoolean("mu_eq", ringEq.isChecked()).apply();
                    KxMusicBubble.update(a);
                    if (disc != null) { disc.invalidate(); place(); }
                    if (panelDisc != null) panelDisc.invalidate();
                    update();
                }).show();
    }

    /** Entry point for Settings > Music, matching the legacy index settings placement. */
    void showMusicButtonSettingsFromApp() {
        if (ui == null) ui = KxUi.current();
        if (ui == null) ui = new KxUi(a, KxUi.lastColors(a));
        showMusicButtonSettings();
    }

    void showEqualizerSettingsFromApp() {
        if (ui == null) ui = KxUi.current();
        if (ui == null) ui = new KxUi(a, KxUi.lastColors(a));
        showEqualizerDialog();
    }

    private boolean isFavorite(String uri) {
        if (uri == null || uri.isEmpty()) return false;
        try {
            JSONArray a = new JSONArray(prefs().getString("favorites_json", "[]"));
            for (int i = 0; i < a.length(); i++) if (uri.equals(a.optString(i))) return true;
        } catch (Exception ignored) { }
        return false;
    }

    private void toggleFavorite(String uri) {
        if (uri == null || uri.isEmpty()) return;
        try {
            JSONArray a = new JSONArray(prefs().getString("favorites_json", "[]"));
            ArrayList<String> values = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                String old = a.optString(i, "");
                if (!old.isEmpty() && !values.contains(old)) values.add(old);
            }
            if (values.contains(uri)) values.remove(uri); else values.add(uri);
            JSONArray out = new JSONArray();
            for (String value : values) out.put(value);
            prefs().edit().putString("favorites_json", out.toString()).apply();
            listKey = "";
            update();
        } catch (Exception ignored) { }
    }

    private View headerRow() {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout brand = col();
        brand.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout logo = row();
        logo.setGravity(Gravity.CENTER_VERTICAL);
        logo.addView(ui.single("Keey", 21, ui.TEXT, true));
        { KxBoltX bx = new KxBoltX(a, 21, ui.ACCENT, true); logo.addView(bx, bx.tight(logo)); }
        logo.addView(ui.single(" Musik", 21, ui.TEXT, true));
        brand.addView(logo);
        TextView subtitle = ui.single("AUDIO STUDIO  ·  PREMIUM PLAYER", 8.5f, artworkAccent, true);
        subtitle.setLetterSpacing(0.12f);
        brand.addView(subtitle);
        r.addView(brand);
        // Output route lives in a full-width status card below the playback controls.
        View settings = iconBtn("settings", artworkAccent, ui.PANEL2, ui.LINE);
        settings.setContentDescription("Pengaturan musik");
        settings.setOnClickListener(v -> showMusicSettings());
        r.addView(settings, lp(dp(34), dp(34), 6, 0, 4, 0));
        View favorites = iconBtn("heart", artworkAccent, ui.PANEL2, ui.LINE);
        favorites.setContentDescription("Favorit / Playlist");
        favorites.setOnClickListener(v -> {
            activeTab = "favorites".equals(activeTab) ? "playlist" : "favorites";
            listKey = "";
            if (search != null) search.setText("");
            update();
        });
        r.addView(favorites, lp(dp(34), dp(34), 4, 0, 4, 0));
        r.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        if (onClose != null) { // panel di luar aplikasi: sama seperti index (buka app + power di pojok atas)
            View open = iconBtn("launch", 0xFFFFFFFF, ui.PANEL2, ui.LINE);
            open.setOnClickListener(v -> {
                try {
                    a.startActivity(new android.content.Intent(a, MainActivity.class)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
                } catch (RuntimeException ignored) { }
                close();
            });
            r.addView(open, lp(dp(36), dp(36), 0, 0, 8, 0));
            View pw = iconBtn("power", 0xFFFFFFFF, ui.PANEL2, ui.LINE);
            pw.setOnClickListener(v -> confirmShutdown());
            r.addView(pw, lp(dp(36), dp(36), 0, 0, 8, 0));
        }
        return r;
    }

    /** Active route card: only the connected Bluetooth audio-device battery is shown. */
    private View outputStatusRow() {
        LinearLayout card = col();
        card.setPadding(dp(10), dp(8), dp(10), dp(8));
        card.setBackground(ui.rect(ui.PANEL2, 11, ui.LINE));

        LinearLayout row = row();
        row.setGravity(Gravity.CENTER_VERTICAL);
        outIcon = new KxIconView(a, "speaker", artworkAccent);
        row.addView(outIcon, lp(dp(24), dp(24), 0, 0, 9, 0));

        LinearLayout identity = col();
        identity.setGravity(Gravity.CENTER_VERTICAL);
        outLabel = ui.text("Speaker HP", 11.5f, ui.TEXT, true);
        outLabel.setSingleLine(true);
        outLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        identity.addView(outLabel);
        outMeta = ui.text("OUTPUT INTERNAL", 9, ui.MUTED, true);
        outMeta.setSingleLine(true);
        outMeta.setEllipsize(android.text.TextUtils.TruncateAt.END);
        identity.addView(outMeta, lp(-1, -2, 0, 1, 0, 0));
        row.addView(identity, new LinearLayout.LayoutParams(0, -2, 1f));

        deviceBattery = row();
        deviceBattery.setGravity(Gravity.CENTER_VERTICAL);
        batIcon = new KxIconView(a, "battery", ui.MUTED);
        deviceBattery.addView(batIcon, lp(dp(15), dp(15), 0, 0, 3, 0));
        batLabel = ui.text("", 10, ui.MUTED, true);
        deviceBattery.addView(batLabel);
        row.addView(deviceBattery, lp(-2, -2, 5, 0, 0, 0));

        card.addView(row);
        TextView change = ui.text("GANTI OUTPUT  ›", 9, artworkAccent, true);
        change.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        change.setPadding(0, dp(7), 0, 0);
        card.addView(change, lp(-1, -2, 0, 0, 0, 0));
        card.setContentDescription("Output audio aktif. Ketuk untuk membuka pengaturan Bluetooth.");
        card.setOnClickListener(v -> openAudioOutputSettings());
        change.setOnClickListener(v -> openAudioOutputSettings());
        updateOutput();
        return card;
    }

    private void openAudioOutputSettings() {
        try {
            a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));
        } catch (RuntimeException unavailable) {
            try { a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)); }
            catch (RuntimeException ignored) { }
        }
    }

    private void updateOutput() {
        if (outIcon == null || outLabel == null) return;
        long now = android.os.SystemClock.uptimeMillis();
        if (now - outAt < 2500) return;
        outAt = now;
        KxAudioOut.Info o = KxAudioOut.current(a);
        if (o == null) return;

        String type = o.type == null ? "speaker" : o.type;
        String icon = "bt_salon".equals(type) || "bt_speaker".equals(type) ? "bt_speaker"
                : "bt_headset".equals(type) ? "bt_headset"
                : "bt_tws".equals(type) ? "bt_tws"
                : "bt".equals(type) ? "bt"
                : "headset".equals(type) ? "headset" : "speaker";
        outIcon.setIcon(icon);
        outIcon.setColor(artworkAccent);
        outLabel.setText(o.name == null || o.name.trim().isEmpty() ? "Perangkat audio" : o.name);

        boolean bluetooth = AudioOutputDevicePolicy.isBluetoothType(type);
        String kind = "bt_tws".equals(type) ? "BLUETOOTH · TWS"
                : "bt_headset".equals(type) ? "BLUETOOTH · HEADSET"
                : "bt_salon".equals(type) ? "BLUETOOTH · SPEAKER SALON"
                : "bt_speaker".equals(type) ? "BLUETOOTH · SPEAKER"
                : "bt".equals(type) ? "BLUETOOTH · AUDIO"
                : "headset".equals(type) ? "KABEL / USB · HEADSET" : "OUTPUT INTERNAL";
        if (outMeta != null) outMeta.setText(kind);

        // No battery badge at all when the audio peripheral doesn't publish its level.
        boolean hasBattery = bluetooth && AudioOutputDevicePolicy.hasBatteryLevel(o.battery);
        deviceBattery.setVisibility(hasBattery ? View.VISIBLE : View.GONE);
        batIcon.setVisibility(hasBattery ? View.VISIBLE : View.GONE);
        batLabel.setVisibility(hasBattery ? View.VISIBLE : View.GONE);
        batLabel.setText(hasBattery ? "BT " + o.battery + "%" : "");
        batLabel.setTextColor(hasBattery && o.battery <= 20 ? 0xFFFF6464 : ui.MUTED);

        if (bluetooth && KxAudioOut.btPermissionMissing(a)
                && !prefs().getBoolean("bt_asked", false) && android.os.Build.VERSION.SDK_INT >= 31) {
            prefs().edit().putBoolean("bt_asked", true).apply();
            try { a.requestPermissions(new String[]{android.Manifest.permission.BLUETOOTH_CONNECT}, 77); }
            catch (RuntimeException ignored) { }
        }
    }

    private View iconBtn(String icon, int color, int bg, int line) {
        FrameLayout b = new FrameLayout(a);
        b.setBackground(ui.rect(bg, 18, line));
        b.addView(new KxIconView(a, icon, color), new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        return b;
    }

    /** Sama seperti tombol power di index: konfirmasi, lalu matikan musik dan keluar. */
    private void confirmShutdown() {
        new KxDialog(a)
                .setMessage(Lang.t("Matikan musik dan semua proses aplikasi, lalu keluar? Perubahan yang belum disimpan akan hilang."))
                .setNegativeButton(Lang.t("Batal"), null)
                .setPositiveButton(Lang.t("Keluar"), (d, w) -> KxMusicBubble.shutdownAll(a))
                .show();
    }

    /** Circular seekbar mengelilingi artwork; drag pada lingkaran mengubah posisi lagu. */
    private final class RingSeekView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float progress;
        private boolean dragging;
        RingSeekView(Context context) { super(context); setLayerType(View.LAYER_TYPE_SOFTWARE, null); }
        void setProgress(float value) { progress = Math.max(0f, Math.min(1f, value)); invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float d=getResources().getDisplayMetrics().density;
            float side=Math.min(getWidth(),getHeight()), pad=dp(5);
            RectF arc=new RectF((getWidth()-side)/2+pad,(getHeight()-side)/2+pad,
                    (getWidth()+side)/2-pad,(getHeight()+side)/2-pad);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(dp(3)); paint.setColor(KxUi.alpha(artworkAccent,.22f));
            canvas.drawArc(arc,-90,360,false,paint);
            paint.setStrokeWidth(dp(4)); paint.setColor(artworkAccent);
            canvas.drawArc(arc,-90,360*progress,false,paint);
            float angle=(float)Math.toRadians(-90+360*progress);
            float radius=arc.width()/2;
            float cx=arc.centerX()+(float)Math.cos(angle)*radius;
            float cy=arc.centerY()+(float)Math.sin(angle)*radius;
            paint.setStyle(Paint.Style.FILL); paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(cx,cy,dp(4),paint);
        }
        @Override public boolean onTouchEvent(MotionEvent event) {
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN || event.getActionMasked()==MotionEvent.ACTION_MOVE) {
                dragging=true;
                float dx=event.getX()-getWidth()/2f, dy=event.getY()-getHeight()/2f;
                double angle=Math.atan2(dy,dx)+Math.PI/2;
                if(angle<0) angle+=Math.PI*2;
                float value=(float)(angle/(Math.PI*2));
                setProgress(value);
                int duration=MusicPlaybackService.durationMs();
                if(duration>0 && tCur!=null) tCur.setText(time((long)(duration*value)));
                return true;
            }
            if(event.getActionMasked()==MotionEvent.ACTION_UP) {
                if(dragging) {
                    int duration=MusicPlaybackService.durationMs();
                    if(duration>0) MusicPlaybackService.seekTo((int)(duration*progress));
                }
                dragging=false; performClick(); return true;
            }
            if(event.getActionMasked()==MotionEvent.ACTION_CANCEL) { dragging=false; return true; }
            return true;
        }
        @Override public boolean performClick() { super.performClick(); return true; }
    }

    private void applyCenterPlayerModel(String id) {
        boolean cassette = "cassette".equals(id);
        if (playerModelView != null) {
            playerModelView.setModel(id);
            playerModelView.setVisibility(cassette ? View.GONE : View.VISIBLE);
        }
        if (centerCassetteView != null) {
            centerCassetteView.setVisibility(cassette ? View.VISIBLE : View.GONE);
            centerCassetteView.invalidate();
        }
    }

    /** Premium artwork stage shared by vinyl, cassette, deck, reel, CD and spectrum models. */
    private View playerArtwork() {
        FrameLayout shell = new FrameLayout(a);
        GradientDrawable shellBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{KxUi.mix(artworkAccent, 0xFF17263E, 0.34f), 0xFF070D18, 0xFF101B2C});
        shellBg.setCornerRadius(dp(18));
        shellBg.setStroke(Math.max(1, dp(1)), KxUi.alpha(artworkAccent, 0.72f));
        shell.setBackground(shellBg);
        shell.setPadding(dp(7), dp(7), dp(7), dp(7));
        shell.setElevation(dp(5));

        FrameLayout stage = new FrameLayout(a);
        playerArtStage = stage;
        playerModelView = new KxMusicModelView(a);
        centerCassetteView = new KxCassetteView(a, artworkAccent);
        stage.addView(playerModelView, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        stage.addView(centerCassetteView, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        shell.addView(stage, new FrameLayout.LayoutParams(-1, -1));

        TextView brand = ui.single("KEEYX  •  AUDIO STUDIO", 8.5f, 0xFFF2F7FF, true);
        brand.setLetterSpacing(0.12f);
        brand.setPadding(dp(8), dp(5), dp(8), dp(5));
        brand.setBackground(ui.rect(0xB90A1220, 8, KxUi.alpha(artworkAccent, 0.54f)));
        FrameLayout.LayoutParams brandLp = new FrameLayout.LayoutParams(-2, -2,
                Gravity.TOP | Gravity.LEFT);
        brandLp.leftMargin = dp(7);
        brandLp.topMargin = dp(7);
        shell.addView(brand, brandLp);

        TextView visual = ui.single("◖  LIVE VISUALIZER  ◗", 8, artworkAccent, true);
        visual.setLetterSpacing(0.08f);
        visual.setPadding(dp(8), dp(4), dp(8), dp(4));
        visual.setBackground(ui.rect(0xB9091321, 7, KxUi.alpha(artworkAccent, 0.40f)));
        FrameLayout.LayoutParams visualLp = new FrameLayout.LayoutParams(-2, -2,
                Gravity.BOTTOM | Gravity.RIGHT);
        visualLp.rightMargin = dp(7);
        visualLp.bottomMargin = dp(7);
        shell.addView(visual, visualLp);

        String selected = a.getSharedPreferences(POS, 0).getString(KxMusicModelView.PREF_KEY, "vinyl");
        applyCenterPlayerModel(selected);
        shell.setContentDescription("Artwork album dan animasi pemutar KeeyX Musik");
        return shell;
    }

    /** Featured Now Playing card for Audio Studio; compact mode retains a slim track label. */
    private View nowRow(boolean featured) {
        LinearLayout now = col();
        now.setGravity(Gravity.CENTER_VERTICAL);
        now.setPadding(featured ? dp(12) : dp(2), featured ? dp(10) : dp(1),
                featured ? dp(12) : dp(2), featured ? dp(10) : dp(1));
        if (featured) now.setBackground(ui.rect(ui.PANEL2, 13, ui.LINE));

        if (featured) {
            TextView eyebrow = ui.text("NOW PLAYING", 8.5f, artworkAccent, true);
            eyebrow.setLetterSpacing(0.14f);
            now.addView(eyebrow, lp(-1, -2, 0, 0, 0, 3));
        }
        title = ui.text("Tidak ada musik diputar", featured ? 19 : 12,
                ui.MUTED, featured);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setGravity(Gravity.CENTER_VERTICAL);
        artist = ui.single("", featured ? 12.5f : 11, ui.MUTED, false);
        artist.setVisibility(View.GONE);
        now.addView(title, lp(-1, -2, 0, 0, 0, featured ? 3 : 0));
        now.addView(artist);
        return now;
    }

    private View playerModelPicker() {
        LinearLayout wrap = row();
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = ui.text("PLAYER DECK  ·  VISUAL STYLE", 9, ui.MUTED, true);
        label.setLetterSpacing(0.08f);
        wrap.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
        playerModelButton = smallBtn("Vinyl  ▾");
        playerModelButton.setTextColor(artworkAccent);
        playerModelButton.setOnClickListener(v -> {
            String[] labels = KxMusicModelView.LABELS;
            new KxDialog(a).setTitle("Pilih Model Pemutar dan Overlay").setItems(labels, (dlg, which) -> {
                String id = KxMusicModelView.IDS[which];
                a.getSharedPreferences(POS, 0).edit().putString(KxMusicModelView.PREF_KEY, id).apply();
                applyCenterPlayerModel(id);
                update();
                KxMusicBubble.update(a);
                if (playerModelView != null) playerModelView.setModel(id);
                if (playerModelButton != null) {
                    playerModelButton.setText(labels[which] + "  ▾");
                    playerModelButton.setTextColor(artworkAccent);
                }
            }).show();
        });
        String current = a.getSharedPreferences(POS, 0).getString(KxMusicModelView.PREF_KEY, "vinyl");
        int selected = 0;
        for (int i=0;i<KxMusicModelView.IDS.length;i++) if (KxMusicModelView.IDS[i].equals(current)) selected=i;
        playerModelButton.setText(KxMusicModelView.LABELS[selected] + "  ▾");
        wrap.addView(playerModelButton);
        return wrap;
    }

    /** One-touch studio tools, wired to the app's existing audio features. */
    private View quickActionStrip() {
        android.widget.HorizontalScrollView scroller = new android.widget.HorizontalScrollView(a);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setFillViewport(false);
        LinearLayout rail = row();
        rail.setGravity(Gravity.CENTER_VERTICAL);
        rail.addView(featureTile("EQ", "Equalizer", this::showEqualizerDialog));
        rail.addView(featureTile("Aa", "Lirik", () -> {
            boolean enabled = !MusicNow.lyricsOn(a);
            MusicNow.setLyricsOn(a, enabled);
            KxToast.make(a, enabled ? "Lirik diaktifkan" : "Lirik dinonaktifkan",
                    android.widget.Toast.LENGTH_SHORT).show();
            update();
        }), lp(-2, -1, 6, 0, 0, 0));
        rail.addView(featureTile("BT", "Output", this::openAudioOutputSettings),
                lp(-2, -1, 6, 0, 0, 0));
        rail.addView(featureTile("◷", "Timer", this::timer),
                lp(-2, -1, 6, 0, 0, 0));
        rail.addView(featureTile("♫", "Musik online", this::showOnlineMusic),
                lp(-2, -1, 6, 0, 0, 0));
        scroller.addView(rail, new android.widget.HorizontalScrollView.LayoutParams(-2, -1));
        return scroller;
    }

    private View featureTile(String glyph, String label, Runnable action) {
        LinearLayout tile = col();
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(10), dp(5), dp(10), dp(5));
        tile.setMinimumWidth(dp(76));
        tile.setBackground(ui.rect(ui.PANEL2, 10, KxUi.alpha(artworkAccent, 0.32f)));
        TextView icon = ui.text(glyph, 14, artworkAccent, true);
        icon.setGravity(Gravity.CENTER);
        tile.addView(icon, lp(-1, dp(22), 0, 0, 0, 1));
        TextView caption = ui.text(label, 9, ui.TEXT, true);
        caption.setGravity(Gravity.CENTER);
        caption.setMaxLines(1);
        caption.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tile.addView(caption);
        tile.setContentDescription(label);
        tile.setOnClickListener(v -> {
            KxHaptics.tick(v);
            action.run();
        });
        return tile;
    }

    private View lyricsBox() {
        // Index menampilkan lirik sebagai tiga baris tepat di bawah artwork,
        // bukan kartu berwarna besar yang tetap kosong ketika belum ada lirik.
        LinearLayout b = col();
        b.setGravity(Gravity.CENTER_HORIZONTAL);
        b.setPadding(dp(4), dp(1), dp(4), dp(1));
        b.setBackgroundColor(0x00000000);
        b.setMinimumHeight(dp(28));
        lyricsSurface = b;
        lyrPrev = lyricLine(11.5f, ui.MUTED, false, 0.72f);
        lyrCur = lyricLine(14, artworkAccent, true, 1f);
        lyrNext = lyricLine(11.5f, ui.MUTED, false, 0.72f);
        b.addView(lyrPrev);
        b.addView(lyrCur, lp(-1, -2, 0, 2, 0, 2));
        b.addView(lyrNext);
        lyrPlain = ui.text("", 12.5f, ui.TEXT, false);
        lyrPlain.setGravity(Gravity.CENTER);
        lyrPlainScroll = new ScrollView(a);
        lyrPlainScroll.setFillViewport(false);
        lyrPlainScroll.addView(lyrPlain);
        lyrPlainScroll.setVisibility(View.GONE);
        b.addView(lyrPlainScroll, new LinearLayout.LayoutParams(-1, dp(72)));
        b.setVisibility(View.GONE);
        return b;
    }

    private TextView lyricLine(float sp, int color, boolean bold, float alpha) {
        TextView t = ui.text("", sp, color, bold);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setAlpha(alpha);
        return t;
    }

    /** Warna kontrol mengikuti aksen aktif KeeyX (termasuk warna klub), bukan tint biru Android. */
    private void tintMusicSeekBar(SeekBar bar) {
        if (bar == null || ui == null) return;
        try {
            int accent = artworkAccent;
            android.content.res.ColorStateList tint = android.content.res.ColorStateList.valueOf(accent);
            bar.setProgressTintList(tint);
            bar.setThumbTintList(tint);
            bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    KxUi.alpha(ui.MUTED, 0.42f)));
        } catch (Throwable ignored) { }
    }

    private View seekRow() {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        tCur = ui.single("0:00", 11.5f, ui.MUTED, false);
        tDur = ui.single("0:00", 11.5f, ui.MUTED, false);
        seek = new SeekBar(a);
        seek.setMax(1000);
        tintMusicSeekBar(seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (user) { int d = MusicPlaybackService.durationMs(); if (d > 0) tCur.setText(time((long) d * v / 1000)); }
            }
            @Override public void onStartTrackingTouch(SeekBar s) { seeking = true; }
            @Override public void onStopTrackingTouch(SeekBar s) {
                seeking = false;
                int d = MusicPlaybackService.durationMs();
                if (d > 0) MusicPlaybackService.seekTo((int) ((long) d * s.getProgress() / 1000));
            }
        });
        r.addView(tCur);
        r.addView(seek, new LinearLayout.LayoutParams(0, dp(32), 1f));
        r.addView(tDur);
        return r;
    }

    private View controls() {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        String[] ic = {"prev", "play", "next", "stop"};
        String[] act = {MusicPlaybackService.ACTION_PREV, null, MusicPlaybackService.ACTION_NEXT, MusicPlaybackService.ACTION_STOP};
        for (int i = 0; i < ic.length; i++) {
            View b = ctl(ic[i], i == 1);
            final String ac = act[i];
            if (i == 1) {
                playBtn = b;
                b.setOnClickListener(v -> {
                    if (activeQueueSize() == 0) {
                        if ("online".equals(prefs().getString("queue_source", "local"))) showOnlineMusic();
                        else host.addSongs();
                        return;
                    }
                    boolean playing = MusicPlaybackService.isPlaying();
                    MusicPlaybackService.command(a, playing ? MusicPlaybackService.ACTION_PAUSE : MusicPlaybackService.ACTION_PLAY);
                });
            } else b.setOnClickListener(v -> MusicPlaybackService.command(a, ac));
            LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(0, dp(i == 1 ? 52 : 42), i == 1 ? 1.18f : 1f);
            if (i > 0) buttonLp.leftMargin = dp(7);
            r.addView(b, buttonLp);
        }
        modeBtn = ctl("shuffle", false);
        modeBtn.setOnClickListener(v -> {
            int n = (MusicPlaybackService.getPlayMode(a) + 1) % 3;
            MusicPlaybackService.setPlayMode(a, n);
            KxToast.make(a, MusicPlaybackService.playModeLabel(n), android.widget.Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams modeLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
        modeLp.leftMargin = dp(7);
        r.addView(modeBtn, modeLp);
        return r;
    }

    /** Tactile glass controls with a dedicated glowing play/pause action. */
    private View ctl(String icon, boolean primary) {
        FrameLayout b = new FrameLayout(a);
        GradientDrawable skin = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                primary
                        ? new int[]{KxUi.mix(artworkAccent, 0xFFFFFFFF, 0.16f), artworkAccent,
                                KxUi.mix(artworkAccent, 0xFF081220, 0.36f)}
                        : new int[]{0xFF202D41, 0xFF0C1422});
        skin.setCornerRadius(dp(primary ? 17 : 13));
        skin.setStroke(Math.max(1, dp(primary ? 1.5f : 1)), primary
                ? KxUi.alpha(artworkAccent, 0.92f) : ui.LINE);
        b.setBackground(skin);
        b.setElevation(dp(primary ? 8 : 3));
        KxIconView v = new KxIconView(a, icon, 0xFFFFFFFF);
        b.addView(v, new FrameLayout.LayoutParams(dp(primary ? 25 : 20),
                dp(primary ? 25 : 20), Gravity.CENTER));
        b.setTag(v);
        b.setContentDescription(primary ? "Putar atau jeda" : icon);
        return b;
    }

    private void setIcon(View b, String icon) {
        if (b != null && b.getTag() instanceof KxIconView) ((KxIconView) b.getTag()).setIcon(icon);
    }

    private View volumeRow() {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        muteIcon = new KxIconView(a, MusicPlaybackService.isMuted(a) ? "volmute" : "vol",
                MusicPlaybackService.isMuted(a) ? 0xFFFF8A8A : artworkAccent);
        muteButton = new FrameLayout(a);
        muteButton.setContentDescription(MusicPlaybackService.isMuted(a) ? "Suarakan musik" : "Bisukan musik");
        muteButton.setOnClickListener(v -> {
            boolean on = !MusicPlaybackService.isMuted(a);
            MusicPlaybackService.setMuted(a, on);
            syncMute();
        });
        muteButton.addView(muteIcon, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        r.addView(muteButton, new LinearLayout.LayoutParams(dp(34), dp(34)));
        syncMute();
        vol = new SeekBar(a);
        vol.setMax(100);
        tintMusicSeekBar(vol);
        vol.setProgress(MusicPlaybackService.getVolumePercent(a));
        vol.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) { if (user) MusicPlaybackService.setVolume(a, v); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        r.addView(vol, new LinearLayout.LayoutParams(0, dp(32), 1f));
        TextView eqButton = ui.single("EQ", 12, ui.TEXT, true);
        eqButton.setGravity(Gravity.CENTER);
        eqButton.setPadding(dp(9), dp(5), dp(9), dp(5));
        GradientDrawable eqBg = new GradientDrawable();
        eqBg.setColor(ui.PANEL);
        eqBg.setStroke(dp(1), ui.ACCENT);
        eqBg.setCornerRadius(dp(8));
        eqButton.setBackground(eqBg);
        eqButton.setOnClickListener(v -> showEqualizerDialog());
        r.addView(eqButton, new LinearLayout.LayoutParams(dp(44), dp(32)));
        return r;
    }

    /** Dialog Equalizer native: 5 pita, preset, bass boost; hanya mengubah efek audio sesi aktif. */
    private void showEqualizerDialog() {
        LinearLayout content = col();
        content.setPadding(dp(18), dp(8), dp(18), dp(8));

        android.widget.Switch enabled = new android.widget.Switch(a);
        enabled.setTextColor(ui.TEXT);
        enabled.setChecked(MusicEqualizer.enabled(a));
        enabled.setText(enabled.isChecked() ? "Equalizer: Hidup" : "Equalizer: Mati");
        content.addView(enabled, lp(-1, -2, 0, 0, 0, 2));

        TextView stateHint = ui.text(
                MusicEqualizer.status(a) + " · Profil awal datar 0 dB; Bass Boost 0% sampai Anda menaikkannya.",
                11, ui.MUTED, false);
        content.addView(stateHint, lp(-1, -2, 0, 0, 0, 10));
        Runnable refreshEqStatus = () -> content.postDelayed(
                () -> stateHint.setText(MusicEqualizer.status(a)
                        + " · Profil awal datar 0 dB; Bass Boost 0% sampai Anda menaikkannya."), 250);

        final int[] gains = MusicEqualizer.gains(a);
        TextView presetTitle = ui.single("Preset", 12, ui.MUTED, true);
        content.addView(presetTitle, lp(-1, -2, 0, 4, 0, 4));

        android.widget.HorizontalScrollView presetScroll = new android.widget.HorizontalScrollView(a);
        presetScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout presetRow = row();
        final TextView[] presetChips = new TextView[EqPresets.CUSTOM];
        final Runnable syncPresetSelection = () -> {
            int selected = EqPresets.match(gains);
            presetTitle.setText("Preset • " + EqPresets.NAMES[selected]);
            for (int i = 0; i < presetChips.length; i++) {
                styleEqualizerPresetChip(presetChips[i], i == selected);
            }
        };

        for (int p = 0; p < EqPresets.CUSTOM; p++) {
            final int preset = p;
            TextView chip = ui.single(EqPresets.NAMES[p], 11, ui.TEXT, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(10), dp(7), dp(10), dp(7));
            presetChips[p] = chip;
            styleEqualizerPresetChip(chip, false);
            chip.setOnClickListener(v -> {
                int[] selected = EqPresets.preset(preset);
                // Sinkronkan buffer UI juga. Tanpa ini, menggeser pita setelah memilih
                // preset akan menulis ulang empat pita lain memakai nilai sebelum preset.
                System.arraycopy(selected, 0, gains, 0, EqPresets.BANDS);
                MusicEqualizer.setGains(a, gains);
                refreshEqStatus.run();
                for (int b = 0; b < bandBars.length; b++) {
                    bandBars[b].setProgress(gains[b] + 12);
                    bandValues[b].setText(gains[b] + " dB");
                }
                syncPresetSelection.run();
            });
            presetRow.addView(chip, lp(-2, -2, 0, 0, 6, 0));
        }
        presetScroll.addView(presetRow);
        content.addView(presetScroll, lp(-1, -2, 0, 0, 0, 12));
        syncPresetSelection.run();

        bandBars = new SeekBar[EqPresets.BANDS];
        bandValues = new TextView[EqPresets.BANDS];
        for (int b = 0; b < EqPresets.BANDS; b++) {
            final int band = b;
            LinearLayout line = row();
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(ui.single(EqPresets.LABELS[b], 12, ui.TEXT, true),
                    new LinearLayout.LayoutParams(dp(62), -2));
            SeekBar bar = new SeekBar(a);
            bar.setMax(24);
            bar.setProgress(gains[b] + 12);
            tintMusicSeekBar(bar);
            bandBars[b] = bar;
            line.addView(bar, new LinearLayout.LayoutParams(0, dp(34), 1f));
            TextView value = ui.single(gains[b] + " dB", 11, ui.MUTED, false);
            value.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            bandValues[b] = value;
            line.addView(value, new LinearLayout.LayoutParams(dp(48), -2));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seek, int progress, boolean fromUser) {
                    if (!fromUser) return;
                    gains[band] = EqPresets.clampDb(progress - 12);
                    value.setText(gains[band] + " dB");
                    MusicEqualizer.setGains(a, gains);
                    refreshEqStatus.run();
                    syncPresetSelection.run();
                }
                @Override public void onStartTrackingTouch(SeekBar seek) { }
                @Override public void onStopTrackingTouch(SeekBar seek) { }
            });
            content.addView(line, lp(-1, -2, 0, 2, 0, 2));
        }

        LinearLayout bassHeader = row();
        bassHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView bassTitle = ui.single("Bass Boost", 12, ui.TEXT, true);
        bassHeader.addView(bassTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        int initialBass = MusicEqualizer.bass(a);
        TextView bassValue = ui.single((initialBass / 10) + "%", 11, ui.MUTED, true);
        bassValue.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        bassHeader.addView(bassValue, new LinearLayout.LayoutParams(dp(48), -2));
        content.addView(bassHeader, lp(-1, -2, 0, 12, 0, 2));

        SeekBar bass = new SeekBar(a);
        bass.setMax(1000);
        bass.setProgress(initialBass);
        tintMusicSeekBar(bass);
        bass.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seek, int progress, boolean fromUser) {
                if (fromUser) {
                    MusicEqualizer.setBass(a, progress);
                    refreshEqStatus.run();
                    bassValue.setText((progress / 10) + "%");
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seek) { }
            @Override public void onStopTrackingTouch(SeekBar seek) { }
        });
        content.addView(bass, lp(-1, dp(36), 0, 0, 0, 4));

        enabled.setOnCheckedChangeListener((button, checked) -> {
            button.setText(checked ? "Equalizer: Hidup" : "Equalizer: Mati");
            MusicEqualizer.setEnabled(a, checked);
            refreshEqStatus.run();
        });

        // ScrollView adalah child langsung panel FrameLayout milik AlertDialog.
        // Pasang FrameLayout.LayoutParams secara eksplisit agar Android 12 tidak
        // menerima ViewGroup.LayoutParams generik saat measureChildWithMargins().
        android.widget.ScrollView scroll = new android.widget.ScrollView(a);
        scroll.setFillViewport(true);
        scroll.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        content.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.addView(content, new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        new KxDialog(a)
                .setTitle("Equalizer")
                .setView(scroll)
                .setPositiveButton("Selesai", null)
                .show();
    }

    private void styleEqualizerPresetChip(TextView chip, boolean selected) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(selected ? KxUi.alpha(ui.ACCENT, 0.14f) : ui.PANEL);
        bg.setStroke(Math.max(1, dp(selected ? 2 : 1)), selected ? ui.ACCENT : ui.LINE);
        bg.setCornerRadius(dp(9));
        chip.setBackground(bg);
        chip.setTextColor(selected ? ui.ACCENT : ui.TEXT);
    }

    private SeekBar[] bandBars;
    private TextView[] bandValues;

    private LinearLayout playlist(boolean land) {
        LinearLayout p = col();
        p.setPadding(dp(12), dp(12), dp(12), dp(12));
        p.setBackground(ui.rect(ui.PANEL2, 14, ui.LINE));
        LinearLayout hdr = row();
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout libraryTitle = col();
        libraryTitle.addView(ui.text("YOUR LIBRARY", 8.5f, artworkAccent, true));
        libraryTitle.addView(ui.text("Playlist & Queue", 15, ui.TEXT, true));
        hdr.addView(libraryTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView onlineList = smallBtn("Daftar Online");
        onlineList.setOnClickListener(v -> showOnlineQueue());
        hdr.addView(onlineList, wrapLp(dp(76), 5));
        TextView online = smallBtn("Cari Online");
        online.setOnClickListener(v -> showOnlineMusic());
        hdr.addView(online, wrapLp(dp(72), 5));
        count = ui.single("0 lokal · 0 online", 9.5f, ui.MUTED, true);
        hdr.addView(count, wrapLp(-2, 8));
        p.addView(hdr);
        LinearLayout sr = row();
        search = new EditText(a);
        ui.styleInput(search);
        search.setSingleLine(true);
        search.setHint("Cari koleksi musik…");
        search.setTextSize(13);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setOnEditorActionListener((v, act, ev) -> {
            android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(v.getWindowToken(), 0);
            v.clearFocus();
            return true;
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { listKey = ""; }
            @Override public void afterTextChanged(Editable e) { }
        });
        sr.addView(search, new LinearLayout.LayoutParams(0, dp(40), 1f));
        timerBtn = smallBtn("⏱ Timer");
        timerBtn.setOnClickListener(v -> timer());
        sr.addView(timerBtn, wrapLp(dp(40), 6));
        p.addView(sr, lp(-1, -2, 0, 8, 0, 8));
        list = col();
        playlistScroll = new ScrollView(a);
        playlistScroll.setVerticalScrollBarEnabled(false);
        playlistScroll.addView(list);
        int portraitQueueHeight = standalone ? 220 : 200;
        p.addView(playlistScroll, land ? new LinearLayout.LayoutParams(-1, 0, 1f)
                : new LinearLayout.LayoutParams(-1, dp(portraitQueueHeight)));
        // Hanya panel yang benar-benar berada di dalam MainActivity boleh mengelola
        // playlist lokal. Floating activity / fallback di luar aplikasi adalah remote-only:
        // jangan tampilkan aksi Tambah Lagu maupun Kosongkan Playlist di sana.
        // Aksi tambah/kosongkan hanya muncul di dalam aplikasi; panel floating luar aplikasi remote-only.
        boolean canManageLocalQueue = !(a instanceof KxMusicPanelActivity)
                && !standalone && onClose == null;
        if (canManageLocalQueue) {
            LinearLayout br = row();
            TextView add = smallBtn("＋ Tambah Lagu");
            add.setOnClickListener(v -> host.addSongs());
            br.addView(add, new LinearLayout.LayoutParams(0, dp(40), 1.4f));
            TextView clr = smallBtn("Kosongkan");
            clr.setOnClickListener(v -> clearQueue());
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, dp(40), 1f);
            cl.leftMargin = dp(6);
            br.addView(clr, cl);
            p.addView(br, lp(-1, -2, 0, 8, 0, 0));
            LinearLayout backupRow = row();
            TextView backup = smallBtn("Backup Playlist");
            backup.setOnClickListener(v -> MusicPlaylistBackup.launchExport(a));
            backupRow.addView(backup, new LinearLayout.LayoutParams(0, dp(38), 1f));
            TextView restore = smallBtn("Restore Playlist");
            restore.setOnClickListener(v -> MusicPlaylistBackup.launchImport(a));
            LinearLayout.LayoutParams restoreLp = new LinearLayout.LayoutParams(0, dp(38), 1f);
            restoreLp.leftMargin = dp(6);
            backupRow.addView(restore, restoreLp);
            p.addView(backupRow, lp(-1, -2, 0, 6, 0, 0));
        }
        return p;
    }

    /** Pencarian katalog musik Online (Audius API) tanpa mengganti antrean lokal. */
    private void showOnlineQueue() {
        android.content.SharedPreferences p = prefs();
        ArrayList<String> uris = new ArrayList<>(), names = new ArrayList<>();
        try {
            org.json.JSONArray u = new org.json.JSONArray(p.getString("online_queue_json", "[]"));
            org.json.JSONArray n = new org.json.JSONArray(p.getString("online_queue_names", "[]"));
            for (int i=0;i<u.length();i++) uris.add(u.optString(i,""));
            for (int i=0;i<n.length();i++) names.add(MusicNow.cleanName(n.optString(i,"")));
        } catch(Exception ignored) { }
        LinearLayout root=col(); root.setPadding(dp(12),dp(8),dp(12),dp(8));
        TextView countOnline=ui.text(uris.size()+" lagu di playlist online",12,ui.MUTED,false); root.addView(countOnline);
        ScrollView scroll=new ScrollView(a); LinearLayout rows=col(); scroll.addView(rows);
        for(int i=0;i<uris.size();i++){
            final int at=i; final String uri=uris.get(i);
            final String label=i<names.size()&&!names.get(i).isEmpty()?names.get(i):"Lagu Online "+(i+1);
            LinearLayout item=row(); item.setGravity(Gravity.CENTER_VERTICAL);
            TextView name=ui.text(label,13,ui.TEXT,true); name.setMaxLines(1); name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            item.addView(name,new LinearLayout.LayoutParams(0,-2,1f));
            TextView play=smallBtn("Putar"); play.setOnClickListener(v->{MusicPlaybackService.addOnlineTrack(a,uri,true);KxToast.make(a,"Memutar: "+label,android.widget.Toast.LENGTH_SHORT).show();});
            item.addView(play,wrapLp(dp(42),5));
            TextView del=smallBtn("✕");
            del.setTextSize(17); del.setTextColor(ui.ACCENT);
            del.setContentDescription("Hapus lagu dari playlist online");
            del.setOnClickListener(v->new KxDialog(a)
                    .setTitle("Hapus lagu online?")
.setMessage("\""+label+"\" akan dihapus dari playlist Online KeeyX. Lagu lokal tidak akan terpengaruh.")
                    .setNegativeButton("Batal",null)
                    .setPositiveButton("Ya, hapus",(dlg,w)->{
                        MusicPlaybackService.removeOnlineTrackAt(a,at,uri);
                        rows.removeView(item);
                        countOnline.setText(Math.max(0,rows.getChildCount())+" lagu di playlist online");
                    }).show());
            item.addView(del,wrapLp(dp(36),4)); rows.addView(item);
        }
        if(uris.isEmpty()){TextView empty=ui.text("Playlist online kosong. Cari lagu lalu tekan + untuk menyimpan.",13,ui.MUTED,false);empty.setPadding(0,dp(12),0,dp(12));rows.addView(empty);}
        root.addView(scroll,new LinearLayout.LayoutParams(-1,dp(280)));
        new android.app.AlertDialog.Builder(a).setTitle("Playlist Online").setView(root).setPositiveButton("Selesai",null).show();
    }

    private void showOnlineMusic() {
        LinearLayout root = col();
        root.setPadding(dp(14), dp(10), dp(14), dp(8));
        LinearLayout searchRow = row();
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText query = new EditText(a);
        ui.styleInput(query);
        query.setSingleLine(true);
        query.setTextSize(14);
        query.setHint("Cari judul atau artis…");
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
                | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        searchRow.addView(query, new LinearLayout.LayoutParams(0, dp(44), 1f));
        TextView searchButton = smallBtn("Cari");
        searchRow.addView(searchButton, wrapLp(dp(40), 8));
        root.addView(searchRow);

        TextView status = ui.text("Memuat lagu populer…", 12, ui.MUTED, false);
        status.setPadding(0, dp(8), 0, dp(6));
        root.addView(status);
        LinearLayout results = col();
        ScrollView scroll = new ScrollView(a);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.addView(results);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        final android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(a)
                .setTitle("Musik Online")
                .setView(root)
                .setNegativeButton("Tutup", null)
                .create();
        final int[] requestGeneration = {0};
        Runnable[] request = new Runnable[1];
        request[0] = () -> {
            final int generation = ++requestGeneration[0];
            String term = query.getText().toString().trim();
            status.setText(term.isEmpty() ? "Memuat lagu populer…" : "Mencari: " + term);
            results.removeAllViews();
            TextView loading = ui.text("Mengambil daftar lagu…", 13, ui.MUTED, false);
            loading.setGravity(Gravity.CENTER);
            loading.setPadding(0, dp(18), 0, dp(18));
            results.addView(loading);
            String url = term.isEmpty() ? AudiusApi.trendingUrl() : AudiusApi.searchUrl(term);
            new Thread(() -> {
                List<AudiusApi.Track> tracks;
                String error = null;
                try { tracks = AudiusApi.fetch(url); }
                catch (Exception e) { tracks = new ArrayList<>(); error = e.getMessage(); }
                final List<AudiusApi.Track> found = tracks;
                final String problem = error;
                a.runOnUiThread(() -> {
                    // Ignore stale responses: a slower previous query must never replace
                    // the results of the most recent search.
                    if (!dialog.isShowing() || generation != requestGeneration[0]) return;
                    results.removeAllViews();
                    if (problem != null) {
                        status.setText("Koneksi Online gagal. Periksa internet lalu coba lagi.");
                        TextView detail = ui.text(problem, 11, ui.MUTED, false);
                        results.addView(detail);
                        return;
                    }
                    status.setText(found.size() + " lagu tersedia");
                    if (found.isEmpty()) {
                        TextView empty = ui.text("Tidak ada lagu yang ditemukan.", 13, ui.MUTED, false);
                        empty.setGravity(Gravity.CENTER);
                        empty.setPadding(0, dp(18), 0, dp(18));
                        results.addView(empty);
                        return;
                    }
                    for (AudiusApi.Track track : found) {
                        LinearLayout item = row();
                        item.setGravity(Gravity.CENTER_VERTICAL);
                        item.setPadding(dp(8), dp(7), dp(4), dp(7));
                        LinearLayout info = col();
                        TextView name = ui.text(track.title, 13, ui.TEXT, true);
                        name.setMaxLines(1);
                        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                        TextView by = ui.text(track.artist, 11, ui.MUTED, false);
                        by.setMaxLines(1);
                        by.setEllipsize(android.text.TextUtils.TruncateAt.END);
                        info.addView(name);
                        info.addView(by);
                        item.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
                        TextView add = smallBtn("+");
                        add.setContentDescription("Tambahkan ke antrean");
                        add.setOnClickListener(v -> {
                            MusicPlaybackService.addOnlineTrack(a, AudiusApi.queueUri(track), false);
                            KxToast.make(a, "Ditambahkan ke antrean: " + track.title,
                                    android.widget.Toast.LENGTH_SHORT).show();
                        });
                        item.addView(add, wrapLp(dp(34), 5));
                        item.setOnClickListener(v -> {
                            MusicPlaybackService.addOnlineTrack(a, AudiusApi.queueUri(track), true);
                            KxToast.make(a, "Memutar: " + track.title,
                                    android.widget.Toast.LENGTH_SHORT).show();
                            dialog.dismiss();
                        });
                        View line = new View(a);
                        line.setBackgroundColor(ui.LINE);
                        results.addView(item);
                        results.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
                    }
                });
            }, "KeeyX-OnlineMusic").start();
        };
        dialog.setOnDismissListener(d -> requestGeneration[0]++);
        searchButton.setOnClickListener(v -> request[0].run());
        query.setOnEditorActionListener((v, action, event) -> {
            android.view.inputmethod.InputMethodManager im =
                    (android.view.inputmethod.InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(query.getWindowToken(), 0);
            request[0].run();
            return true;
        });
        dialog.setOnShowListener(d -> request[0].run());
        dialog.show();
        if (dialog.getWindow() != null) {
            root.setLayoutParams(new ViewGroup.LayoutParams(-1, -1));
            android.view.Window window = dialog.getWindow();
            window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            // Re-measure against the live dialog window after keyboard and orientation changes.
            // The old fixed screen-height snapshot could leave the result list clipped after rotation.
            final int[] appliedSize = {-1, -1};
            Runnable fitOnlineDialog = () -> {
                if (!dialog.isShowing() || dialog.getWindow() == null) return;
                android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
                android.view.View decorView = dialog.getWindow().getDecorView();
                int availableW = decorView.getWidth() > 0 ? decorView.getWidth() : dm.widthPixels;
                int availableH = decorView.getHeight() > 0 ? decorView.getHeight() : dm.heightPixels;
                int width = Math.max(dp(200), Math.min(dp(520), availableW - dp(28)));
                int height = Math.max(dp(160), Math.min(dp(620), availableH - dp(24)));
                if (width != appliedSize[0] || height != appliedSize[1]) {
                    appliedSize[0] = width;
                    appliedSize[1] = height;
                    dialog.getWindow().setLayout(width, height);
                }
            };
            window.setLayout(Math.max(dp(200), Math.min(dp(520),
                    a.getResources().getDisplayMetrics().widthPixels - dp(28))),
                    Math.max(dp(160), Math.min(dp(620),
                            a.getResources().getDisplayMetrics().heightPixels - dp(24))));
            window.getDecorView().addOnLayoutChangeListener((v, left, top, right, bottom,
                    oldLeft, oldTop, oldRight, oldBottom) -> {
                if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop)
                    v.post(fitOnlineDialog);
            });
            window.getDecorView().post(fitOnlineDialog);
        }
    }

    private TextView smallBtn(String s) {
        TextView b = ui.single(s, 12.5f, ui.TEXT, false);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(10), 0, dp(10), 0);
        b.setBackground(ui.rect(ui.PANEL2, 10, ui.LINE));
        return b;
    }

    private void timer() {
        final int[] mins = {15, 30, 45, 60, 90, 0};
        String[] labels = {"15 menit", "30 menit", "45 menit", "60 menit", "90 menit", "Matikan timer"};
        new KxDialog(a).setTitle("Timer tidur").setItems(labels, (dlg, w) -> {
            MusicPlaybackService.setSleepTimer(a, mins[w]);
            KxToast.make(a, mins[w] == 0 ? "Timer dimatikan" : "Musik dijeda dalam " + mins[w] + " menit",
                    android.widget.Toast.LENGTH_SHORT).show();
        }).setNegativeButton("Batal", null).show();
    }

    private void clearQueue() {
        if (queueSize() == 0) return;
        new KxDialog(a).setTitle("Kosongkan playlist?")
                .setMessage("Semua lagu dihapus dari playlist. File di HP tidak dihapus.")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Kosongkan", (dlg, w) -> {
                    prefs().edit().putString("local_queue_json", "[]").putString("local_queue_names", "[]").apply();
                    if ("local".equals(prefs().getString("queue_source", "local"))) {
                        android.content.Intent i = new android.content.Intent(a, MusicPlaybackService.class)
                                .setAction(MusicPlaybackService.ACTION_QUEUE)
                                .putStringArrayListExtra(MusicPlaybackService.EXTRA_URIS, new ArrayList<>());
                        MusicPlaybackService.startQueue(a, i);
                    }
                    listKey = "";
                }).show();
    }

    private void playIndex(int idx) {
        List<String> uris = queueUris();
        if (idx < 0 || idx >= uris.size()) return;
        if ("online".equals(activeQueueSource())) {
            android.content.Intent jump = new android.content.Intent(a, MusicPlaybackService.class)
                    .setAction(MusicPlaybackService.ACTION_JUMP).putExtra(MusicPlaybackService.EXTRA_INDEX, idx);
            MusicPlaybackService.startQueue(a, jump);
            return;
        }
        android.content.Intent i = new android.content.Intent(a, MusicPlaybackService.class)
                .setAction(MusicPlaybackService.ACTION_QUEUE)
                .putStringArrayListExtra(MusicPlaybackService.EXTRA_URIS, new ArrayList<>(uris))
                .putExtra(MusicPlaybackService.EXTRA_INDEX, idx);
        MusicPlaybackService.startQueue(a, i);
    }

    // ================================================================== pembaruan

    private SharedPreferences prefs() { return a.getSharedPreferences(PREF, 0); }

    private int activeQueueSize() {
        String source = prefs().getString("queue_source", "local");
        String key = "online".equals(source) ? "online_queue_json" : "local_queue_json";
        try { return new JSONArray(prefs().getString(key, "[]")).length(); }
        catch (Exception ignored) { return 0; }
    }

    private String activeQueueSource() {
        return "online".equals(prefs().getString("queue_source", "local")) ? "online" : "local";
    }

    private String activeQueueUrisKey() { return "online".equals(activeQueueSource()) ? "online_queue_json" : "local_queue_json"; }
    private String activeQueueNamesKey() { return "online".equals(activeQueueSource()) ? "online_queue_names" : "local_queue_names"; }

    private int queueSize() {
        // Render the same source that MusicPlaybackService currently owns; local and online
        // queues remain separately persisted and are never silently substituted for each other.
        try { return new JSONArray(prefs().getString(activeQueueUrisKey(), "[]")).length(); }
        catch (Exception ignored) { return 0; }
    }

    private List<String> queueUris() {
        List<String> out = new ArrayList<>();
        try {
            JSONArray q = new JSONArray(prefs().getString(activeQueueUrisKey(), "[]"));
            for (int i = 0; i < q.length(); i++) out.add(q.optString(i));
        } catch (Exception ignored) { }
        return out;
    }

    private List<String> queueNames(int n) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray q = new JSONArray(prefs().getString(activeQueueNamesKey(), "[]"));
            for (int i = 0; i < q.length(); i++) out.add(MusicNow.cleanName(q.optString(i)));
        } catch (Exception ignored) { }
        List<String> uris = queueUris();
        while (out.size() < n && out.size() < uris.size()) {
            String u = uris.get(out.size());
            String last = android.net.Uri.parse(u).getLastPathSegment();
            if (last != null && last.contains("/")) last = last.substring(last.lastIndexOf('/') + 1);
            out.add(MusicNow.cleanName(last == null ? "Lagu " + (out.size() + 1) : last));
        }
        return out;
    }

    /** Cahaya ambient artwork hanya di sudut; pusat panel tetap solid mengikuti tema. */
    private static final class ArtworkCornerGlowDrawable extends android.graphics.drawable.Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF bounds = new RectF();
        private final float radius;
        private int baseColor, accentColor;
        private android.graphics.RadialGradient[] corners = new android.graphics.RadialGradient[4];

        ArtworkCornerGlowDrawable(float radiusPx, int base, int accent) {
            radius = radiusPx;
            baseColor = base;
            accentColor = accent;
            border.setStyle(Paint.Style.STROKE);
            border.setStrokeWidth(Math.max(1f, radiusPx / 14f));
            rebuild();
        }
        void setColors(int base, int accent) {
            if (baseColor == base && accentColor == accent) return;
            baseColor = base; accentColor = accent; rebuild(); invalidateSelf();
        }
        private void rebuild() {
            Rect b = getBounds();
            float w = Math.max(1, b.width()), h = Math.max(1, b.height());
            float r = Math.max(radius, Math.max(w, h) * .48f);
            int soft = KxUi.alpha(accentColor, .24f);
            int clear = KxUi.alpha(accentColor, 0f);
            corners[0] = new android.graphics.RadialGradient(b.left, b.top, r, new int[]{soft, clear}, null, Shader.TileMode.CLAMP);
            corners[1] = new android.graphics.RadialGradient(b.right, b.top, r, new int[]{soft, clear}, null, Shader.TileMode.CLAMP);
            corners[2] = new android.graphics.RadialGradient(b.left, b.bottom, r, new int[]{soft, clear}, null, Shader.TileMode.CLAMP);
            corners[3] = new android.graphics.RadialGradient(b.right, b.bottom, r, new int[]{soft, clear}, null, Shader.TileMode.CLAMP);
            bounds.set(b);
            clip.reset();
            clip.addRoundRect(bounds, radius, radius, Path.Direction.CW);
        }
        @Override protected void onBoundsChange(Rect b) { rebuild(); }
        @Override public void draw(Canvas canvas) {
            if (bounds.isEmpty()) return;
            int save = canvas.save();
            canvas.clipPath(clip);
            fill.setShader(null); fill.setColor(baseColor);
            canvas.drawRoundRect(bounds, radius, radius, fill);
            for (android.graphics.RadialGradient shader : corners) {
                glow.setShader(shader);
                canvas.drawRect(bounds, glow);
            }
            glow.setShader(null);
            border.setColor(KxUi.alpha(accentColor, .24f));
            canvas.drawRoundRect(bounds, radius, radius, border);
            canvas.restoreToCount(save);
        }
        @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); glow.setAlpha(alpha); border.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(android.graphics.ColorFilter filter) {
            fill.setColorFilter(filter); glow.setColorFilter(filter); border.setColorFilter(filter); invalidateSelf();
        }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Beri permukaan panel nuansa warna artwork tanpa mengganti tema dasar KeeyX. */
    private void syncArtworkPanelColors() {
        if (lastPanelArtworkAccent == artworkAccent) return;
        lastPanelArtworkAccent = artworkAccent;
        if (cardView != null && ui != null && cardView.getForeground() instanceof ArtworkCornerGlowDrawable) {
            ((ArtworkCornerGlowDrawable) cardView.getForeground()).setColors(0x00000000, artworkAccent);
        }
        if (panelWallpaperShade != null && ui != null) {
            android.graphics.drawable.GradientDrawable shade =
                    new android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[]{ui.PANEL,
                                    KxUi.mix(ui.PANEL, ui.BG, 0.34f),
                                    ui.BG});
            shade.setCornerRadius(dp(14));
            // Jangan menutup wallpaper sepenuhnya: artwork harus tetap terbaca sebagai
            // latar blur yang lembut, sementara panel gelap menjaga kontras teks.
            shade.setAlpha(184);
            panelWallpaperShade.setBackground(shade);
        }
        if (lyricsSurface != null) {
            // Index menampilkan lirik sebagai teks di atas panel, bukan kartu/tombol
            // berwarna. Artwork hanya mewarnai teks aktif, tidak menjadi latar lirik.
            lyricsSurface.setBackgroundColor(0x00000000);
        }
    }

    private void update() {
        if (dockRoot != null && !open && imeShown <= 0
                && (dockRoot.getVisibility() == View.VISIBLE) != discWanted()) place();
        SharedPreferences sp = prefs();
        boolean playing = MusicPlaybackService.isPlaying(); // Sumber status tunggal: keadaan MediaPlayer yang benar-benar berjalan.
        KxMusicAnimationClock.setPlaying(playing);
        MusicNow.Snap s = MusicNow.poll(a, open);
        // Semua kontrol musik mengikuti artwork lagu aktif; tanpa artwork gunakan tema aktif.
        artworkAccent = s != null && s.art != null && !s.art.isRecycled()
                ? KxArtworkPalette.accent(s.art, ui == null ? 0xFFE6EAF0 : ui.ACCENT)
                : (ui == null ? 0xFFE6EAF0 : ui.ACCENT);
        if (panelWallpaper != null) {
            Bitmap wallpaperArt = s == null ? null : s.art;
            if (wallpaperArt != panelWallpaperArt) {
                panelWallpaperArt = wallpaperArt;
                panelWallpaper.setImageBitmap(wallpaperArt);
                panelWallpaper.setVisibility(wallpaperArt == null ? View.GONE : View.VISIBLE);
            }
        }
        syncArtworkPanelColors();
        tintMusicSeekBar(seek);
        tintMusicSeekBar(vol);
        if (bandBars != null) for (SeekBar band : bandBars) tintMusicSeekBar(band);
        int size = queueSize();
        boolean has = s.uri.length() > 0;
        KxUi cur = KxUi.current();
        if (disc != null) {
            disc.setAccent(artworkAccent);
            disc.setModel(sp.getString(KxMusicModelView.PREF_KEY, "vinyl"));
            disc.setArt(has ? s.art : null);
            disc.setPlaying(playing);
            refreshDockButtons();
        }
        if (panelDisc != null) {
            panelDisc.setAccent(artworkAccent);
            panelDisc.setModel(sp.getString(KxMusicModelView.PREF_KEY, "vinyl"));
            panelDisc.setArt(has ? s.art : null);
            panelDisc.setPlaying(playing);
        }
        if (panelCassette != null) {
            panelCassette.setArt(has ? s.art : null);
            panelCassette.setInfo(has ? s.title : "Belum ada lagu", has ? s.artist : "");
            panelCassette.setPlaybackState(playing ? "Playing" : (has ? "Paused" : "Stopped"));
        }
        String selectedPlayerModel = sp.getString(KxMusicModelView.PREF_KEY, "vinyl");
        if (playerModelView != null) {
            playerModelView.setArt(has ? s.art : null);
            playerModelView.setAccent(artworkAccent);
            playerModelView.setPlaying(playing);
            playerModelView.setModel(selectedPlayerModel);
            playerModelView.setVisibility("cassette".equals(selectedPlayerModel) ? View.GONE : View.VISIBLE);
        }
        if (centerCassetteView != null) {
            centerCassetteView.setArt(has ? s.art : null);
            centerCassetteView.setPlaybackState(playing ? "Playing" : (has ? "Paused" : "Stopped"));
            centerCassetteView.setVisibility("cassette".equals(selectedPlayerModel) ? View.VISIBLE : View.GONE);
        }
        if (playerModelButton != null) {
            playerModelButton.setTextColor(artworkAccent);
            int selectedIndex = 1;
            for (int i = 0; i < KxMusicModelView.IDS.length; i++) {
                if (KxMusicModelView.IDS[i].equals(selectedPlayerModel)) { selectedIndex = i; break; }
            }
            playerModelButton.setText(KxMusicModelView.LABELS[selectedIndex] + "  ▾");
        }
        if (!open || title == null) return;

        String key = s.uri + "|" + (s.art != null);
        // Artwork thumbnail is optional in the index-matched panel. Never abort the
        // remaining playback-state refresh when no thumbnail view is attached.
        if (art != null && !key.equals(artKey)) {
            artKey = key;
            if (has && s.art != null) art.setImageBitmap(s.art);
            else art.setImageResource(com.keey.x.R.drawable.keeyx_icon);
        }
        title.setText(has ? s.title : "Tidak ada musik diputar");
        title.setTextColor(has ? ui.TEXT : ui.MUTED);
        artist.setText(has ? (s.artist.length() > 0 ? s.artist : (s.uri.startsWith("https") ? "KeeyX Online" : "Musik offline")) : "");
        artist.setVisibility(has ? View.VISIBLE : View.GONE);
        updateOutput();
        setIcon(playBtn, playing ? "pause" : "play");
        int mode = MusicPlaybackService.getPlayMode(a);
        setIcon(modeBtn, mode == MusicPlaybackService.MODE_SHUFFLE ? "shuffle" : mode == MusicPlaybackService.MODE_REPEAT ? "repeat" : "seq");
        modeBtn.setBackground(ui.rect(mode == 0 ? ui.PANEL2 : KxUi.alpha(artworkAccent, 0.18f), 10, mode == 0 ? ui.LINE : artworkAccent));
        timerBtn.setTextColor(MusicPlaybackService.sleepAt(a) > 0 ? artworkAccent : ui.TEXT);

        int pos = MusicPlaybackService.positionMs(), dur = MusicPlaybackService.durationMs();
        if (pos < 0) pos = has ? sp.getInt("position_ms", 0) : 0;
        if (dur > 0) pos = Math.max(0, Math.min(pos, dur));
        if (!seeking) {
            if (ringSeek != null) ringSeek.setProgress(dur > 0 ? (float) pos / dur : 0f);
            if (seek != null) seek.setProgress(MusicOverlayProgressPolicy.toPermille(pos, dur));
            if (tCur != null) tCur.setText(time(pos));
        }
        if (tDur != null) tDur.setText(time(Math.max(0, dur)));
        if (seek != null) seek.setEnabled(MusicOverlayProgressPolicy.canSeek(dur));
        if (!vol.isPressed()) vol.setProgress(MusicPlaybackService.getVolumePercent(a));
        syncMute();

        // lirik
        if (!has) lyr("", "", "", null);
        else if (!MusicNow.lyricsOn(a)) lyr("", "Pencarian lirik dimatikan", "", null);
        else if (s.lrc == null) lyr("", s.lyricsLoading ? "Mencari lirik…" : "Lirik tidak ditemukan", "", null);
        else if (!s.lrc.synced) {
            StringBuilder b = new StringBuilder();
            for (String l : s.lrc.lines) { if (b.length() > 0) b.append('\n'); b.append(l); }
            lyr(null, null, null, b.toString());
        } else {
            int i = s.lrc.indexAt(pos);
            lyr(s.lrc.line(i - 1), i < 0 ? "♪" : s.lrc.line(i), s.lrc.line(i + 1), null);
        }

        // playlist
        int idx = sp.getInt("queue_index", 0);
        String q = search == null ? "" : search.getText().toString().trim().toLowerCase(Locale.ROOT);
        String favoritesJson = sp.getString("favorites_json", "[]");
        // Daftar dibangun ulang hanya bila ISI antrean / pencarian berubah. Ganti lagu cukup mewarnai ulang 2 baris
        // (dulu 250 baris dibangun ulang tiap ganti lagu & tiap 0,4 detik dibuat string pembanding besar -> sentuhan macet).
        String source = activeQueueSource();
        String qj = sp.getString(activeQueueUrisKey(), ""), qn = sp.getString(activeQueueNamesKey(), "");
        int localSize = 0, onlineSize = 0;
        try { localSize = new JSONArray(sp.getString("local_queue_json", "[]")).length(); } catch (Exception ignored) { }
        try { onlineSize = new JSONArray(sp.getString("online_queue_json", "[]")).length(); } catch (Exception ignored) { }
        count.setText(localSize + " lokal · " + onlineSize + " online");
        boolean dataChanged = listKey.isEmpty() || !(qj == lastQJson || qj.equals(lastQJson))
                || !(qn == lastQNames || qn.equals(lastQNames)) || !q.equals(lastQuery)
                || !favoritesJson.equals(lastFavoritesJson) || !activeTab.equals(lastActiveTab);
        if (dataChanged || !source.equals(lastRenderedQueueSource)) {
            lastRenderedQueueSource = source;
            listKey = "built";
            lastQJson = qj; lastQNames = qn; lastQuery = q;
            lastFavoritesJson = favoritesJson; lastActiveTab = activeTab;
            list.removeAllViews();
            rowByIndex.clear();
            List<String> names = queueNames(size);
            int shown = 0;
            for (int i = 0; i < names.size(); i++) {
                String n = names.get(i);
                String uri = queueUriAt(i);
                if (!q.isEmpty() && !n.toLowerCase(Locale.ROOT).contains(q)) continue;
                if ("favorites".equals(activeTab) && !isFavorite(uri)) continue;
                View rv = songRow(i, n, false);
                rowByIndex.put(i, rv);
                list.addView(rv);
                shown++;
            }
            if (shown == 0) {
                TextView e = ui.text(size == 0
                        ? ("online".equals(source) ? "Playlist online kosong. Cari lagu online untuk menambahkannya."
                           : (standalone ? "Playlist lokal kosong. Tambahkan lagu dari dalam aplikasi atau buka Cari Online." : "Belum ada lagu. Ketuk Tambah lagu dari HP."))
                        : "Tidak ada lagu yang cocok.", 12, ui.MUTED, false);
                e.setGravity(Gravity.CENTER);
                e.setPadding(0, dp(14), 0, dp(14));
                list.addView(e);
            }
            markedIdx = -1;
            if (animRows) { animRows = false; if (q.isEmpty() && shown > 0) animateRowsIn(); }
        }
        int want = has ? idx : -1;
        if (want != markedIdx) {
            styleRow(markedIdx, false);
            styleRow(want, true);
            markedIdx = want;
            if (q.isEmpty()) scrollToSong(want);
        }
    }

    private final java.util.HashMap<Integer, View> rowByIndex = new java.util.HashMap<>();
    private String lastQJson, lastQNames, lastQuery = "";
    private String lastFavoritesJson = "", lastActiveTab = "";
    private int markedIdx = -1;

    /** Seperti index.html: lagu yang diputar digulir ke posisi teratas playlist (urutan lagu tidak diubah). */
    private void scrollToSong(int i) {
        final View row = rowByIndex.get(i);
        if (row == null || !(list.getParent() instanceof ScrollView)) return;
        final ScrollView box = (ScrollView) list.getParent();
        box.post(() -> box.scrollTo(0, row.getTop()));
    }

    /** Warnai satu baris playlist sebagai lagu yang sedang diputar / biasa. */
    private void styleRow(int i, boolean current) {
        View v = i < 0 ? null : rowByIndex.get(i);
        if (!(v instanceof LinearLayout)) return;
        LinearLayout r = (LinearLayout) v;
        r.setBackground(current ? ui.rect(KxUi.alpha(ui.ACCENT, 0.16f), 9, KxUi.alpha(ui.ACCENT, 0.5f)) : null);
        if (r.getChildCount() >= 1 && r.getChildAt(0) instanceof TextView) {
            TextView t = (TextView) r.getChildAt(0);
            Object nm = t.getTag();
            if (nm instanceof String) t.setText(current ? "♪ " + nm : (String) nm);
            t.setTextColor(current ? ui.ACCENT : ui.TEXT);
            t.setTypeface(t.getTypeface(), current ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }
    }

    private void lyr(String p, String c, String n, String plain) {
        if (lyricsSurface == null) return;
        boolean hasPlain = plain != null && !plain.trim().isEmpty();
        boolean hasTimed = !hasPlain && ((p != null && !p.trim().isEmpty())
                || (c != null && !c.trim().isEmpty()) || (n != null && !n.trim().isEmpty()));
        lyricsSurface.setVisibility(hasPlain || hasTimed ? View.VISIBLE : View.GONE);
        if (hasPlain) {
            lyrPrev.setVisibility(View.GONE); lyrCur.setVisibility(View.GONE); lyrNext.setVisibility(View.GONE);
            lyrPlainScroll.setVisibility(View.VISIBLE);
            if (!plain.contentEquals(lyrPlain.getText())) lyrPlain.setText(plain);
            return;
        }
        lyrPlainScroll.setVisibility(View.GONE);
        lyrPrev.setVisibility(View.VISIBLE); lyrCur.setVisibility(View.VISIBLE); lyrNext.setVisibility(View.VISIBLE);
        String prev = p == null ? "" : p, current = c == null ? "" : c, next = n == null ? "" : n;
        if (!prev.contentEquals(lyrPrev.getText())) lyrPrev.setText(prev);
        if (!current.contentEquals(lyrCur.getText())) lyrCur.setText(current);
        if (!next.contentEquals(lyrNext.getText())) lyrNext.setText(next);
    }

    private String queueUriAt(int index) {
        try {
            org.json.JSONArray arr = new org.json.JSONArray(prefs().getString(activeQueueUrisKey(), "[]"));
            return index >= 0 && index < arr.length() ? arr.optString(index, "") : "";
        } catch (org.json.JSONException ignored) { return ""; }
    }

    private View songRow(final int i, String name, boolean current) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(10), dp(4), dp(4), dp(4));
        r.setMinimumHeight(dp(38));
        if (current) r.setBackground(ui.rect(KxUi.alpha(ui.ACCENT, 0.16f), 9, KxUi.alpha(ui.ACCENT, 0.5f)));
        // Seperti index: tanpa nomor; lagu yang diputar diberi "♪ " di depan judul dan diwarnai aksen.
        TextView t = ui.single(current ? "♪ " + name : name, 13, current ? ui.ACCENT : ui.TEXT, current);
        t.setTag(name);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        final String expectedUri = queueUriAt(i);
        TextView fav = smallBtn(isFavorite(expectedUri) ? "♥" : "♡");
        fav.setTextColor(isFavorite(expectedUri) ? ui.ACCENT : ui.MUTED);
        fav.setContentDescription(isFavorite(expectedUri) ? "Hapus dari favorit" : "Tambah ke favorit");
        fav.setOnClickListener(v -> toggleFavorite(expectedUri));
        r.addView(fav, new LinearLayout.LayoutParams(dp(34), dp(34)));
        TextView del = smallBtn("×");
        if ("online".equals(activeQueueSource())) del.setVisibility(View.GONE);
        del.setTextSize(18);
        del.setTextColor(ui.ACCENT);
        del.setGravity(Gravity.CENTER);
        del.setContentDescription("Hapus lagu dari playlist lokal");
        del.setOnClickListener(v -> new KxDialog(a)
                .setTitle("Hapus lagu offline?")
                .setMessage("\"" + name + "\" akan dihapus dari playlist lokal KeeyX. File musik asli di HP tetap aman dan tidak akan dihapus.")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Ya, hapus", (dlg, w) -> {
                    // Match the original URI too, so a changed playlist cannot delete another row.
                    MusicPlaybackService.removeLocalTrackAt(a, i, expectedUri);
                })
                .show());
        r.addView(del, new LinearLayout.LayoutParams(dp(36), dp(34)));
        r.setOnClickListener(v -> playIndex(i));
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.bottomMargin = dp(2);
        r.setLayoutParams(l);
        return r;
    }

    private static String time(long ms) {
        long s = Math.max(0, ms / 1000);
        return (s / 60) + ":" + String.format(Locale.US, "%02d", s % 60);
    }

    // ================================================================== tata letak

    private LinearLayout row() { LinearLayout l = new LinearLayout(a); l.setOrientation(LinearLayout.HORIZONTAL); return l; }

    private LinearLayout col() { LinearLayout l = new LinearLayout(a); l.setOrientation(LinearLayout.VERTICAL); return l; }

    private LinearLayout.LayoutParams lp(int w, int hh, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, hh);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    private LinearLayout.LayoutParams weight(int leftDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1f);
        p.leftMargin = dp(leftDp);
        return p;
    }

    private LinearLayout.LayoutParams wrapLp(int hh, int leftDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, hh);
        p.leftMargin = dp(leftDp);
        return p;
    }
}
