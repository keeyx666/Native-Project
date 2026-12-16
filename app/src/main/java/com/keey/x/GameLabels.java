package com.keey.x;

import java.util.List;

/** Label, warna, dan format teks murni (tanpa keadaan) yang dulu ada di GameScreens. */
final class GameLabels {
    private GameLabels() {}

    static String msg(Exception e) {
        String m = e.getMessage();
        return m == null || m.isEmpty() ? e.getClass().getSimpleName() : m;
    }

    static String join(List<String> names, int max) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < Math.min(max, names.size()); i++) { if (i > 0) b.append(", "); b.append(names.get(i)); }
        if (names.size() > max) b.append(" +").append(names.size() - max);
        return b.toString();
    }

    static String styleLabel(String s) {
        switch (s) {
            case "vet": return "Mengandalkan veteran";
            case "star": return "Pemburu bintang";
            case "frugal": return "Hemat";
            case "youth": return "Pengembang pemuda";
            case "balanced": return "Seimbang";
            default: return s.isEmpty() ? "-" : s;
        }
    }

    static int gradeColor(String g) {
        switch (g) {
            case "A": return 0xFF2EC4B6;
            case "B": return 0xFF7BD23C;
            case "C": return 0xFFE0A21B;
            case "D": return 0xFFE8741F;
            case "E": return 0xFFE04848;
            default: return 0xFF9A9EA8;
        }
    }

    static String group(String pos) {
        if ("GK".equals(pos)) return "GK";
        if ("CB".equals(pos) || "LB".equals(pos) || "RB".equals(pos)) return "DF";
        if ("LWF".equals(pos) || "RWF".equals(pos) || "SS".equals(pos) || "CF".equals(pos)) return "FW";
        return "MF";
    }

    static String roleLabel(String r) {
        switch (r) {
            case "starter": return "Inti";
            case "rotation": return "Rotasi";
            case "backup": return "Cadangan";
            case "prospect": return "Prospek";
            default: return r.isEmpty() ? "-" : r;
        }
    }

    static int intensity(String d) {
        switch (d) {
            case "intense": case "hard": return 96;
            case "normal": return 64;
            case "recovery": return 34;
            default: return 10;
        }
    }

    static String dayLabel(String d) {
        switch (d) {
            case "intense": case "hard": return "Intens";
            case "normal": return "Normal";
            case "recovery": return "Pemulihan";
            case "rest": return "Istirahat";
            case "match": return "Laga";
            default: return d;
        }
    }

   // =================================================================== KEUANGAN

    static String financeLabel(String kind) {
        switch (kind) {
            case "tv": return "Pendapatan TV";
            case "matchday": return "Tiket hari pertandingan";
            case "sponsor": return "Sponsor";
            case "europe": return "Bonus kompetisi Eropa";
            case "prize": return "Hadiah";
            case "board": return "Alokasi dewan direksi";
            case "transfer-out": return "Pemasukan transfer";
            case "transfer-in": return "Pembelian pemain";
            case "wages": return "Gaji pemain";
            case "coach-wage": return "Gaji manajer";
            case "opex": return "Biaya operasional";
            case "release": return "Pelepasan pemain";
            default: return kind;
        }
    }

    static String styleNote(String s) {
        switch (s) {
            case "Menyerang": return "Banyak gol, tapi pertahanan terbuka (serangan +8%, pertahanan -6%).";
            case "Bertahan": return "Rapat di belakang, gol lebih sedikit (serangan -8%, pertahanan +8%).";
            case "Serang balik": return "Hebat saat jadi underdog (+7% serangan, +3% bertahan); kurang berguna saat unggulan.";
            case "Penguasaan bola": return "Untung saat unggulan (+4% serangan & bertahan); merugi saat underdog (-3%).";
            default: return "Tidak ada bonus maupun risiko tambahan.";
        }
    }

   // =================================================================== PELATIH

    static String coachAttrLabel(String k) {
        switch (k) {
            case "tactics": return "Taktik";
            case "motivation": return "Motivasi";
            case "fitness": return "Kebugaran";
            case "discipline": return "Disiplin";
            case "coaching": return "Kemampuan melatih";
            case "negotiation": return "Negosiasi transfer";
            case "youth": return "Pengembangan akademi";
            case "management": return "Manajemen tim";
            default: return k;
        }
    }
}
