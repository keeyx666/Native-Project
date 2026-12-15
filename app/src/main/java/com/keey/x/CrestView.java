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

import java.util.List;

/**
 * Lambang klub. Menampilkan logo FootyLogos bila sudah ada di cache; sebelum itu (atau bila
 * logo tidak tersedia) menggambar perisai polos berwarna klub dengan inisial — bukan tiruan logo.
 */
public final class CrestView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shield = new Path();
    private final Rect src = new Rect();
    private final RectF dst = new RectF();
    private long clubId = -1;
    private String name = "";
    private Bitmap crest;
    private int c1 = 0xFF3A3F4B, c2 = 0xFF1C1F26;
    private final boolean lite;
    private Shader shieldShader;
    private float shaderH;
    private int shaderC1;

    public CrestView(Context c) {
        super(c);
        lite = KxPerf.lite(c);
        text.setColor(0xFFFFFFFF);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    }

    /** Siapkan cadangan untuk klub ini (dipanggil ClubCrests.bind). */
    public void setClub(long id, String clubName) {
        if (id != clubId) crest = null;
        clubId = id;
        name = clubName == null ? "" : clubName;
        List<String> sw = ThemeManager.clubSwatches(id);
        if (sw.size() >= 2) { c1 = ThemeManager.hex(sw.get(0)); c2 = ThemeManager.hex(sw.get(1)); }
        else if (sw.size() == 1) { c1 = ThemeManager.hex(sw.get(0)); c2 = KxUi.mix(c1, 0xFF000000, 0.45f); }
        else {
            float h = (float) ((Math.abs(id) * 137) % 360);
            c1 = android.graphics.Color.HSVToColor(new float[]{h, 0.55f, 0.55f});
            c2 = android.graphics.Color.HSVToColor(new float[]{(h + 30) % 360, 0.55f, 0.22f});
        }
        invalidate();
    }

    public void setCrest(long id, Bitmap b) {
        if (id != clubId) return;
        crest = b;
        invalidate();
    }

    public long clubId() { return clubId; }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (crest != null && !crest.isRecycled()) {
            float bw = crest.getWidth(), bh = crest.getHeight();
            float k = Math.min(w / bw, h / bh);
            float dw = bw * k, dh = bh * k;
            src.set(0, 0, crest.getWidth(), crest.getHeight());
            dst.set((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f);
            c.drawBitmap(crest, src, dst, paint);
            return;
        }
        // Perisai cadangan dalam kotak 64×68 (bukan logo klub).
        float k = Math.min(w / 64f, h / 68f);
        float ox = (w - 64f * k) / 2f, oy = (h - 68f * k) / 2f;
        shield.reset();
        shield.moveTo(ox + 32 * k, oy + 3 * k);
        shield.lineTo(ox + 58 * k, oy + 11 * k);
        shield.lineTo(ox + 58 * k, oy + 33 * k);
        shield.cubicTo(ox + 58 * k, oy + 49 * k, ox + 46 * k, oy + 60 * k, ox + 32 * k, oy + 65 * k);
        shield.cubicTo(ox + 18 * k, oy + 60 * k, ox + 6 * k, oy + 49 * k, ox + 6 * k, oy + 33 * k);
        shield.lineTo(ox + 6 * k, oy + 11 * k);
        shield.close();
        paint.setStyle(Paint.Style.FILL);
        if (lite) {
            paint.setColor(c1);
        } else {
            if (shieldShader == null || shaderH != h || shaderC1 != c1) {
                shieldShader = new LinearGradient(0, oy, 0, oy + 68 * k, c1, c2, Shader.TileMode.CLAMP);
                shaderH = h;
                shaderC1 = c1;
            }
            paint.setShader(shieldShader);
        }
        c.drawPath(shield, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.5f, 3f * k));
        paint.setColor(0xE6FFFFFF);
        c.drawPath(shield, paint);
        paint.setStyle(Paint.Style.FILL);
        String ini = KxUi.initials(SeasonData.cleanClubName(name));
        text.setTextSize((ini.length() > 1 ? 19f : 23f) * k);
        c.drawText(ini, ox + 32 * k, oy + 41 * k, text);
    }
}
