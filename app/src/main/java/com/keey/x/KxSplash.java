package com.keey.x;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

/**
 * Intro studio "KeeyX.Corp" (digambar langsung, tanpa gambar/aset luar).
 *
 * 0,0–0,6 s  garis cahaya memanjang dari tengah
 * 0,3–1,3 s  wordmark "KeeyX" tersapu muncul (perak metalik, X emas) + kilau lewat
 * 1,1–1,7 s  ".Corp" + tagline INTERACTIVE ENTERTAINMENT
 * 1,0–3,0 s  bar loading + status
 * 3,0–3,4 s  memudar ke aplikasi.  Ketuk untuk melewati (setelah 0,6 s).
 */
public final class KxSplash extends View {
    static final float TOTAL = 3.4f, FADE = 0.4f;
    static final int GOLD = 0xFFFFC94A, GOLD_DEEP = 0xFFFF8F00;

    private final boolean lite;
    private final Runnable onDone;
    private long start;
    private boolean done;
    private final String version;
    private final String[] status;

    private final Paint bg = new Paint(), word = new Paint(Paint.ANTI_ALIAS_FLAG), x = new Paint(Paint.ANTI_ALIAS_FLAG),
            shine = new Paint(Paint.ANTI_ALIAS_FLAG), corp = new Paint(Paint.ANTI_ALIAS_FLAG), tag = new Paint(Paint.ANTI_ALIAS_FLAG),
            line = new Paint(Paint.ANTI_ALIAS_FLAG), bar = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float cx, cy, wordSize, keeyW, xW, corpW;
    private LinearGradient silver, gold;

    public KxSplash(Context c, Runnable onDone) {
        super(c);
        this.onDone = onDone;
        this.lite = KxPerf.lite(c);
        this.version = KxVersion.label();
        this.status = new String[]{Lang.t("Menyiapkan mesin laga…"), Lang.t("Memuat data klub…"), Lang.t("Menyusun jadwal musim…"), Lang.t("Siap")};
        Typeface black = Typeface.create("sans-serif-black", Typeface.NORMAL);
        word.setTypeface(black);
        x.setTypeface(black);
        shine.setTypeface(black);
        corp.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        corp.setColor(0xFFC9D1DE);
        corp.setLetterSpacing(0.06f);
        tag.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tag.setColor(0xFF6B7A90);
        tag.setLetterSpacing(0.38f);
        tag.setTextAlign(Paint.Align.CENTER);
        small.setColor(0xFF8794A8);
        small.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        setClickable(true);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        cx = w / 2f;
        cy = h * 0.46f;
        bg.setShader(new RadialGradient(cx, cy, Math.max(w, h) * 0.75f,
                new int[]{0xFF101A2C, 0xFF070B14, 0xFF000000}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        wordSize = Math.min(w * 0.15f, h * 0.13f);
        word.setTextSize(wordSize);
        x.setTextSize(wordSize);
        shine.setTextSize(wordSize);
        corp.setTextSize(wordSize * 0.42f);
        tag.setTextSize(Math.max(10f, wordSize * 0.13f));
        small.setTextSize(Math.max(10f, wordSize * 0.12f));
        keeyW = word.measureText("Keey");
        xW = word.measureText("X");
        corpW = corp.measureText(".Corp");
        float top = cy - wordSize * 0.78f, bottom = cy + wordSize * 0.12f;
        silver = new LinearGradient(0, top, 0, bottom, new int[]{0xFFFFFFFF, 0xFFDCE2EC, 0xFF9AA4B5, 0xFFE9EDF3},
                new float[]{0f, 0.45f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        gold = new LinearGradient(0, top, 0, bottom, new int[]{0xFFFFF1B8, GOLD, GOLD_DEEP}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        word.setShader(silver);
        x.setShader(gold);
        if (!lite) {
            word.setShadowLayer(wordSize * 0.12f, 0, 0, 0x553C6EFF);
            x.setShadowLayer(wordSize * 0.18f, 0, 0, 0x66FFB300);
        }
    }

    private float t() {
        if (start == 0) start = System.nanoTime();
        return (System.nanoTime() - start) / 1e9f;
    }

    static float clamp01(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    static float ease(float u) { u = clamp01(u); return 1f - (1f - u) * (1f - u) * (1f - u); }

    static float span(float t, float a, float b) { return clamp01((t - a) / (b - a)); }

    @Override protected void onDraw(Canvas c) {
        float t = t();
        int w = getWidth(), h = getHeight();
        float fade = 1f - span(t, TOTAL - FADE, TOTAL);
        c.drawRect(0, 0, w, h, bg);

        // ---- wordmark: posisi total "KeeyX" + ".Corp" di tengah
        float total = keeyW + xW + corpW * 0.98f;
        float left = cx - total / 2f;
        float baseY = cy;

        // garis cahaya di bawah wordmark
        float lw = ease(span(t, 0.0f, 0.6f)) * total * 0.62f;
        if (lw > 1) {
            line.setShader(new LinearGradient(cx - lw, 0, cx + lw, 0, new int[]{0x00FFC94A, 0xCCFFC94A, 0x00FFC94A}, null, Shader.TileMode.CLAMP));
            line.setStrokeWidth(Math.max(2f, wordSize * 0.025f));
            line.setAlpha((int) (255 * fade));
            float ly = baseY + wordSize * 0.32f;
            c.drawLine(cx - lw, ly, cx + lw, ly, line);
        }

        // sapuan muncul kiri → kanan
        float reveal = ease(span(t, 0.3f, 1.25f));
        float wordEnd = left + keeyW + xW;
        float clipX = left + (wordEnd - left) * reveal;
        float scale = 0.94f + 0.06f * ease(span(t, 0.3f, 1.4f));
        int a = (int) (255 * fade * clamp01(span(t, 0.3f, 0.7f) * 1.4f));
        c.save();
        c.scale(scale, scale, cx, baseY - wordSize * 0.3f);
        c.save();
        c.clipRect(left - wordSize, 0, clipX + wordSize * 0.05f, h);
        word.setAlpha(a);
        x.setAlpha(a);
        c.drawText("Keey", left, baseY, word);
        c.drawText("X", left + keeyW, baseY, x);
        c.restore();

        // kilau melintas
        if (!lite) {
            float st = span(t, 1.15f, 1.9f);
            if (st > 0 && st < 1) {
                float sx = left - wordSize + (wordEnd - left + wordSize * 2) * st;
                shine.setShader(new LinearGradient(sx - wordSize * 0.5f, baseY - wordSize, sx + wordSize * 0.5f, baseY,
                        new int[]{0x00FFFFFF, 0xAAFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
                shine.setAlpha((int) (255 * fade));
                c.drawText("KeeyX", left, baseY, shine);
            }
        }

        // ".Corp"
        float ct = ease(span(t, 1.1f, 1.7f));
        if (ct > 0) {
            corp.setAlpha((int) (255 * ct * fade));
            c.drawText(".Corp", wordEnd + wordSize * 0.02f + (1 - ct) * wordSize * 0.25f, baseY, corp);
        }
        c.restore();

        // tagline
        float tg = ease(span(t, 1.35f, 1.95f));
        if (tg > 0) {
            tag.setAlpha((int) (255 * tg * fade));
            c.drawText("INTERACTIVE ENTERTAINMENT", cx, baseY + wordSize * 0.62f + (1 - tg) * 6f, tag);
        }

        // bar loading
        float lt = span(t, 1.0f, 1.3f);
        if (lt > 0) {
            float p = ease(span(t, 1.0f, 3.0f));
            float bw = Math.min(w * 0.42f, wordSize * 3.2f), bx = cx - bw / 2, by = h * 0.82f, bh = Math.max(3f, wordSize * 0.03f);
            int alpha = (int) (255 * lt * fade);
            bar.setShader(null);
            bar.setColor(0x33FFFFFF);
            bar.setAlpha((int) (0x33 * lt * fade));
            c.drawRect(bx, by, bx + bw, by + bh, bar);
            bar.setShader(new LinearGradient(bx, 0, bx + bw, 0, GOLD_DEEP, GOLD, Shader.TileMode.CLAMP));
            bar.setAlpha(alpha);
            c.drawRect(bx, by, bx + bw * p, by + bh, bar);
            small.setAlpha(alpha);
            small.setTextAlign(Paint.Align.LEFT);
            String s = status[Math.min(status.length - 1, (int) (p * status.length))];
            c.drawText(s, bx, by - bh * 2.5f, small);
            small.setTextAlign(Paint.Align.RIGHT);
            c.drawText(Math.round(p * 100) + "%", bx + bw, by - bh * 2.5f, small);
        }

        // footer
        small.setTextAlign(Paint.Align.CENTER);
        small.setAlpha((int) (160 * fade * span(t, 0.8f, 1.4f)));
        c.drawText("© 2026 KeeyX.Corp  ·  v" + version, cx, h - Math.max(24f, h * 0.04f), small);

        if (t >= TOTAL) {
            // Jangan melepas view dari dalam onDraw (bisa membuat app tertutup); tunda ke antrean berikutnya.
            if (!finishPosted) { finishPosted = true; post(this::finish); }
            return;
        }
        postInvalidateOnAnimation();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN && t() > 0.6f && t() < TOTAL - FADE) {
            // lompat ke fase memudar
            start = System.nanoTime() - (long) ((TOTAL - FADE) * 1e9);
            invalidate();
        }
        return true; // blok sentuhan ke aplikasi di bawahnya selama intro
    }

    private boolean finishPosted;

    private void finish() {
        if (done) return;
        done = true;
        ViewGroup p = (ViewGroup) getParent();
        if (p != null) p.removeView(this);
        if (onDone != null) onDone.run();
    }

    /** Tampilkan di atas semua konten (aman walau setContentView dipanggil ulang). */
    public static void show(Activity a, Runnable after) {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        KxSplash s = new KxSplash(a, after);
        decor.addView(s, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        s.bringToFront();
    }
}
