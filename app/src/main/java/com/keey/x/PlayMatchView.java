package com.keey.x;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.CheckBox;
import android.app.AlertDialog;

/**
 * Layar main langsung (tahap 2). Kamera mengikuti bola; logika PlayMatch 60 tick/detik, gambar ikut refresh layar.
 * Sentuh: stik mengambang di separuh kiri; tombol TEMBAK / OPER / GANTI di kanan.
 * Gamepad: stik kiri/D-pad gerak, A oper, B tembak (bertahan: tekel), LB ganti, RB lari, Start jeda.
 */
public final class PlayMatchView extends View {
    public interface Callback {
        void finished(PlayMatch game);
        void quit(PlayMatch game);
    }

    final PlayMatch game;
    private final String homeName, awayName;
    private final boolean mineIsHome, lite, spectator;
    private long homeClubId = -1L, awayClubId = -1L;
    private final Callback cb;
    private int speedIdx;
    private static final int[] SPECTATOR_SPEEDS = {1, 2, 4, 8};
    private boolean paused, ended;
    private long lastNs;
    private float acc;

    private float scale, camX, camY, hudH;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(), dot = new Paint(Paint.ANTI_ALIAS_FLAG),
            text = new Paint(Paint.ANTI_ALIAS_FLAG), hud = new Paint(Paint.ANTI_ALIAS_FLAG), shade = new Paint(Paint.ANTI_ALIAS_FLAG),
            ctl = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final GoalFx fx = new GoalFx();
    private final MatchCommentary commentary;
    private FilamentMatchSceneView spectatorScene;
    private int seenGoal;
    private long fxStart;
    private boolean fullTimeCommentarySent;

    // sentuh
    private int stickId = -1;
    private float stickCx, stickCy, stickX, stickY;
    private boolean gamepadMode;
    private float btnShootX, btnShootY, btnPassX, btnPassY, btnSwX, btnSwY, btnR;

    static final int MINE = LiveMatchView.HOME, MINE_GK = LiveMatchView.HOME_GK, CPU = LiveMatchView.AWAY, CPU_GK = LiveMatchView.AWAY_GK;

    public PlayMatchView(Context c, PlayMatch game, String homeName, String awayName, boolean mineIsHome, Callback cb) {
        this(c, game, homeName, awayName, mineIsHome, false, cb);
    }

    private PlayMatchView(Context c, PlayMatch game, String homeName, String awayName,
                          boolean mineIsHome, boolean spectator, Callback cb) {
        super(c);
        this.game = game;
        this.homeName = homeName;
        this.awayName = awayName;
        this.mineIsHome = mineIsHome;
        this.spectator = spectator;
        this.cb = cb;
        this.commentary = new MatchCommentary(c);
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
        ctl.setTypeface(Typeface.DEFAULT_BOLD);
        ctl.setTextAlign(Paint.Align.CENTER);
        camX = game.bx;
        camY = game.by;
    }

    void setSpectatorScene(FilamentMatchSceneView scene) {
        this.spectatorScene = scene;
        if (scene != null) scene.setMatchTeams(homeClubId, awayClubId, mineIsHome);
    }

    void setClubIds(long homeClubId, long awayClubId) {
        this.homeClubId = homeClubId;
        this.awayClubId = awayClubId;
    }

    public void togglePause() { paused = !paused; lastNs = 0; invalidate(); }

    public boolean isPaused() { return paused; }

    public void cycleSpeed() { speedIdx = (speedIdx + 1) % SPECTATOR_SPEEDS.length; invalidate(); }

    public String speedLabel() { return SPECTATOR_SPEEDS[speedIdx] + "×"; }

    public void skipToEnd() {
        if (!game.finished) game.finishNow();
        paused = false;
        lastNs = 0;
        acc = 0f;
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        hudH = LiveMatchView.hudHeight(w, h, 0.1f, 0.1f);
        // lanskap: terlihat ±90 × 36 m mengikuti bola; potret: lebar ±45 m
        scale = w >= h ? Math.max((h - hudH) / 45f, w / 90f) : w / 45f;
        text.setTextSize(Math.max(11f, scale * 1.3f));
        hud.setTextSize(Math.max(14f, hudH * 0.38f));
        btnR = Math.max(28f, Math.min(w, h) * 0.085f);
        btnShootX = w - btnR * 1.5f;
        btnShootY = h - btnR * 1.6f;
        btnPassX = btnShootX - btnR * 2.3f;
        btnPassY = h - btnR * 1.1f;
        btnSwX = btnShootX - btnR * 0.4f;
        btnSwY = btnShootY - btnR * 2.3f;
        ctl.setTextSize(btnR * 0.36f);
    }

    private float sx(float mx) { return getWidth() / 2f + (mx - camX) * scale; }

    private float sy(float my) { return hudH + (getHeight() - hudH) / 2f + (my - camY) * scale; }

    @Override protected void onDraw(Canvas c) {
        long now = System.nanoTime();
        if (!paused && !game.finished) {
            if (lastNs != 0) {
                acc += Math.min(0.25f, (now - lastNs) / 1e9f) * (spectator ? SPECTATOR_SPEEDS[speedIdx] : 1f);
                int steps = 0;
                while (acc >= PlayMatch.DT && steps < 30) { game.step(); acc -= PlayMatch.DT; steps++; }
            }
            lastNs = now;
        }
        float a = Math.min(1f, acc / PlayMatch.DT);
        float bx = LiveMatchView.lerp(game.pbx, game.bx, a), by = LiveMatchView.lerp(game.pby, game.by, a);
        float ballHeight = LiveMatchView.lerp(game.previousBallHeight, game.ballHeight, a);

        // kamera mengikuti bola dengan halus
        float visW = getWidth() / scale, visH = (getHeight() - hudH) / scale;
        float wantX = clamp(bx, visW / 2 - 4f, PlayMatch.LEN + 4f - visW / 2);
        float wantY = visH >= PlayMatch.WID + 4f ? PlayMatch.WID / 2 : clamp(by, visH / 2 - 2f, PlayMatch.WID + 2f - visH / 2);
        if (visW >= PlayMatch.LEN + 8f) wantX = PlayMatch.LEN / 2;
        camX += (wantX - camX) * 0.12f;
        camY += (wantY - camY) * 0.12f;

        boolean use3dScene = spectator && spectatorScene != null && spectatorScene.isReady();
        if (use3dScene) {
            spectatorScene.update(game, a);
            drawOfficials(c, a, true);
        } else {
        drawPitch(c);

        float rad = Math.max(scale * 0.85f, 6f);
        for (int i = 0; i < PlayMatch.N; i++) {
            float x = sx(LiveMatchView.lerp(game.px[i], game.x[i], a)), y = sy(LiveMatchView.lerp(game.py[i], game.y[i], a));
            boolean mine = i < 11;
            dot.setColor(game.keeper[i] ? (mine ? MINE_GK : CPU_GK) : (mine ? MINE : CPU));
            c.drawCircle(x, y, rad, dot);
            if (!spectator && i == game.controlled) {
                line.setStrokeWidth(Math.max(2f, rad * 0.25f));
                line.setColor(0xFFFFD54F);
                c.drawCircle(x, y, rad * 1.5f, line);
                line.setColor(0xCCFFFFFF);
                // penunjuk arah
                dot.setColor(0xFFFFD54F);
                c.drawCircle(x + game.fx[i] * rad * 2.1f, y + game.fy[i] * rad * 2.1f, rad * 0.3f, dot);
                c.drawText(game.label[i], x, y - rad * 2.0f, text);
                // bar stamina pemain yang dikendalikan (hijau → kuning → merah)
                float fat = Math.min(1f, game.fatigue(i) / 0.25f);
                float bw = rad * 2.6f, bh = Math.max(3f, rad * 0.28f), bx0 = x - bw / 2f, by0 = y + rad * 1.9f;
                dot.setColor(0x88000000);
                c.drawRect(bx0, by0, bx0 + bw, by0 + bh, dot);
                dot.setColor(fat < 0.5f ? 0xFF3ECF8E : fat < 0.8f ? 0xFFFFB454 : 0xFFFF6B6B);
                c.drawRect(bx0, by0, bx0 + bw * (1f - fat), by0 + bh, dot);
            } else if (i == game.owner && !lite) {
                c.drawText(game.label[i], x, y - rad * 1.8f, text);
            }
        }
        drawOfficials(c, a, false);
        float ballScreenX = sx(bx), ballGroundY = sy(by);
        float liftMeters = Math.max(0f, ballHeight - MatchBallPhysics.BALL_RADIUS);
        float ballScreenY = ballGroundY - liftMeters * scale * 1.15f;
        float shadowScale = 1f / (1f + liftMeters * 0.12f);
        float shadowW = rad * 0.95f * shadowScale;
        float shadowH = rad * 0.42f * shadowScale;
        fill.setColor(0x66000000);
        c.drawOval(ballScreenX - shadowW, ballGroundY - shadowH,
                ballScreenX + shadowW, ballGroundY + shadowH, fill);
        dot.setColor(Color.WHITE);
        float ballRadius = Math.max(3f, rad * 0.5f * (1f - Math.min(0.12f, liftMeters * 0.025f)));
        c.drawCircle(ballScreenX, ballScreenY, ballRadius, dot);

        }

        drawHud(c);
        if (spectator) drawRadar(c);
        if (game.goalSeq != seenGoal) startGoalFx(now);
        if (fxStart != 0) {
            float t = (now - fxStart) / 1e9f / 3.0f;
            if (t >= 1f || game.stoppage <= 0f) fxStart = 0; else fx.draw(c, t, getWidth(), getHeight(), 0, hudH, getWidth(), getHeight() - hudH, hud);
        }
        if (!spectator && !gamepadMode) drawControls(c);
        if (paused) {
            hud.setTextAlign(Paint.Align.CENTER);
            c.drawText(Lang.t("JEDA"), getWidth() / 2f, getHeight() / 2f, hud);
        }

        if (game.finished && !ended) {
            ended = true;
            if (!fullTimeCommentarySent) {
                fullTimeCommentarySent = true;
                commentary.fullTime();
            }
            postDelayed(() -> cb.finished(game), 1500);
        }
        if (!paused && !game.finished || fxStart != 0) KxPerf.nextFrame(this, true);
    }

    private void startGoalFx(long now) {
        seenGoal = game.goalSeq;
        int sc = game.lastScorer;
        if (sc < 0) return;
        boolean mine = sc < 11;
        String assist = game.lastAssist >= 0 ? "  ·  assist " + game.nameOf(game.lastAssist) : "";
        fx.start(game.nameOf(sc), game.minute() + "'" + assist, game.scored[sc], mine ? MINE : CPU, mine ? MINE_GK : CPU_GK,
                lite, 3.0f, game.goalSeq * 7919L + sc);
        commentary.goal(mine == mineIsHome, game.nameOf(sc));
        fxStart = now;
    }

    private void drawOfficials(Canvas c, float alpha, boolean project3d) {
        // This method shares paints with the pitch, player and ball renderers.
        // Restore them so official overlays cannot leak styles into the next frame.
        int oldDotColor = dot.getColor();
        int oldFillColor = fill.getColor();
        int oldLineColor = line.getColor();
        float oldLineWidth = line.getStrokeWidth();
        int oldTextColor = text.getColor();
        float oldTextSize = text.getTextSize();

        float[] point = new float[2];
        float marker = project3d ? Math.max(3.2f, Math.min(getWidth(), getHeight()) * 0.0065f)
                : Math.max(3.2f, scale * 0.43f);
        for (int i = 0; i < MatchOfficials.COUNT; i++) {
            float worldX = game.officials.renderX(i, alpha);
            float worldY = game.officials.renderY(i, alpha);
            float px, py;
            if (project3d) {
                if (!spectatorScene.projectWorldPoint(worldX, worldY, point)) continue;
                px = point[0];
                py = point[1];
                if (px < -marker * 4 || px > getWidth() + marker * 4
                        || py < hudH * 0.7f || py > getHeight() + marker * 4) continue;
            } else {
                px = sx(worldX);
                py = sy(worldY);
            }

            boolean referee = i == MatchOfficials.REFEREE;
            boolean flagRaised = !referee && game.officials.raisedAssistant(game.clock) == i;
            if (project3d) {
                // The 3D official mesh and 3D assistant flag are rendered by Filament.
                // Keep only compact identifiers/status text in the Canvas overlay.
                text.setTextSize(Math.max(7f, marker * 1.25f));
                text.setColor(flagRaised ? 0xFFFFD54F : 0xFFFFFFFF);
                c.drawText(referee ? "W" : i == MatchOfficials.ASSISTANT_TOP ? "A1" : "A2",
                        px, py - marker * 2.2f, text);
                if (flagRaised) {
                    text.setColor(0xFFFFD54F);
                    text.setTextSize(Math.max(7f, marker * 1.05f));
                    c.drawText("OFFSIDE", px + marker * 2f, py - marker, text);
                }
                continue;
            }
            dot.setColor(referee ? 0xFFFFC928 : 0xFFF1F3F6);
            c.drawCircle(px, py, marker, dot);
            fill.setColor(referee ? 0xFF202020 : 0xFF263747);
            c.drawRect(px - marker * 0.42f, py - marker * 0.42f,
                    px + marker * 0.42f, py + marker * 0.42f, fill);
            line.setStrokeWidth(Math.max(1.2f, marker * 0.24f));
            line.setColor(0xFF101820);
            c.drawLine(px, py + marker * 0.5f, px - marker * 0.35f, py + marker * 1.05f, line);
            c.drawLine(px, py + marker * 0.5f, px + marker * 0.35f, py + marker * 1.05f, line);

            if (!referee) {
                float poleX = px + marker * 0.9f;
                float poleY = py - marker * 0.4f;
                line.setColor(0xFF202020);
                c.drawLine(poleX, poleY, poleX, poleY - marker * 2.0f, line);
                fill.setColor(flagRaised ? 0xFFFF3D3D : 0xFFFFD54F);
                c.drawRect(poleX, poleY - marker * 1.9f,
                        poleX + marker * (flagRaised ? 1.5f : 1.0f),
                        poleY - marker * 0.8f, fill);
            }
            if (!lite || flagRaised) {
                text.setTextSize(Math.max(7f, marker * 1.25f));
                text.setColor(referee ? 0xFFFFE082 : 0xFFFFFFFF);
                c.drawText(referee ? "W" : i == MatchOfficials.ASSISTANT_TOP ? "A1" : "A2",
                        px, py - marker * 1.25f, text);
            }
        }

        dot.setColor(oldDotColor);
        fill.setColor(oldFillColor);
        line.setColor(oldLineColor);
        line.setStrokeWidth(oldLineWidth);
        text.setColor(oldTextColor);
        text.setTextSize(oldTextSize);
    }

    private void drawPitch(Canvas c) {
        c.drawColor(0xFF0B1220);
        float l = sx(0), t = sy(0), rr = sx(PlayMatch.LEN), b = sy(PlayMatch.WID), pw = rr - l, ph = b - t;
        int stripes = lite ? 1 : 10;
        for (int i = 0; i < stripes; i++) {
            fill.setColor(i % 2 == 0 ? 0xFF2E7D32 : 0xFF2A7330);
            c.drawRect(l + pw * i / stripes, t, l + pw * (i + 1) / stripes, b, fill);
        }
        line.setStrokeWidth(Math.max(2f, scale * 0.15f));
        c.drawRect(l, t, rr, b, line);
        c.drawLine((l + rr) / 2, t, (l + rr) / 2, b, line);
        c.drawCircle((l + rr) / 2, (t + b) / 2, 9.15f * scale, line);
        float boxW = 16.5f * scale, boxH = 40.3f * scale, sixW = 5.5f * scale, sixH = 18.3f * scale, goalH = 7.32f * scale, goalD = 1.5f * scale;
        float cy = (t + b) / 2;
        c.drawRect(l, cy - boxH / 2, l + boxW, cy + boxH / 2, line);
        c.drawRect(rr - boxW, cy - boxH / 2, rr, cy + boxH / 2, line);
        c.drawRect(l, cy - sixH / 2, l + sixW, cy + sixH / 2, line);
        c.drawRect(rr - sixW, cy - sixH / 2, rr, cy + sixH / 2, line);
        c.drawRect(l - goalD, cy - goalH / 2, l, cy + goalH / 2, line);
        c.drawRect(rr, cy - goalH / 2, rr + goalD, cy + goalH / 2, line);
    }

    private String shownRaw, shown;
    private String tacticLabel;

    private static String teamCode(String name) {
        if (name == null) return "—";
        String normalized = name.trim().replaceAll("[^A-Za-z0-9 ]", " ");
        String[] parts = normalized.split("\\s+");
        StringBuilder code = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            code.append(Character.toUpperCase(part.charAt(0)));
            if (code.length() == 3) break;
        }
        if (code.length() == 0) return "—";
        while (code.length() < 3) code.append(' ');
        return code.toString();
    }

    /** Broadcast scoreboard modeled on the uploaded match footage, colored by active KeeyX theme. */
    private void drawSpectatorHud(Canvas c) {
        int[] colors = KxUi.lastColors(getContext());
        int panel = KxUi.alpha(colors[1], 0.96f);
        int accent = colors[4];
        int accent2 = colors[5];
        int textColor = colors[2];
        int muted = colors[3];
        int onAccent = ThemeManager.onColor(accent);
        int oldShade = shade.getColor();
        float w = getWidth(), top = hudH * 0.08f, left = w * 0.025f;
        float width = Math.min(w * 0.54f, dp(300));
        float height = hudH * 0.82f;
        r.set(left, top, left + width, top + height);
        shade.setColor(panel);
        c.drawRoundRect(r, height * 0.16f, height * 0.16f, shade);

        // Slim KeeyX accent rail and separate match-clock segment.
        shade.setColor(accent);
        c.drawRoundRect(left, top, left + Math.max(dp(3), width * 0.012f),
                top + height, dp(2), dp(2), shade);
        float clockWidth = Math.max(dp(42), width * 0.16f);
        r.set(left + width - clockWidth, top, left + width, top + height);
        shade.setColor(KxUi.alpha(accent2, 0.22f));
        c.drawRoundRect(r, height * 0.12f, height * 0.12f, shade);

        float base = top + height * 0.66f;
        hud.setTypeface(Typeface.DEFAULT_BOLD);
        hud.setTextSize(Math.max(10f, height * 0.34f));
        hud.setColor(textColor);
        hud.setTextAlign(Paint.Align.LEFT);
        c.drawText(teamCode(homeName), left + width * 0.055f, base, hud);

        hud.setTextSize(Math.max(13f, height * 0.48f));
        hud.setTextAlign(Paint.Align.CENTER);
        hud.setColor(accent);
        int homeGoals = mineIsHome ? game.score[0] : game.score[1];
        int awayGoals = mineIsHome ? game.score[1] : game.score[0];
        c.drawText(homeGoals + " : " + awayGoals, left + width * 0.49f, base, hud);

        hud.setTextSize(Math.max(10f, height * 0.34f));
        hud.setColor(textColor);
        hud.setTextAlign(Paint.Align.LEFT);
        c.drawText(teamCode(awayName), left + width * 0.68f, base, hud);

        hud.setTextSize(Math.max(9f, height * 0.30f));
        hud.setColor(onAccent);
        hud.setTextAlign(Paint.Align.CENTER);
        c.drawText(game.finished ? "FT" : game.minute() + "'",
                left + width - clockWidth * 0.5f, base, hud);

        hud.setTextSize(Math.max(8f, height * 0.22f));
        hud.setColor(muted);
        hud.setTextAlign(Paint.Align.LEFT);
        c.drawText("KEEYX  •  MATCHDAY", left + width * 0.055f,
                top + height * 0.27f, hud);
        hud.setTextAlign(Paint.Align.CENTER);
        hud.setTextSize(Math.max(8f, height * 0.22f));
        c.drawText(game.tactics.formation, left + width * 0.49f,
                top + height * 0.27f, hud);
        hud.setTextSize(Math.max(11f, hudH * 0.38f));
        hud.setTextAlign(Paint.Align.CENTER);
        hud.setColor(Color.WHITE);
        shade.setColor(oldShade);
    }

    /** Compact live radar: 22 AI positions and ball are projected from the same simulation frame. */
    private void drawRadar(Canvas c) {
        int[] colors = KxUi.lastColors(getContext());
        float density = getResources().getDisplayMetrics().density;
        float rw = Math.min(124f * density, getWidth() * 0.22f);
        float rh = rw * 0.48f;
        float left = (getWidth() - rw) * 0.5f;
        float top = getHeight() - rh - 8f * density;
        float pad = Math.max(5f, rw * 0.055f);
        int oldDot = dot.getColor(), oldLine = line.getColor(), oldShade = shade.getColor();
        r.set(left, top, left + rw, top + rh);
        shade.setColor(KxUi.alpha(colors[1], 0.92f));
        c.drawRoundRect(r, 5f * density, 5f * density, shade);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Math.max(1f, density));
        line.setColor(KxUi.alpha(colors[6], 0.9f));
        c.drawRoundRect(r, 5f * density, 5f * density, line);
        float l = left + pad, t = top + pad, rr = left + rw - pad, b = top + rh - pad;
        c.drawRect(l, t, rr, b, line);
        c.drawLine((l + rr) * 0.5f, t, (l + rr) * 0.5f, b, line);
        c.drawCircle((l + rr) * 0.5f, (t + b) * 0.5f, Math.min(rw, rh) * 0.11f, line);
        line.setStyle(Paint.Style.FILL);
        for (int i = 0; i < PlayMatch.N; i++) {
            float px = l + clamp(game.x[i] / PlayMatch.LEN, 0f, 1f) * (rr - l);
            float py = t + clamp(game.y[i] / PlayMatch.WID, 0f, 1f) * (b - t);
            dot.setColor(i < 11 ? colors[4] : colors[5]);
            c.drawCircle(px, py, Math.max(1.8f * density, rw * 0.018f), dot);
        }
        float bx = l + clamp(game.bx / PlayMatch.LEN, 0f, 1f) * (rr - l);
        float by = t + clamp(game.by / PlayMatch.WID, 0f, 1f) * (b - t);
        dot.setColor(colors[2]);
        c.drawCircle(bx, by, Math.max(2f * density, rw * 0.023f), dot);
        dot.setColor(oldDot);
        line.setColor(oldLine);
        shade.setColor(oldShade);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private void drawHud(Canvas c) {
        if (spectator) {
            drawSpectatorHud(c);
            return;
        }
        int w = getWidth();
        float pl = w < getHeight() ? w * 0.03f : w * 0.2f, pr = w - pl;
        r.set(pl, hudH * 0.1f, pr, hudH * 0.92f);
        c.drawRoundRect(r, hudH * 0.2f, hudH * 0.2f, shade);
        int hg = mineIsHome ? game.score[0] : game.score[1], ag = mineIsHome ? game.score[1] : game.score[0];
        hud.setTextAlign(Paint.Align.CENTER);
        float keep = hud.getTextSize();
        c.drawText(hg + "  -  " + ag, w / 2f, hudH * 0.64f, hud);
        hud.setTextSize(keep * 0.72f);
        float nameMax = w / 2f - keep * 2.2f - pl - w * 0.01f;
        hud.setTextAlign(Paint.Align.RIGHT);
        c.drawText(LiveMatchView.fit(hud, homeName, nameMax), w / 2f - keep * 2.2f, hudH * 0.62f, hud);
        hud.setTextAlign(Paint.Align.LEFT);
        c.drawText(LiveMatchView.fit(hud, awayName, nameMax), w / 2f + keep * 2.2f, hudH * 0.62f, hud);
        hud.setTextAlign(Paint.Align.RIGHT);
        c.drawText(game.finished ? "FT" : game.minute() + "'", pr - w * 0.02f, hudH * 0.88f, hud);
        if (tacticLabel == null) tacticLabel = game.tactics.formation + " · " + Lang.t(game.tactics.style);
        hud.setTextAlign(Paint.Align.LEFT);
        c.drawText(tacticLabel + (game.subsMade > 0 ? "  ⇄" + game.subsMade : ""), pl + w * 0.02f, hudH * 0.88f, hud);
        if (game.event != null && game.clock - game.eventAt < 2.5f) {
            if (game.event != shownRaw) { shownRaw = game.event; shown = Lang.t(game.event); }
            hud.setTextAlign(Paint.Align.CENTER);
            r.set(w * 0.25f, hudH * 1.1f, w * 0.75f, hudH * 1.7f);
            c.drawRoundRect(r, hudH * 0.15f, hudH * 0.15f, shade);
            LiveMatchView.shrinkToFit(hud, shown, r.width() * 0.92f, 10f);
            c.drawText(shown, w / 2f, hudH * 1.52f, hud);
        }
        hud.setTextSize(keep);
    }

    private void drawControls(Canvas c) {
        if (stickId >= 0) {
            ctl.setColor(0x33FFFFFF);
            c.drawCircle(stickCx, stickCy, btnR * 1.5f, ctl);
            ctl.setColor(0x88FFFFFF);
            c.drawCircle(stickCx + stickX * btnR * 1.5f, stickCy + stickY * btnR * 1.5f, btnR * 0.6f, ctl);
        } else {
            ctl.setColor(0x22FFFFFF);
            c.drawCircle(btnR * 2.2f, getHeight() - btnR * 2.2f, btnR * 1.5f, ctl);
        }
        boolean attack = game.owner < 11; // lawan pegang bola → tombol bertahan
        button(c, btnShootX, btnShootY, btnR, attack ? "TEMBAK" : "TEKEL", 0x99E53935);
        button(c, btnPassX, btnPassY, btnR * 0.82f, attack ? "OPER" : "GANTI", 0x991E88E5);
        button(c, btnSwX, btnSwY, btnR * 0.72f, "LARI", inputSprint ? 0xCCFFB300 : 0x66FFB300);
    }

    private final java.util.HashMap<String, String> btnText = new java.util.HashMap<>();

    private void button(Canvas c, float x, float y, float rr, String label, int color) {
        ctl.setColor(color);
        c.drawCircle(x, y, rr, ctl);
        ctl.setColor(Color.WHITE);
        String t = btnText.get(label);
        if (t == null) { t = Lang.t(label); btnText.put(label, t); }
        c.drawText(t, x, y + ctl.getTextSize() * 0.35f, ctl);
    }

    private boolean inputSprint;
    private int sprintId = -1;

    private boolean hit(float x, float y, float cx, float cy, float rr) {
        float dx = x - cx, dy = y - cy;
        return dx * dx + dy * dy <= rr * rr * 1.3f;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (spectator) return true;
        gamepadMode = false;
        int act = e.getActionMasked();
        int idx = e.getActionIndex();
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
            float x = e.getX(idx), y = e.getY(idx);
            int id = e.getPointerId(idx);
            if (hit(x, y, btnShootX, btnShootY, btnR)) game.pressShoot();
            else if (hit(x, y, btnPassX, btnPassY, btnR * 0.82f)) {
                if (game.owner == game.controlled) game.pressPass(); else game.pressSwitch();
            } else if (hit(x, y, btnSwX, btnSwY, btnR * 0.72f)) { sprintId = id; inputSprint = true; game.inSprint = true; }
            else if (x < getWidth() * 0.5f && stickId < 0) { stickId = id; stickCx = x; stickCy = y; stickX = stickY = 0; }
        } else if (act == MotionEvent.ACTION_MOVE) {
            for (int i = 0; i < e.getPointerCount(); i++) {
                if (e.getPointerId(i) != stickId) continue;
                float dx = (e.getX(i) - stickCx) / (btnR * 1.5f), dy = (e.getY(i) - stickCy) / (btnR * 1.5f);
                float m = (float) Math.sqrt(dx * dx + dy * dy);
                if (m > 1f) { dx /= m; dy /= m; }
                stickX = dx;
                stickY = dy;
                game.setStick(dx, dy);
            }
        } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_POINTER_UP || act == MotionEvent.ACTION_CANCEL) {
            int id = act == MotionEvent.ACTION_CANCEL ? -2 : e.getPointerId(idx);
            if (id == stickId || id == -2) { stickId = -1; stickX = stickY = 0; game.setStick(0, 0); }
            if (id == sprintId || id == -2) { sprintId = -1; inputSprint = false; game.inSprint = false; }
        }
        invalidate();
        return true;
    }

    // ------------------------------------------------------------------ gamepad

    private float padX, padY, hatX, hatY;

    @Override public boolean onGenericMotionEvent(MotionEvent e) {
        if (spectator) return true;
        if ((e.getSource() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK && e.getAction() == MotionEvent.ACTION_MOVE) {
            gamepadMode = true;
            padX = dead(e.getAxisValue(MotionEvent.AXIS_X));
            padY = dead(e.getAxisValue(MotionEvent.AXIS_Y));
            hatX = e.getAxisValue(MotionEvent.AXIS_HAT_X);
            hatY = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
            game.setStick(padX != 0 || padY != 0 ? padX : hatX, padX != 0 || padY != 0 ? padY : hatY);
            return true;
        }
        return super.onGenericMotionEvent(e);
    }

    static float dead(float v) { return Math.abs(v) < 0.18f ? 0f : v; }

    private boolean up, down, left, right;

    private void dpad() {
        game.setStick((right ? 1 : 0) - (left ? 1 : 0), (down ? 1 : 0) - (up ? 1 : 0));
    }

    /** Dipanggil dari dialog untuk ACTION_DOWN dan ACTION_UP. */
    boolean key(int code, boolean isDown) {
        if (spectator) {
            if (code == KeyEvent.KEYCODE_BUTTON_START && isDown) { togglePause(); return true; }
            return false;
        }
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: gamepadMode = true; up = isDown; dpad(); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: gamepadMode = true; down = isDown; dpad(); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: gamepadMode = true; left = isDown; dpad(); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: gamepadMode = true; right = isDown; dpad(); return true;
            case KeyEvent.KEYCODE_BUTTON_R1: gamepadMode = true; game.inSprint = isDown; return true;
            default: break;
        }
        if (!isDown) return false;
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_A:
                gamepadMode = true;
                if (game.owner == game.controlled) game.pressPass(); else game.pressSwitch();
                return true;
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_BUTTON_X:
                gamepadMode = true;
                game.pressShoot();
                return true;
            case KeyEvent.KEYCODE_BUTTON_L1:
                gamepadMode = true;
                game.pressSwitch();
                return true;
            case KeyEvent.KEYCODE_BUTTON_START:
                togglePause();
                return true;
            default:
                return false;
        }
    }

    static float clamp(float v, float lo, float hi) { return lo > hi ? (lo + hi) / 2 : v < lo ? lo : v > hi ? hi : v; }

    // ------------------------------------------------------------------ dialog

    /** Spectator-only AI match: no joystick, no pass/shoot/switch buttons, only pause/speed/skip. */
    public static Dialog showSpectator(final Activity a, final AIMatchSimulation simulation,
            String homeName, String awayName, boolean mineIsHome, final Callback cb) {
        return showSpectator(a, simulation, homeName, awayName, mineIsHome, -1L, -1L, cb);
    }

    public static Dialog showSpectator(final Activity a, final AIMatchSimulation simulation,
            String homeName, String awayName, boolean mineIsHome, long homeClubId, long awayClubId,
            final Callback cb) {
        if (simulation == null) throw new IllegalArgumentException("Simulasi AI diperlukan.");
        return showInternal(a, simulation.renderState(), homeName, awayName,
                mineIsHome, homeClubId, awayClubId, true, cb);
    }

    public static Dialog show(final Activity a, final PlayMatch game, String homeName, String awayName, boolean mineIsHome,
                              final Callback cb) {
        return showInternal(a, game, homeName, awayName, mineIsHome, -1L, -1L, false, cb);
    }

    private static Dialog showInternal(final Activity a, final PlayMatch game, String homeName, String awayName,
            boolean mineIsHome, long homeClubId, long awayClubId, boolean spectator, final Callback cb) {
        final Dialog d = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        final boolean[] done = {false};
        final Callback once = new Callback() {
            @Override public void finished(PlayMatch g) {
                if (done[0]) return;
                done[0] = true;
                if (d.isShowing()) d.dismiss();
                cb.finished(g);
            }

            @Override public void quit(PlayMatch g) {
                if (done[0]) return;
                done[0] = true;
                if (d.isShowing()) d.dismiss();
                cb.quit(g);
            }
        };
        final PlayMatchView v = new PlayMatchView(a, game, homeName, awayName, mineIsHome, spectator, once);
        v.setClubIds(homeClubId, awayClubId);
        FrameLayout root = new FrameLayout(a);
        if (spectator) {
            FilamentMatchSceneView scene = new FilamentMatchSceneView(a);
            root.addView(scene, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            v.setSpectatorScene(scene);
        }
        root.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        final Button pause = KxUi.overlayButton(new Button(a));
        pause.setText(Lang.t("Jeda"));
        final Button exit = KxUi.overlayButton(new Button(a));
        exit.setText(Lang.t("Keluar"));
        final Button speed = spectator ? KxUi.overlayButton(new Button(a)) : null;
        final Button camera = spectator ? KxUi.overlayButton(new Button(a)) : null;
        final Button skip = spectator ? KxUi.overlayButton(new Button(a)) : null;
        if (spectator) {
            speed.setText(v.speedLabel());
            camera.setText(Lang.t("Kamera"));
            skip.setText(Lang.t("Skip Match"));
        }
        final Runnable askQuit = () -> {
            if (!v.isPaused()) v.togglePause();
            pause.setText(Lang.t("Lanjut"));
            new KxDialog(a)
                    .setTitle(Lang.t("Keluar dari laga?"))
                    .setMessage(Lang.t(spectator
                            ? "Simulasi akan diselesaikan oleh AI dan hasil akhirnya disimpan."
                            : "Hasil laga ini akan dihitung KeeyX."))
                    .setPositiveButton(Lang.t(spectator ? "Skip Match" : "Keluar"),
                            (x, w) -> {
                                if (spectator) { v.skipToEnd(); once.finished(game); }
                                else once.quit(game);
                            })
                    .setNegativeButton(Lang.t("Lanjut main"), null)
                    .show();
        };
        pause.setOnClickListener(x -> { v.togglePause(); pause.setText(Lang.t(v.isPaused() ? "Lanjut" : "Jeda")); });
        if (spectator) {
            speed.setOnClickListener(x -> { v.cycleSpeed(); speed.setText(v.speedLabel()); });
            camera.setOnClickListener(x -> showCameraSettings(a, v.spectatorScene));
            skip.setOnClickListener(x -> v.skipToEnd());
        }
        exit.setOnClickListener(x -> askQuit.run());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.setMargins(dp(a, 8), dp(a, 8), 0, 0);
        bar.addView(pause, blp);
        if (spectator) {
            bar.addView(speed, blp);
            bar.addView(camera, blp);
            bar.addView(skip, blp);
        }
        bar.addView(exit, blp);
        android.widget.HorizontalScrollView barScroll = new android.widget.HorizontalScrollView(a);
        barScroll.setHorizontalScrollBarEnabled(false);
        barScroll.setFillViewport(false);
        barScroll.addView(bar, new android.widget.HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        root.addView(barScroll, lp);
        root.setKeepScreenOn(true); // layar tetap menyala selama laga
        d.setContentView(root);
        d.setOnKeyListener((dlg, code, e) -> {
            boolean isDown = e.getAction() == KeyEvent.ACTION_DOWN;
            if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_BUTTON_SELECT) {
                if (isDown) askQuit.run();
                return true;
            }
            boolean h = v.key(code, isDown);
            pause.setText(Lang.t(v.isPaused() ? "Lanjut" : "Jeda"));
            return h;
        });
        d.setCancelable(false);
        d.show();
        v.requestFocus();
        return d;
    }


    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /** Camera controls are available during the AI spectator match and persist between fixtures. */
    private static void showCameraSettings(Activity activity, FilamentMatchSceneView scene) {
        if (scene == null) return;
        android.content.SharedPreferences prefs = activity.getSharedPreferences(
                FilamentMatchSceneView.CAMERA_PREFS, Context.MODE_PRIVATE);
        int angle = prefs.getInt("angle", MatchCameraRig.DEFAULT_ANGLE_DEGREES);
        int distance = prefs.getInt("distance", MatchCameraRig.DEFAULT_DISTANCE);
        int fov = prefs.getInt("fov", MatchCameraRig.DEFAULT_FOV_DEGREES);
        boolean follow = prefs.getBoolean("follow_ball", true);
        boolean adaptiveZoom = prefs.getBoolean("adaptive_zoom", true);

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18f * activity.getResources().getDisplayMetrics().density);
        content.setPadding(pad, pad / 2, pad, 0);

        final int[] values = {angle, distance, fov};
        TextView[] labels = new TextView[3];
        SeekBar[] sliders = new SeekBar[3];
        String[] names = {"Sudut kamera", "Jarak kamera", "Bidang pandang"};
        int[] minimums = {MatchCameraRig.MIN_ANGLE_DEGREES, MatchCameraRig.MIN_DISTANCE,
                MatchCameraRig.MIN_FOV_DEGREES};
        int[] maximums = {MatchCameraRig.MAX_ANGLE_DEGREES, MatchCameraRig.MAX_DISTANCE,
                MatchCameraRig.MAX_FOV_DEGREES};
        for (int i = 0; i < 3; i++) {
            final int index = i;
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView name = new TextView(activity);
            name.setText(Lang.t(names[i]));
            name.setTextSize(14f);
            row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            labels[i] = new TextView(activity);
            labels[i].setText(values[i] + (i == 1 ? " m" : "°"));
            labels[i].setTextSize(14f);
            row.addView(labels[i]);
            content.addView(row);
            sliders[i] = new SeekBar(activity);
            sliders[i].setMax(maximums[i] - minimums[i]);
            sliders[i].setProgress(values[i] - minimums[i]);
            content.addView(sliders[i]);
            sliders[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    values[index] = minimums[index] + progress;
                    labels[index].setText(values[index] + (index == 1 ? " m" : "°"));
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) { }
                @Override public void onStopTrackingTouch(SeekBar seekBar) { }
            });
        }
        CheckBox followBox = new CheckBox(activity);
        followBox.setText(Lang.t("Ikuti pergerakan bola"));
        followBox.setChecked(follow);
        content.addView(followBox);
        CheckBox zoomBox = new CheckBox(activity);
        zoomBox.setText(Lang.t("Zoom otomatis di area gawang"));
        zoomBox.setChecked(adaptiveZoom);
        content.addView(zoomBox);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(Lang.t("Pengaturan Kamera"))
                .setView(content)
                .setPositiveButton(Lang.t("Terapkan"), (d, which) -> {
                    prefs.edit().putInt("angle", values[0]).putInt("distance", values[1])
                            .putInt("fov", values[2])
                            .putBoolean("follow_ball", followBox.isChecked())
                            .putBoolean("adaptive_zoom", zoomBox.isChecked()).apply();
                    scene.applyCameraSettings(values[0], values[1], values[2],
                            followBox.isChecked(), zoomBox.isChecked());
                })
                .setNeutralButton(Lang.t("Reset"), (d, which) -> {
                    prefs.edit().clear().apply();
                    scene.applyCameraSettings(MatchCameraRig.DEFAULT_ANGLE_DEGREES,
                            MatchCameraRig.DEFAULT_DISTANCE, MatchCameraRig.DEFAULT_FOV_DEGREES,
                            true, true);
                })
                .setNegativeButton(Lang.t("Batal"), null)
                .create();
        dialog.show();
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); KxJank.acquire(getContext()); }

    @Override protected void onDetachedFromWindow() {
        commentary.release();
        KxJank.release();
        super.onDetachedFromWindow();
    }
}
