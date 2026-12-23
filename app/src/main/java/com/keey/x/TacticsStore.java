package com.keey.x;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

/** Menyimpan pilihan taktik pemain (per perangkat) dan membentuk {@link Tactics} dengan bonus manajer. */
public final class TacticsStore {
    private static final String PREFS = "kx_tactics";

    private TacticsStore() { }

    /**
     * Dua set taktik terpisah: Karier (laga liga, Lewati/Tonton/Main sendiri) dan Match Online (online & tanding
     * lokal). Set online memakai kunci berawalan "online_" dan nilai ASLI pemain (lihat {@link PlayerBase}).
     */
    private static String k(boolean online, String key) { return online ? "online_" + key : key; }

    public static String formation(Context c) { return formation(c, false); }

    public static String style(Context c) { return style(c, false); }

    public static String formation(Context c, boolean online) { return prefs(c).getString(k(online, "formation"), Tactics.DEFAULT_FORMATION); }

    public static String style(Context c, boolean online) { return prefs(c).getString(k(online, "style"), Tactics.DEFAULT_STYLE); }

    public static void set(Context c, String formation, String style) { set(c, formation, style, false); }

    public static void set(Context c, String formation, String style, boolean online) {
        // Simpan hanya pilihan yang dikenal; nilai kosong/asing kembali ke default aman.
        Tactics validated = new Tactics(formation, style, 0);
        prefs(c).edit()
                .putString(k(online, "formation"), validated.formation)
                .putString(k(online, "style"), validated.style)
                .apply();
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
    public static java.util.List<String[]> rawSubs(Context c) { return rawSubs(c, false); }

    public static java.util.List<String[]> rawSubs(Context c, boolean online) {
        java.util.List<String[]> out = new java.util.ArrayList<>();
        try {
            org.json.JSONArray a = new org.json.JSONArray(prefs(c).getString(k(online, "subs"), "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null) out.add(new String[]{String.valueOf(o.optInt("m", 60)), o.optString("out"), o.optString("in")});
            }
        } catch (Exception ignored) { }
        return out;
    }

    public static void setRawSubs(Context c, java.util.List<String[]> subs) { setRawSubs(c, subs, false); }

    public static void setRawSubs(Context c, java.util.List<String[]> subs, boolean online) {
        org.json.JSONArray a = new org.json.JSONArray();
        java.util.Set<String> usedOut = new java.util.HashSet<>();
        java.util.Set<String> usedIn = new java.util.HashSet<>();
        if (subs != null) for (String[] s : subs) {
            // Satu entri rusak tidak boleh membatalkan seluruh rencana pergantian.
            if (s == null || s.length < 3 || s[1] == null || s[2] == null
                    || s[1].trim().isEmpty() || s[2].trim().isEmpty()) continue;
            try {
                int minute = Integer.parseInt(s[0]);
                if (minute < 1 || minute > 90 || s[1].equals(s[2])
                        || usedOut.contains(s[1]) || usedIn.contains(s[2])
                        || a.length() >= Stamina.MAX_SUBS) continue;
                a.put(new JSONObject().put("m", minute).put("out", s[1]).put("in", s[2]));
                usedOut.add(s[1]);
                usedIn.add(s[2]);
            } catch (Exception ignored) { /* lewati entri invalid saja */ }
        }
        prefs(c).edit().putString(k(online, "subs"), a.toString()).apply();
    }

    /** Taktik + rencana pergantian yang valid terhadap susunan saat ini (pergantian yang tak valid dibuang). */
    public static Tactics current(Context c, NativeCareerRepository repo) { return current(c, repo, false); }

    /** online = true: taktik Match Online dengan nilai asli pemain (editan tidak dipakai). */
    public static Tactics current(Context c, NativeCareerRepository repo, boolean online) {
        Tactics t = new Tactics(formation(c, online), style(c, online), online ? 0 : coachRating(repo));
        try {
            java.util.List<MatchEngine.Player> xi = new java.util.ArrayList<>();
            java.util.Map<String, MatchEngine.Player> bench = new java.util.LinkedHashMap<>();
            for (int i : MatchDay.xiIndexes(repo)) xi.add(MatchDay.enginePlayer(repo, i, online));
            for (int i : MatchDay.benchIndexes(repo)) {
                MatchEngine.Player p = MatchDay.enginePlayer(repo, i, online);
                bench.put(p.key, p);
            }
            java.util.Set<String> xiKeys = new java.util.HashSet<>();
            for (MatchEngine.Player p : xi) xiKeys.add(p.key);
            java.util.List<Stamina.Sub> plan = new java.util.ArrayList<>();
            java.util.Set<String> usedOut = new java.util.HashSet<>(), usedIn = new java.util.HashSet<>();
            for (String[] s : rawSubs(c, online)) {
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
