package com.keey.x;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Menyaring hasil PesdbParser menjadi isian yang BOLEH diterapkan ke editor: hanya skill/gaya/negara
 * yang dikenal game, ukuran dalam rentang valid. Yang dilewati dicatat supaya bisa dilaporkan.
 * ID kartu PESDB disimpan sebagai identitas provider terpisah; ID internal gameplayer pada save tetap dipertahankan. Java murni.
 */
public final class PesdbPlan {
    public final PesdbParser.Result r;
    public final List<String> skills = new ArrayList<>();
    public final List<String> skippedSkills = new ArrayList<>();
    public Integer natId;
    public String natSkipped;
    public Integer attackStyle, defenceStyle;
    public Integer height, weight;
    /** kode posisi -> 0 buruk, 1 bisa, 2 alami; null bila halaman tak memuat daftar posisi. */
    public Map<String, Integer> fits;

    private PesdbPlan(PesdbParser.Result r) { this.r = r; }

    public static PesdbPlan build(PesdbParser.Result r, Set<String> knownSkills,
                                  Set<Integer> attackStyles, Set<Integer> defenceStyles, Set<Integer> nations) {
        PesdbPlan p = new PesdbPlan(r);
        for (String raw : r.skills) {
            String k = GameData.canonicalSkill(raw);
            if (knownSkills.contains(k)) { if (!p.skills.contains(k)) p.skills.add(k); }
            else p.skippedSkills.add(raw);
        }
        if (r.nat != null) {
            if (nations.contains(r.nat)) p.natId = r.nat;
            else p.natSkipped = r.country.isEmpty() ? String.valueOf(r.nat) : r.country;
        }
        if (r.ps1 > 0 && attackStyles.contains(r.ps1)) p.attackStyle = r.ps1;
        if (r.ps2 > 0 && defenceStyles.contains(r.ps2)) p.defenceStyle = r.ps2;
        try {
            int h = Integer.parseInt(r.height);
            if (h >= 100 && h <= 230) p.height = h;
        } catch (NumberFormatException ignored) { }
        try {
            int w = Integer.parseInt(r.weight);
            if (w >= 40 && w <= 150) p.weight = w;
        } catch (NumberFormatException ignored) { }
        if (r.pos != null && r.secondary != null) {
            p.fits = new LinkedHashMap<>();
            String main = r.mainPos();
            for (String code : PesdbTables.POS) {
                if (code.equals(main)) continue;
                Integer lv = r.posLv == null ? null : r.posLv.get(code);
                p.fits.put(code, lv != null ? lv : (r.secondary.contains(code) ? 2 : 0));
            }
        }
        return p;
    }

    /** Ada sesuatu yang bisa diisi? Bila tidak, halaman kemungkinan bukan halaman pemain. */
    public boolean hasData() {
        return !r.name.isEmpty() && r.card != null && r.card.matches("\\d{4,18}")
                && (r.pos != null || !skills.isEmpty() || !r.attrs.isEmpty()
                || attackStyle != null || defenceStyle != null || height != null);
    }

    public String summary() {
        StringBuilder s = new StringBuilder(r.name.isEmpty() ? "(tanpa nama)" : r.name);
        if (r.mainPos() != null) s.append(" · ").append(r.mainPos());
        if (r.ovr != null) s.append(" · OVR ").append(r.ovr);
        s.append("\n").append(r.attrs.size()).append(" atribut, ").append(skills.size()).append(" skill");
        if (fits != null) s.append(", posisi tambahan");
        if (!skippedSkills.isEmpty()) s.append("\nSkill dilewati (belum didukung editor): ").append(String.join(", ", skippedSkills));
        if (natSkipped != null) s.append("\nNegara tidak ada di daftar game: ").append(natSkipped);
        return s.toString();
    }
}
