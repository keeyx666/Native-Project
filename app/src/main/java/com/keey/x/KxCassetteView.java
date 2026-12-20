package com.keey.x;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.text.TextPaint;
import android.view.View;

/** Kaset digambar langsung: label berisi sampul album (offline/online), dua reel berputar saat lagu diputar. */
public final class KxCassetteView extends View {
    private final int accent;
    private final int bgColor, cardColor, textColor, mutedColor, lineColor;
    private Bitmap art;
    private int artTone = 0xFF555555;
    private String title = "", artist = "";
    private boolean playing;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG), bmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint txt = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final RectF labelBounds = new RectF(), artBounds = new RectF(), windowBounds = new RectF();
    private final Rect src = new Rect(), dst = new Rect();
    private final Path clip = new Path();
    private final Path basePath = new Path();
    private static final float[] REEL_X = {1f, 0.5f, -0.5f, -1f, -0.5f, 0.5f};
    private static final float[] REEL_Y = {0f, 0.8660254f, 0.8660254f, 0f, -0.8660254f, -0.8660254f};

    public KxCassetteView(Context c, int accent) {
        super(c);
        this.accent = accent;
        int[] palette = KxUi.lastColors(c);
        this.bgColor = palette[0];
        this.cardColor = palette[1];
        this.textColor = palette[2];
        this.mutedColor = palette[3];
        this.lineColor = palette[6];
        stroke.setStyle(Paint.Style.STROKE);
        txt.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); KxJank.acquire(getContext()); }

    @Override protected void onDetachedFromWindow() { KxJank.release(); super.onDetachedFromWindow(); }

    public void setArt(Bitmap b) {
        if (b == art) return;
        art = b;
        if (b != null && !b.isRecycled() && b.getWidth() > 0 && b.getHeight() > 0) {
            // Ambil warna dari sampul album agar bodi kaset ikut artwork, bukan aksen UI.
            int x = Math.max(0, Math.min(b.getWidth() - 1, b.getWidth() / 2));
            int y = Math.max(0, Math.min(b.getHeight() - 1, b.getHeight() / 2));
            artTone = b.getPixel(x, y);
        }
        invalidate();
    }

    private int cassetteTone() {
        return art != null && !art.isRecycled() ? KxUi.mix(artTone, bgColor, 0.22f) : accent;
    }

    public void setInfo(String title, String artist) {
        title = title == null ? "" : title; artist = artist == null ? "" : artist;
        if (!title.equals(this.title) || !artist.equals(this.artist)) { this.title = title; this.artist = artist; invalidate(); }
    }

    public void setPlaying(boolean p) { if (p != playing) { playing = p; invalidate(); } }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        if (w <= 0 || MeasureSpec.getMode(wSpec) == MeasureSpec.UNSPECIFIED) w = Math.round(getResources().getDisplayMetrics().density * 300);
        setMeasuredDimension(w, Math.round(w * 0.64f));
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float pad = w * 0.012f;
        // Bodi kaset modern: shell kaca gelap dengan outline mengikuti warna artwork.
        int tone = cassetteTone();
        fill.setColor(KxUi.mix(tone, bgColor, 0.68f));
        r.set(pad, pad, w - pad, h - pad);
        c.drawRoundRect(r, h * 0.075f, h * 0.075f, fill);
        RectF glass = new RectF(w * 0.025f, h * 0.025f, w * 0.975f, h * 0.975f);
        fill.setColor(KxUi.alpha(KxUi.mix(tone, textColor, 0.22f), 0x24));
        c.drawRoundRect(glass, h * 0.07f, h * 0.07f, fill);
        stroke.setColor(KxUi.alpha(tone, 0xE8)); stroke.setStrokeWidth(w * 0.008f);
        c.drawRoundRect(r, h * 0.075f, h * 0.075f, stroke);
        stroke.setColor(KxUi.alpha(textColor, 0x55)); stroke.setStrokeWidth(w * 0.0025f);
        c.drawRoundRect(glass, h * 0.07f, h * 0.07f, stroke);

        // label
        RectF lab = labelBounds;
        lab.set(w * 0.07f, h * 0.07f, w * 0.93f, h * 0.48f);
        fill.setColor(art != null && !art.isRecycled() ? KxUi.mix(artTone, bgColor, 0.68f) : KxUi.mix(cardColor, bgColor, 0.30f));
        c.drawRoundRect(lab, h * 0.03f, h * 0.03f, fill);
        float pic = lab.height() - h * 0.04f;
        RectF ar = artBounds;
        ar.set(lab.left + h * 0.02f, lab.top + h * 0.02f, lab.left + h * 0.02f + pic, lab.top + h * 0.02f + pic);
        drawArt(c, ar);
        float tx = ar.right + w * 0.035f, tw = lab.right - tx - w * 0.025f;
        txt.setColor(art != null && !art.isRecycled() ? textColor : accent); txt.setTextSize(h * 0.062f); txt.setFakeBoldText(true);
        c.drawText("KeeyX.Musik", tx, lab.top + h * 0.10f, txt);
        txt.setFakeBoldText(false);
        txt.setColor(textColor); txt.setTextSize(h * 0.082f);
        c.drawText(TextUtils.ellipsize(title.length() == 0 ? "Belum ada lagu" : title, txt, tw, TextUtils.TruncateAt.END).toString(), tx, lab.top + h * 0.22f, txt);
        txt.setColor(mutedColor); txt.setTextSize(h * 0.066f);
        c.drawText(TextUtils.ellipsize(artist, txt, tw, TextUtils.TruncateAt.END).toString(), tx, lab.top + h * 0.31f, txt);
        stroke.setColor(KxUi.alpha(lineColor, 0.55f)); stroke.setStrokeWidth(Math.max(1f, w * 0.004f));
        c.drawLine(tx, lab.bottom - h * 0.06f, lab.right - w * 0.025f, lab.bottom - h * 0.06f, stroke);

        // jendela pita + reel
        RectF win = windowBounds;
        win.set(w * 0.18f, h * 0.53f, w * 0.82f, h * 0.82f);
        fill.setColor(bgColor);
        c.drawRoundRect(win, win.height() / 2f, win.height() / 2f, fill);
        float cy = win.centerY(), rr = win.height() * 0.42f;
        float ang = playing ? KxMusicAnimationClock.angleDegrees() : 0f;
        drawReel(c, win.left + win.height() * 0.55f, cy, rr, ang, 0.9f);
        drawReel(c, win.right - win.height() * 0.55f, cy, rr, ang, 0.6f);
        stroke.setColor(lineColor); stroke.setStrokeWidth(h * 0.012f);
        c.drawLine(win.left + win.height() * 0.55f, cy + rr * 0.9f, win.right - win.height() * 0.55f, cy + rr * 0.9f, stroke);

        // dasar kaset
        basePath.reset();
        basePath.moveTo(w * 0.18f, h - pad); basePath.lineTo(w * 0.82f, h - pad);
        basePath.lineTo(w * 0.76f, h * 0.84f); basePath.lineTo(w * 0.24f, h * 0.84f); basePath.close();
        fill.setColor(art != null && !art.isRecycled() ? KxUi.mix(artTone, bgColor, 0.30f) : KxUi.mix(accent, bgColor, 0.28f));
        c.drawPath(basePath, fill);
        fill.setColor(bgColor);
        c.drawCircle(w * 0.34f, h * 0.915f, h * 0.022f, fill);
        c.drawCircle(w * 0.66f, h * 0.915f, h * 0.022f, fill);
        // sekrup
        fill.setColor(KxUi.alpha(textColor, 0.35f));
        float s = h * 0.016f;
        c.drawCircle(w * 0.04f, h * 0.06f, s, fill); c.drawCircle(w * 0.96f, h * 0.06f, s, fill);
        c.drawCircle(w * 0.04f, h * 0.94f, s, fill); c.drawCircle(w * 0.96f, h * 0.94f, s, fill);

        // Kaset mengikuti frame vsync layar (refresh rate sistem), bukan timer 30 FPS mode hemat.
        if (playing && isAttachedToWindow()) postInvalidateOnAnimation();
    }

    private void drawReel(Canvas c, float cx, float cy, float rad, float angDeg, float tape) {
        fill.setColor(KxUi.mix(cassetteTone(), bgColor, 0.48f));
        c.drawCircle(cx, cy, rad * tape, fill);
        fill.setColor(KxUi.mix(textColor, cardColor, 0.15f));
        c.drawCircle(cx, cy, rad * 0.55f, fill);
        fill.setColor(bgColor);
        c.drawCircle(cx, cy, rad * 0.30f, fill);
        stroke.setColor(textColor); stroke.setStrokeWidth(rad * 0.12f);
        int save = c.save();
        c.rotate(angDeg, cx, cy);
        for (int i = 0; i < 6; i++) {
            float dx = REEL_X[i] * rad, dy = REEL_Y[i] * rad;
            c.drawLine(cx + dx * 0.18f, cy + dy * 0.18f,
                    cx + dx * 0.34f, cy + dy * 0.34f, stroke);
        }
        c.restoreToCount(save);
    }

    private void drawArt(Canvas c, RectF box) {
        float rad = box.width() * 0.08f;
        if (art == null || art.isRecycled()) {
            fill.setColor(KxUi.mix(accent, bgColor, 0.60f));
            c.drawRoundRect(box, rad, rad, fill);
            txt.setColor(accent); txt.setTextSize(box.height() * 0.62f); txt.setFakeBoldText(true);
            txt.setTextAlign(Paint.Align.CENTER);
            c.drawText("X", box.centerX(), box.centerY() + box.height() * 0.22f, txt);
            txt.setTextAlign(Paint.Align.LEFT); txt.setFakeBoldText(false);
            return;
        }
        int bw = art.getWidth(), bh = art.getHeight(), side = Math.min(bw, bh);
        src.set((bw - side) / 2, (bh - side) / 2, (bw + side) / 2, (bh + side) / 2);
        dst.set(Math.round(box.left), Math.round(box.top), Math.round(box.right), Math.round(box.bottom));
        c.save();
        clip.reset(); clip.addRoundRect(box, rad, rad, Path.Direction.CW);
        c.clipPath(clip);
        c.drawBitmap(art, src, dst, bmp);
        c.restore();
    }
}
