package com.keey.x;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

/** Menyimpan pilihan taktik pemain (per perangkat) dan membentuk {@link Tactics} dengan bonus manajer. */
public final class TacticsStore {
    private static final String PREFS = "kx_tactics";

    private TacticsStore() { }

    public static String formation(Context c) { return prefs(c).getString("formation", Tactics.DEFAULT_FORMATION); }

    public static String style(Context c) { return prefs(c).getString("style", Tactics.DEFAULT_STYLE); }

    public static void set(Context c, String formation, String style) {
        prefs(c).edit().putString("formation", formation).putString("style", style).apply();
    }

    /** Rata-rata kemampuan manajer pada save (0 bila tidak ada). */
    public static double coachRating(NativeCareerRepository repo) {
        try {
            JSONObject attrs = repo.coach().optJSONObject("attributes");
            if (attrs == null) return 0;
            double sum = 0;
            int n = 0;
            java.util.Iterator<String> it = attrs.keys();
            while (it.hasNext()) { sum += attrs.optInt(it.next()); n++; }
            return n == 0 ? 0 : sum / n;
        } catch (Exception e) { return 0; }
    }

    // ------------------------------------------------------------------ rencana pergantian

    /** Pergantian mentah: {menit, kartuKeluar, kartuMasuk}. */
    public static java.util.List<String[]> rawSubs(Context c) {
        java.util.List<String[]> out = new java.util.ArrayList<>();
        try {
            org.json.JSONArray a = new org.json.JSONArray(prefs(c).getString("subs", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null) out.add(new String[]{String.valueOf(o.optInt("m", 60)), o.optString("out"), o.optString("in")});
            }
        } catch (Exception ignored) { }
        return out;
    }

    public static void setRawSubs(Context c, java.util.List<String[]> subs) {
        org.json.JSONArray a = new org.json.JSONArray();
        try {
            for (String[] s : subs) a.put(new JSONObject().put("m", Integer.parseInt(s[0])).put("out", s[1]).put("in", s[2]));
        } catch (Exception ignored) { }
        prefs(c).edit().putString("subs", a.toString()).apply();
    }

    /** Taktik + rencana pergantian yang valid terhadap susunan saat ini (pergantian yang tak valid dibuang). */
    public static Tactics current(Context c, NativeCareerRepository repo) {
        Tactics t = new Tactics(formation(c), style(c), coachRating(repo));
        try {
            java.util.List<MatchEngine.Player> xi = new java.util.ArrayList<>();
            java.util.Map<String, MatchEngine.Player> bench = new java.util.LinkedHashMap<>();
            for (int i : MatchDay.xiIndexes(repo)) xi.add(MatchDay.enginePlayer(repo, i));
            for (int i : MatchDay.benchIndexes(repo)) {
                MatchEngine.Player p = MatchDay.enginePlayer(repo, i);
                bench.put(p.key, p);
            }
            java.util.Set<String> xiKeys = new java.util.HashSet<>();
            for (MatchEngine.Player p : xi) xiKeys.add(p.key);
            java.util.List<Stamina.Sub> plan = new java.util.ArrayList<>();
            java.util.Set<String> usedOut = new java.util.HashSet<>(), usedIn = new java.util.HashSet<>();
            for (String[] s : rawSubs(c)) {
                if (plan.size() >= Stamina.MAX_SUBS) break;
                String out = "c" + s[1], in = "c" + s[2];
                MatchEngine.Player inP = bench.get(in);
                if (!xiKeys.contains(out) || inP == null || usedOut.contains(out) || usedIn.contains(in)) continue;
                usedOut.add(out);
                usedIn.add(in);
                plan.add(new Stamina.Sub(Integer.parseInt(s[0]), out, inP));
            }
            java.util.List<MatchEngine.Player> benchList = new java.util.ArrayList<>(bench.values());
            t.withPlan(Stamina.fitness(xi, benchList, plan, t.drain()), plan);
        } catch (Exception ignored) { }
        return t;
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
}
