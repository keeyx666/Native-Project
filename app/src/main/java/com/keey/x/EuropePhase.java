package com.keey.x;

/** Aturan tampilan fase liga Eropa (logika murni, bisa dites). */
final class EuropePhase {
    static final int NONE = 0, DIRECT = 1, PLAYOFF = 2, OUT = 3;
    /** Format 36 tim: 1-8 langsung ke 16 besar, 9-24 play-off, 25-36 tersingkir (sesuai legenda referensi). */
    static final int FORMAT_TEAMS = 36;

    /** Zona peringkat (mulai 1). Hanya dikenali untuk format 36 tim; selain itu NONE (tidak ditebak). */
    static int zone(int rank, int teams) {
        if (teams != FORMAT_TEAMS || rank < 1 || rank > teams) return NONE;
        return rank <= 8 ? DIRECT : rank <= 24 ? PLAYOFF : OUT;
    }

    /** Matchday awal: yang terbesar yang sudah ada laga dimainkan; bila belum ada, yang terkecil; -1 bila kosong. */
    static int defaultMatchday(int[] mds, boolean[] played) {
        int best = -1, min = -1;
        for (int i = 0; i < mds.length; i++) {
            if (min < 0 || mds[i] < min) min = mds[i];
            if (played[i] && mds[i] > best) best = mds[i];
        }
        return best >= 0 ? best : min;
    }
}
