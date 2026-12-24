package com.keey.x;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.io.File;

/**
 * Figur pemain 2.5D untuk detail pemain Master League: badan berjersey klub, wajah asli dari foto pesdb
 * (files/photos/{kartu}.png atau foto Data Pack). Geser kiri/kanan untuk memutar; sisi belakang menampilkan
 * nama + nomor punggung. Tanpa model 3D milik pihak lain: semua digambar dengan Canvas.
 */
public final class KxPlayerFigure extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint tx = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rf = new RectF();
    private final Rect src = new Rect();
    private Bitmap face;
    private int kit1 = 0xFF1C3FB8, kit2 = 0xFFFFFFFF, skin = 0xFFC68C67, hair = 0xFF2A1B12;
    private String name = "", initials = "";
    private int number;
    private boolean goalkeeper;
    private boolean tattoos;
    private int tattooSeed;
    private boolean longSleeves;
    private String socksStyle = "middle";
    private String accessoryStyle = "none";
    private String hairStyleId = "default";
    private int bootColor = 0xFF111318;
    private int sockColor = 0xFFF0F2F5;
    /** sudut putar dalam derajat, 0 = menghadap depan. */
    private float angle = -18f, breath;
    private float lastX;
    private ValueAnimator idle, settle;
    private String card;
    private volatile String retried;

    public KxPlayerFigure(Context c) {
        super(c);
        tx.setTextAlign(Paint.Align.CENTER);
        tx.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        setClickable(true);
    }

    public void setPlayer(String name, int number, boolean goalkeeper) {
        this.name = name == null ? "" : name;
        this.number = number;
        this.goalkeeper = goalkeeper;
        this.initials = KxUi.initials(this.name);
        invalidate();
    }

    /** Aktifkan tato hanya untuk pemain yang memang memiliki data tato di profilnya. */
    public void setTattoos(boolean hasTattoos) {
        tattoos = hasTattoos;
        tattooSeed = Math.abs((name == null ? 0 : name.hashCode()) % 7);
        invalidate();
    }

    public void setKit(int primary, int secondary) {
        kit1 = primary;
        kit2 = secondary;
        invalidate();
    }

    /** Apply the saved cosmetic choices to this live 2.5D player figure. */
    public void setAppearance(String kitId, String bootsId, String hairId, String sleeveId,
            String socksId, String accessoryId, boolean hasTattoos) {
        String kit = kitId == null ? "home_red" : kitId.toLowerCase(java.util.Locale.ROOT);
        if (kit.contains("white") || kit.contains("away")) {
            kit1 = 0xFFF0F2F5; kit2 = 0xFF243044;
        } else if (kit.contains("goalkeeper")) {
            kit1 = 0xFF169A58; kit2 = 0xFF20242C;
        } else if (kit.contains("red")) {
            kit1 = 0xFFC9273B; kit2 = 0xFFF6F6F6;
        } else if (kit.contains("black")) {
            kit1 = 0xFF202630; kit2 = 0xFFF0F2F5;
        } else {
            kit1 = 0xFF1C3FB8; kit2 = 0xFFFFFFFF;
        }
        String boot = bootsId == null ? "classic_black" : bootsId.toLowerCase(java.util.Locale.ROOT);
        bootColor = boot.contains("white") ? 0xFFF7F7F7
                : boot.contains("red") ? 0xFFDA2639
                : boot.contains("blue") ? 0xFF2358C8
                : boot.contains("gold") ? 0xFFB58A2D : 0xFF171A20;
        String sleeve = sleeveId == null ? "short" : sleeveId;
        longSleeves = "long".equalsIgnoreCase(sleeve);
        hairStyleId = hairId == null ? "default" : hairId.toLowerCase(java.util.Locale.ROOT);
        socksStyle = socksId == null ? "middle" : socksId.toLowerCase(java.util.Locale.ROOT);
        sockColor = kit2;
        accessoryStyle = accessoryId == null ? "none" : accessoryId.toLowerCase(java.util.Locale.ROOT);
        setTattoos(hasTattoos);
        invalidate();
    }

    /** Muat wajah dari foto yang sudah tersimpan di HP (hasil unduh pesdb / Data Pack). */
    public void setCard(final String cardId) {
        card = cardId;
        face = null;
        if (cardId == null || !cardId.matches("\\d{1,20}")) { invalidate(); return; }
        final Context app = getContext().getApplicationContext();
        new Thread(() -> {
            Bitmap b = null;
            try {
                File f = new File(new File(app.getFilesDir(), "photos"), cardId + ".png");
                if (!f.isFile()) f = PackPhotoIndex.find(app, cardId);
                if (f != null && f.isFile()) {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                    int s = 1;
                    while (Math.min(o.outWidth, o.outHeight) / (s * 2) >= 360) s *= 2;
                    BitmapFactory.Options d = new BitmapFactory.Options();
                    d.inSampleSize = s;
                    b = BitmapFactory.decodeFile(f.getAbsolutePath(), d);
                }
            } catch (Throwable ignored) { }
            if (b == null && KxFaces.auto(app) && !cardId.equals(retried)) {
                retried = cardId;
                KxFaces.ensure(app, cardId, ok -> { if (ok) post(() -> { if (cardId.equals(card)) setCard(cardId); }); });
            }
            final Bitmap done = b;
            post(() -> {
                if (cardId.equals(card)) {
                    face = done;
                    if (done != null) skin = sampleSkin(done);
                    invalidate();
                }
            });
        }, "keeyx-face").start();
    }

    public boolean hasFace() { return face != null; }

    /** Warna kulit dari bagian pipi foto, supaya leher & lengan serasi dengan wajah asli. */
    private static int sampleSkin(Bitmap b) {
        try {
            int w = b.getWidth(), h = b.getHeight();
            long r = 0, g = 0, bl = 0; int n = 0;
            for (int y = (int) (h * 0.30f); y < h * 0.42f; y += Math.max(1, h / 60)) {
                for (int x = (int) (w * 0.38f); x < w * 0.62f; x += Math.max(1, w / 60)) {
                    int c = b.getPixel(x, y);
                    if ((c >>> 24) < 200) continue;
                    r += (c >> 16) & 255; g += (c >> 8) & 255; bl += c & 255; n++;
                }
            }
            if (n == 0) return 0xFFC68C67;
            return 0xFF000000 | ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (bl / n);
        } catch (Throwable t) { return 0xFFC68C67; }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (KxPerf.lite(getContext())) return;
        idle = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2));
        idle.setDuration(3600);
        idle.setRepeatCount(ValueAnimator.INFINITE);
        idle.setInterpolator(new LinearInterpolator());
        idle.addUpdateListener(v -> { breath = (float) Math.sin((float) v.getAnimatedValue()); invalidate(); });
        idle.start();
    }

    @Override protected void onDetachedFromWindow() {
        if (idle != null) idle.cancel();
        if (settle != null) settle.cancel();
        super.onDetachedFromWindow();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = e.getX();
                if (settle != null) settle.cancel();
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                angle += (e.getX() - lastX) * 360f / Math.max(1, getWidth() * 1.6f);
                lastX = e.getX();
                angle = wrap(angle);
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
        }
        return super.onTouchEvent(e);
    }

    /** Putar setengah lingkaran (tombol "Putar"). */
    public void flip() {
        if (settle != null) settle.cancel();
        final float from = angle, to = angle + 180f;
        settle = ValueAnimator.ofFloat(0f, 1f);
        settle.setDuration(650);
        settle.addUpdateListener(v -> { float t = (float) v.getAnimatedValue(); t = t * t * (3 - 2 * t); angle = wrap(from + (to - from) * t); invalidate(); });
        settle.start();
    }

    private static float wrap(float a) {
        while (a > 180f) a -= 360f;
        while (a < -180f) a += 360f;
        return a;
    }

    @Override protected void onDraw(Canvas c) {
        float W = getWidth(), H = getHeight();
        if (W <= 0 || H <= 0) return;
        double rad = Math.toRadians(angle);
        float cos = (float) Math.cos(rad), sin = (float) Math.sin(rad);
        boolean back = cos < 0;
        float turn = Math.max(0.42f, Math.abs(cos));          // lebar badan terlihat
        float u = Math.min(W / 0.62f, H) / 100f;              // satuan: tinggi figur = 100u
        float cx = W / 2f + sin * 1.5f * u;
        float top = (H - 100f * u) / 2f + 2f * u;
        float br = breath * 0.35f * u;
        int shirt = goalkeeper ? KxUi.mix(kit1, 0xFF20C060, 0.55f) : kit1;
        int light = KxUi.mix(shirt, 0xFFFFFFFF, 0.22f), dark = KxUi.mix(shirt, 0xFF000000, 0.45f);
        float shade = sin * (back ? -1 : 1);                  // sisi yang kena cahaya

        // bayangan di tanah
        p.setShader(new RadialGradient(cx, top + 99f * u, 22f * u, 0x66000000, 0x00000000, Shader.TileMode.CLAMP));
        c.drawOval(cx - 24f * u, top + 96f * u, cx + 24f * u, top + 102f * u, p);
        p.setShader(null);

        // kaki: kaus kaki + sepatu
        for (int s = -1; s <= 1; s += 2) {
            float lx = cx + s * 6.5f * u * turn;
            float sockTop = "long".equals(socksStyle) ? 65f
                    : "short".equals(socksStyle) ? 77f
                    : "noguard".equals(socksStyle) ? 83f : 71f;
            p.setColor(skin);
            rf.set(lx - 3.4f * u, top + 62f * u, lx + 3.4f * u, top + (sockTop + 2f) * u);
            c.drawRoundRect(rf, 3f * u, 3f * u, p);
            p.setColor(sockColor);
            rf.set(lx - 3.6f * u, top + sockTop * u, lx + 3.6f * u, top + 93f * u);
            c.drawRoundRect(rf, 3f * u, 3f * u, p);
            p.setColor(bootColor);
            float toe = back ? -2.5f : 3.5f;
            rf.set(lx - 4.2f * u, top + 92f * u, lx + 4.2f * u + toe * u * Math.abs(cos) * 0.4f, top + 97.5f * u);
            c.drawRoundRect(rf, 2.5f * u, 2.5f * u, p);
            if ("ankle_tape".equals(accessoryStyle)) {
                p.setColor(0xFFE9E2CB);
                rf.set(lx - 3.7f * u, top + 88.5f * u, lx + 3.7f * u, top + 90.4f * u);
                c.drawRoundRect(rf, 0.8f * u, 0.8f * u, p);
            }
        }

        // celana
        p.setShader(new LinearGradient(cx - 14f * u * turn, 0, cx + 14f * u * turn, 0,
                KxUi.mix(kit2, 0xFF000000, shade > 0 ? 0.05f : 0.3f), KxUi.mix(kit2, 0xFF000000, shade > 0 ? 0.3f : 0.05f), Shader.TileMode.CLAMP));
        path.reset();
        path.moveTo(cx - 13f * u * turn, top + 50f * u);
        path.lineTo(cx + 13f * u * turn, top + 50f * u);
        path.lineTo(cx + 14.5f * u * turn, top + 66f * u);
        path.lineTo(cx + 1.2f * u * turn, top + 66f * u);
        path.lineTo(cx, top + 60f * u);
        path.lineTo(cx - 1.2f * u * turn, top + 66f * u);
        path.lineTo(cx - 14.5f * u * turn, top + 66f * u);
        path.close();
        c.drawPath(path, p);
        p.setShader(null);

        // lengan (di belakang badan)
        for (int s = -1; s <= 1; s += 2) {
            float ax = cx + s * 15.5f * u * turn;
            p.setColor(skin);
            rf.set(ax - 3.2f * u, top + 30f * u - br, ax + 3.2f * u, top + 58f * u - br);
            c.drawRoundRect(rf, 3.2f * u, 3.2f * u, p);
            p.setColor(KxUi.mix(skin, 0xFF000000, 0.12f));
            c.drawCircle(ax, top + 58.5f * u - br, 3.6f * u, p);
            p.setColor(s * shade > 0 ? light : dark);
            rf.set(ax - 4.4f * u, top + 22f * u - br, ax + 4.4f * u, top + (longSleeves ? 56f : 37f) * u - br);
            c.drawRoundRect(rf, 4f * u, 4f * u, p);
        }

        // badan / jersey
        p.setShader(new LinearGradient(cx - 14f * u * turn, 0, cx + 14f * u * turn, 0,
                shade > 0 ? dark : light, shade > 0 ? light : dark, Shader.TileMode.CLAMP));
        path.reset();
        path.moveTo(cx - 13f * u * turn, top + 21f * u - br);
        path.quadTo(cx, top + 18.5f * u - br, cx + 13f * u * turn, top + 21f * u - br);
        path.lineTo(cx + 12f * u * turn, top + 52f * u);
        path.quadTo(cx, top + 54f * u, cx - 12f * u * turn, top + 52f * u);
        path.close();
        c.drawPath(path, p);
        p.setShader(null);
        // Tato lengan bawah: pola tinta halus, hanya untuk pemain yang ditandai bertato di profil.
        // Digambar pada area kulit yang terlihat di bawah ujung lengan jersey.
        if (tattoos && !longSleeves && !back && Math.abs(cos) > 0.28f) {
            int ink = 0xB51A1715;
            for (int side = -1; side <= 1; side += 2) {
                float ax = cx + side * 15.5f * u * turn;
                float y0 = top + 39.5f * u - br;
                c.save();
                rf.set(ax - 3.0f * u, y0, ax + 3.0f * u, top + 58f * u - br);
                c.clipRect(rf);
                p.setColor(ink);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(0.65f, 0.8f * u));
                p.setStrokeCap(Paint.Cap.ROUND);
                // Gelang/garis geometri bervariasi, bukan tato generik pada semua pemain.
                float shift = (tattooSeed % 3) * 1.1f * u;
                for (int band = 0; band < 2 + tattooSeed % 2; band++) {
                    float yy = y0 + (2.5f + band * 4.2f + shift) * u;
                    c.drawLine(ax - 2.3f * u, yy, ax + 2.3f * u, yy + (side * 0.8f * u), p);
                }
                path.reset();
                path.moveTo(ax - 1.8f * u, y0 + 3f * u);
                path.lineTo(ax + 1.5f * u, y0 + 7f * u);
                path.lineTo(ax - 1.2f * u, y0 + 11f * u);
                path.lineTo(ax + 1.8f * u, y0 + 15f * u);
                c.drawPath(path, p);
                p.setStyle(Paint.Style.FILL);
                c.restore();
            }
        }
        // Aksesori kosmetik; hanya mengubah figur, tidak menyentuh atribut pemain.
        if (!"none".equals(accessoryStyle) && !back) {
            for (int side = -1; side <= 1; side += 2) {
                float ax = cx + side * 15.5f * u * turn;
                if ("wristband".equals(accessoryStyle) || "captain_armband".equals(accessoryStyle)) {
                    p.setColor("captain_armband".equals(accessoryStyle) ? 0xFFFFD23F : 0xFF20252D);
                    float yy = longSleeves ? 51f : 55f;
                    rf.set(ax - 4.1f * u, top + (yy - 1.4f) * u - br,
                            ax + 4.1f * u, top + (yy + 1.4f) * u - br);
                    c.drawRoundRect(rf, 1f * u, 1f * u, p);
                } else if ("gloves".equals(accessoryStyle)) {
                    p.setColor(0xFFF4F5F6);
                    c.drawCircle(ax, top + 58.5f * u - br, 3.9f * u, p);
                }
            }
        }
        // garis samping warna kedua
        p.setColor(KxUi.alpha(kit2, 0.85f));
        for (int s = -1; s <= 1; s += 2) {
            rf.set(cx + s * 12.6f * u * turn - 1.1f * u, top + 24f * u - br, cx + s * 12.6f * u * turn + 1.1f * u, top + 51f * u);
            c.drawRect(rf, p);
        }
        // kerah
        p.setColor(kit2);
        rf.set(cx - 5.5f * u * turn, top + 18.6f * u - br, cx + 5.5f * u * turn, top + 22.6f * u - br);
        c.drawRoundRect(rf, 2f * u, 2f * u, p);

        int on = ThemeManager.onColor(shirt);
        if (back) {
            // nama + nomor punggung
            tx.setColor(on);
            tx.setTextSize(4.2f * u);
            tx.setTextScaleX(turn);
            String nm = KxUi.shortName(name).toUpperCase(java.util.Locale.ROOT);
            c.drawText(nm.length() > 12 ? nm.substring(0, 12) : nm, cx, top + 28.5f * u - br, tx);
            tx.setTextSize(17f * u);
            c.drawText(number > 0 ? String.valueOf(number) : "", cx, top + 46f * u - br, tx);
            tx.setTextScaleX(1f);
        } else {
            tx.setColor(on);
            tx.setTextSize(6.5f * u);
            tx.setTextScaleX(turn);
            if (number > 0 && Math.abs(cos) > 0.55f) c.drawText(String.valueOf(number), cx, top + 33f * u - br, tx);
            tx.setTextScaleX(1f);
            // logo dada kecil
            p.setColor(KxUi.alpha(on, 0.75f));
            c.drawCircle(cx - 6f * u * turn * Math.signum(cos == 0 ? 1 : cos), top + 26f * u - br, 1.6f * u, p);
        }

        // leher
        p.setColor(KxUi.mix(skin, 0xFF000000, 0.15f));
        rf.set(cx - 3.4f * u, top + 14f * u - br, cx + 3.4f * u, top + 21f * u - br);
        c.drawRoundRect(rf, 2f * u, 2f * u, p);

        // kepala
        float hr = 8.6f * u, hy = top + 9f * u - br * 1.2f;
        float hx = cx + sin * 1.2f * u;
        if (back) {
            p.setColor(hair);
            c.drawCircle(hx, hy, hr, p);
            p.setColor(KxUi.mix(hair, 0xFFFFFFFF, 0.1f));
            c.drawCircle(hx - sin * 2f * u, hy - 2f * u, hr * 0.55f, p);
            if ("curly".equals(hairStyleId)) {
                p.setColor(hair);
                for (int curl = -2; curl <= 2; curl++)
                    c.drawCircle(hx + curl * 3.0f * u, hy - 7.0f * u, 2.2f * u, p);
            }
        } else if (face != null && !face.isRecycled()) {
            int save = c.save();
            float fw = hr * (0.55f + 0.45f * Math.abs(cos));
            rf.set(hx - fw, hy - hr * 1.12f, hx + fw, hy + hr * 1.08f);
            path.reset();
            path.addOval(rf, Path.Direction.CW);
            c.clipPath(path);
            p.setColor(skin);
            c.drawRect(rf, p);
            // foto kartu pesdb: wajah ada di bagian atas tengah
            int bw = face.getWidth(), bh = face.getHeight();
            int sw = (int) (bw * 0.56f), sh = (int) (sw * 1.12f);
            int sx = (int) ((bw - sw) / 2f - sin * bw * 0.08f), sy = (int) (bh * 0.06f);
            sx = Math.max(0, Math.min(bw - sw, sx));
            src.set(sx, sy, sx + sw, Math.min(bh, sy + sh));
            c.drawBitmap(face, src, rf, p);
            // cahaya samping
            p.setShader(new LinearGradient(rf.left, 0, rf.right, 0,
                    shade > 0 ? 0x55000000 : 0x00000000, shade > 0 ? 0x00000000 : 0x55000000, Shader.TileMode.CLAMP));
            c.drawRect(rf, p);
            p.setShader(null);
            c.restoreToCount(save);
        } else {
            // tanpa foto: kepala polos + inisial
            p.setColor(skin);
            c.drawCircle(hx, hy, hr, p);
            p.setColor(hair);
            float hairDepth = "short".equals(hairStyleId) ? 0.48f
                    : "curly".equals(hairStyleId) ? 0.18f : 0.1f;
            rf.set(hx - hr, hy - hr * 1.05f, hx + hr, hy - hr * hairDepth);
            c.drawArc(rf, 180, 180, true, p);
            if ("curly".equals(hairStyleId)) {
                for (int curl = -2; curl <= 2; curl++)
                    c.drawCircle(hx + curl * 3.1f * u, hy - 6.2f * u, 2.4f * u, p);
            }
            tx.setColor(0xCC000000);
            tx.setTextSize(5.2f * u);
            c.drawText(initials, hx, hy + 3.6f * u, tx);
        }

        if (!"none".equals(accessoryStyle)) {
            if ("headband".equals(accessoryStyle)) {
                p.setColor(0xFFE9E2CB);
                rf.set(hx - hr * 0.88f, hy - hr * 0.36f, hx + hr * 0.88f, hy - hr * 0.08f);
                c.drawRoundRect(rf, 1.5f * u, 1.5f * u, p);
            } else if ("face_mask".equals(accessoryStyle) && !back) {
                p.setColor(0xFFCBD4DE);
                rf.set(hx - hr * 0.64f, hy + hr * 0.08f, hx + hr * 0.64f, hy + hr * 0.55f);
                c.drawRoundRect(rf, 2.4f * u, 2.4f * u, p);
                p.setColor(0xFF8B9AAA);
                c.drawLine(rf.left, rf.centerY(), rf.right, rf.centerY(), p);
            }
        }
    }
}
