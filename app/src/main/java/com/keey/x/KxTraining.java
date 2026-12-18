package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Latihan Master League: rencana mingguan (5 hari latihan + laga + libur), fokus tim, dan latihan individu.
 * Disimpan di meta iml_training_v1 (format save asli: plan.days, plan.focus, plan.individual, points).
 * Setiap pekan dimainkan, poin latihan individu bertambah; tiap 100 poin atribut fokus naik +1 dan dicatat
 * di iml_growth_v1.events (tampil di Catatan perkembangan). Java murni.
 */
public final class KxTraining {
    private KxTraining() { }

    public static final String[] DAYS = {"rest", "recovery", "normal", "intense"};
    public static final String[] FOCUS = {"attack", "defense", "stamina"};
    static final int[][] FOCUS_ATTRS = {
            {14, 17, 18, 19, 20, 21, 22, 23, 27, 28, 37},
            {15, 24, 25, 26},
            {34, 35, 36, 38, 39, 40}};
    /** Atribut yang bisa dipilih untuk latihan individu. */
    public static final int[] TRAINABLE = {14, 17, 18, 19, 20, 21, 22, 23, 27, 28, 37, 15, 24, 25, 26, 34, 38, 36, 35, 39, 40, 16, 29, 30, 31, 32};
    public static final int NATURAL_CAP = 99;

    public static int load(String d) {
        if (d == null) return 0;
        switch (d) {
            case "intense": case "hard": case "high": return 3;
            case "normal": return 2;
            case "recovery": return 1;
            default: return 0;
        }
    }

    public static String next(String d) {
        if ("high".equals(d) || "hard".equals(d)) d = "intense";
        for (int i = 0; i < DAYS.length; i++) if (DAYS[i].equals(d)) return DAYS[(i + 1) % DAYS.length];
        return "normal";
    }

    /** Meta latihan (dibuat bila belum ada). */
    public static JSONObject root(NativeCareerRepository repo) throws JSONException {
        JSONObject t = repo.metaObject("iml_training_v1");
        if (t == null) throw new JSONException("Data latihan tidak ada di save");
        JSONObject plan = t.optJSONObject("plan");
        if (plan == null) { plan = new JSONObject(); t.put("plan", plan); }
        JSONArray days = plan.optJSONArray("days");
        if (days == null || days.length() < 5) {
            days = new JSONArray();
            for (int i = 0; i < 5; i++) days.put("normal");
            plan.put("days", days);
        }
        if (!plan.has("focus")) plan.put("focus", "attack");
        if (plan.optJSONObject("individual") == null) plan.put("individual", new JSONObject());
        if (t.optJSONObject("points") == null) t.put("points", new JSONObject());
        return t;
    }

    public static void commit(NativeCareerRepository repo) throws JSONException {
        repo.commitMeta("iml_training_v1");
    }

    /** Total muatan 5 hari (0–15), pekan normal = 10. */
    public static int weekLoad(JSONObject plan) {
        JSONArray d = plan.optJSONArray("days");
        int s = 0;
        for (int i = 0; d != null && i < Math.min(5, d.length()); i++) s += load(d.optString(i));
        return s;
    }

    static int focusIndex(String f) {
        if ("defense".equals(f) || "defence".equals(f)) return 1;
        if ("stamina".equals(f)) return 2;
        return 0;
    }

    static boolean inFocus(String focus, int attr) {
        for (int a : FOCUS_ATTRS[focusIndex(focus)]) if (a == attr) return true;
        return false;
    }

    /** Poin latihan per pekan untuk satu pemain. */
    public static double weeklyPoints(int load, int age, int ca, int pa, boolean focus) {
        double ageMul = age <= 21 ? 1.5 : age <= 25 ? 1.2 : age <= 29 ? 0.9 : age <= 32 ? 0.5 : 0.25;
        double potMul = pa > 0 && ca >= pa ? 0.35 : 1.0;
        return 14.0 * (load / 10.0) * ageMul * potMul * (focus ? 1.25 : 1.0);
    }

    /** Terapkan satu pekan latihan. Mengembalikan daftar kenaikan "Nama: Atribut +1". */
    public static List<String> applyWeek(NativeCareerRepository repo, int season, int fixture) throws JSONException {
        List<String> out = new ArrayList<>();
        JSONObject t = repo.metaObject("iml_training_v1");
        if (t == null) return out;
        root(repo);
        JSONObject plan = t.getJSONObject("plan");
        JSONObject ind = plan.getJSONObject("individual");
        if (ind.length() == 0) return out;
        JSONObject pts = t.getJSONObject("points");
        int load = weekLoad(plan);
        String focus = plan.optString("focus", "attack");
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) idx.put(repo.cardAt(i), i);
        JSONObject g = repo.metaObject("iml_growth_v1");
        JSONArray ev = g == null ? null : g.optJSONArray("events");
        if (g != null && ev == null) { ev = new JSONArray(); g.put("events", ev); }
        Iterator<String> it = ind.keys();
        List<String> gone = new ArrayList<>();
        while (it.hasNext()) {
            String card = it.next();
            Integer i = idx.get(card);
            if (i == null) { gone.add(card); continue; }
            int attr = ind.optInt(card, -1);
            if (attr < 14 || attr > 40 || attr == 33) continue;
            JSONObject p = repo.player(i);
            JSONObject c = p.optJSONObject("_iml_ca");
            int ca = c == null ? 0 : c.optInt("ca", 0), pa = c == null ? 0 : c.optInt("pa", 0);
            double now = pts.optDouble(card, 0) + weeklyPoints(load, NativeCareerRepository.age(p), ca, pa, inFocus(focus, attr));
            int v = NativeCareerRepository.param(p, attr);
            if (now >= 100 && v < NATURAL_CAP) {
                now -= 100;
                NativeCareerRepository.applyAttribute(p, attr, v + 1);
                repo.writePlayerStats(i, p);
                out.add(repo.displayName(i) + ": " + GameData.abilityName(attr) + " +1");
                if (ev != null) {
                    JSONObject e = new JSONObject();
                    e.put("season", season).put("fixture", fixture).put("index", attr).put("delta", 1).put("reason", "training");
                    try { e.put("card", Long.parseLong(card)); } catch (NumberFormatException x) { e.put("card", card); }
                    ev.put(e);
                }
            } else if (v >= NATURAL_CAP) {
                now = Math.min(now, 99);
            }
            pts.put(card, Math.round(now * 10) / 10.0);
        }
        for (String c : gone) { ind.remove(c); pts.remove(c); }
        repo.commitMeta("iml_training_v1");
        if (g != null && !out.isEmpty()) repo.commitMeta("iml_growth_v1");
        return out;
    }
}
