package com.keey.x;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.util.List;
import java.util.Map;

/**
 * Layar laga langsung tahap 1 (tonton). Logika: 15 tick/detik × kecepatan (tetap, sama di semua HP).
 * Gambar: mengikuti refresh layar (postInvalidateOnAnimation) dengan interpolasi antar-tick.
 */
public final class LiveMatchView extends View {
    static final float TICKS_PER_SECOND = 15f;
    static final int[] SPEEDS = {1, 2, 4, 8};

    private final LiveMatchSim sim;
    private final String homeName, awayName;
    private final Runnable onFinish;
    private boolean finishedCalled;

    private int speedIdx;
    private boolean paused;
    private long lastNs;
    private float acc;

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG),
            text = new Paint(Paint.ANTI_ALIAS_FLAG), hud = new Paint(Paint.ANTI_ALIAS_FLAG), shade = new Paint();
    private final RectF r = new RectF();
    private Bitmap pitchCache, homeCrest, awayCrest;
    private final RectF homeCrestRect = new RectF(), awayCrestRect = new RectF();
    private final Paint crestPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private float left, top, pw, ph, rad;
    private final boolean lite;

    static final int HOME = 0xFF2F80ED, HOME_GK = 0xFF8EC5FF, AWAY = 0xFFF2994A, AWAY_GK = 0xFFFFD59A;

    public LiveMatchView(Context c, String homeName, String awayName, List<MatchEngine.Player> home,
                         List<MatchEngine.Player> away, MatchEngine.Result result, Map<String, String> names, Runnable onFinish) {
        this(c, homeName, awayName, home, away, result, names, null, false, onFinish);
    }

    private final Tactics mine;
    private final boolean mineIsHome;
    private String speech;
    private int speechTick = -1000;
    private boolean halfSaid;
    private final MatchCommentary commentary;

    public LiveMatchView(Context c, String homeName, String awayName, List<MatchEngine.Player> home,
                         List<MatchEngine.Player> away, MatchEngine.Result result, Map<String, String> names,
                         Tactics mine, boolean mineIsHome, Runnable onFinish) {
        this(c, homeName, awayName, home, away, result, names, mine, mineIsHome, -1L, -1L, onFinish);
    }

    public LiveMatchView(Context c, String homeName, String awayName, List<MatchEngine.Player> home,
                         List<MatchEngine.Player> away, MatchEngine.Result result, Map<String, String> names,
                         Tactics mine, boolean mineIsHome, long homeClubId, long awayClubId, Runnable onFinish) {
        super(c);
        this.mine = mine;
        this.commentary = new MatchCommentary(c);
        this.mineIsHome = mineIsHome;
        float[][] mySlots = mine == null ? null : Tactics.slots(mine.formation);
        List<Stamina.Sub> mySubs = mine == null ? null : mine.subs;
        this.sim = new LiveMatchSim(home, away, result, names, mineIsHome ? mySlots : null, mineIsHome ? null : mySlots,
                mineIsHome ? mySubs : null, mineIsHome ? null : mySubs);
        this.homeName = homeName;
        this.awayName = awayName;
        this.onFinish = onFinish;
        this.lite = KxPerf.lite(c);
        setFocusable(true);
        setFocusableInTouchMode(true);
        line.setStyle(Paint.Style.STROKE);
        line.setColor(0xCCFFFFFF);
        text.setColor(Color.WHITE);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        hud.setColor(Color.WHITE);
        hud.setTypeface(Typeface.DEFAULT_BOLD);
        shade.setColor(0xB0000000);
        setClubIds(homeClubId, awayClubId);
    }

    void setClubIds(long homeClubId, long awayClubId) {
        if (homeClubId > 0) ClubCrests.get(getContext()).fetch(homeClubId, homeName, bitmap -> {
            if (bitmap == null || bitmap.isRecycled()) return;
            homeCrest = bitmap;
            invalidate();
        });
        if (awayClubId > 0) ClubCrests.get(getContext()).fetch(awayClubId, awayName, bitmap -> {
            if (bitmap == null || bitmap.isRecycled()) return;
            awayCrest = bitmap;
            invalidate();
        });
    }

    private void drawClubCrest(Canvas canvas, Bitmap bitmap, RectF target, float centerX, float centerY, float size) {
        if (bitmap == null || bitmap.isRecycled() || size <= 0f) return;
        target.set(centerX - size * 0.5f, centerY - size * 0.5f,
                centerX + size * 0.5f, centerY + size * 0.5f);
        canvas.drawBitmap(bitmap, null, target, crestPaint);
    }

    public void togglePause() { paused = !paused; lastNs = 0; invalidate(); }

    public void faster() { speedIdx = Math.min(SPEEDS.length - 1, speedIdx + 1); invalidate(); }

    public void slower() { speedIdx = Math.max(0, speedIdx - 1); invalidate(); }

    public void skipToEnd() { sim.finishNow(); seenGoalSeq = sim.goalSeq; celStart = 0; invalidate(); }

    public String speedLabel() { return SPEEDS[speedIdx] + "×"; }

    public boolean isPaused() { return paused; }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        float hudH = hudHeight(w, h, 0.12f, 0.11f);
        float availW = w * 0.96f, availH = h - hudH - h * 0.04f;
        // lapangan 105×68
        pw = Math.min(availW, availH * 105f / 68f);
        ph = pw * 68f / 105f;
        left = (w - pw) / 2f;
        top = hudH + (availH - ph) / 2f;
        rad = Math.max(pw * 0.011f, 5f);
        text.setTextSize(rad * 1.05f);
        hud.setTextSize(Math.max(14f, hudH * 0.36f));
        buildPitch(w, h);
    }

    private void buildPitch(int w, int h) {
        if (w <= 0 || h <= 0) return;
        if (pitchCache != null) pitchCache.recycle();
        pitchCache = renderPitch(w, h, left, top, pw, ph, lite);
    }

    /** Lapangan 105×68 digambar sekali ke bitmap (dipakai mode tonton & main). */
    static Bitmap renderPitch(int w, int h, float left, float top, float pw, float ph, boolean lite) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
        Canvas c = new Canvas(bmp);
        Paint pitch = new Paint(), line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setColor(0xCCFFFFFF);
        c.drawColor(0xFF0B1220);
        int stripes = lite ? 1 : 10;
        for (int i = 0; i < stripes; i++) {
            pitch.setColor(i % 2 == 0 ? 0xFF2E7D32 : 0xFF2A7330);
            c.drawRect(left + pw * i / stripes, top, left + pw * (i + 1) / stripes, top + ph, pitch);
        }
        line.setStrokeWidth(Math.max(2f, pw * 0.003f));
        c.drawRect(left, top, left + pw, top + ph, line);
        c.drawLine(left + pw / 2, top, left + pw / 2, top + ph, line);
        c.drawCircle(left + pw / 2, top + ph / 2, ph * 0.135f, line);
        float boxW = pw * 16.5f / 105f, boxH = ph * 40.3f / 68f, sixW = pw * 5.5f / 105f, sixH = ph * 18.3f / 68f;
        c.drawRect(left, top + (ph - boxH) / 2, left + boxW, top + (ph + boxH) / 2, line);
        c.drawRect(left + pw - boxW, top + (ph - boxH) / 2, left + pw, top + (ph + boxH) / 2, line);
        c.drawRect(left, top + (ph - sixH) / 2, left + sixW, top + (ph + sixH) / 2, line);
        c.drawRect(left + pw - sixW, top + (ph - sixH) / 2, left + pw, top + (ph + sixH) / 2, line);
        float goalH = ph * 7.3f / 68f, goalD = pw * 0.012f;
        c.drawRect(left - goalD, top + (ph - goalH) / 2, left, top + (ph + goalH) / 2, line);
        c.drawRect(left + pw, top + (ph - goalH) / 2, left + pw + goalD, top + (ph + goalH) / 2, line);
        return bmp;
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        KxJank.acquire(getContext());
    }

    @Override protected void onDetachedFromWindow() {
        KxJank.release();
        super.onDetachedFromWindow();
        if (pitchCache != null) { pitchCache.recycle(); pitchCache = null; }
        commentary.release();
    }

    @Override protected void onDraw(Canvas c) {
        long now = System.nanoTime();
        if (sim.goalSeq != seenGoalSeq) startCelebration(now);
        if (sim.goalSeq != commentarySeenGoalSeq) {
            commentarySeenGoalSeq = sim.goalSeq;
            if (sim.lastScorer >= 0) {
                boolean ours = (sim.lastScorer < 11) == mineIsHome;
                commentary.goal(ours, sim.nameOf(sim.lastScorer));
            }
        }
        float cel = celebrationProgress(now); // -1 = tidak selebrasi
        if (cel >= 0f) {
            lastNs = now;
        } else if (!paused && !sim.finished()) {
            if (lastNs != 0) {
                float dt = Math.min(0.25f, (now - lastNs) / 1e9f);
                acc += dt * TICKS_PER_SECOND * SPEEDS[speedIdx];
                int steps = 0;
                while (acc >= 1f && steps < 240 && !sim.finished()) { sim.step(); acc -= 1f; steps++; }
            }
            lastNs = now;
        }
        float a = paused || sim.finished() ? 1f : Math.min(1f, acc);

        if (pitchCache != null) c.drawBitmap(pitchCache, 0, 0, null);
        else c.drawColor(0xFF0B1220);

        // pemain
        for (int i = 0; i < LiveMatchSim.N; i++) {
            float nx = lerp(sim.px[i], sim.x[i], a), ny = lerp(sim.py[i], sim.y[i], a);
            if (cel >= 0f && celTx[i] >= 0f) {
                float k = celWeight(cel);
                nx = lerp(celSx[i], celTx[i], k);
                ny = lerp(celSy[i], celTy[i], k);
            }
            float x = left + pw * nx;
            float y = top + ph * ny;
            boolean home = i < 11;
            dot.setColor(sim.keeper[i] ? (home ? HOME_GK : AWAY_GK) : (home ? HOME : AWAY));
            c.drawCircle(x, y, rad, dot);
            if (i == sim.owner) {
                line.setStrokeWidth(Math.max(2f, rad * 0.28f));
                c.drawCircle(x, y, rad * 1.45f, line);
                if (!lite) c.drawText(LiveMatchSim.shortName(sim.nameOf(i)), x, y - rad * 1.9f, text);
            }
        }
        // bola
        float bx = left + pw * lerp(sim.pbx, sim.bx, a), by = top + ph * lerp(sim.pby, sim.by, a);
        dot.setColor(Color.WHITE);
        c.drawCircle(bx, by, rad * 0.55f, dot);

        drawHud(c);
        drawManager(c);
        if (cel >= 0f) drawCelebration(c, cel);

        if (sim.finished() && !finishedCalled) {
            finishedCalled = true;
            commentary.fullTime();
            if (onFinish != null) postDelayed(onFinish, 1500);
        }
        if (cel >= 0f || (!paused && !sim.finished())) KxPerf.nextFrame(this, true);
    }

    // ------------------------------------------------------------------ selebrasi gol

    private int seenGoalSeq;
    private int commentarySeenGoalSeq;
    private long celStart;
    private float celDur;
    private final float[] celSx = new float[LiveMatchSim.N], celSy = new float[LiveMatchSim.N];
    private final float[] celTx = new float[LiveMatchSim.N], celTy = new float[LiveMatchSim.N];
    private final GoalFx fx = new GoalFx();

    private void startCelebration(long now) {
        seenGoalSeq = sim.goalSeq;
        int sc = sim.lastScorer;
        if (sc < 0) return;
        celStart = now;
        celDur = SPEEDS[speedIdx] >= 4 ? 2.0f : 3.6f;
        boolean home = sc < 11;
        // pencetak gol lari ke pojok lapangan lawan; rekan setim mengerubungi
        float cornerX = home ? 0.93f : 0.07f;
        float cornerY = sim.y[sc] < 0.5f ? 0.08f : 0.92f;
        int off = home ? 0 : 11;
        int ring = 0;
        for (int i = 0; i < LiveMatchSim.N; i++) {
            celSx[i] = sim.x[i];
            celSy[i] = sim.y[i];
            celTx[i] = -1f;
            if (i == sc) { celTx[i] = cornerX; celTy[i] = cornerY; continue; }
            if (i >= off && i < off + 11 && !sim.keeper[i] && ring < 6) {
                double ang = ring * Math.PI / 3.0;
                celTx[i] = cornerX + (float) Math.cos(ang) * 0.035f * (home ? -1 : 1);
                celTy[i] = cornerY + (float) Math.sin(ang) * 0.05f * (cornerY < 0.5f ? 1 : -1);
                if (celTy[i] < 0.02f) celTy[i] = 0.02f;
                if (celTy[i] > 0.98f) celTy[i] = 0.98f;
                ring++;
            }
        }
        String assist = sim.lastAssist >= 0 ? "  ·  assist " + sim.nameOf(sim.lastAssist) : "";
        fx.start(sim.nameOf(sc), sim.lastGoalMinute + "'" + assist, sim.scored[sc], home ? HOME : AWAY, home ? HOME_GK : AWAY_GK,
                lite, celDur, sim.goalSeq * 7919L + sc);
    }

    /** 0..1 selama selebrasi, -1 bila tidak. */
    private float celebrationProgress(long now) {
        if (celStart == 0) return -1f;
        float t = (now - celStart) / 1e9f / celDur;
        if (t >= 1f) { celStart = 0; return -1f; }
        return t;
    }

    /** Lari ke pojok (0..0,35), bertahan, lalu kembali halus ke posisi laga (0,8..1). */
    private static float celWeight(float t) {
        if (t < 0.35f) { float u = t / 0.35f; return u * u * (3 - 2 * u); }
        if (t < 0.8f) return 1f;
        float u = (t - 0.8f) / 0.2f;
        return 1f - u * u * (3 - 2 * u);
    }

    public boolean celebrating() { return celStart != 0; }

    public void skipCelebration() { celStart = 0; invalidate(); }

    private void drawCelebration(Canvas c, float t) {
        fx.draw(c, t, getWidth(), getHeight(), left, top, pw, ph, hud);
    }

    @Override public boolean onTouchEvent(android.view.MotionEvent e) {
        if (celebrating() && e.getAction() == android.view.MotionEvent.ACTION_DOWN) { skipCelebration(); return true; }
        return super.onTouchEvent(e);
    }

    // ------------------------------------------------------------------ manajer di pinggir lapangan

    private void drawManager(Canvas c) {
        if (mine == null || pw <= 0) return;
        // reaksi manajer: gol, turun minum
        if (sim.goalSeq != mgrSeenGoal) {
            mgrSeenGoal = sim.goalSeq;
            boolean ours = (sim.lastScorer >= 0 && sim.lastScorer < 11) == mineIsHome;
            speech = ours ? "Mantap!" : "Tenang, fokus!";
            speechTick = sim.tick;
        }
        if (sim.event != null && sim.event.startsWith("Pergantian") && sim.eventTick != mgrSeenSub) {
            mgrSeenSub = sim.eventTick;
            speech = "Tenaga segar masuk!";
            speechTick = sim.tick;
            commentary.substitution(null);
        }
        if (!halfSaid && sim.tick >= 2700) {
            halfSaid = true;
            speech = "Ikuti rencana, " + mine.formation;
            speechTick = sim.tick;
            commentary.halfTime();
        }
        float h = rad * 4.4f;
        float cx = left + pw * 0.08f;
        float feet = Math.min(getHeight() - 2f, top + ph + h * 0.62f);
        float headR = h * 0.13f;
        float bodyW = h * 0.30f, bodyH = h * 0.42f;
        float bodyTop = feet - h * 0.34f - bodyH;
        dot.setColor(0xFF1B2433);
        r.set(cx - bodyW / 2, bodyTop, cx + bodyW / 2, bodyTop + bodyH);
        c.drawRoundRect(r, bodyW * 0.25f, bodyW * 0.25f, dot);
        r.set(cx - bodyW * 0.36f, bodyTop + bodyH, cx - bodyW * 0.04f, feet);
        c.drawRect(r, dot);
        r.set(cx + bodyW * 0.04f, bodyTop + bodyH, cx + bodyW * 0.36f, feet);
        c.drawRect(r, dot);
        dot.setColor(mineIsHome ? HOME : AWAY);
        r.set(cx - bodyW * 0.07f, bodyTop + bodyH * 0.08f, cx + bodyW * 0.07f, bodyTop + bodyH * 0.6f);
        c.drawRect(r, dot);
        dot.setColor(0xFFE8B98F);
        c.drawCircle(cx, bodyTop - headR * 0.8f, headR, dot);
        // gelembung: label taktik, atau komentar sesaat
        boolean talking = speech != null && sim.tick - speechTick < 90;
        String msg = talking ? Lang.t(speech) : Lang.t("Manajer") + " \u00B7 " + mine.label();
        float ts = Math.max(rad * 1.15f, 11f);
        float oldSize = text.getTextSize();
        Paint.Align oldAlign = text.getTextAlign();
        text.setTextSize(ts);
        text.setTextAlign(Paint.Align.LEFT);
        float tw = text.measureText(msg);
        float bx0 = cx + bodyW * 0.8f, by0 = bodyTop - headR * 0.2f - ts * 1.9f;
        r.set(bx0, by0, bx0 + tw + ts, by0 + ts * 1.7f);
        c.drawRoundRect(r, ts * 0.6f, ts * 0.6f, shade);
        c.drawText(msg, bx0 + ts * 0.5f, by0 + ts * 1.15f, text);
        text.setTextSize(oldSize);
        text.setTextAlign(oldAlign);
    }

    private int mgrSeenGoal, mgrSeenSub = -1;

    /** Tinggi papan skor: di layar potret dibatasi lebar supaya teks tidak membengkak mengikuti tinggi layar. */
    static float hudHeight(int w, int h, float hFrac, float wFrac) { return Math.min(h * hFrac, w * wFrac); }

    /** Potong teks dengan "…" agar muat dalam maxW piksel. */
    static String fit(Paint p, String s, float maxW) {
        if (s == null || maxW <= 0) return "";
        return android.text.TextUtils.ellipsize(s, new android.text.TextPaint(p), maxW, android.text.TextUtils.TruncateAt.END).toString();
    }

    /** Kecilkan ukuran huruf paint sampai teks muat dalam maxW (minimal minSize). Pemanggil memulihkan ukuran. */
    static void shrinkToFit(Paint p, String s, float maxW, float minSize) {
        while (s != null && p.measureText(s) > maxW && p.getTextSize() > minSize) p.setTextSize(p.getTextSize() - 1f);
    }

    private void drawHud(Canvas c) {
        int w = getWidth(), screenH = getHeight();
        float hudH = hudHeight(w, screenH, 0.12f, 0.11f);
        boolean portrait = w < screenH;
        float pl = portrait ? w * 0.03f : w * 0.2f, pr = w - pl;
        r.set(pl, hudH * 0.12f, pr, hudH * 0.92f);
        c.drawRoundRect(r, hudH * 0.2f, hudH * 0.2f, shade);
        hud.setTextAlign(Paint.Align.CENTER);
        String clock = sim.finished() ? "FT" : sim.minute() + "'";
        c.drawText(sim.homeGoals + "  -  " + sim.awayGoals, w / 2f, hudH * 0.62f, hud);
        float side = hud.getTextSize() * 0.72f;
        float keep = hud.getTextSize();
        hud.setTextSize(side);
        float nameMax = w / 2f - keep * 2.2f - pl - w * 0.01f;
        float crestSize = Math.min(hudH * 0.46f, w * 0.06f);
        float sidePad = w * 0.02f;
        float homeNameLeft = pl + sidePad + (homeCrest != null ? crestSize * 1.28f : 0f);
        float awayNameRight = pr - sidePad - (awayCrest != null ? crestSize * 1.28f : 0f);
        float homeNameMax = Math.max(0f, w / 2f - keep * 2.2f - homeNameLeft);
        float awayNameMax = Math.max(0f, awayNameRight - (w / 2f + keep * 2.2f));
        hud.setTextAlign(Paint.Align.RIGHT);
        c.drawText(fit(hud, homeName, homeNameMax), w / 2f - keep * 2.2f, hudH * 0.6f, hud);
        hud.setTextAlign(Paint.Align.LEFT);
        c.drawText(fit(hud, awayName, awayNameMax), w / 2f + keep * 2.2f, hudH * 0.6f, hud);
        drawClubCrest(c, homeCrest, homeCrestRect, pl + sidePad + crestSize * 0.5f, hudH * 0.54f, crestSize);
        drawClubCrest(c, awayCrest, awayCrestRect, pr - sidePad - crestSize * 0.5f, hudH * 0.54f, crestSize);
        hud.setTextAlign(Paint.Align.RIGHT);
        c.drawText(clock + (paused ? "  II" : "  " + speedLabel()), pr - w * 0.02f, hudH * 0.86f, hud);
        // kejadian terakhir (tampil 8 detik laga × kecepatan)
        if (sim.event != null && sim.tick - sim.eventTick < 40) {
            hud.setTextAlign(Paint.Align.CENTER);
            r.set(left + pw * 0.2f, top + hudH * 0.12f, left + pw * 0.8f, top + hudH * 0.62f);
            c.drawRoundRect(r, hudH * 0.15f, hudH * 0.15f, shade);
            if (sim.event != shownEventRaw) { shownEventRaw = sim.event; shownEvent = Lang.t(sim.event); }
            shrinkToFit(hud, shownEvent, r.width() * 0.92f, 10f);
            c.drawText(shownEvent, w / 2f, top + hudH * 0.47f, hud);
        }
        hud.setTextSize(keep);
    }

    private String shownEventRaw, shownEvent;

    static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_A:
                if (celebrating()) { skipCelebration(); return true; }
                togglePause(); return true;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_DPAD_CENTER:
                togglePause(); return true;
            case KeyEvent.KEYCODE_BUTTON_R1:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                faster(); return true;
            case KeyEvent.KEYCODE_BUTTON_L1:
            case KeyEvent.KEYCODE_DPAD_LEFT:
                slower(); return true;
            case KeyEvent.KEYCODE_BUTTON_Y:
                skipToEnd(); return true;
            default:
                return super.onKeyDown(code, e);
        }
    }

    // ------------------------------------------------------------------ dialog layar penuh

    /** Tampilkan laga layar penuh. onDone dipanggil saat peluit akhir atau saat ditutup. */
    public static Dialog show(Activity a, String homeName, String awayName, List<MatchEngine.Player> home,
                              List<MatchEngine.Player> away, MatchEngine.Result result, Map<String, String> names,
                              final Runnable onDone) {
        return show(a, homeName, awayName, home, away, result, names, null, false, onDone);
    }

    /** Dengan taktik klubmu: formasi tampil di lapangan dan manajer berdiri di pinggir lapangan. */
    public static Dialog show(Activity a, String homeName, String awayName, List<MatchEngine.Player> home,
                              List<MatchEngine.Player> away, MatchEngine.Result result, Map<String, String> names,
                              Tactics mine, boolean mineIsHome, final Runnable onDone) {
        return show(a, homeName, awayName, home, away, result, names, mine, mineIsHome, -1L, -1L, onDone);
    }

    public static Dialog show(Activity a, String homeName, String awayName, List<MatchEngine.Player> home,
                              List<MatchEngine.Player> away, MatchEngine.Result result, Map<String, String> names,
                              Tactics mine, boolean mineIsHome, long homeClubId, long awayClubId,
                              final Runnable onDone) {
        final Dialog d = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        final boolean[] done = {false};
        final Runnable finish = () -> {
            if (done[0]) return;
            done[0] = true;
            if (d.isShowing()) d.dismiss();
            if (onDone != null) onDone.run();
        };
        final LiveMatchView v = new LiveMatchView(a, homeName, awayName, home, away, result, names,
                mine, mineIsHome, homeClubId, awayClubId, () -> v0(finish));
        FrameLayout root = new FrameLayout(a);
        root.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        final Button pause = smallButton(a, "Jeda");
        final Button speed = smallButton(a, "1×");
        Button end = smallButton(a, "Hasil");
        Button close = smallButton(a, "Tutup");
        pause.setOnClickListener(x -> { v.togglePause(); pause.setText(Lang.t(v.isPaused() ? "Lanjut" : "Jeda")); });
        speed.setOnClickListener(x -> {
            if (v.speedIdx == SPEEDS.length - 1) v.speedIdx = 0; else v.faster();
            speed.setText(v.speedLabel());
        });
        end.setOnClickListener(x -> v.skipToEnd());
        close.setOnClickListener(x -> finish.run());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.setMargins(4, 0, 4, 8);
        bar.addView(pause, blp);
        bar.addView(speed, blp);
        bar.addView(end, blp);
        bar.addView(close, blp);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        root.addView(bar, lp);
        root.setKeepScreenOn(true); // layar tetap menyala selama laga
        d.setContentView(root);
        d.setOnKeyListener((dlg, code, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code == KeyEvent.KEYCODE_BUTTON_B || code == KeyEvent.KEYCODE_BACK) { finish.run(); return true; }
            boolean handled = v.onKeyDown(code, e);
            pause.setText(Lang.t(v.isPaused() ? "Lanjut" : "Jeda"));
            speed.setText(v.speedLabel());
            return handled;
        });
        d.setCancelable(false);
        d.show();
        v.requestFocus();
        return d;
    }

    private static void v0(Runnable r) { r.run(); }

    private static Button smallButton(Context c, String label) {
        Button b = KxUi.overlayButton(new Button(c));
        b.setText(Lang.t(label));
        return b;
    }
}
