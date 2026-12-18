package com.keey.x;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Ringkasan pencetak gol satu laga (logika murni, bisa dites). Tiap gol = {nama, assist atau ""}. */
final class GoalSummary {
    private GoalSummary() { }

    /**
     * Satu baris per pencetak, urutan kemunculan pertama: "Nama", "Nama ×2", dan bila ada assist
     * " · assist: A, B" (nama assist unik, urutan kemunculan). Gol tanpa nama dilewati.
     */
    static List<String> lines(List<String[]> goals) {
        Map<String, Integer> count = new LinkedHashMap<>();
        Map<String, Set<String>> assists = new LinkedHashMap<>();
        for (String[] g : goals) {
            if (g == null || g.length == 0 || g[0] == null || g[0].isEmpty()) continue;
            String name = g[0];
            Integer c = count.get(name);
            count.put(name, c == null ? 1 : c + 1);
            Set<String> as = assists.get(name);
            if (as == null) { as = new LinkedHashSet<>(); assists.put(name, as); }
            if (g.length > 1 && g[1] != null && !g[1].isEmpty()) as.add(g[1]);
        }
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Integer> e : count.entrySet()) {
            StringBuilder sb = new StringBuilder(e.getKey());
            if (e.getValue() > 1) sb.append(" \u00d7").append(e.getValue());
            Set<String> as = assists.get(e.getKey());
            if (!as.isEmpty()) sb.append(" \u00b7 assist: ").append(String.join(", ", as));
            out.add(sb.toString());
        }
        return out;
    }

    /** Jumlah gol bernama (yang dihitung untuk dibandingkan dengan skor). */
    static int namedGoals(List<String[]> goals) {
        int n = 0;
        for (String[] g : goals) if (g != null && g.length > 0 && g[0] != null && !g[0].isEmpty()) n++;
        return n;
    }
}
