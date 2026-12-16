package com.keey.x;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;

/**
 * Huruf "X" logo KeeyX yang disambar petir berkala, seperti @keyframes kxBolt di index.html:
 * jeda panjang, lalu X memutih + membesar + miring sebentar dengan kilat zigzag berinti putih
 * dan cahaya warna UI. Dipakai di header, judul "KeeyX Musik", dan "Designed by KeeyX".
 */
public final class KxBoltX extends View {
    /** Satu siklus 5 detik, mulai 1,5 detik setelah tampil (index: 5s linear 1.5s infinite). */
    static final float PERIOD = 5f, DELAY = 1.5f;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bolt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float textPx;
    private int accent;
    private final long t0 = System.nanoTime();
    private final boolean still;

    public KxBoltX(Context c, float sp, int accent, boolean bold) {
        super(c);
        this.accent = accent;
        textPx = sp * c.getResources().getDisplayMetrics().scaledDensity;
        p.setTextSize(textPx);
        p.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        p.setTextAlign(Paint.Align.CENTER);
        bolt.setStyle(Paint.Style.FILL);
        still = KxPerf.lite(c);
        setLayerType(LAYER_TYPE_SOFTWARE, null); // bayangan cahaya (setShadowLayer) pada teks
    }

    public void setAccent(int c) { accent = c; invalidate(); }

    public void setTypeface(Typeface t) { p.setTypeface(t); requestLayout(); invalidate(); }

    /** Ruang kosong di tiap sisi untuk cahaya kilat; pasang margin negatif sebesar ini supaya huruf tetap rapat. */
    public int glowPad() { return Math.round(textPx * 0.45f); }

    /** LayoutParams berimpit (margin negatif) agar "X" menempel ke teks di sebelahnya; induk tidak memotong cahaya. */
    public android.widget.LinearLayout.LayoutParams tight(android.view.ViewGroup parent) {
        if (parent != null) { parent.setClipChildren(false); parent.setClipToPadding(false); }
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(-2, -2);
        int g = glowPad();
        lp.setMargins(-g, -g, -g, -g);
        lp.gravity = android.view.Gravity.CENTER_VERTICAL;
        return lp;
    }

    @Override protected void onMeasure(int w, int h) {
        Paint.FontMetrics fm = p.getFontMetrics();
        int g = glowPad();
        int width = Math.round(p.measureText("X")) + 2 * g;
        int height = Math.round(fm.descent - fm.ascent) + 2 * g;
        setMeasuredDimension(resolveSize(width, w), resolveSize(height, h));
    }

    /**
     * Keadaan pada waktu t (detik): {kilat 0..1, skala, miring, putih 0..1}. Mengikuti persentase kxBolt:
     * 0–84% diam; 85% putih+besar 1.18+miring; 87% padam; 89% menyala lagi; 92% redup; 96% kembali.
     */
    static float[] state(float t) {
        if (t < DELAY) return new float[]{0, 1, 0, 0};
        float k = ((t - DELAY) % PERIOD) / PERIOD;
        if (k < 0.84f) return new float[]{0, 1, 0, 0};
        if (k < 0.85f) { float u = (k - 0.84f) / 0.01f; return new float[]{u, 1 + 0.18f * u, -8 * u, u}; }
        if (k < 0.87f) return new float[]{0, 1.04f, -2, 0.3f};
        if (k < 0.89f) return new float[]{1, 1.14f, -6, 1};
        if (k < 0.92f) return new float[]{0.85f, 1.1f, -3, 0.8f};
        if (k < 0.94f) return new float[]{0, 1.04f, 0, 0.35f};
        if (k < 0.96f) { float u = (0.96f - k) / 0.02f; return new float[]{0, 1, 0, 0.2f * u}; }
        return new float[]{0, 1, 0, 0};
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float[] s = still ? new float[]{0, 1, 0, 0} : state((System.nanoTime() - t0) / 1e9f);
        Paint.FontMetrics fm = p.getFontMetrics();
        float base = h / 2f - (fm.ascent + fm.descent) / 2f;
        c.save();
        c.translate(w / 2f, h / 2f);
        c.scale(s[1], s[1]);
        c.skew((float) Math.tan(Math.toRadians(s[2])), 0);
        c.translate(-w / 2f, -h / 2f);
        int col = s[3] > 0 ? KxUi.mix(0xFFFFFFFF, accent, Math.min(1f, s[3])) : accent;
        if (s[3] > 0.05f) p.setShadowLayer(textPx * 0.35f * s[3], 0, 0, KxUi.alpha(0xFFFFE66B, Math.min(1f, s[3])));
        else p.clearShadowLayer();
        p.setColor(col);
        c.drawText("X", w / 2f, base, p);
        c.restore();
        if (s[0] > 0.01f) {
            // kilat zigzag (clip-path polygon kxBoltZ), inti putih-kuning, cahaya warna UI
            float g = glowPad(), gw = w - 2 * g, gh = h - 2 * g;
            float bx = g + gw * 0.05f, bw = gw * 0.9f, by = g, bh = gh * 0.95f;
            path.reset();
            float[][] pts = {{0.58f, 0}, {0.22f, 0.54f}, {0.46f, 0.54f}, {0.30f, 1f}, {0.82f, 0.40f}, {0.56f, 0.40f}, {0.78f, 0}};
            path.moveTo(bx + pts[0][0] * bw, by + pts[0][1] * bh);
            for (int i = 1; i < pts.length; i++) path.lineTo(bx + pts[i][0] * bw, by + pts[i][1] * bh);
            path.close();
            bolt.setShadowLayer(textPx * 0.25f, 0, 0, KxUi.alpha(accent, s[0]));
            bolt.setColor(KxUi.alpha(0xFFFFF6C8, s[0]));
            c.drawPath(path, bolt);
        }
        if (!still && isAttachedToWindow() && getVisibility() == VISIBLE) {
            // Hemat baterai: di luar sambaran (84% waktu) cukup bangun tepat saat sambaran berikutnya.
            float t = (System.nanoTime() - t0) / 1e9f;
            float k = t < DELAY ? -1 : ((t - DELAY) % PERIOD) / PERIOD;
            if (k >= 0.835f && k < 0.97f) KxPerf.nextFrame(this, false);
            else {
                float wait = t < DELAY ? DELAY - t + 0.835f * PERIOD : (k < 0.835f ? (0.835f - k) : (1f - k + 0.835f)) * PERIOD;
                postInvalidateDelayed(Math.max(16, (long) (wait * 1000)));
            }
        }
    }
}
