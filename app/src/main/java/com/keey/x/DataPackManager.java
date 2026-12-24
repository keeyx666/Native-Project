package com.keey.x;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.provider.MediaStore;
import android.text.InputType;
import android.webkit.MimeTypeMap;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Enumeration;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.json.JSONObject;

import com.github.junrar.Archive;
import com.github.junrar.rarfile.FileHeader;

/**
 * Dua data pack KeeyX: Data (tanpa password) dan Komentator (arsip ber-password). Keduanya disimpan di
 * folder privat aplikasi (bukan Download), jadi tidak butuh izin penyimpanan dan ikut terhapus saat uninstall.
 *
 * - Link & password bawaan datang dari build (GitHub variable/secret) dalam bentuk teracak, tidak ditampilkan di layar.
 *   Ini hanya penyamaran: orang yang membongkar APK tetap bisa menemukannya.
 * - Arsip yang sudah terunduh disimpan sampai ekstrak berhasil, jadi password salah / relog tidak mengunduh ulang.
 *   Unduhan yang terputus dilanjutkan (HTTP Range) bila server mendukung.
 */
public final class DataPackManager {
    public interface Listener {
        void onProgress(String status);
        void onDone(boolean ok, String message);
        /** Arsip terkunci dan password kosong/salah. Arsip tetap tersimpan, cukup panggil install lagi dengan password. */
        default void onNeedPassword(boolean wrongPassword) { }
    }

    public enum Pack {
        /** Disimpan di folder privat aplikasi, tidak masuk Download. */
        DATA("kx_dp_a", "kx_dp_a_done", null),
        /**
         * Disimpan di folder privat aplikasi (subfolder komentator). Nama "narracao_origem" hanya dipakai untuk
         * mengenali folder induk di dalam arsip dan untuk migrasi dari lokasi lama Download/narracao_origem.
         */
        KOMENTATOR("kx_dp_b", "kx_dp_b_done", "narracao_origem"),
        /** Mapping identitas pemain yang dipasang dari GitHub PESDB Release Data Pack. */
        PESDB("kx_dp_pesdb", "kx_dp_pesdb_done", "pesdb");

        final String prefKey, doneKey, downloadFolder;
        Pack(String prefKey, String doneKey, String downloadFolder) {
            this.prefKey = prefKey; this.doneKey = doneKey; this.downloadFolder = downloadFolder;
        }
    }

    private static final String PREFS = "keeyx_prefs";
    private static final int MAX_ENTRIES = 100000;
    private static final long SPACE_MARGIN = 64L << 20;
    private static final byte[] OBF_KEY = "com.keey.x/kx-pack".getBytes(StandardCharsets.UTF_8);
    private static volatile Pack running;
    private static boolean promptedThisRun;

    /** Pesan bila arsip terkunci tetapi password belum ada. */
    public static final String MSG_NEED_PASSWORD = "Arsip ini dikunci password. Isi password, lalu coba lagi (tidak perlu unduh ulang).";
    public static final String MSG_WRONG_PASSWORD = "Password salah.";

    private DataPackManager() { }

    public static boolean isRunning() { return running != null; }
    public static boolean isRunning(Pack p) { return running == p; }

    public static boolean isInstalled(Context c, Pack p) {
        return prefs(c).getBoolean(p.doneKey, false);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String enc(String plain) {
        if (plain == null || plain.isEmpty()) return "";
        return Base64.getEncoder().encodeToString(plain.getBytes(StandardCharsets.UTF_8));
    }

    static String dec(String encoded) {
        if (encoded == null || encoded.isEmpty()) return "";
        try { return new String(Base64.getDecoder().decode(encoded.trim()), StandardCharsets.UTF_8); }
        catch (Exception e) { return ""; }
    }

    /** Kebalikan dari kxObf di app/build.gradle (XOR dengan kunci tetap lalu Base64). */
    static String deobf(String b64) {
        if (b64 == null || b64.isEmpty()) return "";
        try {
            byte[] raw = Base64.getDecoder().decode(b64.trim());
            for (int i = 0; i < raw.length; i++) raw[i] ^= OBF_KEY[i % OBF_KEY.length];
            return new String(raw, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    static String obf(String plain) {
        if (plain == null || plain.isEmpty()) return "";
        byte[] raw = plain.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < raw.length; i++) raw[i] ^= OBF_KEY[i % OBF_KEY.length];
        return Base64.getEncoder().encodeToString(raw);
    }

    private static String builtInUrl(Pack p) {
        if (p == Pack.PESDB) return "";
        return dec(p == Pack.DATA ? BuildConfig.KEEYX_DATA_URL_B64 : BuildConfig.KEEYX_KOMENTATOR_URL_B64);
    }

    /** Link cadangan bawaan (dicoba otomatis bila link utama gagal). */
    private static String builtInAltUrl(Pack p) {
        if (p == Pack.PESDB) return "";
        return dec(p == Pack.DATA ? BuildConfig.KEEYX_DATA_URL_ALT_B64 : BuildConfig.KEEYX_KOMENTATOR_URL_ALT_B64);
    }

    /** Daftar link yang dicoba berurutan: link ketikan pengguna, atau {utama, cadangan} bawaan. */
    private static java.util.List<String> candidateUrls(Context c, Pack p, String chosen) {
        java.util.List<String> out = new java.util.ArrayList<>();
        String typed = userUrl(c, p).trim();
        if (chosen != null && !chosen.trim().isEmpty() && !chosen.trim().equals(builtInUrl(p))) {
            out.add(chosen.trim());
        } else {
            String main = builtInUrl(p).trim();
            String alt = builtInAltUrl(p).trim();
            if (!typed.isEmpty()) out.add(typed);
            if (!main.isEmpty() && !out.contains(main)) out.add(main);
            if (!alt.isEmpty() && !out.contains(alt)) out.add(alt);
        }
        return out;
    }

    private static String builtInPassword(Pack p) {
        if (p == Pack.PESDB) return "";
        return deobf(p == Pack.DATA ? BuildConfig.KEEYX_DATA_PW_OBF : BuildConfig.KEEYX_KOMENTATOR_PW_OBF);
    }

    public static boolean hasBuiltInUrl(Pack p) { return !builtInUrl(p).trim().isEmpty(); }

    public static boolean hasBuiltInPassword(Pack p) { return !builtInPassword(p).isEmpty(); }

    /** Link yang diketik pengguna saja (link bawaan tidak pernah dikembalikan untuk ditampilkan). */
    public static String userUrl(Context c, Pack p) {
        return dec(prefs(c).getString(p.prefKey, ""));
    }

    /** Link aktif: isian pengguna bila ada, selain itu link bawaan dari build. */
    public static String url(Context c, Pack p) {
        String saved = userUrl(c, p).trim();
        return saved.isEmpty() ? builtInUrl(p) : saved;
    }

    /** Kosong = kembali memakai link bawaan. */
    public static void setUrl(Context c, Pack p, String url) {
        String v = url == null ? "" : url.trim();
        SharedPreferences.Editor e = prefs(c).edit();
        if (v.isEmpty()) e.remove(p.prefKey); else e.putString(p.prefKey, enc(v));
        e.apply();
    }

    /** Kedua pack kini disimpan di folder privat aplikasi, jadi izin penyimpanan tidak lagi diperlukan. */
    public static boolean needsLegacyStoragePermission() { return false; }

    private static File privateBase(Context c) {
        File base = c.getExternalFilesDir(null);
        if (base == null) base = c.getFilesDir();
        return base;
    }

    /** Folder privat KeeyX tempat pack DATA disimpan (tidak terlihat di aplikasi Berkas/Files umum). */
    public static File dataFolder(Context c) {
        return new File(privateBase(c), "pack");
    }

    /** Folder privat KeeyX tempat suara komentator disimpan; dibaca pemutar komentator di dalam aplikasi. */
    public static File commentaryFolder(Context c) {
        return new File(privateBase(c), "komentator");
    }

    /** Folder privat khusus mapping/foto dari PESDB Release Data Pack. */
    public static File pesdbFolder(Context c) {
        return new File(privateBase(c), "pesdb");
    }

    private static File folderOf(Context c, Pack p) {
        if (p == Pack.DATA) return dataFolder(c);
        if (p == Pack.KOMENTATOR) return commentaryFolder(c);
        return pesdbFolder(c);
    }

    private static String destinationLabel(Pack p) {
        if (p == Pack.DATA) return "folder data aplikasi";
        if (p == Pack.KOMENTATOR) return "folder komentator aplikasi";
        return "folder PESDB aplikasi";
    }

    private static void notifyPackInstalled(Pack p) {
        PackPhotoIndex.invalidate();
        PesdbReleasePackIndex.invalidate();
        PlayerPhotoView.onDataPackInstalled();
    }

    /**
     * Saat aplikasi dibuka dan komentator belum terpasang, muncul pop-up unduh.
     * Tidak muncul bila link belum ada (build tanpa link & pengguna belum mengisi).
     */
    public static void promptIfNeeded(final Activity a) { promptIfNeeded(a, null); }

    /** importFile: buka pemilih file (.zip/.rar di HP); null = tanpa tombol impor. */
    public static void promptIfNeeded(final Activity a, final Runnable importFile) {
        if (promptedThisRun || isRunning() || isInstalled(a, Pack.KOMENTATOR) || url(a, Pack.KOMENTATOR).trim().isEmpty()) return;
        promptedThisRun = true;
        AlertDialog.Builder b = new KxDialog(a)
                .setTitle(Lang.t("Data komentator belum terpasang"))
                .setMessage(Lang.t("Ukurannya besar, sebaiknya pakai Wi-Fi."))
                .setPositiveButton(Lang.t("Unduh"), (d, w) -> startWithDialog(a, Pack.KOMENTATOR, null))
                .setNegativeButton(Lang.t("Nanti"), null);
        if (importFile != null) b.setNeutralButton(Lang.t("Impor file"), (d, w) -> importFile.run());
        b.show();
    }

    private static void startWithDialog(final Activity a, final Pack p, final String password) {
        if (needsLegacyStoragePermission()
                && a.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 4201);
            promptedThisRun = false;
            return;
        }
        final AlertDialog dlg = new KxDialog(a)
                .setTitle(p == Pack.DATA ? "Data pack" : p == Pack.PESDB ? "PESDB Release Data Pack" : "Data komentator")
                .setMessage("Memulai…")
                .setCancelable(false)
                .setPositiveButton("Tutup", null)
                .show();
        install(a, p, url(a, p), password, new Listener() {
            @Override public void onProgress(String status) { dlg.setMessage(status); }
            @Override public void onDone(boolean ok, String message) {
                dlg.setMessage(ok ? message + ". Selesai! Siap digunakan."
                        : message + "\n\nUnduhan yang sudah jalan disimpan. Tutup lalu buka ulang KeeyX untuk melanjutkan.");
            }
            @Override public void onNeedPassword(boolean wrong) {
                KxDialog.close(dlg);
                askPassword(a, p, wrong);
            }
        });
    }

    private static void askPassword(final Activity a, final Pack p, boolean wrong) {
        final EditText in = new EditText(a);
        in.setSingleLine(true);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        in.setHint("Password arsip");
        LinearLayout box = new LinearLayout(a);
        int pad = Math.round(20 * a.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(in, new LinearLayout.LayoutParams(-1, -2));
        new KxDialog(a)
                .setTitle(wrong ? "Password salah" : "Arsip dikunci password")
                .setMessage("File sudah terunduh. Masukkan password untuk mengekstrak.")
                .setView(box)
                .setNegativeButton("Nanti", null)
                .setPositiveButton("Ekstrak", (d, w) -> startWithDialog(a, p, in.getText().toString()))
                .show();
    }

    public static void install(Context context, Pack p, String link, Listener l) {
        install(context, p, link, null, l);
    }

    /** Password ketikan dipakai bila diisi; bila kosong dipakai password bawaan build. Tidak pernah disimpan. */
    public static void install(Context context, Pack p, String link, String password, Listener l) {
        final Context app = context.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        if (isRunning()) { l.onDone(false, "Proses data pack lain masih berjalan."); return; }
        final String u = link == null ? "" : link.trim();
        if (!u.toLowerCase(Locale.ROOT).startsWith("https://")) {
            l.onDone(false, u.isEmpty() ? "Link belum diisi." : "Link harus diawali https://");
            return;
        }
        String typed = password == null ? "" : password;
        final char[] pw = typed.isEmpty() ? (hasBuiltInPassword(p) ? builtInPassword(p).toCharArray() : null) : typed.toCharArray();
        final java.util.List<String> urls = candidateUrls(app, p, u);
        running = p;
        new Thread(() -> {
            String lastMsg = "Gagal mengunduh.";
            boolean needPw = false, wrongPw = false;
            try {
                for (int i = 0; i < urls.size(); i++) {
                    String candidate = urls.get(i);
                    boolean alt = i > 0;
                    // Tiap link punya file sendiri, supaya unduhan setengah jalan tidak terhapus saat pindah link.
                    String key = stateKey(p, candidate);
                    File archive = archiveFile(app, p, candidate);
                    try {
                        if (!reuseDownload(app, key, archive)) {
                            post(main, l, alt ? "Mencoba link cadangan…" : "Mengunduh…");
                            download(app, key, candidate, archive, main, l);
                        } else {
                            post(main, l, "Memakai file yang sudah terunduh…");
                        }
                        post(main, l, "Mengekstrak ke " + destinationLabel(p) + "…");
                        int n = extract(app, p, archive, pw);
                        prefs(app).edit().putBoolean(p.doneKey, true).apply();
                        notifyPackInstalled(p);
                        forgetAllDownloads(app, p);
                        running = null;
                        final int fn = n;
                        main.post(() -> l.onDone(true, fn + " file terpasang di " + destinationLabel(p)));
                        return;
                    } catch (Exception e) {
                        String m = e.getMessage();
                        lastMsg = (m == null || m.isEmpty()) ? e.getClass().getSimpleName() : m;
                        needPw = lastMsg.startsWith(MSG_NEED_PASSWORD);
                        wrongPw = lastMsg.startsWith(MSG_WRONG_PASSWORD);
                        // Masalah password bukan soal link: hentikan, jangan coba cadangan.
                        if (needPw || wrongPw) break;
                        // Arsip lengkap tapi rusak: buang supaya kandidat berikutnya mengunduh ulang.
                        if (prefs(app).getBoolean(key + "_ok", false)) forgetDownload(app, key, archive);
                    }
                }
            } finally {
                if (pw != null) java.util.Arrays.fill(pw, '\0');
            }
            running = null;
            final String fmsg = lastMsg; final boolean need = needPw, wrong = wrongPw;
            main.post(() -> {
                if (need || wrong) l.onNeedPassword(wrong);
                l.onDone(false, (need || wrong) ? fmsg : "Gagal: " + fmsg);
            });
        }, "keeyx-datapack-" + p.name().toLowerCase(Locale.ROOT)).start();
    }

    // ------------------------------------------------------------------ impor dari file di HP

    public static final String MSG_NOT_ARCHIVE = "File harus berupa arsip .zip atau .rar.";

    /**
     * Impor arsip .zip/.rar yang sudah ada di HP. Disalin dulu ke folder aplikasi, lalu diekstrak seperti unduhan.
     * Salinan disimpan sampai ekstrak berhasil, jadi salah password tidak perlu menyalin ulang.
     */
    public static void importFromUri(Context context, Pack p, Uri uri, String password, Listener l) {
        final Context app = context.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        if (isRunning()) { l.onDone(false, "Proses data pack lain masih berjalan."); return; }
        if (uri == null) { l.onDone(false, "File tidak terbaca."); return; }
        String typed = password == null ? "" : password;
        final char[] pw = typed.isEmpty() ? (hasBuiltInPassword(p) ? builtInPassword(p).toCharArray() : null) : typed.toCharArray();
        final String key = p.prefKey + "_import";
        final File archive = new File(downloadDir(app), archivePrefix(p) + "_import.bin");
        running = p;
        new Thread(() -> {
            String lastMsg = "Gagal mengimpor.";
            boolean needPw = false, wrongPw = false;
            try {
                SharedPreferences sp = prefs(app);
                boolean copied = sp.getBoolean(key + "_ok", false) && uri.toString().equals(sp.getString(key + "_uri", ""))
                        && archive.isFile();
                if (copied) {
                    post(main, l, "Memakai file yang sudah disalin…");
                } else {
                    sp.edit().remove(key + "_ok").putString(key + "_uri", uri.toString()).apply();
                    copyIn(app, uri, archive, main, l);
                    sp.edit().putBoolean(key + "_ok", true).apply();
                }
                if (!isArchive(archive)) throw new IOException(MSG_NOT_ARCHIVE);
                post(main, l, "Mengekstrak ke " + destinationLabel(p) + "…");
                final int n = extract(app, p, archive, pw);
                prefs(app).edit().putBoolean(p.doneKey, true).apply();
                notifyPackInstalled(p);
                forgetAllDownloads(app, p);
                running = null;
                main.post(() -> l.onDone(true, n + " file terpasang di " + destinationLabel(p)));
                return;
            } catch (Exception e) {
                String m = e.getMessage();
                lastMsg = (m == null || m.isEmpty()) ? e.getClass().getSimpleName() : m;
                needPw = lastMsg.startsWith(MSG_NEED_PASSWORD);
                wrongPw = lastMsg.startsWith(MSG_WRONG_PASSWORD);
                if (!needPw && !wrongPw) {
                    //noinspection ResultOfMethodCallIgnored
                    archive.delete();
                    prefs(app).edit().remove(key + "_ok").remove(key + "_uri").apply();
                }
            } finally {
                if (pw != null) java.util.Arrays.fill(pw, '\0');
            }
            running = null;
            final String fmsg = lastMsg; final boolean need = needPw, wrong = wrongPw;
            main.post(() -> {
                if (need || wrong) l.onNeedPassword(wrong);
                l.onDone(false, (need || wrong) ? fmsg : "Gagal: " + fmsg);
            });
        }, "keeyx-datapack-import").start();
    }

    private static void copyIn(Context app, Uri uri, File out, Handler main, Listener l) throws IOException {
        ContentResolver cr = app.getContentResolver();
        long size = -1;
        try (Cursor c = cr.query(uri, new String[]{android.provider.OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) { long s = c.getLong(0); if (s > 0) size = s; }
        } catch (RuntimeException ignored) { }
        if (size > 0) {
            long free = new StatFs(app.getFilesDir().getAbsolutePath()).getAvailableBytes();
            long need = size * 2 + SPACE_MARGIN; // salinan + hasil ekstrak
            if (free < need) throw new IOException(String.format(Locale.US, "Ruang penyimpanan kurang: butuh sekitar %d MB, tersedia %d MB", need >> 20, free >> 20));
        }
        long done = 0, lastUi = 0;
        try (InputStream in = cr.openInputStream(uri)) {
            if (in == null) throw new IOException("File tidak terbaca.");
            try (OutputStream os = new FileOutputStream(out)) {
                byte[] buf = new byte[256 * 1024];
                int r;
                while ((r = in.read(buf)) > 0) {
                    os.write(buf, 0, r);
                    done += r;
                    long now = System.currentTimeMillis();
                    if (now - lastUi > 400) {
                        lastUi = now;
                        post(main, l, size > 0
                                ? String.format(Locale.US, "Menyalin… %d%% (%d / %d MB)", done * 100 / size, done >> 20, size >> 20)
                                : String.format(Locale.US, "Menyalin… %d MB", done >> 20));
                    }
                }
            }
        }
        if (size > 0 && done != size) throw new IOException("Penyalinan terputus. Coba lagi.");
    }

    /** Zip ("PK") atau RAR ("Rar!"), dicek dari isi file, bukan nama. */
    static boolean isArchive(File f) throws IOException {
        byte[] h = new byte[4];
        try (InputStream in = new java.io.FileInputStream(f)) {
            if (in.read(h) < 4) return false;
        }
        boolean zip = h[0] == 0x50 && h[1] == 0x4B;
        boolean rar = h[0] == 0x52 && h[1] == 0x61 && h[2] == 0x72 && h[3] == 0x21;
        return zip || rar;
    }

    private static void post(Handler h, Listener l, String s) { h.post(() -> l.onProgress(s)); }

    // ------------------------------------------------------------------ unduhan yang bisa dilanjutkan

    private static String stateKey(Pack p, String link) {
        return p.prefKey + "_" + Integer.toHexString(link.hashCode());
    }

    private static File downloadDir(Context c) {
        File dir = new File(c.getFilesDir(), "dl");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return dir;
    }

    private static String archivePrefix(Pack p) {
        return "pack_" + p.name().toLowerCase(Locale.ROOT);
    }

    private static File archiveFile(Context c, Pack p, String link) {
        return new File(downloadDir(c), archivePrefix(p) + "_" + Integer.toHexString(link.hashCode()) + ".bin");
    }

    /** true bila arsip untuk link ini sudah lengkap terunduh. */
    private static boolean reuseDownload(Context c, String key, File archive) {
        SharedPreferences sp = prefs(c);
        long len = sp.getLong(key + "_len", -1);
        return sp.getBoolean(key + "_ok", false) && archive.isFile() && (len <= 0 || archive.length() == len);
    }

    private static void forgetDownload(Context c, String key, File archive) {
        //noinspection ResultOfMethodCallIgnored
        archive.delete();
        prefs(c).edit().remove(key + "_len").remove(key + "_ok").apply();
    }

    /** Setelah berhasil: hapus semua arsip pack ini, termasuk sisa link lain dan file versi lama. */
    private static void forgetAllDownloads(Context c, Pack p) {
        File[] files = downloadDir(c).listFiles();
        if (files != null) {
            for (File f : files) {
                //noinspection ResultOfMethodCallIgnored
                if (f.getName().startsWith(archivePrefix(p))) f.delete();
            }
        }
        SharedPreferences.Editor e = prefs(c).edit();
        for (String k : prefs(c).getAll().keySet()) {
            if (k.startsWith(p.prefKey + "_") && !k.equals(p.doneKey)) e.remove(k);
        }
        e.apply();
    }

    /**
     * Banyak link berbagi (mis. MediaFire) mengarah ke HALAMAN, bukan file. Fungsi ini mengubahnya
     * menjadi tautan unduhan langsung. Link biasa dikembalikan apa adanya.
     */
    static String resolveDirect(String link) {
        try {
            String host = new URL(link).getHost().toLowerCase(Locale.ROOT);
            if (host.contains("mediafire.com")) {
                String d = resolveMediafire(link);
                if (d != null) return d;
            }
            if (host.contains("gofile.io")) {
                String d = resolveGofile(link);
                if (d != null) return d;
            }
        } catch (Exception ignored) {
            // pakai link apa adanya
        }
        return link;
    }

    /**
     * GoFile: link "https://gofile.io/d/&lt;kode&gt;" adalah folder, bukan file. Alur resmi API:
     *   1) buat akun tamu  -> token
     *   2) ambil "wt" dari skrip global.js
     *   3) GET contents/&lt;kode&gt;?wt=..  (Bearer token) -> cari file pertama
     *   4) POST contents/&lt;idFile&gt;/directlinks (Bearer token) -> directLink yang bisa diunduh langsung
     * Semua lewat JSON. Bila ada langkah gagal, kembalikan null (pakai link asli).
     */
    private static String resolveGofile(String shareUrl) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("gofile\\.io/(?:d|w)/([A-Za-z0-9]+)").matcher(shareUrl);
            String code = m.find() ? m.group(1) : null;
            if (code == null) return null;

            // 1) token tamu
            String accResp = httpJson("https://api.gofile.io/accounts", "POST", null, null);
            String token = accResp == null ? null : new JSONObject(accResp).optJSONObject("data") != null
                    ? new JSONObject(accResp).getJSONObject("data").optString("token", "") : "";
            if (token == null || token.isEmpty()) return null;

            // 2) wt dari global.js
            String js = fetchText("https://gofile.io/dist/js/global.js");
            String wt = null;
            if (js != null) {
                java.util.regex.Matcher wm = java.util.regex.Pattern.compile("[\"']?wt[\"']?\\s*[:=]\\s*[\"']([A-Za-z0-9]+)[\"']").matcher(js);
                if (wm.find()) wt = wm.group(1);
            }

            // 3) daftar isi folder -> id file pertama
            String contentsUrl = "https://api.gofile.io/contents/" + code + (wt != null ? "?wt=" + wt : "");
            String listing = httpJson(contentsUrl, "GET", "Bearer " + token, null);
            if (listing == null) return null;
            JSONObject data = new JSONObject(listing).optJSONObject("data");
            if (data == null) return null;
            // Bila node ini sudah file (punya directLink/link), pakai langsung.
            String direct = firstDirect(data, token);
            if (direct != null) return direct;
            JSONObject children = data.optJSONObject("children");
            if (children == null) return null;
            java.util.Iterator<String> it = children.keys();
            while (it.hasNext()) {
                JSONObject child = children.optJSONObject(it.next());
                if (child == null) continue;
                String d = firstDirect(child, token);
                if (d != null) return d;
            }
        } catch (Exception ignored) {
            // gagal -> pakai link asli
        }
        return null;
    }

    /** Dari satu node GoFile: pakai directLink bila ada, atau buat satu lewat API directlinks. */
    private static String firstDirect(JSONObject node, String token) {
        try {
            if (!"file".equals(node.optString("type"))) return null;
            String id = node.optString("id", "");
            // Buat direct link yang tidak perlu cookie.
            if (!id.isEmpty()) {
                String resp = httpJson("https://api.gofile.io/contents/" + id + "/directlinks", "POST", "Bearer " + token, "{}");
                if (resp != null) {
                    JSONObject d = new JSONObject(resp).optJSONObject("data");
                    if (d != null) {
                        String dl = d.optString("directLink", d.optString("link", ""));
                        if (dl.startsWith("http")) return dl;
                    }
                }
            }
            // Cadangan: tautan langsung yang menyertakan token sebagai query (tanpa cookie).
            String link = node.optString("link", "");
            if (link.startsWith("http")) return link + (link.contains("?") ? "&" : "?") + "token=" + token;
        } catch (Exception ignored) {
            // lanjut
        }
        return null;
    }

    /** Permintaan JSON sederhana (GET/POST). Mengembalikan body teks, atau null bila gagal. */
    private static String httpJson(String url, String method, String auth, String body) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setRequestMethod(method);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) KeeyX/1.0");
            c.setRequestProperty("Accept", "application/json");
            if (auth != null) c.setRequestProperty("Authorization", auth);
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream os = c.getOutputStream()) { os.write(body.getBytes(StandardCharsets.UTF_8)); }
            }
            int code = c.getResponseCode();
            InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
            if (in == null) return null;
            try (InputStream s = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int n, total = 0;
                while ((n = s.read(buf)) > 0) { total += n; if (total > 2 * 1024 * 1024) break; out.write(buf, 0, n); }
                return out.toString("UTF-8");
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Ekstrak tautan unduhan asli dari halaman MediaFire (tombol unduh atau data-scrambled-url). */
    private static String resolveMediafire(String pageUrl) {
        String html = fetchText(pageUrl);
        if (html == null) return null;
        // 1) href langsung ke host download MediaFire.
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("href=\"(https?://download[^\"]*?mediafire\\.com/[^\"]+)\"").matcher(html);
        if (m.find()) return htmlUnescape(m.group(1));
        // 2) tautan teracak (base64) pada tombol unduh versi baru.
        m = java.util.regex.Pattern.compile("data-scrambled-url=\"([^\"]+)\"").matcher(html);
        if (m.find()) {
            try {
                String url = new String(android.util.Base64.decode(m.group(1), android.util.Base64.DEFAULT),
                        StandardCharsets.UTF_8).trim();
                if (url.startsWith("http")) return htmlUnescape(url);
            } catch (Exception ignored) {
                // lanjut
            }
        }
        return null;
    }

    private static String htmlUnescape(String s) {
        return s.replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"");
    }

    /** Ambil isi halaman (HTML) dengan batas ukuran, hanya untuk resolve tautan. */
    private static String fetchText(String link) {
        String cur = link;
        try {
            for (int i = 0; i < 6; i++) {
                HttpURLConnection c = (HttpURLConnection) new URL(cur).openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(20000);
                c.setInstanceFollowRedirects(false);
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) KeeyX/1.0");
                int code = c.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = c.getHeaderField("Location");
                    c.disconnect();
                    if (loc == null) return null;
                    cur = new URL(new URL(cur), loc).toString();
                    continue;
                }
                if (code != 200) { c.disconnect(); return null; }
                try (InputStream in = c.getInputStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[16384];
                    int n, total = 0;
                    while ((n = in.read(buf)) > 0) {
                        total += n;
                        if (total > 3 * 1024 * 1024) break; // halaman tidak akan sebesar ini
                        out.write(buf, 0, n);
                    }
                    return out.toString("UTF-8");
                } finally {
                    c.disconnect();
                }
            }
        } catch (Exception ignored) {
            // gagal resolve -> biarkan pemanggil memakai link asli
        }
        return null;
    }

    static boolean isWebPage(String contentType) {
        return contentType != null && contentType.trim().toLowerCase(Locale.ROOT).startsWith("text/html");
    }

    private static HttpURLConnection open(String link, long from) throws IOException {
        String cur = link;
        for (int i = 0; i < 6; i++) {
            HttpURLConnection c = (HttpURLConnection) new URL(cur).openConnection();
            c.setConnectTimeout(20000);
            c.setReadTimeout(30000);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent", "KeeyX-Android/1.0");
            if (from > 0) c.setRequestProperty("Range", "bytes=" + from + "-");
            int code = c.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null) throw new IOException("Redirect tanpa tujuan");
                cur = new URL(new URL(cur), loc).toString();
                if (!cur.toLowerCase(Locale.ROOT).startsWith("https://")) throw new IOException("Redirect ke link non-HTTPS ditolak");
                continue;
            }
            if (code == 416 && from > 0) { c.disconnect(); return open(link, 0); }
            if (code != 200 && code != 206) { c.disconnect(); throw new IOException("Server membalas HTTP " + code); }
            if (isWebPage(c.getContentType())) {
                c.disconnect();
                throw new IOException("Link membuka halaman web, bukan file. Link mungkin mati atau perlu diganti link unduhan langsung.");
            }
            return c;
        }
        throw new IOException("Terlalu banyak redirect");
    }

    private static void download(Context app, String key, String link, File out, Handler main, Listener l) throws IOException {
        SharedPreferences sp = prefs(app);
        String direct = resolveDirect(link);
        long have = out.isFile() ? out.length() : 0;
        HttpURLConnection c = open(direct, have);
        boolean resume = have > 0 && c.getResponseCode() == 206;
        if (!resume) have = 0;
        long rest = c.getContentLengthLong();
        long total = rest > 0 ? have + rest : -1;
        if (total > 0) sp.edit().putLong(key + "_len", total).apply();
        if (rest > 0) {
            long free = new StatFs(app.getFilesDir().getAbsolutePath()).getAvailableBytes();
            long need = rest + (total > 0 ? total : rest) + SPACE_MARGIN; // arsip + hasil ekstrak
            if (free < need) {
                c.disconnect();
                throw new IOException(String.format(Locale.US, "Ruang penyimpanan kurang: butuh sekitar %d MB, tersedia %d MB", need >> 20, free >> 20));
            }
        }
        long done = have, lastUi = 0;
        try (InputStream in = c.getInputStream(); OutputStream os = new FileOutputStream(out, resume)) {
            byte[] buf = new byte[64 * 1024];
            int r;
            while ((r = in.read(buf)) > 0) {
                os.write(buf, 0, r);
                done += r;
                long now = System.currentTimeMillis();
                if (now - lastUi > 400) {
                    lastUi = now;
                    String s = total > 0
                            ? String.format(Locale.US, "Mengunduh… %d%% (%d / %d MB)", done * 100 / total, done >> 20, total >> 20)
                            : String.format(Locale.US, "Mengunduh… %d MB", done >> 20);
                    post(main, l, s);
                }
            }
        } finally {
            c.disconnect();
        }
        if (total > 0 && done != total) throw new IOException("Unduhan terputus di " + (done >> 20) + " MB. Coba lagi untuk melanjutkan.");
        sp.edit().putBoolean(key + "_ok", true).putLong(key + "_len", done).apply();
    }

    // ------------------------------------------------------------------ ekstrak

    static String clean(String name) throws IOException {
        String n = name.replace('\\', '/');
        while (n.startsWith("/")) n = n.substring(1);
        for (String part : n.split("/")) {
            if (part.equals("..")) throw new IOException("Arsip tidak aman: " + name);
        }
        return n;
    }

    /** Jika semua isi zip berada di dalam satu folder dengan nama folder tujuan, folder itu tidak digandakan. */
    private static String detectPrefix(ZipFile zf, Pack p) throws IOException {
        java.util.List<String> names = new java.util.ArrayList<>();
        Enumeration<? extends ZipEntry> en = zf.entries();
        while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            if (!e.isDirectory()) names.add(e.getName());
        }
        return detectPrefixNames(names, p);
    }

    /** Format arsip terdeteksi dari isi file, bukan dari ekstensi link, jadi link apa pun bisa dipakai. */
    private static boolean isRar(File file) throws IOException {
        byte[] head = new byte[7];
        try (InputStream in = new java.io.FileInputStream(file)) {
            int n = in.read(head);
            if (n < 4) return false;
        }
        // "Rar!\x1A\x07" menandai RAR 1.5-4.x dan RAR 5.
        return head[0] == 0x52 && head[1] == 0x61 && head[2] == 0x72 && head[3] == 0x21;
    }

    private static int extract(Context ctx, Pack p, File archiveFile, char[] pw) throws IOException {
        // Release Data Pack memakai kontrak ZIP tervalidasi, bukan arsip RAR umum.
        if (p == Pack.PESDB && isRar(archiveFile)) throw new IOException("PESDB Release Data Pack harus berupa ZIP");
        if (p == Pack.PESDB) PesdbReleasePackIndex.validateArchive(archiveFile);
        int count = isRar(archiveFile) ? extractRar(ctx, p, archiveFile, pw) : extractZip(ctx, p, archiveFile, pw);
        if (count == 0) throw new IOException("Arsip kosong");
        return count;
    }

    private static boolean isZipEncrypted(File zip) {
        try (net.lingala.zip4j.ZipFile z = new net.lingala.zip4j.ZipFile(zip)) {
            return z.isEncrypted();
        } catch (Exception e) {
            return false;
        }
    }

    /** Zip terkunci password: dibaca dengan zip4j (mendukung ZipCrypto dan AES). */
    private static int extractEncryptedZip(Context ctx, Pack p, File zip, char[] pw) throws IOException {
        if (pw == null) throw new IOException(MSG_NEED_PASSWORD);
        int count = 0;
        try (net.lingala.zip4j.ZipFile zf = new net.lingala.zip4j.ZipFile(zip, pw)) {
            java.util.List<net.lingala.zip4j.model.FileHeader> headers = zf.getFileHeaders();
            java.util.List<String> names = new java.util.ArrayList<>();
            for (net.lingala.zip4j.model.FileHeader h : headers) if (!h.isDirectory()) names.add(h.getFileName());
            String prefix = detectPrefixNames(names, p);
            for (net.lingala.zip4j.model.FileHeader h : headers) {
                if (h.isDirectory()) continue;
                String rel = clean(h.getFileName());
                if (rel.startsWith(prefix)) rel = rel.substring(prefix.length());
                if (rel.isEmpty()) continue;
                if (++count > MAX_ENTRIES) throw new IOException("Arsip terlalu banyak file");
                try (InputStream in = zf.getInputStream(h)) {
                    writeOne(ctx, p, rel, in);
                }
            }
        } catch (net.lingala.zip4j.exception.ZipException e) {
            if (e.getType() == net.lingala.zip4j.exception.ZipException.Type.WRONG_PASSWORD) throw new IOException(MSG_WRONG_PASSWORD, e);
            throw new IOException("Zip tidak valid: " + e.getMessage(), e);
        }
        return count;
    }

    private static int extractZip(Context ctx, Pack p, File zip, char[] pw) throws IOException {
        if (isZipEncrypted(zip)) return extractEncryptedZip(ctx, p, zip, pw);
        int count = 0;
        try (ZipFile zf = new ZipFile(zip)) {
            String prefix = detectPrefix(zf, p);
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                String rel = clean(e.getName());
                if (rel.startsWith(prefix)) rel = rel.substring(prefix.length());
                if (rel.isEmpty()) continue;
                if (++count > MAX_ENTRIES) throw new IOException("Arsip terlalu banyak file");
                try (InputStream in = zf.getInputStream(e)) {
                    writeOne(ctx, p, rel, in);
                }
            }
        }
        return count;
    }

    /** Jika semua isi arsip berada di dalam satu folder dengan nama folder tujuan, folder itu tidak digandakan. */
    static String detectPrefixNames(Iterable<String> names, Pack p) {
        if (p.downloadFolder == null) return "";
        String want = p.downloadFolder + "/";
        boolean any = false;
        for (String raw : names) {
            String n;
            try { n = clean(raw); } catch (IOException e) { return ""; }
            if (n.isEmpty()) continue;
            any = true;
            if (!n.startsWith(want)) return "";
        }
        return any ? want : "";
    }

    private static int extractRar(Context ctx, Pack p, File rar, char[] pw) throws IOException {
        int count = 0;
        String pass = pw == null ? null : new String(pw);
        try (Archive ar = pass == null ? new Archive(rar) : new Archive(rar, pass)) {
            if (pw == null && ar.isPasswordProtected()) throw new IOException(MSG_NEED_PASSWORD);
            java.util.List<String> names = new java.util.ArrayList<>();
            for (FileHeader h : ar.getFileHeaders()) if (!h.isDirectory()) names.add(h.getFileNameString().trim());
            String prefix = detectPrefixNames(names, p);
            for (FileHeader h : ar.getFileHeaders()) {
                if (h.isDirectory()) continue;
                String rel = clean(h.getFileNameString().trim());
                if (rel.startsWith(prefix)) rel = rel.substring(prefix.length());
                if (rel.isEmpty()) continue;
                if (++count > MAX_ENTRIES) throw new IOException("Arsip terlalu banyak file");
                java.io.PipedInputStream pin = new java.io.PipedInputStream(1 << 16);
                java.io.PipedOutputStream pout = new java.io.PipedOutputStream(pin);
                final String fr = rel;
                final java.util.concurrent.atomic.AtomicReference<Exception> fail = new java.util.concurrent.atomic.AtomicReference<>();
                Thread t = new Thread(() -> {
                    try { ar.extractFile(h, pout); } catch (Exception ex) { fail.set(ex); }
                    finally { try { pout.close(); } catch (IOException ignored) { } }
                }, "keeyx-rar-entry");
                t.start();
                try (InputStream in = pin) { writeOne(ctx, p, fr, in); }
                try { t.join(); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
                if (fail.get() != null) {
                    // Password salah pada RAR biasanya muncul sebagai kegagalan CRC/dekripsi.
                    throw new IOException(pass != null ? MSG_WRONG_PASSWORD + " (" + fail.get().getMessage() + ")"
                            : "Gagal mengekstrak " + fr + ": " + fail.get().getMessage(), fail.get());
                }
            }
        } catch (com.github.junrar.exception.RarException e) {
            throw new IOException(pass != null ? MSG_WRONG_PASSWORD + " (" + e.getMessage() + ")"
                    : "Arsip RAR tidak valid: " + e.getMessage(), e);
        }
        return count;
    }

    private static void writeOne(Context ctx, Pack p, String rel, InputStream in) throws IOException {
        writePrivate(ctx, p, rel, in);
    }

    /** Folder privat aplikasi (bukan Download), dihapus otomatis saat aplikasi di-uninstall. */
    private static void writePrivate(Context ctx, Pack p, String rel, InputStream in) throws IOException {
        File f = new File(folderOf(ctx, p), rel);
        File dir = f.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) throw new IOException("Tidak bisa membuat folder " + dir);
        try (OutputStream os = new FileOutputStream(f)) { copy(in, os); }
    }

    private static final String LEGACY_REL_PREFIX = Environment.DIRECTORY_DOWNLOADS + "/narracao_origem/";
    private static final String MOVED_KEY = "kx_dp_b_moved";

    /**
     * Memindahkan komentator dari lokasi lama (Download/narracao_origem) ke folder privat aplikasi, sekali saja.
     * Hanya menyentuh file milik KeeyX sendiri; file lain di Download tidak diubah. Aman dipanggil berulang.
     * Panggil dari thread latar. Mengembalikan jumlah file yang dipindah.
     */
    public static int migrateLegacyKomentator(Context ctx) {
        SharedPreferences sp = prefs(ctx);
        if (sp.getBoolean(MOVED_KEY, false)) return 0;
        int moved = 0;
        try {
            if (Build.VERSION.SDK_INT >= 29) moved = moveFromMediaStore(ctx);
            else moved = moveFromLegacyDir(ctx);
        } catch (Exception ignored) { }
        boolean hasFiles = hasAnyFile(commentaryFolder(ctx));
        SharedPreferences.Editor e = sp.edit().putBoolean(MOVED_KEY, true);
        // Tandai belum terpasang bila folder baru kosong, supaya layar Data Pack menawarkan pasang ulang.
        if (!hasFiles) e.putBoolean(Pack.KOMENTATOR.doneKey, false);
        e.apply();
        return moved;
    }

    private static boolean hasAnyFile(File dir) {
        File[] list = dir.listFiles();
        if (list == null) return false;
        for (File f : list) if (f.isFile() || hasAnyFile(f)) return true;
        return false;
    }

    private static int moveFromMediaStore(Context ctx) throws IOException {
        ContentResolver cr = ctx.getContentResolver();
        Uri coll = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        java.util.List<Object[]> items = new java.util.ArrayList<>();
        try (Cursor c = cr.query(coll, new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.RELATIVE_PATH,
                        MediaStore.MediaColumns.DISPLAY_NAME},
                MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?", new String[]{LEGACY_REL_PREFIX + "%"}, null)) {
            while (c != null && c.moveToNext()) items.add(new Object[]{c.getLong(0), c.getString(1), c.getString(2)});
        }
        int count = 0;
        for (Object[] it : items) {
            String relPath = (String) it[1], name = (String) it[2];
            if (relPath == null || name == null || !relPath.startsWith(LEGACY_REL_PREFIX)) continue;
            String rel = relPath.substring(LEGACY_REL_PREFIX.length()) + name;
            if (rel.contains("..")) continue;
            Uri uri = ContentUris.withAppendedId(coll, (Long) it[0]);
            try (InputStream in = cr.openInputStream(uri)) {
                if (in == null) continue;
                writePrivate(ctx, Pack.KOMENTATOR, rel, in);
            } catch (IOException ex) {
                continue; // jangan hapus sumber kalau salinan gagal
            }
            File copy = new File(commentaryFolder(ctx), rel);
            if (copy.isFile()) { cr.delete(uri, null, null); count++; }
        }
        return count;
    }

    @SuppressWarnings("deprecation")
    private static int moveFromLegacyDir(Context ctx) throws IOException {
        File root = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "narracao_origem");
        if (!root.isDirectory()) return 0;
        return moveDir(ctx, root, root);
    }

    private static int moveDir(Context ctx, File root, File dir) throws IOException {
        File[] list = dir.listFiles();
        if (list == null) return 0;
        int count = 0;
        String base = root.getAbsolutePath();
        for (File f : list) {
            if (f.isDirectory()) { count += moveDir(ctx, root, f); continue; }
            String rel = f.getAbsolutePath().substring(base.length() + 1);
            try (InputStream in = new java.io.FileInputStream(f)) {
                writePrivate(ctx, Pack.KOMENTATOR, rel, in);
            } catch (IOException ex) { continue; }
            if (new File(commentaryFolder(ctx), rel).length() == f.length() && f.delete()) count++;
        }
        return count;
    }

    private static void copy(InputStream in, OutputStream os) throws IOException {
        byte[] buf = new byte[64 * 1024];
        int r;
        while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
    }
}
