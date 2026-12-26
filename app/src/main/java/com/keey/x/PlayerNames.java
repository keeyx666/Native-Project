package com.keey.x;

import android.content.Context;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Nama pemain bawaan: ID kartu -> nama, dari assets/player_names.tsv (satu baris "idKartu[TAB]nama").
 * Dipakai hanya sebagai cadangan terakhir bila save tidak memuat nama pemain itu.
 */
public final class PlayerNames {
    private PlayerNames() { }

    private static final String ASSET = "player_names.tsv";
    private static Context app;
    private static volatile Map<String, String> table;

    /** Dipanggil sekali dari MainActivity.onCreate. */
    public static void init(Context c) {
        if (c != null) app = c.getApplicationContext();
    }

    /** Nama untuk ID kartu, atau "" bila tidak dikenal. */
    public static String get(String card) {
        if (card == null) return "";
        String n = load().get(card);
        return n == null ? "" : n;
    }

    /**
     * Human-readable player-name casing for UI only.
     * Preserve mixed-case source spelling; normalize only names stored entirely in capitals
     * (e.g. "A. HUGHES" -> "A. Hughes"). This never mutates the save or source database.
     */
    public static String formatDisplayName(String raw) {
        if (raw == null) return "";
        String value = raw.trim().replaceAll("\\s+", " ");
        if (value.isEmpty()) return value;

        boolean hasLetter = false;
        for (int offset = 0; offset < value.length();) {
            int codePoint = value.codePointAt(offset);
            if (Character.isLetter(codePoint)) hasLetter = true;
            offset += Character.charCount(codePoint);
        }
        if (!hasLetter || !value.equals(value.toUpperCase(java.util.Locale.ROOT))) return value;

        String lower = value.toLowerCase(java.util.Locale.ROOT);
        StringBuilder out = new StringBuilder(lower.length());
        boolean capitalizeNext = true;
        for (int offset = 0; offset < lower.length();) {
            int codePoint = lower.codePointAt(offset);
            offset += Character.charCount(codePoint);
            if (Character.isLetter(codePoint)) {
                out.appendCodePoint(capitalizeNext ? Character.toTitleCase(codePoint) : codePoint);
                capitalizeNext = false;
            } else {
                out.appendCodePoint(codePoint);
                if (Character.isWhitespace(codePoint) || codePoint == '-' || codePoint == '\\''
                        || codePoint == '\\u2019' || codePoint == '.') {
                    capitalizeNext = true;
                }
            }
        }

        // Retain the conventional internal capital in surnames such as McDONALD.
        java.util.regex.Matcher mc = java.util.regex.Pattern.compile("\\bMc([a-z])")
                .matcher(out.toString());
        StringBuffer formatted = new StringBuffer();
        while (mc.find()) {
            mc.appendReplacement(formatted, "Mc" + mc.group(1).toUpperCase(java.util.Locale.ROOT));
        }
        mc.appendTail(formatted);
        return formatted.toString();
    }

    public static int size() { return load().size(); }

    private static Map<String, String> load() {
        Map<String, String> t = table;
        if (t != null) return t;
        synchronized (PlayerNames.class) {
            if (table != null) return table;
            Map<String, String> m = Collections.emptyMap();
            if (app != null) {
                try (InputStream in = app.getAssets().open(ASSET)) {
                    m = parse(in);
                } catch (IOException ignored) { }
            }
            table = m;
            return m;
        }
    }

    /** Dipisah dari load() agar bisa diuji JVM tanpa Android. */
    static Map<String, String> parse(InputStream in) throws IOException {
        Map<String, String> m = new HashMap<>();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = r.readLine()) != null) {
            int tab = line.indexOf('\t');
            if (tab <= 0 || tab == line.length() - 1) continue;
            String id = line.substring(0, tab).trim();
            String name = line.substring(tab + 1).trim();
            if (!id.matches("\\d{4,20}") || name.isEmpty()) continue;
            m.put(id, name);
        }
        return m;
    }
}
