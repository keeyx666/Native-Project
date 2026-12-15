package com.keey.x;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;

/** Kartu pencetak gol + konfeti (avatar orisinal: inisial & warna tim). Tanpa alokasi saat menggambar. */
final class GoalFx {
    private static final int MAX_CONFETTI = 70;
    private final float[] cfx = new float[MAX_CONFETTI], cfy = new float[MAX_CONFETTI], cfvy = new float[MAX_CONFETTI],
            cfph = new float[MAX_CONFETTI];
    private final int[] cfc = new int[MAX_CONFETTI];
    private int confetti;
    private String celName, celLine, celBadge, celInitials;
    private int celColor;
    private float celDur = 3.6f;
    private final Paint card = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    void start(String name, String line, int goalsInMatch, int color, int light, boolean lite, float duration, long seed) {
        celName = name;
        celInitials = initials(name);
        celLine = line;
        celBadge = goalsInMatch >= 3 ? "HAT-TRICK" : goalsInMatch == 2 ? "BRACE" : null;
        celColor = color;
        celDur = duration;
        java.util.Random rnd = new java.util.Random(seed);
        confetti = lite ? 24 : MAX_CONFETTI;
        for (int i = 0; i < confetti; i++) {
            cfx[i] = rnd.nextFloat();
            cfy[i] = -rnd.nextFloat() * 0.6f;
            cfvy[i] = 0.25f + rnd.nextFloat() * 0.35f;
            cfph[i] = rnd.nextFloat() * 6.28f;
            int pick = rnd.nextInt(3);
            cfc[i] = pick == 0 ? color : pick == 1 ? light : 0xFFFFD54F;
        }
    }

    static String initials(String n) {
        String[] p = (n == null ? "" : n).trim().split("\\s+");
        if (p.length == 0 || p[0].isEmpty()) return "?";
        String a = p[0].substring(0, 1);
        String b = p.length > 1 ? p[p.length - 1].substring(0, 1) : "";
        return (a + b).toUpperCase(java.util.Locale.ROOT);
    }

    void draw(Canvas c, float t, int w, int h, float left, float top, float pw, float ph, Paint hud) {
        float secs = t * celDur;
        // konfeti
        for (int i = 0; i < confetti; i++) {
            float y = cfy[i] + cfvy[i] * secs;
            if (y < 0f || y > 1f) continue;
            float x = cfx[i] + (float) Math.sin(cfph[i] + secs * 3f) * 0.015f;
            card.setColor(cfc[i]);
            float s = Math.max(4f, w * 0.006f);
            c.drawRect(x * w - s, y * h - s * 0.6f, x * w + s, y * h + s * 0.6f, card);
        }
        // kartu pencetak gol: masuk dari bawah, keluar di akhir
        float in = Math.min(1f, t / 0.12f), out = t > 0.88f ? (t - 0.88f) / 0.12f : 0f;
        float slide = (1f - easeOut(in)) + out;
        float cw = Math.min(pw * 0.62f, w * 0.7f), ch = Math.max(ph * 0.26f, 90f);
        float cx = (w - cw) / 2f, cy = top + ph - ch - ph * 0.06f + slide * (ch + ph * 0.1f);
        card.setColor(0xE6101826);
        r.set(cx, cy, cx + cw, cy + ch);
        c.drawRoundRect(r, ch * 0.14f, ch * 0.14f, card);
        card.setColor(celColor);
        r.set(cx + ch * 0.06f, cy + ch * 0.16f, cx + ch * 0.1f, cy + ch * 0.84f);
        c.drawRoundRect(r, ch * 0.02f, ch * 0.02f, card);
        // avatar orisinal: lingkaran warna tim + inisial
        float ar = ch * 0.34f, ax = cx + ch * 0.18f + ar, ay = cy + ch / 2f;
        c.drawCircle(ax, ay, ar, card);
        card.setColor(0x33FFFFFF);
        c.drawCircle(ax, ay, ar * 0.82f, card);
        float keep = hud.getTextSize();
        hud.setTextAlign(Paint.Align.CENTER);
        hud.setColor(Color.WHITE);
        hud.setTextSize(ar * 0.8f);
        c.drawText(celInitials, ax, ay + ar * 0.28f, hud);
        // teks
        float tx = ax + ar + ch * 0.16f;
        hud.setTextAlign(Paint.Align.LEFT);
        hud.setColor(0xFFFFD54F);
        hud.setTextSize(ch * 0.27f);
        float pulse = 1f + 0.06f * (float) Math.sin(secs * 10f) * (1f - t);
        hud.setTextSize(ch * 0.27f * pulse);
        c.drawText(goalWord(), tx, cy + ch * 0.36f, hud);
        if (celBadge != null) {
            float gw = hud.measureText(goalWord());
            hud.setTextSize(ch * 0.15f);
            card.setColor(0xFFFFD54F);
            float bx0 = tx + gw + ch * 0.1f, bw = hud.measureText(celBadge) + ch * 0.16f;
            r.set(bx0, cy + ch * 0.17f, bx0 + bw, cy + ch * 0.38f);
            c.drawRoundRect(r, ch * 0.05f, ch * 0.05f, card);
            hud.setColor(0xFF101826);
            c.drawText(celBadge, bx0 + ch * 0.08f, cy + ch * 0.33f, hud);
        }
        hud.setColor(Color.WHITE);
        hud.setTextSize(ch * 0.2f);
        c.drawText(celName, tx, cy + ch * 0.62f, hud);
        hud.setColor(0xFFB8C2D3);
        hud.setTextSize(ch * 0.14f);
        c.drawText(celLine, tx, cy + ch * 0.84f, hud);
        hud.setColor(Color.WHITE);
        hud.setTextSize(keep);
    }

    private String goalWordCache;

    private String goalWord() {
        if (goalWordCache == null) goalWordCache = Lang.t("GOL!");
        return goalWordCache;
    }

    static float easeOut(float u) { return 1f - (1f - u) * (1f - u) * (1f - u); }
}
