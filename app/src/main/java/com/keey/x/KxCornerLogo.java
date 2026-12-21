package com.keey.x;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Logo klub samar di pojok kanan atas kartu, seperti index.html (clubLogoBox, dan ::after pada popup/dropdown):
 * lebar sekian persen kartu, sedikit keluar dari tepi kanan/atas, dipotong mengikuti sudut kartu, dan memudar ke kiri
 * (mask linear-gradient to left, #000 45% -> transparan). Ukuran dihitung dari batas drawable, jadi cocok untuk
 * kartu apa pun. Hanya menggambar logo; latar kartu digambar drawable lain.
 */
final class KxCornerLogo extends Drawable {
    private final Bitmap bmp;
    private final float widthFrac, rightFrac, topFrac, cornerPx;
    private final int alpha;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint mask = new Paint();
    private final Path clip = new Path();
    private final RectF rf = new RectF();
    private final Rect dst = new Rect();

    /** @param widthFrac lebar logo / lebar kartu; rightFrac, topFrac: geser keluar (positif = keluar) / lebar atau tinggi kartu. */
    KxCornerLogo(Bitmap bmp, float widthFrac, float rightFrac, float topFrac, float opacity, float cornerPx) {
        this.bmp = bmp;
        this.widthFrac = widthFrac;
        this.rightFrac = rightFrac;
        this.topFrac = topFrac;
        this.alpha = Math.round(255f * opacity);
        this.cornerPx = cornerPx;
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    @Override public void draw(Canvas c) {
        Rect b = getBounds();
        if (bmp == null || bmp.isRecycled() || b.isEmpty()) return;
        float w = b.width(), h = b.height();
        float side = w * widthFrac;
        float right = b.right + w * rightFrac, top = b.top - h * topFrac;
        float left = right - side;
        // "contain": pertahankan rasio logo di dalam kotak persegi
        float bw = bmp.getWidth(), bh = bmp.getHeight();
        float sc = Math.min(side / bw, side / bh);
        float dw = bw * sc, dh = bh * sc;
        float dl = left + (side - dw) / 2f, dt = top + (side - dh) / 2f;
        dst.set(Math.round(dl), Math.round(dt), Math.round(dl + dw), Math.round(dt + dh));

        int save = c.save();
        rf.set(b);
        clip.reset();
        clip.addRoundRect(rf, cornerPx, cornerPx, Path.Direction.CW);
        c.clipPath(clip);
        int layer = c.saveLayer(left, top, right, top + side, null);
        p.setAlpha(alpha);
        c.drawBitmap(bmp, null, dst, p);
        mask.setShader(new LinearGradient(right, 0, left, 0, new int[]{0xFF000000, 0xFF000000, 0x00000000},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(left, top, right, top + side, mask);
        c.restoreToCount(layer);
        c.restoreToCount(save);
    }

    /**
     * Lapisan logo klub aktif (match parent) untuk ditaruh PALING BELAKANG di kartu/panel: kosong bila bukan VIP
     * (index: logo hanya Pro) atau klub belum diketahui. Logo diunduh dulu bila belum ada di cache.
     */
    static android.view.View layer(final Context c, final float cornerPx) {
        final android.view.View v = new android.view.View(c);
        v.setClickable(false);
        v.setFocusable(false);
        if (!VipStatus.active(c) || ClubCrests.activeClub <= 0) return v;
        final long id = ClubCrests.activeClub;
        Bitmap bm = ClubCrests.get(c).peek(id);
        if (bm != null) { v.setBackground(new KxCornerLogo(bm, 0.58f, 0.09f, 0.12f, 0.26f, cornerPx)); return v; }
        ClubCrests.get(c).fetch(id, ClubCrests.activeName, loaded -> {
            if (loaded != null && ClubCrests.activeClub == id && v.isAttachedToWindow())
                v.setBackground(new KxCornerLogo(loaded, 0.58f, 0.09f, 0.12f, 0.26f, cornerPx));
        });
        return v;
    }

    @Override public void setAlpha(int a) { }
    @Override public void setColorFilter(ColorFilter cf) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
