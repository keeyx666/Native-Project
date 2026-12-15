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
    private final boolean lite;
    private Bitmap art;
    private String title = "", artist = "";
    private boolean playing;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG), bmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint txt = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Rect src = new Rect(), dst = new Rect();
    private final Path clip = new Path();
    private final long t0 = System.nanoTime();

    public KxCassetteView(Context c, int accent) {
        super(c);
        this.accent = accent;
        this.lite = KxPerf.lite(c);
        stroke.setStyle(Paint.Style.STROKE);
        txt.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); KxJank.acquire(getContext()); }

    @Override protected void onDetachedFromWindow() { KxJank.release(); super.onDetachedFromWindow(); }

    public void setArt(Bitmap b) { if (b != art) { art = b; invalidate(); } }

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
        // badan
        fill.setColor(KxUi.mix(accent, 0xFF12161F, 0.22f));
        r.set(pad, pad, w - pad, h - pad);
        c.drawRoundRect(r, h * 0.06f, h * 0.06f, fill);
        stroke.setColor(KxUi.alpha(0xFFFFFFFF, 0.25f)); stroke.setStrokeWidth(w * 0.006f);
        c.drawRoundRect(r, h * 0.06f, h * 0.06f, stroke);

        // label
        RectF lab = new RectF(w * 0.07f, h * 0.08f, w * 0.93f, h * 0.52f);
        fill.setColor(0xFFEFE8D4);
        c.drawRoundRect(lab, h * 0.03f, h * 0.03f, fill);
        float pic = lab.height() - h * 0.04f;
        RectF ar = new RectF(lab.left + h * 0.02f, lab.top + h * 0.02f, lab.left + h * 0.02f + pic, lab.top + h * 0.02f + pic);
        drawArt(c, ar);
        float tx = ar.right + w * 0.035f, tw = lab.right - tx - w * 0.025f;
        txt.setColor(KxUi.mix(accent, 0xFF000000, 0.35f)); txt.setTextSize(h * 0.062f); txt.setFakeBoldText(true);
        c.drawText("KeeyX.Musik", tx, lab.top + h * 0.10f, txt);
        txt.setFakeBoldText(false);
        txt.setColor(0xFF1B2230); txt.setTextSize(h * 0.082f);
        c.drawText(TextUtils.ellipsize(title.length() == 0 ? "Belum ada lagu" : title, txt, tw, TextUtils.TruncateAt.END).toString(), tx, lab.top + h * 0.22f, txt);
        txt.setColor(0xFF5A6477); txt.setTextSize(h * 0.066f);
        c.drawText(TextUtils.ellipsize(artist, txt, tw, TextUtils.TruncateAt.END).toString(), tx, lab.top + h * 0.31f, txt);
        stroke.setColor(0x33000000); stroke.setStrokeWidth(Math.max(1f, w * 0.004f));
        c.drawLine(tx, lab.bottom - h * 0.06f, lab.right - w * 0.025f, lab.bottom - h * 0.06f, stroke);

        // jendela pita + reel
        RectF win = new RectF(w * 0.20f, h * 0.55f, w * 0.80f, h * 0.80f);
        fill.setColor(0xFF0B0E14);
        c.drawRoundRect(win, win.height() / 2f, win.height() / 2f, fill);
        float cy = win.centerY(), rr = win.height() * 0.42f;
        float ang = (playing && !lite) ? ((System.nanoTime() - t0) / 1e9f * 140f) % 360f : 0f;
        drawReel(c, win.left + win.height() * 0.55f, cy, rr, ang, 0.9f);
        drawReel(c, win.right - win.height() * 0.55f, cy, rr, ang, 0.6f);
        stroke.setColor(0xFF3A2A1E); stroke.setStrokeWidth(h * 0.012f);
        c.drawLine(win.left + win.height() * 0.55f, cy + rr * 0.9f, win.right - win.height() * 0.55f, cy + rr * 0.9f, stroke);

        // dasar kaset
        Path base = new Path();
        base.moveTo(w * 0.18f, h - pad); base.lineTo(w * 0.82f, h - pad);
        base.lineTo(w * 0.76f, h * 0.84f); base.lineTo(w * 0.24f, h * 0.84f); base.close();
        fill.setColor(KxUi.mix(accent, 0xFF0A0D13, 0.12f));
        c.drawPath(base, fill);
        fill.setColor(0xFF0B0E14);
        c.drawCircle(w * 0.34f, h * 0.915f, h * 0.022f, fill);
        c.drawCircle(w * 0.66f, h * 0.915f, h * 0.022f, fill);
        // sekrup
        fill.setColor(KxUi.alpha(0xFFFFFFFF, 0.35f));
        float s = h * 0.016f;
        c.drawCircle(w * 0.04f, h * 0.06f, s, fill); c.drawCircle(w * 0.96f, h * 0.06f, s, fill);
        c.drawCircle(w * 0.04f, h * 0.94f, s, fill); c.drawCircle(w * 0.96f, h * 0.94f, s, fill);

        if (playing && !lite && isAttachedToWindow()) KxPerf.nextFrame(this, false);
    }

    private void drawReel(Canvas c, float cx, float cy, float rad, float angDeg, float tape) {
        fill.setColor(0xFF3A2A1E);
        c.drawCircle(cx, cy, rad * tape, fill);
        fill.setColor(0xFFE9E9EE);
        c.drawCircle(cx, cy, rad * 0.55f, fill);
        fill.setColor(0xFF0B0E14);
        c.drawCircle(cx, cy, rad * 0.30f, fill);
        stroke.setColor(0xFFE9E9EE); stroke.setStrokeWidth(rad * 0.12f);
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(angDeg + i * 60);
            c.drawLine(cx + (float) Math.cos(a) * rad * 0.18f, cy + (float) Math.sin(a) * rad * 0.18f,
                    cx + (float) Math.cos(a) * rad * 0.34f, cy + (float) Math.sin(a) * rad * 0.34f, stroke);
        }
    }

    private void drawArt(Canvas c, RectF box) {
        float rad = box.width() * 0.08f;
        if (art == null || art.isRecycled()) {
            fill.setColor(KxUi.mix(accent, 0xFF10141C, 0.6f));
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
