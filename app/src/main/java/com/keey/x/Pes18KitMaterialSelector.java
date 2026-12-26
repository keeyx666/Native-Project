package com.keey.x;

/**
 * Resolves the verified PES18 club shirt atlas for an individual match player.
 *
 * Team slot 0 is the user's club; slot 1 is the opponent. Atlas coverage is
 * intentionally limited to the two clubs whose P1/P2/G1 textures were validated.
 */
final class Pes18KitMaterialSelector {
    static final int PLAYER_COUNT = 22;
    static final int PLAYERS_PER_TEAM = 11;

    private Pes18KitMaterialSelector() { }

    static boolean isSupportedClub(long clubId) {
        return clubId == 100L || clubId == 101L;
    }

    static long clubIdForPlayer(int player, long homeClubId, long awayClubId,
            boolean team0IsHome) {
        if (player < 0 || player >= PLAYER_COUNT) return -1L;
        boolean playerIsHome = (player < PLAYERS_PER_TEAM) == team0IsHome;
        return playerIsHome ? homeClubId : awayClubId;
    }

    static boolean isHomePlayer(int player, boolean team0IsHome) {
        return player >= 0 && player < PLAYER_COUNT
                && ((player < PLAYERS_PER_TEAM) == team0IsHome);
    }

    /**
     * Home/outfield uses P1, away/outfield uses P2, and either goalkeeper uses G1.
     * Returns null for any club without validated source atlases, preserving fallback.
     */
    static String materialNameForPlayer(int player, long homeClubId, long awayClubId,
            boolean team0IsHome, boolean goalkeeper) {
        long clubId = clubIdForPlayer(player, homeClubId, awayClubId, team0IsHome);
        if (!isSupportedClub(clubId)) return null;
        String role = goalkeeper ? "G1" : (isHomePlayer(player, team0IsHome) ? "P1" : "P2");
        return "KX_PES18_TEAM_" + clubId + "_" + role;
    }


    /**
     * Resolve a club kit for the standalone player editor. The editor's explicit
     * Kandang/Tandang/Kiper choice maps to the club's verified P1/P2/G1 atlas.
     * Unsupported clubs and unknown legacy IDs preserve the existing color fallback.
     */
    static String materialNameForEditor(long clubId, String kitId) {
        if (!isSupportedClub(clubId) || kitId == null) return null;
        final String role;
        switch (kitId.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "home_red": role = "P1"; break;
            case "away_white": role = "P2"; break;
            case "goalkeeper": role = "G1"; break;
            default: return null;
        }
        return "KX_PES18_TEAM_" + clubId + "_" + role;
    }
}
