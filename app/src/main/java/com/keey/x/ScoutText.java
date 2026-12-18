package com.keey.x;

/** Penilaian teks scout dari OVR, CA/PA dan usia (logika murni, bisa dites). Rumus sama dengan laporan scout lama. */
final class ScoutText {
    private ScoutText() { }

    /** Kenaikan OVR yang diharapkan = (PA - CA) / 2; 0 bila CA/PA tidak ada atau PA <= CA. */
    static int growth(int ca, int pa) {
        return pa > 0 && ca > 0 ? Math.max(0, (pa - ca) / 2) : 0;
    }

    /** OVR potensi, dibatasi 99. */
    static int potentialOvr(int ovr, int ca, int pa) {
        return Math.min(99, ovr + growth(ca, pa));
    }

    /** Bintang 1..5 dari OVR (sama dengan {@code KxMasterLeague.stars}). */
    static int stars(int ovr) {
        return ovr >= 90 ? 5 : ovr >= 85 ? 4 : ovr >= 80 ? 3 : ovr >= 75 ? 2 : 1;
    }

    static String currentLabel(int ovr) {
        switch (stars(ovr)) {
            case 5: return "Kelas dunia";
            case 4: return "Pemain inti klub papan atas";
            case 3: return "Pelapis kuat atau starter klub menengah";
            case 2: return "Pemain rotasi";
            default: return "Cadangan atau proyek jangka panjang";
        }
    }

    static String potentialLabel(int growth) {
        return growth >= 25 ? "Potensi sangat tinggi"
                : growth >= 12 ? "Masih punya ruang berkembang yang jelas"
                : growth > 0 ? "Hampir di puncak" : "Sudah di puncak";
    }

    /** Catatan usia: hanya untuk 31 tahun ke atas; "" bila tidak ada. */
    static String ageNote(int age) {
        return age >= 31 ? "Umur 31+: nilai akan turun, kontrak pendek lebih aman." : "";
    }
}
