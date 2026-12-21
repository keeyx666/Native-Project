package com.keey.x;

/** Normalisasi identitas pemain untuk menggabungkan rating dan event ledger.
 * Prefix c = kartu karier, n = pemain katalog native, w = pemain katalog world lama.
 * ID numerik tanpa prefix pada ledger CPU lama diperlakukan sebagai ID katalog n.
 */
final class MatchEventIdentity {
    private MatchEventIdentity() {}

    static String normalize(String raw) {
        if (raw == null) return "";
        String id = raw.trim();
        if (id.isEmpty() || "null".equalsIgnoreCase(id)) return "";
        char prefix = id.charAt(0);
        if ((prefix == 'c' || prefix == 'n' || prefix == 'w')
                && id.length() > 1 && digits(id.substring(1))) return id;
        if (digits(id)) return "n" + id;
        return id;
    }

    private static boolean digits(String value) {
        if (value.isEmpty()) return false;
        for (int i = 0; i < value.length(); i++)
            if (!Character.isDigit(value.charAt(i))) return false;
        return true;
    }

    static String key(long teamId, String playerId) {
        String id = normalize(playerId);
        return id.isEmpty() ? "" : teamId + ":" + id;
    }
}
