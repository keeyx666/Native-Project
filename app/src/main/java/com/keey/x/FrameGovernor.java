package com.keey.x;

/**
 * Penilai ketersendatan (murni Java). Menerima selang antar-frame; bila terlalu banyak frame lambat
 * dalam satu jendela, minta kualitas diturunkan. Anggaran jank mengikuti target FPS aktual yang
 * dipilih dari refresh rate panel dan tingkat performa perangkat.
 */
final class FrameGovernor {
    static final int WINDOW = 120;
    static final long DEFAULT_JANK_NS = 28_000_000L;
    static final long MIN_JANK_NS = 12_000_000L;
    static final long IGNORE_NS = 250_000_000L;   // jeda panjang (aplikasi dijeda) tidak dihitung
    static final float RATIO = 0.30f;

    private int count, slow;
    private long jankNs = DEFAULT_JANK_NS;

    void setTargetFps(float targetFps) {
        if (!Float.isFinite(targetFps) || targetFps < 1f || targetFps > 240f) return;
        long budgetNs = (long) (1_000_000_000d / targetFps);
        jankNs = Math.max(MIN_JANK_NS, (long) (budgetNs * 1.75d));
    }

    void add(long dtNs) {
        if (dtNs <= 0 || dtNs > IGNORE_NS) return;
        count++;
        if (dtNs > jankNs) slow++;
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
