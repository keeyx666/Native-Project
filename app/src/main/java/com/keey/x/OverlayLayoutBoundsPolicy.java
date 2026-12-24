package com.keey.x;

/** Keeps floating and dialog windows inside the currently available viewport. */
public final class OverlayLayoutBoundsPolicy {
    private OverlayLayoutBoundsPolicy() { }

    /**
     * Returns a preferred dimension after reserving edge insets/margins.
     * The minimum is a preference only: a compact viewport always wins.
     */
    public static int fitDimensionPx(int availablePx, int reservedPx, int preferredPx, int minimumPx) {
        if (availablePx <= 0) return 1;
        int usable = Math.max(1, availablePx - Math.max(0, reservedPx));
        int minimum = Math.max(1, minimumPx);
        int preferred = Math.max(1, preferredPx);
        return Math.min(usable, Math.max(minimum, preferred));
    }
}
