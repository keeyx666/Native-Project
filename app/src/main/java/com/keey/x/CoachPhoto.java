package com.keey.x;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import java.io.File;
import java.io.FileOutputStream;

/** Foto pelatih pilihan pengguna: disimpan kecil (512 px) di folder privat, ditampilkan bulat penuh. */
public final class CoachPhoto {
    private static final String FILE = "coach_photo.webp";
    private static Bitmap cache;
    private static long cacheTs = -1;

    private CoachPhoto() { }

    private static File file(Context c) { return new File(c.getFilesDir(), FILE); }

    public static boolean save(Context c, Bitmap src) {
        try {
            int max = 512;
            float s = Math.min(1f, max / (float) Math.max(src.getWidth(), src.getHeight()));
            Bitmap b = s < 1f ? Bitmap.createScaledBitmap(src, Math.round(src.getWidth() * s), Math.round(src.getHeight() * s), true) : src;
            try (FileOutputStream out = new FileOutputStream(file(c))) {
                b.compress(Bitmap.CompressFormat.WEBP, 90, out);
            }
            cache = null;
            cacheTs = -1;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static Bitmap load(Context c) {
        File f = file(c);
        if (!f.isFile()) { cache = null; cacheTs = -1; return null; }
        if (cache != null && cacheTs == f.lastModified()) return cache;
        try {
            cache = BitmapFactory.decodeFile(f.getAbsolutePath());
            cacheTs = f.lastModified();
        } catch (Throwable t) { cache = null; }
        return cache;
    }

    public static void clear(Context c) {
        //noinspection ResultOfMethodCallIgnored
        file(c).delete();
        cache = null;
        cacheTs = -1;
    }

    /** Lingkaran berisi foto (center-crop) dengan cincin warna. */
    public static Drawable circle(Resources res, final Bitmap bm, final int ringColor, final int ringPx) {
        return new Drawable() {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            @Override public void draw(Canvas cv) {
                Rect b = getBounds();
                float d = Math.min(b.width(), b.height()), cx = b.exactCenterX(), cy = b.exactCenterY(), r = d / 2f;
                p.setShader(null);
                p.setColor(ringColor);
                cv.drawCircle(cx, cy, r, p);
                float ir = r - ringPx;
                BitmapShader sh = new BitmapShader(bm, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                Matrix m = new Matrix();
                float sc = (ir * 2) / Math.min(bm.getWidth(), bm.getHeight());
                m.setScale(sc, sc);
                m.postTranslate(cx - bm.getWidth() * sc / 2f, cy - bm.getHeight() * sc / 2f);
                sh.setLocalMatrix(m);
                p.setShader(sh);
                cv.drawCircle(cx, cy, ir, p);
            }
            @Override public void setAlpha(int a) { }
            @Override public void setColorFilter(ColorFilter cf) { }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }
}
