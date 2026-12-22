package com.keey.x;

/**
 * Statistik satu laga (murni Java). Indeks pemain 0..10 = tim 0 (tuan rumah / timmu), 11..21 = tim 1.
 * Dipakai LiveMatchSim (tonton/lewati) dan PlayMatch (main sendiri).
 */
public final class MatchStats {
    public static final int N = 22;
    public final int[] possession = new int[2], shots = new int[2], onTarget = new int[2], passes = new int[2],
            passesDone = new int[2], tackles = new int[2], saves = new int[2], corners = new int[2], goals = new int[2];
    public final int[] pGoals = new int[N], pAssists = new int[N], pPasses = new int[N], pPassesDone = new int[N],
            pShots = new int[N], pOnTarget = new int[N], pTackles = new int[N], pSaves = new int[N], pLost = new int[N];
    public final boolean[] keeper = new boolean[N];
    /** Slot rating is hidden after substitution because slot counters include two identities. */
    public final boolean[] ratingReliable = new boolean[N];

    public MatchStats() {
        java.util.Arrays.fill(ratingReliable, true);
    }

    static int team(int i) { return i < 11 ? 0 : 1; }

    public boolean hasPlayerEvidence(int i) {
        if (i < 0 || i >= N || !ratingReliable[i]) return false;
        return pGoals[i] + pAssists[i] + pPasses[i] + pPassesDone[i]
                + pShots[i] + pOnTarget[i] + pTackles[i] + pSaves[i] + pLost[i] > 0;
    }

    public void tick(int team) { if (team == 0 || team == 1) possession[team]++; }

    public void pass(int from) { if (from < 0) return; passes[team(from)]++; pPasses[from]++; }

    public void passDone(int from) { if (from < 0) return; passesDone[team(from)]++; pPassesDone[from]++; }

    public void shot(int by, boolean target) {
        if (by < 0) return;
        shots[team(by)]++;
        pShots[by]++;
        if (target) { onTarget[team(by)]++; pOnTarget[by]++; }
    }

    public void save(int gk) { if (gk < 0) return; saves[team(gk)]++; pSaves[gk]++; }

    public void tackle(int by, int victim) {
        if (by >= 0) { tackles[team(by)]++; pTackles[by]++; }
        if (victim >= 0) pLost[victim]++;
    }

    public void corner(int team) { if (team == 0 || team == 1) corners[team]++; }

    public void goal(int scorer, int assist, int team) {
        goals[team]++;
        if (scorer >= 0) pGoals[scorer]++;
        if (assist >= 0) pAssists[assist]++;
    }

    public int possessionPct(int team) {
        int t = possession[0] + possession[1];
        return t == 0 ? 50 : Math.round(possession[team] * 100f / t);
    }

    public int passPct(int team) { return passes[team] == 0 ? 0 : Math.round(passesDone[team] * 100f / passes[team]); }

    /** Rating 3,0–10,0 (satu desimal). */
    public float rating(int i) {
        int t = team(i), conceded = goals[1 - t];
        boolean won = goals[t] > goals[1 - t], lost = goals[t] < goals[1 - t];
        double r = 6.0;
        r += pGoals[i] * 1.0 + pAssists[i] * 0.6;
        if (pPasses[i] >= 5) r += (pPassesDone[i] / (double) pPasses[i] - 0.8) * 2.5;
        r += Math.min(pPassesDone[i], 50) * 0.012;
        r += pOnTarget[i] * 0.15 + (pShots[i] - pOnTarget[i]) * -0.05;
        r += Math.min(1.0, pTackles[i] * 0.12) - Math.min(0.5, pLost[i] * 0.04);
        if (keeper[i]) r += Math.min(2.0, pSaves[i] * 0.25) - conceded * 0.35 + (conceded == 0 ? 0.6 : 0);
        else if (conceded == 0) r += 0.25;
        r += won ? 0.3 : lost ? -0.3 : 0;
        r = Math.max(3.0, Math.min(10.0, r));
        return Math.round(r * 10) / 10f;
    }

    /** Pemain terbaik laga (dari kedua tim). */
    public int manOfTheMatch() {
        int best = -1;
        float br = -1;
        boolean tied = false;
        int winningTeam = goals[0] == goals[1] ? -1 : (goals[0] > goals[1] ? 0 : 1);
        for (int i = 0; i < N; i++) {
            if (!hasPlayerEvidence(i)) continue;
            float r = rating(i) + (winningTeam >= 0 && team(i) == winningTeam ? 0.05f : 0f);
            if (r > br + 0.0001f) { br = r; best = i; tied = false; }
            else if (Math.abs(r - br) <= 0.0001f) tied = true;
        }
        // Do not invent a standout player when the best evidence is tied.
        return tied ? -1 : best;
    }
}
