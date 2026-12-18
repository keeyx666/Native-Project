package com.keey.x;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bagan kedalaman skuad: untuk tiap posisi, pemain yang bisa memainkannya, diurut dari yang paling cocok.
 * Logika murni (tanpa Android) supaya bisa dites. Urutan: kecocokan posisi (2 = alami/terdaftar,
 * 1 = bisa dimainkan) lebih dulu, lalu OVR. Tidak ada penalti OVR karangan untuk posisi "bisa dimainkan":
 * rumus penalti game tidak diketahui, jadi OVR ditampilkan apa adanya.
 */
final class SquadDepth {
    /** Urutan posisi di layar: serang, tengah, bertahan, kiper. */
    static final String[][] GROUPS = {
            {"Serang", "LWF", "CF", "SS", "RWF"},
            {"Tengah", "AMF", "LMF", "CMF", "RMF", "DMF"},
            {"Bertahan", "LB", "CB", "RB"},
            {"Kiper", "GK"}};

    /** Jumlah pemain alami minimum agar posisi dianggap aman. */
    static final int THIN_BELOW = 2;

    static final class Entry {
        final String card, name;
        final int ovr, slot;
        /** Kecocokan per posisi menurut urutan GameData.POS (0/1/2). */
        final int[] fit;
        Entry(String card, String name, int ovr, int slot, int[] fit) {
            this.card = card; this.name = name; this.ovr = ovr; this.slot = slot; this.fit = fit;
        }
        boolean starter() { return slot >= 0 && slot < 11; }
        int fitAt(String pos) {
            int i = GameData.positionId(pos);
            return i < 0 || i >= fit.length ? 0 : fit[i];
        }
    }

    static final class Line {
        final String pos;
        final List<Entry> natural = new ArrayList<>(), playable = new ArrayList<>();
        Line(String pos) { this.pos = pos; }
        List<Entry> all() {
            List<Entry> l = new ArrayList<>(natural);
            l.addAll(playable);
            return l;
        }
        boolean thin() { return natural.size() < THIN_BELOW; }
        /** Pemain starter di posisi ini menurut formasi? (hanya bila ada yang bermain di slot dengan peran ini) */
        Entry best() { return natural.isEmpty() ? (playable.isEmpty() ? null : playable.get(0)) : natural.get(0); }
    }

    static Map<String, Line> build(List<Entry> players) {
        Map<String, Line> out = new LinkedHashMap<>();
        for (String[] g : GROUPS) for (int i = 1; i < g.length; i++) out.put(g[i], new Line(g[i]));
        for (Line ln : out.values()) {
            for (Entry e : players) {
                int f = e.fitAt(ln.pos);
                if (f >= 2) ln.natural.add(e);
                else if (f == 1) ln.playable.add(e);
            }
            Collections.sort(ln.natural, BY_OVR);
            Collections.sort(ln.playable, BY_OVR);
        }
        return out;
    }

    private static final java.util.Comparator<Entry> BY_OVR = (x, y) -> y.ovr != x.ovr ? y.ovr - x.ovr : x.name.compareToIgnoreCase(y.name);

    /** Ringkasan: posisi yang kekurangan pemain alami. */
    static List<String> thinPositions(Map<String, Line> m) {
        List<String> r = new ArrayList<>();
        for (Line l : m.values()) if (l.thin()) r.add(l.pos);
        return r;
    }
}
