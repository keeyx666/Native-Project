package com.keey.x;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;

import java.io.IOException;
import java.util.List;

/** Full-screen 3D replay player with frame-accurate seek, pause and variable playback speed. */
public final class MatchReplayDialog {
    private MatchReplayDialog() { }

    public static void show(Activity activity, String replayId) {
        if (activity == null || replayId == null) return;
        try {
            show(activity, MatchReplay.Store.load(activity, replayId));
        } catch (IOException failure) {
            new KxDialog(activity).setTitle("Replay tidak tersedia")
                    .setMessage(failure.getMessage() == null ? "File replay tidak dapat dibaca." : failure.getMessage())
                    .setPositiveButton("OK", null).show();
        }
    }

    public static void show(Activity activity, MatchReplay.Recording replay) {
        if (activity == null || replay == null || replay.frames.size() < 2) return;
        Dialog dialog = new Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        KxUi ui = new KxUi(activity, KxUi.lastColors(activity));
        KxDesignSystem design = ui.design();
        FrameLayout root = new FrameLayout(activity);
        root.setBackground(ui.pageBackground());
        FilamentMatchSceneView scene = new FilamentMatchSceneView(activity);
        root.addView(scene, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout controls = new LinearLayout(activity);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 12));
        controls.setBackground(design.topSurface(KxUi.alpha(ui.PANEL, 0.96f),
                KxDesignSystem.CARD_RADIUS, ui.LINE));

        SeekBar timeline = new SeekBar(activity);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            timeline.setProgressTintList(ColorStateList.valueOf(ui.ACCENT));
            timeline.setThumbTintList(ColorStateList.valueOf(ui.ACCENT));
            timeline.setProgressBackgroundTintList(ColorStateList.valueOf(KxUi.alpha(ui.LINE, 0.9f)));
        }
        timeline.setMax(Math.max(1, replay.frames.size() - 1));
        timeline.setProgress(0);
        controls.addView(timeline, new LinearLayout.LayoutParams(-1, dp(activity, 34)));

        LinearLayout buttons = new LinearLayout(activity);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        Button play = button(ui, "Jeda", true);
        Button speed = button(ui, "1×", false);
        Button camera = button(ui, "Kamera", false);
        Button close = button(ui, "Tutup", false);
        buttons.setGravity(Gravity.CENTER);
        int buttonWidth = dp(activity, 84);
        int buttonHeight = dp(activity, KxDesignSystem.CONTROL_HEIGHT);
        buttons.addView(play, new LinearLayout.LayoutParams(buttonWidth, buttonHeight));
        buttons.addView(speed, new LinearLayout.LayoutParams(buttonWidth, buttonHeight));
        buttons.addView(camera, new LinearLayout.LayoutParams(buttonWidth, buttonHeight));
        buttons.addView(close, new LinearLayout.LayoutParams(buttonWidth, buttonHeight));
        HorizontalScrollView buttonScroll = new HorizontalScrollView(activity);
        buttonScroll.setHorizontalScrollBarEnabled(false);
        buttonScroll.setFillViewport(true);
        buttonScroll.addView(buttons, new HorizontalScrollView.LayoutParams(-2, -2));
        controls.addView(buttonScroll, new LinearLayout.LayoutParams(-1, buttonHeight));

        ReplaySurface surface = new ReplaySurface(activity, replay, scene, timeline,
                () -> play.setText("Putar"));
        FrameLayout.LayoutParams surfaceLp = new FrameLayout.LayoutParams(-1, -1);
        root.addView(surface, surfaceLp);
        FrameLayout.LayoutParams controlsLp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        root.addView(controls, controlsLp);
        root.setKeepScreenOn(true);

        final float[] speeds = new float[]{1f, 2f, 4f, 0.5f};
        final String[] speedLabels = new String[]{"1×", "2×", "4×", "0.5×"};
        final int[] speedIndex = {0};
        final int[][] cameraPresets = new int[][]{
                {MatchCameraRig.DEFAULT_ANGLE_DEGREES, MatchCameraRig.DEFAULT_DISTANCE, MatchCameraRig.DEFAULT_FOV_DEGREES},
                {36, 132, 50},
                {65, 70, 32}
        };
        final String[] cameraLabels = new String[]{"Kamera", "Wide", "Close"};
        final int[] cameraIndex = {0};
        play.setOnClickListener(v -> {
            surface.togglePlayback();
            play.setText(surface.isPlaying() ? "Jeda" : "Putar");
        });
        speed.setOnClickListener(v -> {
            speedIndex[0] = (speedIndex[0] + 1) % speeds.length;
            surface.setSpeed(speeds[speedIndex[0]]);
            speed.setText(speedLabels[speedIndex[0]]);
        });
        camera.setOnClickListener(v -> {
            cameraIndex[0] = (cameraIndex[0] + 1) % cameraPresets.length;
            int[] preset = cameraPresets[cameraIndex[0]];
            scene.applyCameraSettings(preset[0], preset[1], preset[2], true, cameraIndex[0] == 0);
            camera.setText(cameraLabels[cameraIndex[0]]);
        });
        close.setOnClickListener(v -> dialog.dismiss());
        timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) surface.seek(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { surface.pause(); play.setText("Putar"); }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        dialog.setContentView(root);
        dialog.setCancelable(true);
        dialog.setOnDismissListener(d -> surface.pause());
        dialog.show();
    }

    private static Button button(KxUi ui, String label, boolean primary) {
        return ui.design().button(label, primary);
    }

    private static int dp(Activity a, float value) {
        return Math.max(1, (int) (value * a.getResources().getDisplayMetrics().density + 0.5f));
    }

    private static final class ReplaySurface extends View {
        private final MatchReplay.Recording replay;
        private final FilamentMatchSceneView scene;
        private final SeekBar timeline;
        private final Runnable onPlaybackEnded;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final MatchWorldFrame interpolated = new MatchWorldFrame();
        private final List<MatchWorldFrame> frames;
        private final MatchReplayTimeline playback;
        private long lastNanos;

        ReplaySurface(Activity activity, MatchReplay.Recording replay,
                FilamentMatchSceneView scene, SeekBar timeline, Runnable onPlaybackEnded) {
            super(activity);
            this.replay = replay;
            this.scene = scene;
            this.timeline = timeline;
            this.frames = replay.frames;
            this.playback = new MatchReplayTimeline(frames.size());
            this.onPlaybackEnded = onPlaybackEnded;
            setLayerType(View.LAYER_TYPE_HARDWARE, null);
            setClickable(false);
            setFocusable(false);
        }

        boolean isPlaying() { return playback.isPlaying(); }
        void togglePlayback() { playback.toggle(); lastNanos = 0L; invalidate(); }
        void pause() { playback.pause(); lastNanos = 0L; }
        void setSpeed(float value) { playback.setSpeed(value); }
        void seek(int frame) { playback.seek(frame); lastNanos = 0L; invalidate(); }

        @Override protected void onDetachedFromWindow() {
            pause();
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            long now = System.nanoTime();
            if (playback.isPlaying()) {
                if (lastNanos != 0L) {
                    float elapsed = Math.min(0.10f, Math.max(0f, (now - lastNanos) / 1_000_000_000f));
                    if (playback.advance(elapsed) && onPlaybackEnded != null) onPlaybackEnded.run();
                }
                lastNanos = playback.isPlaying() ? now : 0L;
            } else {
                lastNanos = 0L;
            }

            float position = playback.position();
            int first = Math.min(frames.size() - 1, (int) position);
            int second = Math.min(frames.size() - 1, first + 1);
            float alpha = Math.max(0f, Math.min(1f, position - first));
            MatchWorldFrame.interpolate(frames.get(first), frames.get(second), alpha, interpolated);
            scene.updateReplayFrame(interpolated);
            if (!scene.isReady()) drawFallbackPitch(canvas, interpolated);
            drawHud(canvas, interpolated);
            int progress = Math.max(0, Math.min(timeline.getMax(), Math.round(position)));
            if (timeline.getProgress() != progress) timeline.post(() -> timeline.setProgress(progress));
            if (playback.isPlaying()) postInvalidateDelayed(16);
        }

        private void drawFallbackPitch(Canvas c, MatchWorldFrame f) {
            float w = getWidth(), h = getHeight();
            float margin = Math.min(w * 0.06f, h * 0.08f);
            float top = h * 0.16f, bottom = h * 0.72f;
            float pitchW = w - margin * 2f, pitchH = bottom - top;
            paint.setColor(0xFF2B793A);
            c.drawRect(margin, top, margin + pitchW, bottom, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.5f, w * 0.002f));
            paint.setColor(0xCCFFFFFF);
            c.drawRect(margin, top, margin + pitchW, bottom, paint);
            c.drawLine(w / 2f, top, w / 2f, bottom, paint);
            c.drawCircle(w / 2f, (top + bottom) / 2f, pitchH * 0.13f, paint);
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < PlayMatch.N; i++) {
                float x = margin + f.playerX[i] / PlayMatch.LEN * pitchW;
                float y = top + f.playerZ[i] / PlayMatch.WID * pitchH;
                paint.setColor(i < 11 ? 0xFF398DE8 : 0xFFF29B47);
                c.drawCircle(x, y, Math.max(3f, w * 0.007f), paint);
            }
            paint.setColor(Color.WHITE);
            float bx = margin + f.ballX / PlayMatch.LEN * pitchW;
            float by = top + f.ballZ / PlayMatch.WID * pitchH;
            c.drawCircle(bx, by, Math.max(2.5f, w * 0.0045f), paint);
        }

        private void drawHud(Canvas c, MatchWorldFrame f) {
            float w = getWidth(), h = getHeight();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xAA07111D);
            rect.set(w * 0.06f, h * 0.035f, w * 0.94f, h * 0.145f);
            c.drawRoundRect(rect, 18f, 18f, paint);
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            paint.setTextSize(Math.max(16f, Math.min(w, h) * 0.038f));
            String score = replay.homeName + "   " + f.homeGoals + " - " + f.awayGoals + "   " + replay.awayName;
            c.drawText(android.text.TextUtils.ellipsize(score, new android.text.TextPaint(paint),
                    w * 0.82f, android.text.TextUtils.TruncateAt.MIDDLE).toString(), w / 2f, h * 0.085f, paint);
            paint.setTextSize(Math.max(11f, Math.min(w, h) * 0.023f));
            int matchMinute = Math.min(90, f.matchTick / 200);
            int matchSecond = Math.max(0, Math.min(59, (f.matchTick % 200) * 60 / 200));
            String time = String.format(java.util.Locale.ROOT, "%02d:%02d", matchMinute, matchSecond);
            c.drawText(time + (playback.isPlaying() ? "  •  REPLAY" : "  •  JEDA"), w / 2f, h * 0.122f, paint);

            MatchReplay.Event current = null;
            for (MatchReplay.Event event : replay.events) {
                if (event.tick <= f.simulationTick) current = event;
                else break;
            }
            if (current != null && !current.text.isEmpty()) {
                paint.setColor(0xB8081320);
                rect.set(w * 0.13f, h * 0.17f, w * 0.87f, h * 0.225f);
                c.drawRoundRect(rect, 12f, 12f, paint);
                paint.setColor(Color.WHITE);
                paint.setTextSize(Math.max(10f, Math.min(w, h) * 0.021f));
                String eventText = android.text.TextUtils.ellipsize(current.text,
                        new android.text.TextPaint(paint), w * 0.68f,
                        android.text.TextUtils.TruncateAt.END).toString();
                c.drawText(eventText, w / 2f, h * 0.205f, paint);
            }
        }
    }
}
