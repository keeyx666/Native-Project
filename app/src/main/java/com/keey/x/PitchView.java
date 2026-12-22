package com.keey.x;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

/**
 * Susunan XI di papan taktik pelatih: bingkai aluminium, papan hijau, garis kapur, pemain sebagai magnet
 * berwarna kaus klub dengan cincin warna peran, lencana rating bulat, kapten, nama di "selotip", dan cedera.
 * Mode ringan: tanpa bayangan, kilau, dan vinyet.
 * Posisi token memakai rumus vGame() editor lama:
 * kiri = 0.93*position_y + 1.1 (%), bawah = 6.5 + 1.85*position_x (%).
 */
public final class PitchView extends View {
    public interface Listener {
        void onSlotTapped(int slot);
        void onSlotLongPressed(int slot);
        /** Mode geser (setDraggable): token dilepas di posisi baru, dalam persen papan (kiri, bawah). */
        default void onSlotMoved(int slot, float leftPct, float bottomPct) { }
    }

    public static final class Token {
        public float leftPct, bottomPct;
        public String role = "?";
        public String name = "";
        public String initials = "?";
        public int rating;
        public boolean empty, selected, captain, injured;
        public Bitmap portrait;
    }

    private final Paint board = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmp = new RectF();
    private Token[] tokens = new Token[0];
    private Listener listener;
    private int accent = 0xFF3ECF8E;
    private int kit1 = 0xFF1F4FA8, kit2 = 0xFFFFFFFF;
    private Bitmap clubCrest;
    private String clubInitials = "";
    private final Paint crestPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint portraitPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private float aspect = 1.32f;
    private float playerScale = 1f;
    private float downX, downY;
    private long downAt;
    private final float density;
    private final boolean lite;
    private final Typeface cond = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    // Shader dibuat sekali per ukuran, bukan di setiap onDraw (hemat untuk HP kentang).
    private Shader feltShader, vignetteShader;
    private float shaderW, shaderH;

    public PitchView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        lite = KxPerf.lite(context);
        line.setColor(0xCCF4F6F2);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(1.6f * density);
        line.setStrokeCap(Paint.Cap.ROUND);
        label.setColor(Color.WHITE);
        label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        setClickable(true);
    }

    public void setTokens(Token[] tokens) { this.tokens = tokens == null ? new Token[0] : tokens; invalidate(); }
    public void setListener(Listener l) { this.listener = l; }

    private boolean draggable, lockKeeper, dragging;
    private int dragSlot = -1;

    /** Editor formasi: token bisa digeser. lockKeeper = slot 0 (kiper) tetap. */
    public void setDraggable(boolean on, boolean lockKeeper) { this.draggable = on; this.lockKeeper = lockKeeper; }
    public void setAccent(int color) { this.accent = color; invalidate(); }
    /** Logo klub ditampilkan halus di lingkaran tengah, di bawah token pemain. */
    public void setClubCrest(Bitmap crest, String clubName) {
        this.clubCrest = crest != null && !crest.isRecycled() ? crest : null;
        this.clubInitials = KxUi.initials(SeasonData.cleanClubName(clubName == null ? "" : clubName));
        invalidate();
    }
    /** Warna kaus (magnet) klub. */
    public void setKit(int primary, int secondary) { kit1 = primary; kit2 = secondary; invalidate(); }
    /** Tinggi = lebar × aspect. */
    public void setAspect(float a) { this.aspect = Math.max(0.6f, a); requestLayout(); }
    /** Skala foto portrait seluruh pemain di lapangan; badge dan label tidak berubah. */
    public void setPlayerScale(float scale) { playerScale = Math.max(0.72f, Math.min(1.82f, scale)); invalidate(); }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        setMeasuredDimension(w, (int) (w * aspect));
    }

    private float d(float v) { return v * density; }

    /** Jarak dari tepi view ke area bermain (bingkai + margin garis). */
    private float frameInset() { return d(7) + d(10); }

    private void ensureShaders(float w, float h) {
        if (lite || (feltShader != null && w == shaderW && h == shaderH)) return;
        shaderW = w;
        shaderH = h;
        feltShader = new LinearGradient(0, 0, 0, h, 0xFF2C7A47, 0xFF1F6238, Shader.TileMode.CLAMP);
        vignetteShader = new RadialGradient(w / 2f, h / 2f, Math.max(w, h) * 0.78f, 0x00000000, 0x55000000, Shader.TileMode.CLAMP);
    }

    /** Papan taktik pelatih: bingkai aluminium, papan hijau, garis kapur, pemain = magnet. */
    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        ensureShaders(w, h);
        float frame = d(7);
        // Bingkai
        tmp.set(0, 0, w, h);
        fill.setColor(lite ? 0xFF9AA3AE : 0xFFB9C1CB);
        c.drawRoundRect(tmp, d(14), d(14), fill);
        if (!lite) {
            fill.setColor(0x33000000);
            tmp.set(d(2), d(2), w - d(2), h - d(2));
            c.drawRoundRect(tmp, d(12), d(12), fill);
        }
        // Papan
        tmp.set(frame, frame, w - frame, h - frame);
        if (lite) board.setColor(0xFF26703F); else board.setShader(feltShader);
        c.drawRoundRect(tmp, d(8), d(8), board);
        board.setShader(null);
        if (!lite) {
            board.setShader(vignetteShader);
            c.drawRoundRect(tmp, d(8), d(8), board);
            board.setShader(null);
        }

        // Garis kapur
        float m = frame + d(10);
        float L = m, T = m, R = w - m, B = h - m, fw = R - L, fh = B - T;
        tmp.set(L, T, R, B);
        c.drawRect(tmp, line);
        c.drawLine(L, T + fh / 2f, R, T + fh / 2f, line);
        c.drawCircle(w / 2f, T + fh / 2f, fw * 0.14f, line);
        fill.setColor(0xCCF4F6F2);
        c.drawCircle(w / 2f, T + fh / 2f, d(2.4f), fill);
        float boxW = fw * 0.58f, boxH = fh * 0.15f, sixW = fw * 0.28f, sixH = fh * 0.055f;
        c.drawRect((w - boxW) / 2f, T, (w + boxW) / 2f, T + boxH, line);
        c.drawRect((w - boxW) / 2f, B - boxH, (w + boxW) / 2f, B, line);
        c.drawRect((w - sixW) / 2f, T, (w + sixW) / 2f, T + sixH, line);
        c.drawRect((w - sixW) / 2f, B - sixH, (w + sixW) / 2f, B, line);
        c.drawCircle(w / 2f, T + boxH * 0.72f, d(2f), fill);
        c.drawCircle(w / 2f, B - boxH * 0.72f, d(2f), fill);
        float arcR = fw * 0.12f;
        tmp.set(w / 2f - arcR, T + boxH * 0.72f - arcR, w / 2f + arcR, T + boxH * 0.72f + arcR);
        c.drawArc(tmp, 35, 110, false, line);
        tmp.set(w / 2f - arcR, B - boxH * 0.72f - arcR, w / 2f + arcR, B - boxH * 0.72f + arcR);
        c.drawArc(tmp, 215, 110, false, line);

        drawCenterCrest(c, w, h, L, T, R, B, fw, fh);

        // Ukuran pemain mengikuti sisi terpendek, tapi diberi batas minimum supaya tidak pernah terlalu kecil.
        float r = Math.max(Math.min(w, h) * 0.064f, d(16));
        for (Token t : tokens) drawToken(c, t, w, h, r);

        label.setTypeface(Typeface.create(Typeface.SERIF, Typeface.ITALIC));
        label.setTextSize(d(11));
        label.setColor(0xB3F4F6F2);
        c.drawText("arah serang ↑", w - m - d(44), B - d(6), label);
    }

    private void drawCenterCrest(Canvas c, float w, float h, float left, float top,
                                 float right, float bottom, float fieldW, float fieldH) {
        float cx = (left + right) * 0.5f;
        float cy = (top + bottom) * 0.5f;
        float max = Math.min(fieldW * 0.105f, fieldH * 0.105f);
        if (clubCrest != null && !clubCrest.isRecycled()) {
            float scale = Math.min((max * 2f) / clubCrest.getWidth(), (max * 2f) / clubCrest.getHeight());
            float dw = clubCrest.getWidth() * scale, dh = clubCrest.getHeight() * scale;
            tmp.set(cx - dw * 0.5f, cy - dh * 0.5f, cx + dw * 0.5f, cy + dh * 0.5f);
            crestPaint.setAlpha(lite ? 48 : 58);
            c.drawBitmap(clubCrest, null, tmp, crestPaint);
            crestPaint.setAlpha(255);
        } else if (!clubInitials.isEmpty()) {
            label.setTypeface(cond);
            label.setTextSize(Math.max(d(18), max * 0.9f));
            label.setColor(0x35FFFFFF);
            c.drawText(clubInitials, cx, cy + label.getTextSize() * 0.34f, label);
        }
    }

    private static boolean light(int c) {
        return 0.299 * ((c >> 16) & 255) + 0.587 * ((c >> 8) & 255) + 0.114 * (c & 255) > 165;
    }

    private void drawToken(Canvas c, Token t, float w, float h, float r) {
        float cx = w * t.leftPct / 100f;
        float cy = h - h * t.bottomPct / 100f;
        // Jepit agar magnet + label posisi (atas) dan nama (bawah) tidak terpotong tepi lapangan.
        float nameH = Math.max(d(9), r * 0.46f) + r * 0.78f + d(8);
        float pad = frameInset();
        cx = Math.max(pad + r + d(2), Math.min(w - pad - r - d(2), cx));
        cy = Math.max(pad + r + d(13), Math.min(h - pad - r - nameH, cy));
        int role = GameData.roleColor(t.role);
        if (!lite) {
            fill.setColor(0x66000000);
            c.drawCircle(cx + d(1.5f), cy + d(2.5f), r, fill);
        }
        if (t.selected) {
            fill.setColor(accent);
            c.drawCircle(cx, cy, r + d(5), fill);
        }
        // Slider hanya mengubah ukuran foto portrait; token, ring, badge, dan label tetap.
        if (!t.empty && t.portrait != null && !t.portrait.isRecycled()) {
            float photoR = r * playerScale;
            int save = c.save();
            Path clip = new Path();
            clip.addCircle(cx, cy, photoR, Path.Direction.CW);
            c.clipPath(clip);
            int bw = t.portrait.getWidth(), bh = t.portrait.getHeight();
            // Center-crop ke kotak persegi: sumber landscape dipotong kiri/kanan,
            // sumber portrait dipotong atas/bawah. Titik tengah foto tetap terjaga.
            int crop = Math.min(bw, bh);
            int left = (bw - crop) / 2;
            int top = (bh - crop) / 2;
            Rect src = new Rect(left, top, left + crop, top + crop);
            RectF dst = new RectF(cx - photoR, cy - photoR, cx + photoR, cy + photoR);
            c.drawBitmap(t.portrait, src, dst, portraitPaint);
            c.restoreToCount(save);
        } else {
            fill.setColor(t.empty ? 0x55FFFFFF : kit1);
            c.drawCircle(cx, cy, r, fill);
            label.setTypeface(cond);
            label.setTextSize(r * 0.8f);
            label.setColor(t.empty ? Color.WHITE : (light(kit1) ? 0xFF10131A : Color.WHITE));
            c.drawText(t.empty ? "+" : t.initials, cx, cy + r * 0.28f, label);
        }
        fill.setStyle(Paint.Style.STROKE);
        fill.setStrokeWidth(d(2.6f));
        fill.setColor(t.empty ? 0xAAFFFFFF : role);
        c.drawCircle(cx, cy, r, fill);
        fill.setStyle(Paint.Style.FILL);

        // Posisi: stiker kecil di atas magnet.
        label.setTextSize(r * 0.42f);
        float bw = label.measureText(t.role) + d(8);
        tmp.set(cx - bw / 2f, cy - r - d(12), cx + bw / 2f, cy - r - d(1));
        fill.setColor(0xF0101420);
        c.drawRoundRect(tmp, d(5), d(5), fill);
        label.setColor(role);
        c.drawText(t.role, cx, tmp.bottom - d(3.2f), label);

        // Rating: lencana bulat bercincin warna tingkat.
        if (!t.empty && t.rating > 0) {
            int tier = KxUi.tierColor(t.rating);
            float rr = r * 0.46f, rx = cx + r * 0.82f, ry = cy + r * 0.62f;
            fill.setColor(0xFF0A0E17);
            c.drawCircle(rx, ry, rr, fill);
            fill.setStyle(Paint.Style.STROKE);
            fill.setStrokeWidth(d(1.6f));
            fill.setColor(tier);
            c.drawCircle(rx, ry, rr, fill);
            fill.setStyle(Paint.Style.FILL);
            label.setTypeface(cond);
            label.setTextSize(rr * 1.05f);
            label.setColor(Color.WHITE);
            c.drawText(String.valueOf(t.rating), rx, ry + rr * 0.36f, label);
        }

        if (t.captain) {
            fill.setColor(0xFFF5C542);
            float kx = cx - r * 0.82f, ky = cy + r * 0.62f;
            c.drawCircle(kx, ky, r * 0.36f, fill);
            label.setColor(0xFF0B0D12);
            label.setTextSize(r * 0.44f);
            c.drawText("C", kx, ky + r * 0.15f, label);
        }

        // Nama di "selotip" putih seperti papan taktik asli.
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setTextSize(Math.max(d(9), r * 0.46f));
        String n = t.empty ? "Kosong" : t.name + (t.injured ? " ✚" : "");
        float nw = label.measureText(n) + d(12);
        tmp.set(cx - nw / 2f, cy + r + d(5), cx + nw / 2f, cy + r + d(5) + r * 0.78f);
        fill.setColor(t.injured ? 0xFFFFE1E1 : 0xF2F3EFE6);
        c.drawRect(tmp, fill);
        label.setColor(t.injured ? 0xFFB3261E : 0xFF1A1D24);
        c.drawText(n, cx, tmp.bottom - r * 0.22f, label);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX(); downY = e.getY(); downAt = System.currentTimeMillis();
                dragging = false;
                dragSlot = draggable ? hit(e.getX(), e.getY()) : -1;
                if (dragSlot == 0 && lockKeeper) dragSlot = -1;
                // Jangan biarkan ScrollView merebut gerakan saat token dipegang.
                if (dragSlot >= 0 && getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragSlot >= 0 && dragSlot < tokens.length && getWidth() > 0 && getHeight() > 0) {
                    if (!dragging && (Math.abs(e.getX() - downX) > d(6) || Math.abs(e.getY() - downY) > d(6))) {
                        dragging = true;
                        tokens[dragSlot].selected = true;
                    }
                    if (dragging) {
                        Token t = tokens[dragSlot];
                        t.leftPct = Math.max(2f, Math.min(98f, e.getX() * 100f / getWidth()));
                        t.bottomPct = Math.max(2f, Math.min(98f, (getHeight() - e.getY()) * 100f / getHeight()));
                        invalidate();
                    }
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (dragSlot >= 0 && dragSlot < tokens.length) tokens[dragSlot].selected = false;
                dragSlot = -1; dragging = false;
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging && dragSlot >= 0 && dragSlot < tokens.length) {
                    int s = dragSlot;
                    tokens[s].selected = false;
                    dragSlot = -1; dragging = false;
                    invalidate();
                    if (listener != null) listener.onSlotMoved(s, tokens[s].leftPct, tokens[s].bottomPct);
                    return true;
                }
                dragSlot = -1;
                if (Math.abs(e.getX() - downX) > d(16) || Math.abs(e.getY() - downY) > d(16)) return true;
                int slot = hit(e.getX(), e.getY());
                if (slot >= 0 && listener != null) {
                    if (System.currentTimeMillis() - downAt > 480) listener.onSlotLongPressed(slot);
                    else listener.onSlotTapped(slot);
                }
                performClick();
                return true;
            default:
                return true;
        }
    }

    @Override public boolean performClick() { return super.performClick(); }

    private int hit(float x, float y) {
        float w = getWidth(), h = getHeight(), r = Math.max(Math.min(w, h) * 0.062f, d(16)) + d(12);
        int best = -1;
        float bestD = Float.MAX_VALUE;
        for (int i = 0; i < tokens.length; i++) {
            float cx = w * tokens[i].leftPct / 100f, cy = h - h * tokens[i].bottomPct / 100f;
            float dd = (cx - x) * (cx - x) + (cy - y) * (cy - y);
            if (dd < r * r && dd < bestD) { bestD = dd; best = i; }
        }
        return best;
    }
}
