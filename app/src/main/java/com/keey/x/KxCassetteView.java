package com.keey.x;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/** Native cassette deck artwork: album sleeve, twin reels, tape path and playback motion. */
public final class KxCassetteView extends View {
    private final int accent, bgColor, cardColor, textColor, lineColor;
    private Bitmap art;
    private int artTone = 0xFF555555;
    private boolean playing, paused;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect src = new Rect();
    private final Rect dst = new Rect();
    private final RectF box = new RectF();
    private final RectF sleeve = new RectF();
    private final RectF window = new RectF();
    private final Path tape = new Path();
    private final Path sleeveClip = new Path();

    public KxCassetteView(Context c, int accent) {
        super(c);
        this.accent = accent;
        int[] colors = KxUi.lastColors(c);
        bgColor = colors[0]; cardColor = colors[1]; textColor = colors[2]; lineColor = colors[6];
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); KxJank.acquire(getContext()); }
    @Override protected void onDetachedFromWindow() { KxJank.release(); super.onDetachedFromWindow(); }

    public void setArt(Bitmap b) {
        if (b == art) return;
        art = b;
        artTone = b != null && !b.isRecycled() && b.getWidth() > 0 && b.getHeight() > 0
                ? KxArtworkPalette.accent(b, accent) : accent;
        invalidate();
    }
    private int cassetteTrim() {
        return art != null && !art.isRecycled() ? KxUi.mix(artTone, bgColor, 0.34f) : accent;
    }
    private int cassetteShell() {
        return art != null && !art.isRecycled() ? KxUi.mix(cardColor, artTone, 0.42f) : cardColor;
    }
    public void setInfo(String title, String artist) { /* Text is rendered by the native player layout. */ }
    public void setPlaying(boolean value) { setPlaybackState(value ? "Playing" : "Paused"); }
    public void setPlaybackState(String state) {
        boolean vip = VipStatus.active(getContext());
        // Animasi reel kaset adalah kosmetik VIP; playback Free tetap berjalan normal.
        boolean nextPlaying = vip && "Playing".equalsIgnoreCase(state);
        boolean nextPaused = "Paused".equalsIgnoreCase(state) || "Preparing".equalsIgnoreCase(state) || "Buffering".equalsIgnoreCase(state);
        if (playing != nextPlaying || paused != nextPaused) {
            playing = nextPlaying; paused = nextPaused; invalidate();
        }
    }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        if (w <= 0 || MeasureSpec.getMode(ws) == MeasureSpec.UNSPECIFIED)
            w = Math.round(getResources().getDisplayMetrics().density * 300);
        int desired = Math.round(w * 0.66f);
        int h = MeasureSpec.getMode(hs) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(hs)
                : MeasureSpec.getMode(hs) == MeasureSpec.AT_MOST ? Math.min(desired, MeasureSpec.getSize(hs)) : desired;
        setMeasuredDimension(w, h);
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth(), h = getHeight();
        float pad = Math.max(5f, w * 0.025f);
        box.set(pad, pad, w - pad, h - pad);
        float r = Math.min(w, h) * 0.055f;
        int save = c.save();
        int trim = cassetteTrim();
        int shell = cassetteShell();

        // When artwork exists, the cassette shell and trim borrow its palette;
        // the global UI accent is used only for the no-art fallback.
        for (int i = 4; i >= 1; i--) {
            stroke.setStrokeWidth(i * Math.max(1f, w * 0.003f));
            stroke.setColor(KxUi.alpha(trim, art != null ? 10 + (5 - i) * 5 : 12 + (5 - i) * 7));
            c.drawRoundRect(box, r, r, stroke);
        }
        if (art != null && !art.isRecycled()) {
            fill.setShader(new LinearGradient(0, box.top, w, box.bottom,
                    new int[]{KxUi.mix(0xFF25283A, artTone, 0.30f), shell,
                            KxUi.mix(0xFF20243A, artTone, 0.24f)}, null, Shader.TileMode.CLAMP));
        } else {
            fill.setShader(new LinearGradient(0, box.top, w, box.bottom,
                    new int[]{0xFF25283A, 0xFF0B0E19, 0xFF20243A}, null, Shader.TileMode.CLAMP));
        }
        c.drawRoundRect(box, r, r, fill);
        fill.setShader(null);
        stroke.setStrokeWidth(Math.max(1f, w * 0.004f));
        stroke.setColor(KxUi.alpha(trim, 0xD8));
        c.drawRoundRect(box, r, r, stroke);

        // Album sleeve / label across the upper part of the cassette.
        float side = w * 0.075f;
        sleeve.set(box.left + side, box.top + h * 0.10f, box.right - side, box.top + h * 0.43f);
        fill.setColor(0xFF090B13);
        c.drawRoundRect(sleeve, r * 0.45f, r * 0.45f, fill);
        if (art != null && !art.isRecycled() && art.getWidth() > 0 && art.getHeight() > 0) {
            int bw = art.getWidth(), bh = art.getHeight();
            float scale = Math.max(sleeve.width() / bw, sleeve.height() / bh);
            float sw = sleeve.width() / scale, sh = sleeve.height() / scale;
            int l = Math.max(0, Math.round((bw - sw) / 2f));
            int t = Math.max(0, Math.round((bh - sh) / 2f));
            src.set(l, t, Math.min(bw, l + Math.round(sw)), Math.min(bh, t + Math.round(sh)));
            dst.set(Math.round(sleeve.left), Math.round(sleeve.top), Math.round(sleeve.right), Math.round(sleeve.bottom));
            c.save();
            sleeveClip.reset();
            sleeveClip.addRoundRect(sleeve, r * 0.35f, r * 0.35f, Path.Direction.CW);
            c.clipPath(sleeveClip);
            c.drawBitmap(art, src, dst, bitmapPaint);
            c.restore();
        } else {
            labelPaint.setColor(0xFFEAF0FF);
            labelPaint.setTypeface(Typeface.DEFAULT_BOLD);
            labelPaint.setTextSize(Math.min(w * 0.075f, h * 0.19f));
            labelPaint.setTextAlign(Paint.Align.LEFT);
            c.drawText("KEEYX", sleeve.left + w * 0.045f, sleeve.centerY() + labelPaint.getTextSize() * 0.34f, labelPaint);
        }
        stroke.setStrokeWidth(Math.max(1f, w * 0.003f));
        stroke.setColor(KxUi.alpha(0xFFFFFFFF, 0x55));
        c.drawRoundRect(sleeve, r * 0.45f, r * 0.45f, stroke);

        // Transparent tape window and two reels.
        window.set(box.left + w * 0.12f, box.top + h * 0.49f, box.right - w * 0.12f, box.bottom - h * 0.13f);
        fill.setColor(0xCC050711);
        c.drawRoundRect(window, r * 0.55f, r * 0.55f, fill);
        stroke.setStrokeWidth(Math.max(1f, w * 0.003f));
        stroke.setColor(KxUi.alpha(trim, 0x75));
        c.drawRoundRect(window, r * 0.55f, r * 0.55f, stroke);

        float cy = window.centerY();
        float reelR = Math.min(window.height() * 0.34f, window.width() * 0.18f);
        float leftX = window.left + window.width() * 0.27f;
        float rightX = window.right - window.width() * 0.27f;
        tape.reset();
        tape.moveTo(leftX + reelR * 0.65f, cy);
        tape.cubicTo(w * 0.43f, cy - reelR * 0.75f, w * 0.57f, cy - reelR * 0.75f, rightX - reelR * 0.65f, cy);
        stroke.setStrokeWidth(Math.max(2f, w * 0.012f));
        stroke.setColor(KxUi.alpha(trim, 0xC0));
        c.drawPath(tape, stroke);
        // The shared clock also advances for other player models. Keep Free cassette
        // artwork at a deterministic still frame; only VIP playback may animate its reels.
        boolean vipAnimation = VipStatus.active(getContext());
        float reelAngle = vipAnimation ? KxMusicAnimationClock.angleDegrees() : 0f;
        boolean animating = vipAnimation && KxMusicAnimationClock.isAnimating();
        drawReel(c, leftX, cy, reelR, reelAngle, trim);
        drawReel(c, rightX, cy, reelR, -reelAngle, trim);

        // Small screws and deck labels.
        fill.setColor(KxUi.alpha(0xFFDCE4F5, 0xA0));
        float screw = Math.max(1.5f, w * 0.008f);
        c.drawCircle(box.left + w * 0.045f, box.top + h * 0.065f, screw, fill);
        c.drawCircle(box.right - w * 0.045f, box.top + h * 0.065f, screw, fill);
        c.drawCircle(box.left + w * 0.045f, box.bottom - h * 0.065f, screw, fill);
        c.drawCircle(box.right - w * 0.045f, box.bottom - h * 0.065f, screw, fill);
        labelPaint.setColor(KxUi.alpha(textColor, 0xD0));
        labelPaint.setTypeface(Typeface.DEFAULT_BOLD);
        labelPaint.setTextSize(Math.max(8f, w * 0.026f));
        labelPaint.setTextAlign(Paint.Align.LEFT);
        c.drawText("A SIDE", box.left + w * 0.09f, box.bottom - h * 0.035f, labelPaint);
        labelPaint.setTextAlign(Paint.Align.RIGHT);
        c.drawText("KXP STEREO", box.right - w * 0.09f, box.bottom - h * 0.035f, labelPaint);

        c.restoreToCount(save);
        if (animating && isAttachedToWindow()) postInvalidateOnAnimation();
    }

    private void drawReel(Canvas c, float x, float y, float radius, float angle, int trim) {
        fill.setColor(0xFF080A12);
        c.drawCircle(x, y, radius * 1.10f, fill);
        stroke.setStrokeWidth(Math.max(1f, radius * 0.07f));
        stroke.setColor(KxUi.alpha(trim, 0xD0));
        c.drawCircle(x, y, radius * 1.02f, stroke);
        int save = c.save();
        c.rotate(angle, x, y);
        for (int i = 0; i < 8; i++) {
            float a = (float) (Math.PI * 2 * i / 8.0);
            stroke.setStrokeWidth(Math.max(1f, radius * 0.075f));
            stroke.setColor(KxUi.alpha(0xFFE9EEFF, 0xA0));
            c.drawLine(x + (float)Math.cos(a) * radius * 0.24f,
                    y + (float)Math.sin(a) * radius * 0.24f,
                    x + (float)Math.cos(a) * radius * 0.77f,
                    y + (float)Math.sin(a) * radius * 0.77f, stroke);
        }
        c.restoreToCount(save);
        fill.setColor(KxUi.mix(0xFF20263A, trim, 0.28f));
        c.drawCircle(x, y, radius * 0.22f, fill);
        stroke.setStrokeWidth(Math.max(1f, radius * 0.035f));
        stroke.setColor(KxUi.alpha(0xFFFFFFFF, 0x99));
        c.drawCircle(x, y, radius * 0.22f, stroke);
    }
}
