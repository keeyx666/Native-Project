package com.keey.x;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

/**
 * Intro KeeyX sinematik: cakrawala planet bercahaya biru, ikon launcher, wordmark, dan animasi native.
 *
 * 0,0–1,0 s  stadion muncul dengan dorongan kamera dan lampu sorot sinematik
 * 0,4–1,6 s  wordmark "KeeyX" tersapu muncul (perak metalik, X aksen) di atas panel kaca
 * 1,3–2,5 s  tagline dan identitas KeeyX
 * 1,3–3,9 s  bar loading + status
 * 3,95–4,5 s memudar ke aplikasi. Ketuk untuk melewati (setelah 0,8 s).
 */
public final class KxSplash extends View {
    static final float TOTAL = 4.5f, FADE = 0.55f;
    static final int GOLD = 0xFFFFC94A, GOLD_DEEP = 0xFFFF8F00;

    private final boolean lite;
    private final Runnable onDone;
    private long start;
    private boolean done;
    private final String version;
    private final String[] status;

    private final Paint bg = new Paint(), word = new Paint(Paint.ANTI_ALIAS_FLAG), x = new Paint(Paint.ANTI_ALIAS_FLAG),
            shine = new Paint(Paint.ANTI_ALIAS_FLAG), tag = new Paint(Paint.ANTI_ALIAS_FLAG), subTag = new Paint(Paint.ANTI_ALIAS_FLAG),
            line = new Paint(Paint.ANTI_ALIAS_FLAG), bar = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float cx, cy, wordSize, keeyW, xW;
    private LinearGradient silver, gold, shineGradient, barGradient, lineGradient;
    private final Matrix shineMatrix = new Matrix();
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stadiumPhoto = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint stadiumShade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stadiumVignette = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint floodBeam = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint brandPlate = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint brandEdge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF stadiumRect = new RectF();
    private final RectF brandRect = new RectF();
    private final Path beamLeft = new Path();
    private final Path beamRight = new Path();
    private Bitmap stadiumBitmap;
    private String stadiumAssetName;
    private Drawable brandIcon;
    private volatile float loadingProgress = 0.86f;
    private volatile String loadingMessage;
    private long completionStartNanos;
    private boolean removePosted;
    private final Paint ballFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ballEdge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ballPatch = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ballSeam = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ballAura = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ballShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF ballShadowRect = new RectF();
    private final Path ballPolygon = new Path();
    private final Paint brandIconPlate = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint brandIconEdge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF brandIconRect = new RectF();
    private final Path brandIconClip = new Path();
    private boolean landscapeLayout;
    private float textLeft, brandGroupLeft, brandBadgeSize, brandBadgeGap, brandTextWidth, brandTextCenter;
    private float splashProgressY;
    private String footer;
    // dekorasi: warna aksen mengikuti tema, lapangan, pita miring, kilau X, partikel
    private final int acc, acc2;
    private final Paint pitch = new Paint(Paint.ANTI_ALIAS_FLAG), band = new Paint(Paint.ANTI_ALIAS_FLAG),
            glow = new Paint(Paint.ANTI_ALIAS_FLAG), dust = new Paint(Paint.ANTI_ALIAS_FLAG), hint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint earthSurface = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint earthGrid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint earthRim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint earthLights = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path earthShape = new Path();
    private final Path earthHorizon = new Path();
    private final RectF earthArc = new RectF();
    private final Path bandPath = new Path();
    private final RectF arc = new RectF();
    private float glowX;
    private static final int DUST = 22;
    private static final float[][] BANDS = {{0.55f, 0.16f, 0.10f}, {0.74f, 0.09f, 0.07f}, {0.08f, 0.07f, 0.05f}};
    private final float[] dx = new float[DUST], dy = new float[DUST], dr = new float[DUST], dv = new float[DUST], dp = new float[DUST];

    public KxSplash(Context c, Runnable onDone) {
        super(c);
        this.onDone = onDone;
        this.lite = KxPerf.lite(c);
        this.version = KxVersion.label();
        this.footer = "© 2026 KeeyX  ·  v" + version;
        try { brandIcon = c.getDrawable(VipStatus.active(c) ? R.drawable.keeyx_icon_vip : R.drawable.keeyx_icon_regular); } catch (RuntimeException ignored) { brandIcon = null; }
        this.status = new String[]{Lang.t("Menyiapkan stadion…"), Lang.t("Memuat identitas KeeyX…"), Lang.t("Menyusun halaman…"), Lang.t("Siap")};
        this.loadingMessage = status[2];
        Typeface black = Typeface.create("sans-serif-black", Typeface.NORMAL);
        word.setTypeface(black);
        x.setTypeface(black);
        shine.setTypeface(black);
        tag.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tag.setColor(0xFFE2E8F5);
        tag.setLetterSpacing(0.025f);
        tag.setTextAlign(Paint.Align.CENTER);
        subTag.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        subTag.setColor(0xFFB8C4D6);
        subTag.setLetterSpacing(0.015f);
        subTag.setTextAlign(Paint.Align.CENTER);
        small.setColor(0xFF8794A8);
        small.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        // Splash memakai palet yang sudah dihitung MainActivity, bukan aksen dekoratif terpisah.
        // Fallback selalu identitas KeeyX: navy + electric-blue.
        android.content.SharedPreferences themePrefs =
                c.getSharedPreferences("keeyx_prefs", Context.MODE_PRIVATE);
        ThemeManager.Palette defaultPalette = ThemeManager.defaultPalette();
        int splashAccent = themePrefs.getInt("kx_last_splash_accent", defaultPalette.ac);
        int splashAccent2 = themePrefs.getInt("kx_last_splash_accent2", defaultPalette.ac2);
        // Override aksen VIP eksplisit tetap berlaku; permukaan dasarnya tetap navy.
        if (VipStatus.active(c)) {
            int customAccent = KxTheme.get(c, "ac");
            if (customAccent != 0) {
                splashAccent = customAccent;
                splashAccent2 = KxUi.mix(customAccent, defaultPalette.bg, 0.42f);
            }
        }
        acc = splashAccent;
        acc2 = splashAccent2;
        try {
            boolean initialLandscape = c.getResources().getConfiguration().orientation
                    == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            stadiumBitmap = decodeStadium(c, initialLandscape, splashAccent);
            stadiumAssetName = initialLandscape ? "landscape" : "portrait";
        } catch (RuntimeException ignored) {
            stadiumBitmap = null;
        }
        pitch.setStyle(Paint.Style.STROKE);
        hint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        hint.setColor(0xFF8794A8);
        hint.setTextAlign(Paint.Align.CENTER);
        java.util.Random rnd = new java.util.Random(73);
        for (int i = 0; i < DUST; i++) {
            dx[i] = rnd.nextFloat(); dy[i] = rnd.nextFloat(); dr[i] = 0.6f + rnd.nextFloat() * 1.6f;
            dv[i] = 0.015f + rnd.nextFloat() * 0.03f; dp[i] = rnd.nextFloat() * 6.28f;
        }
        setClickable(true);
    }

    /** Decode the bundled reference stadium once, at a device-appropriate sample size. */
    /** Decode the bundled portrait or widescreen stadium frame once, at a device-appropriate sample size. */
    private static Bitmap decodeStadium(Context context, boolean landscape, int brandAccent) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            final String assetPath = "splash/keeyx_stadium.webp";
            try (java.io.InputStream in = context.getAssets().open(assetPath)) {
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

            int sample = 1;
            while (Math.max(bounds.outWidth / sample, bounds.outHeight / sample) > 1800) sample *= 2;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            options.inDither = true;

            Bitmap bitmap;
            try (java.io.InputStream in = context.getAssets().open(assetPath)) {
                bitmap = BitmapFactory.decodeStream(in, null, options);
            }
            if (bitmap == null) return null;

            // Samakan pita stadion dengan aksen aktif KeeyX; jangan sisakan palet ungu terpisah.
            if (landscape) {
                // Ambil pita 16:9 dari bagian stadion bawah, bukan memotong logo atau rumput
                // dengan fit tengah dari gambar portrait.
                int cropHeight = Math.min(bitmap.getHeight(),
                        Math.max(1, Math.round(bitmap.getWidth() * 9f / 16f)));
                int maxTop = Math.max(0, bitmap.getHeight() - cropHeight);
                int top = Math.max(0, Math.min(maxTop, Math.round(maxTop * 0.82f)));
                Bitmap wide = Bitmap.createBitmap(bitmap, 0, top, bitmap.getWidth(), cropHeight);
                if (wide != bitmap) bitmap.recycle();
                bitmap = wide;
            }
            recolorPurpleAccents(bitmap, brandAccent);
            return bitmap;
        } catch (Exception unavailable) {
            return null;
        }
    }

    private static void recolorPurpleAccents(Bitmap bitmap, int brandAccent) {
        int width = bitmap.getWidth(), height = bitmap.getHeight();
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        float[] hsv = new float[3];
        float[] target = new float[3];
        android.graphics.Color.colorToHSV(brandAccent, target);
        float targetStart = (target[0] - 22f + 360f) % 360f;
        for (int i = 0; i < pixels.length; i++) {
            int color = pixels[i];
            android.graphics.Color.colorToHSV(color, hsv);
            if (hsv[1] > 0.20f && hsv[2] > 0.10f && hsv[0] >= 258f && hsv[0] <= 335f) {
                float position = (hsv[0] - 258f) / 77f;
                hsv[0] = (targetStart + position * 44f) % 360f;
                hsv[1] = Math.min(1f, Math.max(hsv[1], target[1] * 0.45f));
                pixels[i] = android.graphics.Color.HSVToColor(android.graphics.Color.alpha(color), hsv);
            }
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height);
    }

    /** Progress is advanced by the app after its actual startup work has completed. */
    public void setProgress(float progress, String message) {
        loadingProgress = Math.max(0f, Math.min(1f, progress));
        if (message != null && !message.trim().isEmpty()) loadingMessage = message;
        postInvalidateOnAnimation();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        // Recompute the entire lockup when the device rotates. Portrait gets a vertical
        // crest/wordmark stack; landscape uses a compact horizontal lockup with safe margins.
        landscapeLayout = w > h;
        float density = getResources().getDisplayMetrics().density;
        float shortSide = Math.min(w, h);
        cx = w / 2f;
        cy = h * (landscapeLayout ? 0.48f : 0.455f);
        bg.setShader(new RadialGradient(cx, cy, Math.max(w, h) * 0.75f,
                new int[]{KxUi.mix(acc2, 0xFF0A1220, 0.82f), 0xFF070B14, 0xFF000000}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        wordSize = Math.max(24f * density, shortSide * (landscapeLayout ? 0.112f : 0.142f));
        wordSize = Math.min(wordSize, landscapeLayout ? h * 0.145f : w * 0.17f);
        word.setTextSize(wordSize);
        x.setTextSize(wordSize);
        shine.setTextSize(wordSize);
        float tagBaseSize = Math.max(10f, wordSize * 0.15f);
        tag.setTextSize(tagBaseSize);
        float tagWidth = tag.measureText("Three Worlds. One Football Universe.");
        if (tagWidth > w * 0.88f && tagWidth > 0f) {
            tag.setTextSize(Math.max(9f, tagBaseSize * (w * 0.88f / tagWidth)));
        }
        subTag.setTextSize(Math.max(9f, tag.getTextSize() * 0.78f));
        small.setTextSize(Math.max(10f, wordSize * 0.12f));
        keeyW = word.measureText("Keey");
        xW = word.measureText("X");
        brandTextWidth = keeyW + xW;
        brandBadgeSize = wordSize * 1.30f;
        brandBadgeGap = wordSize * 0.20f;
        float groupWidth = brandTextWidth;
        brandGroupLeft = cx - groupWidth / 2f;
        textLeft = cx - brandTextWidth / 2f;
        brandTextCenter = textLeft + brandTextWidth / 2f;
        splashProgressY = h * (landscapeLayout ? 0.825f : 0.84f);
        float top = cy - wordSize * 0.78f, bottom = cy + wordSize * 0.12f;
        silver = new LinearGradient(0, top, 0, bottom, new int[]{0xFFFFFFFF, 0xFFDCE2EC, 0xFF9AA4B5, 0xFFE9EDF3},
                new float[]{0f, 0.45f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        gold = new LinearGradient(0, top, 0, bottom, new int[]{KxUi.mix(acc, 0xFFFFFFFF, 0.72f), acc, acc2}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        float lineHalf = brandTextWidth * 0.62f;
        lineGradient = new LinearGradient(brandTextCenter - lineHalf, 0, brandTextCenter + lineHalf, 0,
                new int[]{(acc & 0x00FFFFFF), ((0xCC << 24) | (acc & 0x00FFFFFF)), (acc & 0x00FFFFFF)}, null, Shader.TileMode.CLAMP);
        shineGradient = new LinearGradient(-wordSize * 0.5f, -wordSize, wordSize * 0.5f, 0,
                new int[]{0x00FFFFFF, 0xAAFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP);
        float splashBarWidth = Math.min(w * 0.42f, wordSize * 3.2f);
        barGradient = new LinearGradient(cx - splashBarWidth / 2f, 0, cx + splashBarWidth / 2f, 0, acc2, acc, Shader.TileMode.CLAMP);
        word.setShader(silver);
        x.setShader(gold);
        hint.setTextSize(Math.max(10f, wordSize * 0.11f));
        glowX = textLeft + keeyW + xW / 2f;
        glow.setShader(new RadialGradient(glowX, cy - wordSize * 0.3f, wordSize * 1.3f,
                new int[]{((0x66 << 24) | (acc & 0x00FFFFFF)), ((0x22 << 24) | (acc2 & 0x00FFFFFF)), (acc2 & 0x00FFFFFF)}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        if (!lite) {
            word.setShadowLayer(wordSize * 0.12f, 0, 0, 0x553C6EFF);
            x.setShadowLayer(wordSize * 0.18f, 0, 0, ((0x66 << 24) | (acc & 0x00FFFFFF)));
        }

        // Cinematic stadium treatment: preserve the photo's detail, then shape it for a
        // readable foreground rather than covering it with a flat gradient.
        stadiumShade.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0x85030B18, 0x39030B18, 0x57030B18, 0xD9000309},
                new float[]{0f, 0.36f, 0.68f, 1f}, Shader.TileMode.CLAMP));
        stadiumVignette.setShader(new RadialGradient(cx, cy, Math.max(w, h) * 0.78f,
                new int[]{0x00000000, 0x66000612, 0xC8000309},
                new float[]{0.34f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        floodBeam.setShader(new LinearGradient(0, 0, w * 0.5f, h * 0.72f,
                new int[]{0x2BEAF4FF, 0x12DCEBFF, 0x00DCEBFF},
                new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
        beamLeft.reset();
        beamLeft.moveTo(w * 0.045f, h * 0.135f);
        beamLeft.lineTo(w * 0.16f, h * 0.13f);
        beamLeft.lineTo(w * 0.56f, h * 0.69f);
        beamLeft.lineTo(w * 0.39f, h * 0.73f);
        beamLeft.close();
        beamRight.reset();
        beamRight.moveTo(w * 0.955f, h * 0.135f);
        beamRight.lineTo(w * 0.84f, h * 0.13f);
        beamRight.lineTo(w * 0.44f, h * 0.69f);
        beamRight.lineTo(w * 0.61f, h * 0.73f);
        beamRight.close();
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
        float fade = done
                ? 1f - span((System.nanoTime() - completionStartNanos) / 1e9f, 0f, 0.42f)
                : 1f;
        c.drawRect(0, 0, w, h, bg);
        drawBackdrop(c, t, w, h, fade);

        // ---- wordmark plate: a restrained broadcast-style glass panel over the stadium.
        float total = brandTextWidth;
        float left = textLeft;
        float baseY = cy;
        float textCenter = brandTextCenter;
        float plateProgress = ease(span(t, 0.42f, 1.02f));
        float platePad = wordSize * 0.30f;
        float plateLeft = left;
        float plateRight = left + total;
        float plateTop = baseY - wordSize * 0.92f;
        float plateBottom = baseY + wordSize * 1.18f;
        brandRect.set(plateLeft - platePad, plateTop, plateRight + platePad, plateBottom);
        brandPlate.setColor(0xA707111F);
        brandPlate.setAlpha((int) (210 * plateProgress * fade));
        if (!lite) brandPlate.setShadowLayer(wordSize * 0.20f, 0, wordSize * 0.08f, 0xAA000000);
        c.drawRoundRect(brandRect, wordSize * 0.20f, wordSize * 0.20f, brandPlate);
        brandPlate.clearShadowLayer();
        brandEdge.setStyle(Paint.Style.STROKE);
        brandEdge.setStrokeWidth(Math.max(1f, wordSize * 0.012f));
        brandEdge.setColor(KxUi.mix(acc, 0xFFFFFFFF, 0.18f));
        brandEdge.setAlpha((int) (145 * plateProgress * fade));
        c.drawRoundRect(brandRect, wordSize * 0.20f, wordSize * 0.20f, brandEdge);
        brandEdge.setStyle(Paint.Style.FILL);

        // App mark from the exact KeeyX launcher artwork; side-by-side in landscape,
        // stacked above the wordmark in portrait. This keeps the visual identity clear
        // without clipping or shrinking the title on short/wide displays.
        float badgeCx = cx;
        float badgeCy = plateTop - brandBadgeSize * 0.67f;
        brandIconRect.set(badgeCx - brandBadgeSize / 2f, badgeCy - brandBadgeSize / 2f,
                badgeCx + brandBadgeSize / 2f, badgeCy + brandBadgeSize / 2f);
        brandIconPlate.setColor(0xCC07111F);
        brandIconPlate.setAlpha((int) (220 * plateProgress * fade));
        c.drawRoundRect(brandIconRect, wordSize * 0.18f, wordSize * 0.18f, brandIconPlate);
        if (brandIcon != null) {
            c.save();
            brandIconClip.reset();
            brandIconClip.addRoundRect(brandIconRect, wordSize * 0.15f, wordSize * 0.15f, Path.Direction.CW);
            c.clipPath(brandIconClip);
            brandIcon.setBounds(Math.round(brandIconRect.left), Math.round(brandIconRect.top),
                    Math.round(brandIconRect.right), Math.round(brandIconRect.bottom));
            brandIcon.setAlpha((int) (255 * plateProgress * fade));
            brandIcon.draw(c);
            c.restore();
        } else {
            brandIconPlate.setColor(acc);
            c.drawCircle(badgeCx, badgeCy, brandBadgeSize * 0.30f, brandIconPlate);
            brandIconPlate.setColor(0xFFFFFFFF);
            brandIconPlate.setTextAlign(Paint.Align.CENTER);
            brandIconPlate.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
            brandIconPlate.setTextSize(brandBadgeSize * 0.35f);
            c.drawText("KX", badgeCx, badgeCy + brandBadgeSize * 0.12f, brandIconPlate);
        }
        brandIconEdge.setStyle(Paint.Style.STROKE);
        brandIconEdge.setStrokeWidth(Math.max(1f, wordSize * 0.012f));
        brandIconEdge.setColor(KxUi.mix(acc, 0xFFFFFFFF, 0.20f));
        brandIconEdge.setAlpha((int) (190 * plateProgress * fade));
        c.drawRoundRect(brandIconRect, wordSize * 0.18f, wordSize * 0.18f, brandIconEdge);
        brandIconEdge.setStyle(Paint.Style.FILL);

        // garis cahaya di bawah wordmark
        float lw = ease(span(t, 0.0f, 0.6f)) * total * 0.62f;
        if (lw > 1) {
            line.setShader(lineGradient);
            line.setStrokeWidth(Math.max(2f, wordSize * 0.025f));
            line.setAlpha((int) (255 * fade));
            float ly = baseY + wordSize * 0.32f;
            c.drawLine(textCenter - lw, ly, textCenter + lw, ly, line);
        }

        // sapuan muncul kiri → kanan
        float reveal = ease(span(t, 0.3f, 1.25f));
        float wordEnd = left + keeyW + xW;
        float clipX = left + (wordEnd - left) * reveal;
        float scale = 0.94f + 0.06f * ease(span(t, 0.3f, 1.4f));
        int a = (int) (255 * fade * clamp01(span(t, 0.3f, 0.7f) * 1.4f));
        c.save();
        c.scale(scale, scale, textCenter, baseY - wordSize * 0.3f);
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
                shineMatrix.setTranslate(sx, baseY);
                shineGradient.setLocalMatrix(shineMatrix);
                shine.setShader(shineGradient);
                shine.setAlpha((int) (255 * fade));
                c.drawText("KeeyX", left, baseY, shine);
            }
        }

        c.restore();

        // tagline
        float tg = ease(span(t, 1.35f, 1.95f));
        if (tg > 0) {
            tag.setAlpha((int) (255 * tg * fade));
            c.drawText("Three Worlds. One Football Universe.", textCenter, baseY + wordSize * 0.62f + (1 - tg) * 6f, tag);
            subTag.setAlpha((int) (220 * tg * fade));
            c.drawText("Your Football Career, Your Control.", textCenter, baseY + wordSize * 0.91f + (1 - tg) * 6f, subTag);
        }

        // Pertahankan fokus pada wordmark dan atmosfer stadion; tidak memakai ilustrasi bola generik besar.

        // Progress bermula pada tahap startup yang benar-benar selesai, lalu diselesaikan
        // setelah shell merender halaman pertama. Ini bukan persentase timer dekoratif.
        float lt = ease(span(t, 0.35f, 1.05f));
        if (lt > 0) {
            float p = clamp01(loadingProgress);
            float bw = Math.min(w * 0.42f, wordSize * 3.2f), bx = cx - bw / 2, by = splashProgressY, bh = Math.max(3f, wordSize * 0.03f);
            int alpha = (int) (255 * lt * fade);
            float rad = bh / 2f;
            track.setShader(null);
            track.setColor(0x33FFFFFF);
            track.setAlpha((int) (0x33 * lt * fade));
            arc.set(bx, by, bx + bw, by + bh);
            c.drawRoundRect(arc, rad, rad, track);
            bar.setShader(barGradient);
            bar.setAlpha(alpha);
            arc.set(bx, by, bx + Math.max(bh, bw * p), by + bh);
            c.drawRoundRect(arc, rad, rad, bar);
            if (!lite && p < 1f) {
                // kepala bar bercahaya
                dust.setShader(null);
                dust.setColor(0xFFFFE9A8);
                dust.setAlpha((int) (200 * lt * fade));
                dust.setShadowLayer(bh * 3f, 0, 0, ((0xCC << 24) | (acc & 0x00FFFFFF)));
                c.drawCircle(bx + bw * p, by + bh / 2f, bh * 0.9f, dust);
                dust.clearShadowLayer();
            }
            small.setAlpha(alpha);
            small.setTextAlign(Paint.Align.LEFT);
            String s = loadingMessage == null ? status[0] : loadingMessage;
            c.drawText(s, bx, by - bh * 2.5f, small);
            small.setTextAlign(Paint.Align.RIGHT);
            c.drawText(Math.round(p * 100) + "%", bx + bw, by - bh * 2.5f, small);
        }

        // petunjuk lewati
        float ht = span(t, 1.0f, 1.6f) * (1f - span(t, TOTAL - 0.9f, TOTAL - FADE));
        if (ht > 0) {
            hint.setAlpha((int) (120 * ht * fade));
            c.drawText(Lang.t("Ketuk untuk melewati"), cx, splashProgressY + Math.max(26f, h * 0.045f), hint);
        }

        // footer
        small.setTextAlign(Paint.Align.CENTER);
        small.setAlpha((int) (160 * fade * span(t, 0.8f, 1.4f)));
        c.drawText(footer, cx, h - Math.max(24f, h * 0.04f), small);

        if (!done && t >= TOTAL) {
            // Render halaman utama saat splash masih berada di atasnya; lalu tampilkan status Siap.
            if (!finishPosted) { finishPosted = true; post(this::finish); }
            return;
        }
        if (done) {
            if (fade <= 0f) {
                if (!removePosted) { removePosted = true; post(this::removeSplash); }
                return;
            }
        }
        postInvalidateOnAnimation();
    }

    /** Bola sepak bercahaya, digambar dengan Canvas agar tetap tajam di semua kepadatan layar. */
    private void drawSoccerBall(Canvas c, float t, int w, int h, float fade) {
        if (landscapeLayout) return;
        float radius = Math.min(w, h) * 0.145f;
        float bob = lite ? 0f : (float) Math.sin(t * 2.0f) * radius * 0.025f;
        float bx = cx;
        float by = splashProgressY - radius * 2.18f + bob;
        float pulse = lite ? 1f : 0.84f + 0.16f * (float) Math.sin(t * 2.4f);

        ballAura.setShader(new RadialGradient(bx, by, radius * 1.55f,
                new int[]{KxUi.alpha(acc, 0.25f), KxUi.alpha(acc2, 0.10f), 0x00000000},
                new float[]{0f, 0.58f, 1f}, Shader.TileMode.CLAMP));
        ballAura.setAlpha((int) (220 * pulse * fade));
        c.drawCircle(bx, by, radius * 1.55f, ballAura);

        ballShadow.setShader(new RadialGradient(bx, by + radius * 0.94f, radius * 1.08f,
                new int[]{0x99000612, 0x44000612, 0x00000612},
                new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        ballShadowRect.set(bx - radius * 1.25f, by + radius * 0.62f,
                bx + radius * 1.25f, by + radius * 1.18f);
        c.drawOval(ballShadowRect, ballShadow);

        ballFill.setShader(new RadialGradient(bx - radius * 0.34f, by - radius * 0.42f, radius * 1.65f,
                new int[]{0xFFFFFFFF, 0xFFBFDFFF, 0xFF4775A8, 0xFF091B35},
                new float[]{0f, 0.34f, 0.73f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(bx, by, radius, ballFill);

        ballPatch.setShader(null);
        ballPatch.setColor(0xE9071428);
        ballPatch.setStyle(Paint.Style.FILL);
        makeBallPolygon(ballPolygon, bx, by, radius * 0.29f, 5, -1.5708f);
        c.drawPath(ballPolygon, ballPatch);

        ballSeam.setShader(null);
        ballSeam.setColor(0xB80A2B55);
        ballSeam.setStrokeWidth(Math.max(1.2f, radius * 0.025f));
        ballSeam.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 5; i++) {
            float angle = (float) (-Math.PI / 2.0 + i * Math.PI * 2.0 / 5.0);
            float px = bx + (float) Math.cos(angle) * radius * 0.66f;
            float py = by + (float) Math.sin(angle) * radius * 0.66f;
            c.drawLine(bx + (float) Math.cos(angle) * radius * 0.23f,
                    by + (float) Math.sin(angle) * radius * 0.23f, px, py, ballSeam);
            makeBallPolygon(ballPolygon, px, py, radius * 0.17f, 5, angle);
            ballPatch.setColor(0xD90A1C34);
            c.drawPath(ballPolygon, ballPatch);
            ballPatch.setColor(0xE9071428);
        }
        ballSeam.setStyle(Paint.Style.FILL);

        ballEdge.setShader(new LinearGradient(bx - radius, by - radius, bx + radius, by + radius,
                new int[]{0xFFE8F8FF, acc, 0xFF103D78}, null, Shader.TileMode.CLAMP));
        ballEdge.setStyle(Paint.Style.STROKE);
        ballEdge.setStrokeWidth(Math.max(1.5f, radius * 0.035f));
        c.drawCircle(bx, by, radius, ballEdge);
        ballEdge.setStyle(Paint.Style.FILL);

        if (!lite) {
            ballEdge.setShader(null);
            ballEdge.setColor(0xBFFFFFFF);
            ballEdge.setAlpha((int) (150 * fade));
            ballEdge.setStrokeWidth(Math.max(1.2f, radius * 0.018f));
            ballEdge.setStyle(Paint.Style.STROKE);
            RectF highlight = new RectF(bx - radius * 0.72f, by - radius * 0.78f,
                    bx + radius * 0.30f, by + radius * 0.20f);
            c.drawArc(highlight, 205, 105, false, ballEdge);
            ballEdge.setStyle(Paint.Style.FILL);
        }
    }

    private static void makeBallPolygon(Path path, float cx, float cy, float radius,
                                        int sides, float rotation) {
        path.reset();
        for (int i = 0; i < sides; i++) {
            float angle = rotation + (float) (Math.PI * 2.0 * i / sides);
            float x = cx + (float) Math.cos(angle) * radius;
            float y = cy + (float) Math.sin(angle) * radius;
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        path.close();
    }

    /** Planet horizon, electric-blue atmosphere, subtle orbital lines, and stars. */
    private void drawBackdrop(Canvas c, float t, int w, int h, float fade) {
        if (stadiumBitmap != null && !stadiumBitmap.isRecycled()) {
            // Use the supplied cinematic stadium artwork instead of the old flat,
            // synthetic football-ball scene.
            drawStadiumBackdrop(c, t, w, h, fade);
        } else {
            drawEarthHorizon(c, t, w, h, fade);
        }

        if (!lite) {
            float pulse = 0.76f + 0.24f * (float) Math.sin(t * 1.9f);
            glow.setAlpha((int) (210 * fade * pulse * ease(span(t, 0.35f, 1.1f))));
            c.drawCircle(glowX, cy - wordSize * 0.3f, wordSize * 1.28f, glow);
            dust.setShader(null);
            dust.setColor(0xFFEAF5FF);
            for (int i = 0; i < DUST; i++) {
                float y = ((dy[i] - t * dv[i] * 0.34f) % 1f + 1f) % 1f;
                float twinkle = 0.35f + 0.65f * (float) Math.sin(t * 1.6f + dp[i]) * 0.5f + 0.3f;
                dust.setAlpha((int) (105 * twinkle * fade));
                float radius = dr[i] * Math.max(0.75f, Math.min(1.5f, w / 420f));
                c.drawCircle(dx[i] * w, y * h * 0.57f, radius, dust);
            }
        }
        // The stadium photo carries the football/field detail. Do not draw a second,
        // geometric ball over the real stadium image.
        if (stadiumBitmap == null || stadiumBitmap.isRecycled()) {
            drawSoccerBall(c, t, w, h, fade);
        }
    }

    /** Opaque midnight-blue planet with a crisp electric-blue atmospheric rim. */
    private void drawEarthHorizon(Canvas c, float t, int w, int h, float fade) {
        float horizonY = h * (landscapeLayout ? 0.68f : 0.64f);
        float crown = h * (landscapeLayout ? 0.105f : 0.125f);
        earthShape.reset();
        earthShape.moveTo(0, horizonY);
        earthShape.quadTo(cx, horizonY - crown, w, horizonY);
        earthShape.lineTo(w, h);
        earthShape.lineTo(0, h);
        earthShape.close();
        earthHorizon.reset();
        earthHorizon.moveTo(0, horizonY);
        earthHorizon.quadTo(cx, horizonY - crown, w, horizonY);

        int save = c.save();
        c.clipPath(earthShape);
        earthSurface.setShader(new LinearGradient(0, horizonY - crown, 0, h,
                new int[]{0xFF164879, 0xFF0B2A50, 0xFF071A35, 0xFF020711},
                new float[]{0f, 0.20f, 0.58f, 1f}, Shader.TileMode.CLAMP));
        earthSurface.setAlpha((int) (255 * fade));
        c.drawRect(0, horizonY - crown, w, h, earthSurface);

        earthGrid.setShader(null);
        earthGrid.setStyle(Paint.Style.STROKE);
        earthGrid.setStrokeWidth(Math.max(1f, wordSize * 0.009f));
        earthGrid.setColor(KxUi.alpha(0xFF66BFFF, 0.12f * fade));
        for (int i = 0; i < 4; i++) {
            float inset = h * (0.015f + i * 0.075f);
            earthArc.set(-w * 0.22f, horizonY - crown * 0.22f + inset,
                    w * 1.22f, h * 1.55f - inset);
            c.drawArc(earthArc, 185, 170, false, earthGrid);
        }
        earthGrid.setStyle(Paint.Style.FILL);

        earthLights.setShader(null);
        earthLights.setColor(0xFFB9E7FF);
        for (int i = 0; i < DUST; i++) {
            float px = dx[i] * w;
            float py = horizonY + (0.16f + dy[i] * 0.78f) * (h - horizonY);
            float twinkle = 0.35f + 0.65f * (float) Math.sin(t * 1.25f + dp[i]) * 0.5f + 0.3f;
            earthLights.setAlpha((int) (95 * twinkle * fade));
            c.drawCircle(px, py, Math.max(0.6f, dr[i] * 0.48f), earthLights);
        }
        c.restoreToCount(save);

        earthRim.setShader(new LinearGradient(0, horizonY, w, horizonY,
                new int[]{KxUi.mix(acc, 0xFF8ED8FF, 0.68f), 0xFFEAF7FF,
                        KxUi.mix(acc, 0xFF8ED8FF, 0.72f)},
                null, Shader.TileMode.CLAMP));
        earthRim.setStyle(Paint.Style.STROKE);
        earthRim.setStrokeWidth(Math.max(1.5f, wordSize * 0.022f));
        earthRim.setAlpha((int) (235 * fade));
        if (!lite) earthRim.setShadowLayer(wordSize * 0.26f, 0, 0, KxUi.alpha(acc, 0.62f));
        c.drawPath(earthHorizon, earthRim);
        earthRim.clearShadowLayer();
        earthRim.setShader(null);

        earthGrid.setStyle(Paint.Style.STROKE);
        earthGrid.setStrokeWidth(Math.max(1f, wordSize * 0.008f));
        earthGrid.setColor(KxUi.alpha(acc, 0.15f * fade));
        earthArc.set(-w * 0.16f, horizonY - crown * 1.35f, w * 1.16f, h * 1.55f);
        c.drawArc(earthArc, 197, 146, false, earthGrid);
        earthGrid.setStyle(Paint.Style.FILL);
    }

    /** Slow camera push over the stadium photograph; all motion is GPU-friendly bitmap scaling. */
    private void drawStadiumBackdrop(Canvas c, float t, int w, int h, float fade) {
        if (stadiumBitmap == null || stadiumBitmap.isRecycled()) return;
        float fit = Math.max(w / (float) stadiumBitmap.getWidth(), h / (float) stadiumBitmap.getHeight());
        float zoom = 1.035f + 0.045f * ease(span(t, 0f, TOTAL - FADE));
        float scale = fit * zoom;
        float driftX = (float) Math.sin(t * 0.17f) * w * 0.012f;
        float driftY = (float) Math.cos(t * 0.13f) * h * 0.008f;
        float dw = stadiumBitmap.getWidth() * scale;
        float dh = stadiumBitmap.getHeight() * scale;
        stadiumRect.set(cx - dw * 0.5f + driftX, cy - dh * 0.5f + driftY,
                cx + dw * 0.5f + driftX, cy + dh * 0.5f + driftY);
        stadiumPhoto.setAlpha((int) (255 * fade));
        c.drawBitmap(stadiumBitmap, null, stadiumRect, stadiumPhoto);

        stadiumShade.setAlpha((int) (255 * fade));
        c.drawRect(0, 0, w, h, stadiumShade);
        stadiumVignette.setAlpha((int) (245 * fade));
        c.drawRect(0, 0, w, h, stadiumVignette);

        if (!lite) {
            float beamPulse = 0.70f + 0.30f * (float) Math.sin(t * 1.65f + 0.7f);
            floodBeam.setAlpha((int) (135 * beamPulse * fade));
            c.drawPath(beamLeft, floodBeam);
            c.drawPath(beamRight, floodBeam);
            // Small floodlight cores anchor the beams to the stadium roof.
            dust.setShader(null);
            dust.setColor(0xFFE8F4FF);
            dust.setAlpha((int) (185 * beamPulse * fade));
            dust.setShadowLayer(wordSize * 0.18f, 0, 0, 0x99DCEAFF);
            float radius = Math.max(2f, wordSize * 0.035f);
            c.drawCircle(w * 0.105f, h * 0.145f, radius, dust);
            c.drawCircle(w * 0.895f, h * 0.145f, radius, dust);
            dust.clearShadowLayer();
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (stadiumBitmap != null && !stadiumBitmap.isRecycled()) {
            stadiumBitmap.recycle();
            stadiumBitmap = null;
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN && t() > 0.8f && t() < TOTAL - FADE) {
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
        loadingProgress = 1f;
        loadingMessage = status[status.length - 1];
        try {
            if (onDone != null) onDone.run();
        } finally {
            completionStartNanos = System.nanoTime();
            postInvalidateOnAnimation();
        }
    }

    private void removeSplash() {
        ViewGroup parent = (ViewGroup) getParent();
        if (parent != null) parent.removeView(this);
    }

    /** Tampilkan di atas semua konten dan kembalikan instance untuk progress startup aktual. */
    public static KxSplash show(Activity a, Runnable after) {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        KxSplash splash = new KxSplash(a, after);
        decor.addView(splash, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        splash.bringToFront();
        return splash;
    }
}
