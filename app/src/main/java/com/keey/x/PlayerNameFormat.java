package com.keey.x;

/** Display-only normalization for source databases that encode every player name in uppercase. */
public final class PlayerNameFormat {
    private PlayerNameFormat() { }

    /**
     * Preserve authored mixed-case names. Convert only all-uppercase names to readable title case,
     * including compound names separated by spaces, hyphens, or apostrophes.
     */
    public static String display(String raw) {
        if (raw == null) return "";
        String value = raw.trim().replaceAll("\\s+", " ");
        if (value.isEmpty()) return "";

        boolean hasLetter = false;
        boolean hasLowercase = false;
        for (int offset = 0; offset < value.length();) {
            int cp = value.codePointAt(offset);
            if (Character.isLetter(cp)) {
                hasLetter = true;
                if (Character.isLowerCase(cp)) hasLowercase = true;
            }
            offset += Character.charCount(cp);
        }
        if (!hasLetter || hasLowercase) return value;

        StringBuilder out = new StringBuilder(value.length());
        boolean wordStart = true;
        for (int offset = 0; offset < value.length();) {
            int cp = value.codePointAt(offset);
            if (Character.isLetter(cp)) {
                out.appendCodePoint(wordStart ? Character.toTitleCase(cp) : Character.toLowerCase(cp));
                wordStart = false;
            } else {
                out.appendCodePoint(cp);
                wordStart = Character.isWhitespace(cp) || cp == '-' || cp == '\'' || cp == 0x2019;
            }
            offset += Character.charCount(cp);
        }
        return out.toString();
    }
}
