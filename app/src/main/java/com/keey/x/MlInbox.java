package com.keey.x;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Kotak masuk Master League: daftar tugas yang DITURUNKAN dari kondisi save (cedera, kelelahan, slot kosong,
 * kontrak habis, tawaran menunggu). Save tidak punya tabel inbox, jadi isinya bukan pesan asli game.
 * Logika murni (tanpa Android) supaya bisa dites. Tombol hanya membuka tab terkait; tidak ada saran otomatis.
 */
final class MlInbox {
    static final int INFO = 0, WARN = 1, CRITICAL = 2;
    /** Sama dengan batas label "Kelelahan tinggi" di halaman Perkembangan. */
    static final int TIRED_AT = 50;

    static final class Player {
        final String name;
        final boolean injured;
        final int fatigue;
        Player(String name, boolean injured, int fatigue) { this.name = name; this.injured = injured; this.fatigue = fatigue; }
    }

    static final class Input {
        /** Hanya starter yang terisi (slot 0-10). */
        final List<Player> starters = new ArrayList<>();
        int emptyStarterSlots;
        int injuredOthers;
        final List<String> expiring = new ArrayList<>();
        int waitingBids;
    }

    static final class Item {
        final int severity;
        final String title, detail, tab, action;
        Item(int severity, String title, String detail, String tab, String action) {
            this.severity = severity; this.title = title; this.detail = detail; this.tab = tab; this.action = action;
        }
    }

    static List<Item> build(Input in) {
        List<Item> out = new ArrayList<>();
        List<String> hurt = new ArrayList<>(), tired = new ArrayList<>();
        for (Player p : in.starters) {
            if (p.injured) hurt.add(p.name);
            else if (p.fatigue >= TIRED_AT) tired.add(p.name);
        }
        if (!hurt.isEmpty())
            out.add(new Item(CRITICAL, hurt.size() + " starter cedera", names(hurt) + " cedera dan tidak bisa jadi starter.", "Skuad", "Buka Skuad"));
        if (in.emptyStarterSlots > 0)
            out.add(new Item(CRITICAL, in.emptyStarterSlots + " slot starter kosong", "Susunan belum lengkap 11 pemain.", "Skuad", "Atur susunan"));
        if (!tired.isEmpty())
            out.add(new Item(WARN, tired.size() + " starter kelelahan tinggi", names(tired) + " (kelelahan " + TIRED_AT + "+).", "Skuad", "Buka Skuad"));
        if (!in.expiring.isEmpty())
            out.add(new Item(WARN, in.expiring.size() + " kontrak habis musim ini", names(in.expiring) + ".", "Kontrak", "Buka Kontrak"));
        if (in.waitingBids > 0)
            out.add(new Item(INFO, in.waitingBids + " tawaran menunggu balasan", "Tawaran transfer yang belum dijawab klub.", "Transfer", "Buka Transfer"));
        if (in.injuredOthers > 0)
            out.add(new Item(INFO, in.injuredOthers + " pemain cadangan cedera", "Tidak memengaruhi susunan starter.", "Pemain", "Lihat pemain"));
        Collections.sort(out, (x, y) -> y.severity - x.severity); // stabil: urutan kriteria dipertahankan
        return out;
    }

    static String names(List<String> l) {
        if (l.size() <= 3) return join(l);
        return String.join(", ", l.subList(0, 3)) + " dan " + (l.size() - 3) + " lainnya";
    }

    private static String join(List<String> l) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < l.size(); i++) b.append(i == 0 ? "" : i == l.size() - 1 ? " dan " : ", ").append(l.get(i));
        return b.toString();
    }
}
