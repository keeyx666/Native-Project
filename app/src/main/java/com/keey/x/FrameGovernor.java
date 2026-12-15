package com.keey.x;

/**
 * Penilai ketersendatan (murni Java). Menerima selang antar-frame; bila terlalu banyak frame lambat
 * dalam satu jendela, minta kualitas diturunkan. Ambang tetap 60 fps supaya layar 90/120 Hz yang
 * stabil di 60 fps tidak dianggap tersendat.
 */
final class FrameGovernor {
    static final int WINDOW = 120;
    static final long JANK_NS = 28_000_000L;      // di bawah ±36 fps = tersendat
    static final long IGNORE_NS = 250_000_000L;   // jeda panjang (aplikasi dijeda) tidak dihitung
    static final float RATIO = 0.30f;

    private int count, slow;

    void add(long dtNs) {
        if (dtNs <= 0 || dtNs > IGNORE_NS) return;
        count++;
        if (dtNs > JANK_NS) slow++;
    }

    boolean shouldDegrade() { return count >= WINDOW && slow > WINDOW * RATIO; }

    /** Jendela penuh tanpa tersendat: mulai jendela baru. */
    boolean windowDone() {
        if (count < WINDOW) return false;
        count = 0; slow = 0;
        return true;
    }

    void reset() { count = 0; slow = 0; }
}
