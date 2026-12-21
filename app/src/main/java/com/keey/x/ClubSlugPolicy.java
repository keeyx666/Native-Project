package com.keey.x;

/** Prevents reserve-team IDs from inheriting first-team crests by slug coincidence. */
final class ClubSlugPolicy {
    private ClubSlugPolicy() { }

    static boolean isReserveTeam(long clubId) {
        String name = ClubNames.real(clubId);
        if (name == null) return false;
        String normalized = name.trim().toLowerCase(java.util.Locale.ROOT);
        return normalized.endsWith(" b") || normalized.endsWith(" ii")
                || normalized.endsWith(" u21") || normalized.endsWith(" u23");
    }
}
