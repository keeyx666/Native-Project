package com.keey.x;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Avatar pemain orisinal KeeyX: siluet berkaus warna klub + inisial + cincin warna posisi.
 * Bila ada foto (files/photos/{idKartu}.png dari Impor pesdb, atau gambar ber-ID kartu di folder Data Pack) lewat {@link #setCard}, foto itu dipakai.
 * Foto kartu diunduh oleh {@link PlayerPhotoFetcher} dari pesdb.net (hanya atas perintah pengguna lewat Impor pesdb).
 */
public final class PlayerPhotoView extends android.view.View {
    private String initials = "?";
    private int roleColor = 0xFF8A93A6, kit1 = 0xFF2B4C8C, kit2 = 0xFF0E1A33;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final boolean lite;
    // Shader di-cache per ukuran/warna supaya onDraw tidak membuat objek baru (HP kentang).
    private Shader bgShader, shirtShader;
    private String card;
    private String pesdbCard;
    private long gamePlayerSerial = -1L;
    private Bitmap photo;
    private Runnable photoChanged;
    private final Rect srcR = new Rect();
    private final RectF dstR = new RectF();
    private final Paint bmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    private static final android.os.Handler MAIN = new android.os.Handler(android.os.Looper.getMainLooper());
    private static final int TARGET_PX = 640; // foto HD: cukup tajam untuk kartu besar, tetap diperkecil saat dimuat
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "kx-photo");
        t.setDaemon(true);
        return t;
    });
    // Cache dibatasi menurut BYTE (bukan jumlah), karena foto HD jauh lebih besar dari avatar 256 px.
    private static final android.util.LruCache<String, Bitmap> MEM =
            new android.util.LruCache<String, Bitmap>(Math.max(8, (int) (Runtime.getRuntime().maxMemory() / 1024 / 16))) {
                @Override protected int sizeOf(String key, Bitmap v) { return v.getByteCount() / 1024; }
            };
    private static final Set<String> FAILED = Collections.synchronizedSet(new HashSet<String>());
    private static final Set<String> LOADING = Collections.synchronizedSet(new HashSet<String>());
    private float cacheD;
    private int cacheKit;

    public PlayerPhotoView(Context c) {
        super(c);
        lite = KxPerf.lite(c);
        ring.setStyle(Paint.Style.STROKE);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    }

    /** Dipakai papan taktik untuk menerima foto setelah pemuatan asinkron. */
    public void setPhotoChangedListener(Runnable listener) { photoChanged = listener; }
    public Bitmap getPhotoBitmap() { return photo != null && !photo.isRecycled() ? photo : null; }

    public void setPlayer(String name, String pos) {
        initials = KxUi.initials(name);
        roleColor = GameData.roleColor(pos);
        invalidate();
    }

    /** ID kartu. Foto buatan pemain (jika ada) dimuat async dari penyimpanan app; selain itu siluet tetap tampil. */
    public void setCard(String cardId) {
        String id = cardId == null ? null : cardId.trim();
        if (id != null && !id.matches("\\d{1,20}")) id = null;
        card = id;
        refreshPhoto();
    }

    /** PESDB card ID is provider identity, separate from the internal save ID. */
    public void setPesdbCard(String pesdbCardId) {
        String id = pesdbCardId == null ? null : pesdbCardId.trim();
        if (id != null && !id.matches("\\d{4,18}")) id = null;
        pesdbCard = id;
        refreshPhoto();
    }

    /** Serial identitas pemain internal; dipakai sebagai pasangan ketat pada Release Data Pack. */
    public void setGamePlayerSerial(long serial) {
        if (serial < -1L || gamePlayerSerial == serial) return;
        gamePlayerSerial = serial;
        refreshPhoto();
    }

    /** Clear stale portrait failures/caches after installing a new photo or identity pack. */
    static void onDataPackInstalled() {
        synchronized (MEM) { MEM.evictAll(); }
        FAILED.clear();
        PackPhotoIndex.invalidate();
        PesdbReleasePackIndex.invalidate();
    }

    private void refreshPhoto() {
        photo = card == null ? null : MEM.get(loadKey(card, pesdbCard, gamePlayerSerial));
        if (photo == null && pesdbCard != null) photo = MEM.get(pesdbCard);
        invalidate();
        if (photo == null && card != null
                && !FAILED.contains(loadKey(card, pesdbCard, gamePlayerSerial))) load(card);
    }

    /** Reload after a new photo is written to app storage. */
    public void reload() {
        if (card == null) return;
        MEM.remove(loadKey(card, pesdbCard, gamePlayerSerial));
        FAILED.remove(loadKey(card, pesdbCard, gamePlayerSerial));
        FAILED.remove(loadKey(card, null, gamePlayerSerial));
        if (pesdbCard != null) MEM.remove(pesdbCard);
        photo = null;
        load(card);
    }

    /** Cache/loading/failure identity includes the save row serial, not just its reusable card ID. */
    private static String loadKey(String gameCard, String providerCard, long serial) {
        return gameCard + "|" + serial + "|" + (providerCard == null ? "" : providerCard);
    }

    private void load(final String id) {
        final String providerAtRequest = pesdbCard;
        final long serialAtRequest = gamePlayerSerial;
        final String requestKey = loadKey(id, providerAtRequest, serialAtRequest);
        if (!LOADING.add(requestKey)) {
            MAIN.postDelayed(() -> {
                if (id.equals(card) && serialAtRequest == gamePlayerSerial
                        && requestKey.equals(loadKey(card, pesdbCard, gamePlayerSerial)) && photo == null) {
                    Bitmap b = MEM.get(requestKey);
                    if (b == null && providerAtRequest != null) b = MEM.get(providerAtRequest);
                    if (b != null) { photo = b; invalidate(); if (photoChanged != null) photoChanged.run(); }
                }
            }, 1500);
            return;
        }
        final Context app = getContext().getApplicationContext();
        final File dir = new File(app.getFilesDir(), "photos");
        POOL.execute(() -> {
            Bitmap b = null;
            String resolvedProvider = providerAtRequest;
            if ((resolvedProvider == null || resolvedProvider.isEmpty()) && serialAtRequest >= 0) {
                resolvedProvider = PesdbReleasePackIndex.findProviderCard(app, id, serialAtRequest);
            }
            if (resolvedProvider != null && resolvedProvider.isEmpty()) resolvedProvider = null;
            final String providerId = resolvedProvider;
            try {
                b = decodeFile(new File(dir, id + ".png")); // foto yang dipasang pemain sendiri (Impor pesdb)
                if (b == null && providerId != null) b = decodeFile(new File(dir, providerId + ".png"));
                if (b == null) { // lalu foto yang ikut di dalam Data Pack
                    File pf = PackPhotoIndex.find(app, id);
                    if (pf == null && providerId != null) pf = PackPhotoIndex.find(app, providerId);
                    if (pf != null) b = decodeFile(pf);
                }
            } catch (Throwable ignored) { }
            LOADING.remove(requestKey);
            if (b == null && providerId != null && KxFaces.auto(app)) {
                KxFaces.ensure(app, providerId, ok -> {
                    Bitmap nb = ok ? decodeFile(new File(dir, providerId + ".png")) : null;
                    if (nb == null) { FAILED.add(requestKey); return; }
                    MEM.put(providerId, nb);
                    MEM.put(requestKey, nb);
                    MAIN.post(() -> {
                        if (id.equals(card) && serialAtRequest == gamePlayerSerial
                                && requestKey.equals(loadKey(card, pesdbCard, gamePlayerSerial))) {
                            photo = nb; invalidate(); if (photoChanged != null) photoChanged.run();
                        }
                    });
                });
                return;
            }
            if (b == null) { FAILED.add(requestKey); return; }
            MEM.put(requestKey, b);
            if (providerId != null) MEM.put(providerId, b);
            final Bitmap done = b;
            MAIN.post(() -> { if (id.equals(card) && serialAtRequest == gamePlayerSerial
                    && requestKey.equals(loadKey(card, pesdbCard, gamePlayerSerial))) { photo = done; invalidate(); if (photoChanged != null) photoChanged.run(); } });
        });
    }

    private static Bitmap decodeFile(File f) {
        if (!f.isFile() || f.length() == 0) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (o.outWidth <= 0) return null;
        BitmapFactory.Options d = new BitmapFactory.Options();
        d.inSampleSize = sample(o.outWidth, o.outHeight);
        return BitmapFactory.decodeFile(f.getAbsolutePath(), d);
    }

    private static int sample(int w, int h) {
        int s = 1;
        while (Math.min(w, h) / (s * 2) >= TARGET_PX
                || Math.max(w, h) / (s * 2) > 2048) s *= 2;
        return s;
    }

    public void setKit(int primary, int secondary) {
        kit1 = primary;
        kit2 = secondary;
        bgShader = null;
        invalidate();
    }

    private void ensureShaders(float cy, float r, float in, float top) {
        if (lite || (bgShader != null && cacheD == r && cacheKit == kit1)) return;
        cacheD = r;
        cacheKit = kit1;
        bgShader = new LinearGradient(0, cy - r, 0, cy + r, 0xFF2A3142, 0xFF10131A, Shader.TileMode.CLAMP);
        shirtShader = new LinearGradient(0, top, 0, cy + in, kit1, KxUi.mix(kit1, 0xFF000000, 0.65f), Shader.TileMode.CLAMP);
    }

    private static boolean light(int c) {
        return 0.299 * ((c >> 16) & 255) + 0.587 * ((c >> 8) & 255) + 0.114 * (c & 255) > 165;
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), d = Math.min(w, h), r = d / 2f, cx = w / 2f, cy = h / 2f;
        if (d <= 0) return;
        float stroke = Math.max(1.5f, d * 0.055f), in = r - stroke;
        float top = cy + in * 0.30f;
        ensureShaders(cy, r, in, top);
        if (lite) fill.setColor(0xFF1C2230); else fill.setShader(bgShader);
        c.drawCircle(cx, cy, in, fill);
        fill.setShader(null);
        int save = c.save();
        path.reset();
        path.addCircle(cx, cy, in, Path.Direction.CW);
        c.clipPath(path);
        Bitmap ph = photo;
        if (ph != null && !ph.isRecycled()) {
            // object-fit: cover, rata atas (wajah di atas kartu), seperti .face img di UI asli
            float bw = ph.getWidth(), bh = ph.getHeight(), side = in * 2f;
            float scale = Math.max(side / bw, side / bh);
            float sw = side / scale, sh = side / scale;
            srcR.set((int) ((bw - sw) / 2f), 0, (int) ((bw + sw) / 2f), (int) Math.min(bh, sh));
            dstR.set(cx - in, cy - in, cx + in, cy - in + srcR.height() * scale);
            c.drawBitmap(ph, srcR, dstR, bmp);
            c.restoreToCount(save);
            ring.setStrokeWidth(stroke);
            ring.setColor(roleColor);
            c.drawCircle(cx, cy, r - stroke / 2f, ring);
            return;
        }
        path.reset();
        path.moveTo(cx - in * 1.05f, cy + in * 1.1f);
        path.cubicTo(cx - in, top + in * 0.05f, cx - in * 0.55f, top - in * 0.02f, cx - in * 0.22f, top - in * 0.04f);
        path.lineTo(cx + in * 0.22f, top - in * 0.04f);
        path.cubicTo(cx + in * 0.55f, top - in * 0.02f, cx + in, top + in * 0.05f, cx + in * 1.05f, cy + in * 1.1f);
        path.close();
        if (lite) fill.setColor(kit1); else fill.setShader(shirtShader);
        c.drawPath(path, fill);
        fill.setShader(null);
        path.reset();
        path.moveTo(cx - in * 0.24f, top - in * 0.04f);
        path.lineTo(cx, top + in * 0.22f);
        path.lineTo(cx + in * 0.24f, top - in * 0.04f);
        path.close();
        fill.setColor(kit2);
        c.drawPath(path, fill);
        fill.setColor(0xFF59606E);
        c.drawRect(cx - in * 0.13f, top - in * 0.22f, cx + in * 0.13f, top + in * 0.02f, fill);
        fill.setColor(0xFF6B7383);
        c.drawCircle(cx, cy - in * 0.22f, in * 0.34f, fill);
        c.restoreToCount(save);
        text.setColor(light(kit1) ? 0xFF10131A : 0xFFFFFFFF);
        text.setTextSize(d * 0.2f);
        c.drawText(initials, cx, cy + in * 0.8f, text);
        ring.setStrokeWidth(stroke);
        ring.setColor(roleColor);
        c.drawCircle(cx, cy, r - stroke / 2f, ring);
    }
}
