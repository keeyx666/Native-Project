package com.keey.x;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Memasang mod PES 2018 dari zip (boleh ber-password AES/ZipCrypto) ke folder tujuan pilihan pemain
 * (Storage Access Framework). Tiap mod jadi satu subfolder: files/patch/&lt;subfolder&gt;/.
 */
public final class PesModInstaller {
    static final String PREFS = "kx_pesmod";
    static final String KEY_TREE = "tree";
    public static final String PORT_PATCH_DOC = "primary:Android/data/com.pes2018.port/files/patch";
    static final String KEY_TARGET = "target";
    /** Aplikasi PES 2018 tujuan mod: nama tampilan + nama paket (patch di Android/data/<paket>/files/patch). */
    public static final String[][] TARGETS = {{"Port", "com.pes2018.port"}, {"Elmahwos", "com.elmahwos.pes2018"}};

    public static int target(Context c) {
        int t = prefs(c).getInt(KEY_TARGET, 0);
        return t >= 0 && t < TARGETS.length ? t : 0;
    }

    public static void setTarget(Context c, int t) { prefs(c).edit().putInt(KEY_TARGET, t).apply(); }

    /** Mis. "Android/data/com.pes2018.port/files/patch". */
    public static String patchPath(Context c) { return "Android/data/" + TARGETS[target(c)][1] + "/files/patch"; }

    public static String patchDoc(Context c) { return "primary:" + patchPath(c); }

    public interface Progress { void update(long done, long total, String file); }

    private PesModInstaller() { }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    public static Uri tree(Context c) {
        String s = prefs(c).getString(KEY_TREE, null);
        return s == null ? null : Uri.parse(s);
    }

    public static void setTree(Context c, Uri u) {
        try {
            c.getContentResolver().takePersistableUriPermission(u,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (SecurityException ignored) { }
        prefs(c).edit().putString(KEY_TREE, u.toString()).apply();
    }

    /** Jalur yang mudah dibaca, mis. "Android/data/com.pes2018.port/files/patch". */
    public static String describeTree(Uri u) {
        if (u == null) return null;
        try {
            String id = DocumentsContract.getTreeDocumentId(u);
            int i = id.indexOf(':');
            String vol = i < 0 ? "" : id.substring(0, i);
            String path = i < 0 ? id : id.substring(i + 1);
            return ("primary".equals(vol) ? "" : vol + ": ") + (path.isEmpty() ? "/" : path);
        } catch (RuntimeException e) {
            return u.toString();
        }
    }

    public static boolean isPortFolder(Uri u) {
        try {
            String id = DocumentsContract.getTreeDocumentId(u);
            for (String[] t : TARGETS) if (("primary:Android/data/" + t[1] + "/files/patch").equals(id)) return true;
            return false;
        } catch (RuntimeException e) { return false; }
    }

    /** Daftar mod terpasang: subfolder → judul & pilihan. */
    public static Map<String, String> installed(Context c) {
        Map<String, String> out = new java.util.TreeMap<>();
        for (Map.Entry<String, ?> e : prefs(c).getAll().entrySet())
            if (e.getKey().startsWith("mod:")) out.put(e.getKey().substring(4), String.valueOf(e.getValue()));
        return out;
    }

    // ------------------------------------------------------------------ membuka zip

    /** Zip yang sudah dibuka beserta hasil pemindaian. Tutup dengan close(). */
    public static final class Opened implements java.io.Closeable {
        public final String name;
        public final List<PesMods.Plan> plans;
        public final boolean encrypted;
        final ZipFile zip;
        final ParcelFileDescriptor pfd;
        final File temp;

        Opened(String name, List<PesMods.Plan> plans, boolean encrypted, ZipFile zip, ParcelFileDescriptor pfd, File temp) {
            this.name = name;
            this.plans = plans;
            this.encrypted = encrypted;
            this.zip = zip;
            this.pfd = pfd;
            this.temp = temp;
        }

        @Override public void close() {
            try { zip.close(); } catch (Exception ignored) { }
            try { if (pfd != null) pfd.close(); } catch (Exception ignored) { }
            if (temp != null) temp.delete();
        }
    }

    public static String builtInPassword() { return DataPackManager.deobf(BuildConfig.KEEYX_MOD_PW_OBF); }

    /**
     * Buka zip dari Uri. Dibaca langsung lewat /proc/self/fd (tanpa salin) bila bisa; jika tidak, disalin ke cache.
     * @param password null = pakai password bawaan build (bila zip terkunci)
     */
    public static Opened open(Context c, Uri uri, String password) throws Exception {
        ContentResolver cr = c.getContentResolver();
        String name = displayName(cr, uri);
        ParcelFileDescriptor pfd = cr.openFileDescriptor(uri, "r");
        File f = new File("/proc/self/fd/" + pfd.getFd());
        File temp = null;
        if (!f.canRead()) {
            pfd.close();
            pfd = null;
            temp = new File(c.getCacheDir(), "mod-" + System.currentTimeMillis() + ".zip");
            try (InputStream in = cr.openInputStream(uri); OutputStream out = new FileOutputStream(temp)) { copy(in, out, null, 0, 0, null); }
            f = temp;
        }
        ZipFile zip = new ZipFile(f);
        if (!zip.isValidZipFile()) {
            zip.close();
            if (pfd != null) pfd.close();
            if (temp != null) temp.delete();
            throw new IOException("Bukan file zip yang valid.");
        }
        boolean enc = zip.isEncrypted();
        if (enc) {
            String pw = password != null ? password : builtInPassword();
            if (pw == null || pw.isEmpty()) {
                zip.close();
                if (pfd != null) pfd.close();
                if (temp != null) temp.delete();
                throw new WrongPassword();
            }
            zip.setPassword(pw.toCharArray());
        }
        List<String> names = new ArrayList<>();
        Map<String, Long> sizes = new HashMap<>();
        for (FileHeader h : zip.getFileHeaders()) {
            String n = h.getFileName().replace('\\', '/');
            names.add(h.isDirectory() && !n.endsWith("/") ? n + "/" : n);
            sizes.put(n, h.getUncompressedSize());
        }
        Opened o = new Opened(name, PesMods.scan(name, names, sizes), enc, zip, pfd, temp);
        if (enc) {
            // uji password pada file terkecil
            FileHeader smallest = null;
            for (FileHeader h : zip.getFileHeaders()) if (!h.isDirectory() && (smallest == null || h.getUncompressedSize() < smallest.getUncompressedSize())) smallest = h;
            if (smallest != null) {
                try (InputStream in = zip.getInputStream(smallest)) {
                    byte[] buf = new byte[8192];
                    while (in.read(buf) > 0) { }
                } catch (Exception e) {
                    o.close();
                    throw new WrongPassword();
                }
            }
        }
        return o;
    }

    public static final class WrongPassword extends Exception {
        public WrongPassword() { super("Password zip salah atau belum diisi."); }
    }

    static String displayName(ContentResolver cr, Uri uri) {
        try (Cursor cur = cr.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst()) {
                String n = cur.getString(0);
                if (n != null) return n;
            }
        } catch (RuntimeException ignored) { }
        String p = uri.getLastPathSegment();
        return p == null ? "mod.zip" : p.substring(p.lastIndexOf('/') + 1);
    }

    // ------------------------------------------------------------------ memasang

    public static void install(Context c, Opened z, PesMods.Plan plan, PesMods.Option opt, Progress cb) throws Exception {
        Uri tree = tree(c);
        if (tree == null) throw new IllegalStateException("Pilih folder tujuan dulu.");
        ContentResolver cr = c.getContentResolver();
        Uri root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        // ganti pilihan = hapus subfolder lama lalu buat baru
        Uri old = findChild(cr, tree, root, plan.folder);
        if (old != null) DocumentsContract.deleteDocument(cr, old);
        Uri dir = DocumentsContract.createDocument(cr, root, DocumentsContract.Document.MIME_TYPE_DIR, plan.folder);
        if (dir == null) throw new IOException("Tidak bisa membuat folder " + plan.folder + " di tujuan.");
        long total = 0, done = 0;
        for (String f : opt.files) total += Math.max(0, z.zip.getFileHeader(f).getUncompressedSize());
        byte[] buf = new byte[256 * 1024];
        for (String f : opt.files) {
            FileHeader h = z.zip.getFileHeader(f);
            String name = PesMods.base(f);
            Uri out = DocumentsContract.createDocument(cr, dir, "application/octet-stream", name);
            if (out == null) throw new IOException("Tidak bisa membuat " + name);
            try (InputStream in = z.zip.getInputStream(h); OutputStream os = cr.openOutputStream(out, "w")) {
                done = copy(in, os, buf, done, total, (d, t) -> { if (cb != null) cb.update(d, t, name); });
            }
        }
        prefs(c).edit().putString("mod:" + plan.folder, plan.complete ? plan.title : plan.title + " — " + opt.label).apply();
    }

    /**
     * Install a verified Release CPK/game file as an isolated patch folder.
     * Reuses the app's SAF target and installed-mod index used by ZIP-based mods.
     */
    public static void installReleaseGameFile(Context c, ReleaseAssetManager.Asset asset,
                                              File source, Progress cb) throws Exception {
        if (asset == null || !asset.canInstallGameFile())
            throw new IOException("Aset ini bukan file game yang didukung pemasang.");
        if (source == null || !source.isFile() || !source.getName().equals(asset.name)
                || source.length() != asset.size)
            throw new IOException("File game lokal tidak cocok dengan katalog Release.");
        if (!ReleaseAssetManager.isVerified(c, asset))
            throw new IOException("SHA-256 file game tidak cocok. Unduh ulang sebelum memasang.");

        Uri tree = tree(c);
        if (tree == null) throw new IllegalStateException("Pilih folder patch tujuan dulu.");
        if (!isPortFolder(tree))
            throw new IllegalStateException("Folder tujuan harus files/patch milik PES 2018 Port atau Elmahwos.");

        ContentResolver cr = c.getContentResolver();
        Uri root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        String title = PesMods.cleanTitle(asset.name);
        String folder = "kx_release_" + PesMods.slug(title);
        Uri previous = findChild(cr, tree, root, folder);
        if (previous != null && !DocumentsContract.deleteDocument(cr, previous))
            throw new IOException("Patch lama tidak dapat diganti.");

        Uri destination = DocumentsContract.createDocument(cr, root,
                DocumentsContract.Document.MIME_TYPE_DIR, folder);
        if (destination == null) throw new IOException("Folder patch " + folder + " tidak dapat dibuat.");

        try {
            Uri outputFile = DocumentsContract.createDocument(cr, destination,
                    "application/octet-stream", asset.name);
            if (outputFile == null) throw new IOException("File " + asset.name + " tidak dapat dibuat di folder patch.");
            byte[] buffer = new byte[256 * 1024];
            try (InputStream input = new FileInputStream(source);
                 OutputStream output = cr.openOutputStream(outputFile, "w")) {
                if (output == null) throw new IOException("Aliran tulis ke folder patch tidak tersedia.");
                copy(input, output, buffer, 0L, asset.size,
                        (done, total) -> { if (cb != null) cb.update(done, total, asset.name); });
            }
            prefs(c).edit().putString("mod:" + folder, title).apply();
        } catch (Exception error) {
            try { DocumentsContract.deleteDocument(cr, destination); } catch (Exception ignored) { }
            throw error;
        }
    }

    /** Hapus subfolder mod dari tujuan. */
    public static void remove(Context c, String folder) throws Exception {
        Uri tree = tree(c);
        if (tree != null) {
            ContentResolver cr = c.getContentResolver();
            Uri root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
            Uri old = findChild(cr, tree, root, folder);
            if (old != null) DocumentsContract.deleteDocument(cr, old);
        }
        prefs(c).edit().remove("mod:" + folder).apply();
    }

    static Uri findChild(ContentResolver cr, Uri tree, Uri parent, String name) {
        Uri kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(parent));
        try (Cursor cur = cr.query(kids, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            while (cur != null && cur.moveToNext()) {
                if (name.equals(cur.getString(1))) return DocumentsContract.buildDocumentUriUsingTree(tree, cur.getString(0));
            }
        } catch (RuntimeException ignored) { }
        return null;
    }

    interface Tick { void at(long done, long total); }

    static long copy(InputStream in, OutputStream out, byte[] buf, long done, long total, Tick t) throws IOException {
        if (buf == null) buf = new byte[256 * 1024];
        long last = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            done += n;
            if (t != null && done - last > 2 * 1024 * 1024) { last = done; t.at(done, total); }
        }
        if (t != null) t.at(done, total);
        return done;
    }
}
