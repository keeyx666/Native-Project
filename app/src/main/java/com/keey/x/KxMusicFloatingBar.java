package com.keey.x;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** Floating mini-player bergaya kartu media Android: cover, metadata, transport controls dan progress. */
final class KxMusicFloatingBar {
    private static final String PREF = "kx_mu_bubble";
    private static KxMusicFloatingBar instance;
    private final Context c;
    private final WindowManager wm;
    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private ImageView cover;
    private TextView title, artist;
    private KxIconView playIcon;
    private ProgressBar progress;
    private WindowManager.LayoutParams lp;
    private int accent = 0xFFB02CFF;
    private float downX, downY;
    private int startX, startY;
    private boolean dragged;

    private KxMusicFloatingBar(Context context) {
        c = context.getApplicationContext();
        wm = (WindowManager)c.getSystemService(Context.WINDOW_SERVICE);
    }

    static void update(Context context, boolean wanted) {
        Context app = context.getApplicationContext();
        new Handler(Looper.getMainLooper()).post(() -> {
            boolean show = wanted
                    && !app.getSharedPreferences(PREF, 0).getBoolean("bar_hidden", false);
            if (show) {
                if (instance == null) instance = new KxMusicFloatingBar(app);
                instance.show();
            } else if (instance != null) instance.hide();
        });
    }

    static void resetHidden(Context context) {
        context.getSharedPreferences(PREF, 0).edit().putBoolean("bar_hidden", false).apply();
        update(context, true);
    }

    private int dp(float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    private int accent() {
        KxUi ui = KxUi.current();
        return ui != null ? (ui.ACCENT | 0xFF000000) : accent;
    }

    private void show() {
        if (root != null) { refresh(); return; }
        accent = accent();
        root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(10), dp(8), dp(10), dp(5));
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xF51A1725, 0xF50B1019, 0xF51B1026});
        bg.setCornerRadius(dp(22));
        bg.setStroke(dp(1), (accent & 0x00FFFFFF) | 0xAA000000);
        root.setBackground(bg);
        root.setElevation(dp(12));

        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        cover = new ImageView(c);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setBackground(round(0xFF24202D, dp(12)));
        cover.setClipToOutline(true);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(48), dp(48));
        cp.rightMargin = dp(10);
        row.addView(cover, cp);

        LinearLayout names = new LinearLayout(c);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setGravity(Gravity.CENTER_VERTICAL);
        title = text(13, Color.WHITE, true);
        artist = text(11, 0xFFB8B2C5, false);
        names.addView(title);
        names.addView(artist);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1f);
        np.rightMargin = dp(5);
        row.addView(names, np);

        row.addView(iconButton("prev", () -> command(MusicPlaybackService.ACTION_PREV), 36));
        View play = iconButton("pause", () -> command(
                MusicPlaybackService.isPlaying() ? MusicPlaybackService.ACTION_PAUSE : MusicPlaybackService.ACTION_PLAY), 42);
        playIcon = (KxIconView)play.getTag();
        row.addView(play);
        row.addView(iconButton("next", () -> command(MusicPlaybackService.ACTION_NEXT), 36));
        row.addView(iconButton("close", this::dismiss, 30));
        root.addView(row);

        progress = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x553C3545));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, dp(3));
        pp.topMargin = dp(6);
        root.addView(progress, pp);

        cover.setOnTouchListener(new DragTouch());
        names.setOnTouchListener(new DragTouch());
        names.setOnClickListener(v -> openPanel());

        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int width = Math.min(dp(360), dm.widthPixels - dp(20));
        lp = new WindowManager.LayoutParams(width, -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.x = c.getSharedPreferences(PREF, 0).getInt("bar_x", 0);
        lp.y = c.getSharedPreferences(PREF, 0).getInt("bar_y", Math.max(dp(90), dm.heightPixels - dp(190)));
        try { wm.addView(root, lp); } catch (Throwable failure) { root = null; return; }
        refresh();
        h.removeCallbacks(tick);
        h.post(tick);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (root == null) return;
            refresh();
            h.postDelayed(this, MusicPlaybackService.isPlaying() ? 700 : 2500);
        }
    };

    private void refresh() {
        if (root == null) return;
        try {
            MusicNow.Snap snap = MusicNow.poll(c, false);
            if (snap != null) {
                title.setText(snap.title == null || snap.title.length() == 0 ? "KeeyX Musik" : snap.title);
                artist.setText(snap.artist == null ? "" : snap.artist);
                if (snap.art != null) cover.setImageBitmap(snap.art);
            }
            if (playIcon != null) playIcon.setIcon(MusicPlaybackService.isPlaying() ? "pause" : "play");
            if (progress != null) progress.setProgress(MusicPlaybackService.progressPermille());
        } catch (Throwable ignored) { }
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private TextView text(float size, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        return t;
    }

    private View iconButton(String name, Runnable action, int size) {
        FrameLayout f = new FrameLayout(c);
        KxIconView icon = new KxIconView(c, name, Color.WHITE);
        f.addView(icon, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        f.setTag(icon);
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(44)));
        f.setOnClickListener(v -> action.run());
        return f;
    }

    private void command(String action) {
        MusicPlaybackService.command(c, action);
        h.postDelayed(this::refresh, 250);
    }

    private void openPanel() {
        try {
            c.startActivity(new Intent(c, KxMusicPanelActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable ignored) { }
    }

    private void dismiss() {
        c.getSharedPreferences(PREF, 0).edit().putBoolean("bar_hidden", true).apply();
        hide();
    }

    private void hide() {
        h.removeCallbacks(tick);
        if (root != null) {
            try { wm.removeView(root); } catch (Throwable ignored) { }
        }
        root = null;
    }

    private final class DragTouch implements View.OnTouchListener {
        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX(); downY = e.getRawY();
                    startX = lp.x; startY = lp.y; dragged = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (!dragged && Math.hypot(dx, dy) > dp(7)) dragged = true;
                    if (dragged) {
                        lp.x = startX + Math.round(dx);
                        lp.y = startY + Math.round(dy);
                        try { wm.updateViewLayout(root, lp); } catch (Throwable ignored) { }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (dragged) c.getSharedPreferences(PREF, 0).edit()
                            .putInt("bar_x", lp.x).putInt("bar_y", lp.y).apply();
                    else if (e.getActionMasked() == MotionEvent.ACTION_UP) openPanel();
                    return true;
            }
            return false;
        }
    }
}
