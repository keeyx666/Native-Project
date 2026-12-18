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
