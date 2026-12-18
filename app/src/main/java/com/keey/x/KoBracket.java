package com.keey.x;

/** Aturan tampilan bagan babak gugur Eropa (logika murni, bisa dites). */
final class KoBracket {
    static final int PENDING = 0, WON = 1, LOST = 2;

    private KoBracket() { }

    /** Kunci babak kanonik: "final" dan "f" sama-sama "f", supaya jadi satu kolom. */
    static String stageKey(String stage) {
        return "final".equals(stage) ? "f" : stage;
    }

    /** Status satu sisi pertemuan: winner < 0 berarti belum ada pemenang di save (tidak ditebak dari skor). */
    static int sideState(long winner, long team) {
        if (winner < 0) return PENDING;
        return winner == team ? WON : LOST;
    }
}
