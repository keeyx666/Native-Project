package com.keey.x;

/** Local editor access policy. Competitive authority must still be enforced server-side. */
public final class PlayerEditorAccessPolicy {
    public enum Mode { OFFLINE, COMPETITIVE }
    private PlayerEditorAccessPolicy() {}
    public static boolean canEdit(Mode mode) { return mode == Mode.OFFLINE; }
    public static void requireEditable(Mode mode) {
        if (!canEdit(mode)) throw new SecurityException("Edit Player hanya tersedia di Offline Mode.");
    }
}
