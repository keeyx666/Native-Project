package com.keey.x;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.MotionEvent;
import android.view.View;

/** Roda warna HSV: sudut = hue, jarak dari tengah = saturasi. Kecerahan diatur dari luar (slider). */
public final class ColorWheelView extends View {
    public interface Listener { void changed(int color); }

    private final float[] hsv = {0f, 0f, 1f};
    private final Paint hue = new Paint(Paint.ANTI_ALIAS_FLAG), sat = new Paint(Paint.ANTI_ALIAS_FLAG),
            dark = new Paint(Paint.ANTI_ALIAS_FLAG), knob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float cx, cy, r;
    private Listener listener;

    public ColorWheelView(Context c) {
        super(c);
        knob.setStyle(Paint.Style.STROKE);
    }

    public void setListener(Listener l) { listener = l; }

    public void setColor(int c) { Color.colorToHSV(c, hsv); invalidate(); }

    public void setBrightness(float v) { hsv[2] = Math.max(0f, Math.min(1f, v)); invalidate(); fire(); }

    public float brightness() { return hsv[2]; }

    public int color() { return Color.HSVToColor(hsv); }

    @Override protected void onMeasure(int w, int h) {
        int s = MeasureSpec.getSize(w);
        setMeasuredDimension(s, Math.min(s, (int) (getResources().getDisplayMetrics().density * 220)));
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        cx = w / 2f;
        cy = h / 2f;
        r = Math.min(w, h) / 2f - 6f;
        hue.setShader(new SweepGradient(cx, cy, new int[]{0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000}, null));
        sat.setShader(new RadialGradient(cx, cy, r, 0xFFFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        knob.setStrokeWidth(Math.max(3f, r * 0.03f));
    }

    @Override protected void onDraw(Canvas c) {
        c.drawCircle(cx, cy, r, hue);
        c.drawCircle(cx, cy, r, sat);
        dark.setColor(Color.argb((int) ((1f - hsv[2]) * 255), 0, 0, 0));
        c.drawCircle(cx, cy, r, dark);
        double a = Math.toRadians(hsv[0]);
        float kx = cx + (float) Math.cos(a) * hsv[1] * r, ky = cy + (float) Math.sin(a) * hsv[1] * r;
        knob.setColor(hsv[2] > 0.5f ? 0xFF000000 : 0xFFFFFFFF);
        c.drawCircle(kx, ky, Math.max(10f, r * 0.07f), knob);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float dx = e.getX() - cx, dy = e.getY() - cy;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        float deg = (float) Math.toDegrees(Math.atan2(dy, dx));
        hsv[0] = deg < 0 ? deg + 360f : deg;
        hsv[1] = Math.min(1f, d / r);
        getParent().requestDisallowInterceptTouchEvent(true);
        invalidate();
        fire();
        return true;
    }

    private void fire() { if (listener != null) listener.changed(color()); }
}
