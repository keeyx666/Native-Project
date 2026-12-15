package com.keey.x;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lirik: format LRC bertanda waktu atau teks biasa. Murni Java. */
public final class Lrc {
    private static final Pattern TAG = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
    public final long[] times;
    public final String[] lines;
    public final boolean synced;

    private Lrc(long[] times, String[] lines, boolean synced) { this.times = times; this.lines = lines; this.synced = synced; }

    public boolean isEmpty() { return lines.length == 0; }

    /** Pakai LRC bertanda waktu bila ada, jika tidak teks biasa; null bila keduanya kosong. */
    public static Lrc parse(String syncedText, String plainText) {
        Lrc s = parseSynced(syncedText);
        if (s != null) return s;
        if (plainText == null || plainText.trim().length() == 0) return null;
        List<String> l = new ArrayList<>();
        for (String x : plainText.split("\\r?\\n")) l.add(x.trim());
        return new Lrc(new long[0], l.toArray(new String[0]), false);
    }

    private static Lrc parseSynced(String text) {
        if (text == null) return null;
        List<long[]> idx = new ArrayList<>();
        List<String> txt = new ArrayList<>();
        for (String raw : text.split("\\r?\\n")) {
            Matcher m = TAG.matcher(raw);
            List<Long> ts = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) {
                long min = Long.parseLong(m.group(1)), sec = Long.parseLong(m.group(2));
                long ms = 0;
                if (m.group(3) != null) {
                    String f = m.group(3);
                    ms = Long.parseLong(f);
                    if (f.length() == 1) ms *= 100; else if (f.length() == 2) ms *= 10;
                }
                ts.add(min * 60000 + sec * 1000 + ms);
                end = m.end();
            }
            if (ts.isEmpty()) continue;
            String line = raw.substring(end).trim();
            for (long t : ts) { idx.add(new long[]{t, txt.size()}); txt.add(line); }
        }
        if (idx.isEmpty()) return null;
        idx.sort((a, b) -> Long.compare(a[0], b[0]));
        long[] times = new long[idx.size()];
        String[] lines = new String[idx.size()];
        for (int i = 0; i < idx.size(); i++) { times[i] = idx.get(i)[0]; lines[i] = txt.get((int) idx.get(i)[1]); }
        return new Lrc(times, lines, true);
    }

    /** Indeks baris aktif pada posisi ms; -1 sebelum baris pertama atau bila tidak bertanda waktu. */
    public int indexAt(long ms) {
        if (!synced || times.length == 0 || ms < times[0]) return -1;
        int lo = 0, hi = times.length - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (times[mid] <= ms) lo = mid; else hi = mid - 1;
        }
        return lo;
    }

    public String line(int i) { return i >= 0 && i < lines.length ? lines[i] : ""; }
}
