package com.keey.x;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/** Logo "KeeyX.Musik": X mengikuti warna tema, disambar petir berkala. Digambar langsung (tanpa aset). */
public final class KxMusikLogo extends View {
    private final int accent, text, dim;
    private final boolean lite;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG),
            bolt = new Paint(Paint.ANTI_ALIAS_FLAG), core = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final long t0 = System.nanoTime();
    private float size, w1, w2, w3;

    public KxMusikLogo(Context c, int accent, int text, int dim) {
        super(c);
        this.accent = accent; this.text = text; this.dim = dim;
        this.lite = KxPerf.lite(c);
        Typeface black = Typeface.create("sans-serif-black", Typeface.NORMAL);
        p.setTypeface(black);
        bolt.setStyle(Paint.Style.STROKE); bolt.setStrokeJoin(Paint.Join.MITER); bolt.setStrokeCap(Paint.Cap.ROUND);
        core.setStyle(Paint.Style.STROKE); core.setStrokeJoin(Paint.Join.MITER); core.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        int h = MeasureSpec.getMode(hSpec) == MeasureSpec.UNSPECIFIED ? Math.round(getResources().getDisplayMetrics().density * 36)
                : MeasureSpec.getSize(hSpec);
        size = h * 0.62f;
        p.setTextSize(size);
        w1 = p.measureText("Keey"); w2 = p.measureText("X"); w3 = p.measureText(".Musik");
        int w = Math.round(w1 + w2 + w3 + h * 0.2f);
        setMeasuredDimension(MeasureSpec.getMode(wSpec) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(wSpec) : w, h);
    }

    @Override protected void onDraw(Canvas c) {
        float h = getHeight();
        float base = h * 0.80f;
        float x0 = h * 0.06f;
        float seconds = (System.nanoTime() - t0) / 1e9f;
        float[] f = lite ? new float[]{0, 0, -1} : LogoFx.fx(seconds);
        float xc = x0 + w1 + w2 / 2f, yc = base - size * 0.36f;

        // kilau di belakang X
        float gr = h * (0.55f + 0.5f * f[1]);
        int ga = Math.round(255 * (0.18f + 0.55f * f[1]));
        glow.setShader(new RadialGradient(xc, yc, gr, KxUi.alpha(accent, ga / 255f), 0x00000000, Shader.TileMode.CLAMP));
        c.drawCircle(xc, yc, gr, glow);

        p.setTextSize(size);
        p.setColor(text); c.drawText("Keey", x0, base, p);
        int xcol = f[1] > 0 ? KxUi.mix(0xFFFFFFFF, accent, Math.min(1f, f[1])) : accent;
        p.setColor(xcol); c.drawText("X", x0 + w1, base, p);
        p.setColor(dim); c.drawText(".Musik", x0 + w1 + w2, base, p);

        if (f[0] > 0.01f) {
            float[] px = {xc + h * 0.16f, xc - h * 0.14f, xc + h * 0.10f, xc - h * 0.06f, xc};
            float[] py = {0f, h * 0.22f, h * 0.30f, h * 0.48f, yc};
            path.reset(); path.moveTo(px[0], py[0]);
            for (int i = 1; i < px.length; i++) path.lineTo(px[i], py[i]);
            bolt.setColor(KxUi.alpha(accent, 0.55f * f[0])); bolt.setStrokeWidth(h * 0.10f);
            c.drawPath(path, bolt);
            core.setColor(KxUi.alpha(0xFFFFFFFF, f[0])); core.setStrokeWidth(h * 0.035f);
            c.drawPath(path, core);
        }
        if (f[2] >= 0f) {
            core.setColor(KxUi.alpha(0xFFFFFFFF, 1f - f[2])); core.setStrokeWidth(h * 0.02f);
            for (int i = 0; i < 8; i++) {
                double ang = i * Math.PI / 4 + 0.3;
                float r0 = h * (0.10f + 0.12f * f[2]), r1 = h * (0.16f + 0.30f * f[2]);
                c.drawLine(xc + (float) Math.cos(ang) * r0, yc + (float) Math.sin(ang) * r0,
                        xc + (float) Math.cos(ang) * r1, yc + (float) Math.sin(ang) * r1, core);
            }
        }
        if (!lite && isAttachedToWindow()) KxPerf.nextFrame(this, false);
    }
}
