package com.keey.x;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Watermark klub global yang halus untuk layar native utama KeeyX. */
final class KxGlobalWatermark extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private Bitmap crest;

    KxGlobalWatermark(Context context) {
        super(context);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setAlpha(15); // sekitar 6% agar tidak mengganggu konten.
    }

    void setCrest(Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) return;
        crest = bitmap;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        Bitmap b = crest;
        if (b == null || b.isRecycled() || getWidth() <= 0 || getHeight() <= 0) return;
        float side = Math.min(getWidth() * 0.22f, getHeight() * 0.20f);
        if (side <= 0) return;
        float scale = Math.min(side / b.getWidth(), side / b.getHeight());
        float w = b.getWidth() * scale, h = b.getHeight() * scale;
        float margin = 18f * getResources().getDisplayMetrics().density;
        float left = getWidth() - margin - w;
        float top = getHeight() - margin - h;
        canvas.drawBitmap(b, null, new RectF(left, top, left + w, top + h), paint);
    }
}
