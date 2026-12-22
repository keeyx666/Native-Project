package com.keey.x;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mengambil gambar kartu pemain dari pesdb.net (versi paling besar yang ada di halaman; bila tidak ada,
 * URL standar assets/img/card/f{ID}.png). Disimpan ke files/photos/{idKartuGame}.png, yang dibaca PlayerPhotoView.
 * Hanya https ke pesdb.net. Panggil dari thread latar. Java murni (tanpa android.*).
 */
public final class PlayerPhotoFetcher {
    private PlayerPhotoFetcher() { }

    static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final String UA = "Mozilla/5.0 (Linux; Android 12) KeeyX/1.0";
    private static final Pattern IMG_TAG = Pattern.compile("<img\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ATTR = Pattern.compile(
            "\\b(src|data-src|srcset|data-srcset)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", Pattern.CASE_INSENSITIVE);
    private static final Pattern MD_IMG = Pattern.compile("!\\[[^\\]]*\\]\\((https?:[^)\\s]+)\\)");

    static String cardImageUrl(String card) {
        return "https://pesdb.net/assets/img/card/f" + card + ".png";
    }

    static boolean allowed(String url) {
        try {
            URL u = new URL(url);
            String h = u.getHost().toLowerCase(Locale.ROOT);
            return "https".equals(u.getProtocol()) && (h.equals("pesdb.net") || h.equals("www.pesdb.net"));
        } catch (Exception e) {
            return false;
        }
    }

    /** Dari "a.png 1x, b.png 2x" / "a.png 400w, b.png 800w" ambil yang terbesar. */
    static String largestOfSrcset(String srcset) {
        String best = null;
        double bestW = -1;
        for (String part : srcset.split(",")) {
            String[] t = part.trim().split("\\s+");
            if (t.length == 0 || t[0].isEmpty()) continue;
            double w = 1;
            if (t.length > 1) {
                try { w = Double.parseDouble(t[1].replaceAll("[^0-9.]", "")); } catch (NumberFormatException ignored) { }
            }
            if (w > bestW) { bestW = w; best = t[0]; }
        }
        return best;
    }

    /** Match ID sebagai token angka utuh; 1234 tidak boleh cocok dengan 12345. */
    static boolean containsCardId(String url, String cardId) {
        if (url == null || cardId == null || cardId.isEmpty()) return false;
        return Pattern.compile("(?:^|\\D)" + Pattern.quote(cardId) + "(?:$|\\D)").matcher(url).find();
    }

    /**
     * Pilih hanya gambar yang identitas URL-nya cocok dengan ID kartu secara utuh.
     * Jika tidak ditemukan, gunakan endpoint standar untuk ID tersebut; jangan mengambil foto pemain lain.
     */
    public static String findImageUrl(String html, String pesdbCard, String baseUrl) {
        List<String> cands = new ArrayList<>();
        String h = html == null ? "" : html;
        Matcher tag = IMG_TAG.matcher(h);
        while (tag.find()) {
            String src = null, set = null;
            Matcher a = ATTR.matcher(tag.group());
            while (a.find()) {
                String name = a.group(1).toLowerCase(Locale.ROOT), val = a.group(2) != null ? a.group(2) : a.group(3);
                if (name.endsWith("srcset")) set = val; else if (src == null || name.equals("data-src")) src = val;
            }
            String big = set == null ? null : largestOfSrcset(set);
            if (big != null) cands.add(big);
            if (src != null) cands.add(src);
        }
        Matcher md = MD_IMG.matcher(h);
        while (md.find()) cands.add(md.group(1));
        List<String> abs = new ArrayList<>();
        for (String c : cands) {
            try {
                String u = new URL(new URL(baseUrl == null ? "https://pesdb.net/" : baseUrl), c.replace("&amp;", "&")).toString();
                if (allowed(u)) abs.add(u);
            } catch (Exception ignored) { }
        }
        if (pesdbCard != null && pesdbCard.matches("\\d{4,18}")) {
            for (String u : abs) if (containsCardId(u, pesdbCard)) return u;
            return cardImageUrl(pesdbCard);
        }
        return null;
    }

    private static byte[] download(String url) throws IOException {
        if (!allowed(url)) throw new IOException("host tidak diizinkan");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Referer", "https://pesdb.net/");
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            if (!allowed(c.getURL().toString())) throw new IOException("dialihkan ke host lain");
            String type = c.getContentType();
            if (type == null || !type.toLowerCase(Locale.ROOT).startsWith("image/")) throw new IOException("bukan gambar");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n, total = 0;
            try (InputStream in = c.getInputStream()) {
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_BYTES) throw new IOException("terlalu besar");
                    out.write(buf, 0, n);
                }
            }
            return out.toByteArray();
        } finally {
            c.disconnect();
        }
    }

    /**
     * Unduh gambar kartu dan simpan sebagai photosDir/{idKartuGame}.png (atomik: file sementara lalu rename).
     * @return false bila tidak ada gambar yang bisa dicari.
     */
    public static boolean fetchTo(File photosDir, String gameCard, String pageHtml, String pesdbCard, String baseUrl)
            throws IOException {
        if (gameCard == null || !gameCard.matches("\\d{1,20}")) throw new IOException("ID kartu tidak valid");
        String url = findImageUrl(pageHtml, pesdbCard, baseUrl);
        if (url == null) return false;
        byte[] data = download(url);
        if (!photosDir.isDirectory() && !photosDir.mkdirs()) throw new IOException("folder foto gagal dibuat");
        File tmp = new File(photosDir, gameCard + ".tmp"), dst = new File(photosDir, gameCard + ".png");
        try (FileOutputStream f = new FileOutputStream(tmp)) { f.write(data); }
        if (!tmp.renameTo(dst)) {
            tmp.delete();
            throw new IOException("gagal menyimpan foto");
        }
        return true;
    }
}
