package com.keey.x;

import android.content.Context;
import android.content.res.AssetManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Installs the verified PES18 MINI patch team-flag pack into app-private storage.
 *
 * The source PNGs are indexed directly by PES Team ID in their original names
 * (emblem_<TEAM_ID>_f/r.png). F/R is preserved as supplied by the patch; this
 * class does not exchange licensing variants or infer logos from club names.
 */
public final class Pes18TeamFlagPack {
    private static final String ASSET_PATH = "club-logos/pes18-team-flags-v1.zip";
    private static final String PACK_FORMAT = "keeyx-pes18-team-flag-pack-v1";
    private static final String SOURCE_ARCHIVE_SHA256 =
            "992fad397b15a97729b64dc69d4ae2413da05d164caa45aba91ff6e122644f2d";
    private static final String SOURCE_EMBLEMA_CPK_SHA256 =
            "fa80af8e5dfdcf86bca0b3ad9b5dfe56b49e337dc330f1c967013e227fa2778a";
    private static final int MAX_PACK_BYTES = 16 * 1024 * 1024;
    private static final int MAX_MANIFEST_BYTES = 4 * 1024 * 1024;
    private static final int MAX_FLAG_BYTES = 2 * 1024 * 1024;
    private static final long MAX_TOTAL_FLAG_BYTES = 64L * 1024 * 1024;
    private static final int MAX_FLAG_COUNT = 1000;
    private static final Object LOCK = new Object();

    private static volatile boolean installed;
    private static volatile Map<Long, String> selectedPaths = new HashMap<>();

    private Pes18TeamFlagPack() { }

    /** Cheap existence check used to prioritize an embedded patch over stale remote crest caches. */
    public static boolean hasEmbeddedPack(Context context) {
        if (context == null) return false;
        try (InputStream ignored = context.getApplicationContext().getAssets().open(ASSET_PATH)) {
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Returns a full-size PNG for the PES team ID, or null when this patch has no matching crest. */
    public static File find(Context context, long teamId) {
        if (context == null || teamId <= 0) return null;
        try {
            ensureInstalled(context.getApplicationContext());
            String relative = selectedPaths.get(teamId);
            if (relative == null || !isSafeEntryPath(relative)) return null;
            File root = installDirectory(context.getApplicationContext());
            File result = new File(root, relative);
            String base = root.getCanonicalPath() + File.separator;
            if (!result.getCanonicalPath().startsWith(base) || !result.isFile()) return null;
            return result;
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Exposed for unit tests and manifest validation. */
    static boolean isSafeEntryPath(String path) {
        if (path == null) return false;
        return path.matches("flags/[1-9][0-9]{0,5}/[FR](_low)?\\.png");
    }

    /** Licensed R is preferred when supplied; otherwise preserve the available F/R source. */
    static String selectVariant(JSONObject variants) {
        if (variants == null) return null;
        String[] preferences = {"R_full", "F_full", "R_low", "F_low"};
        for (String key : preferences) {
            String path = variants.optString(key, "");
            if (isSafeEntryPath(path)) return path;
        }
        return null;
    }

    private static File installDirectory(Context context) {
        return new File(context.getNoBackupFilesDir(), "pes18-team-flags-v1");
    }

    private static void ensureInstalled(Context context) throws Exception {
        if (installed && markerValid(installDirectory(context))) return;
        synchronized (LOCK) {
            File root = installDirectory(context);
            if (installed && markerValid(root)) return;
            if (markerValid(root)) {
                selectedPaths = loadSelection(new JSONObject(readText(new File(root, "manifest.json"), MAX_MANIFEST_BYTES)));
                installed = true;
                return;
            }

            File parent = root.getParentFile();
            if (parent == null || (!parent.isDirectory() && !parent.mkdirs()))
                throw new IllegalStateException("Folder cache flag PES18 tidak tersedia.");
            File archive = new File(parent, "pes18-team-flags-v1.tmp.zip");
            File staging = new File(parent, "pes18-team-flags-v1.staging");
            deleteRecursively(staging);
            try {
                copyAsset(context.getAssets(), ASSET_PATH, archive, MAX_PACK_BYTES);
                extractAndVerify(archive, staging);
                deleteRecursively(root);
                if (!staging.renameTo(root))
                    throw new IllegalStateException("Tidak dapat memasang cache flag PES18.");
                installed = true;
            } catch (Exception e) {
                deleteRecursively(staging);
                installed = false;
                throw e;
            } finally {
                //noinspection ResultOfMethodCallIgnored
                archive.delete();
            }
        }
    }

    private static void extractAndVerify(File archiveFile, File staging) throws Exception {
        if (!staging.mkdirs() && !staging.isDirectory())
            throw new IllegalStateException("Folder sementara flag PES18 tidak dapat dibuat.");
        try (ZipFile zip = new ZipFile(archiveFile)) {
            ZipEntry manifestEntry = zip.getEntry("manifest.json");
            if (manifestEntry == null || manifestEntry.getSize() <= 0
                    || manifestEntry.getSize() > MAX_MANIFEST_BYTES)
                throw new IllegalArgumentException("Manifest paket flag PES18 tidak valid.");
            JSONObject manifest;
            try (InputStream in = zip.getInputStream(manifestEntry)) {
                manifest = new JSONObject(new String(readBounded(in, MAX_MANIFEST_BYTES), java.nio.charset.StandardCharsets.UTF_8));
            }
            if (!PACK_FORMAT.equals(manifest.optString("format", ""))
                    || !SOURCE_ARCHIVE_SHA256.equalsIgnoreCase(manifest.optString("source_archive_sha256", ""))
                    || !SOURCE_EMBLEMA_CPK_SHA256.equalsIgnoreCase(manifest.optString("source_inner_cpk_sha256", "")))
                throw new IllegalArgumentException("Identitas sumber paket flag PES18 tidak cocok.");

            JSONArray entries = manifest.optJSONArray("entries");
            if (entries == null || entries.length() <= 0 || entries.length() > MAX_FLAG_COUNT)
                throw new IllegalArgumentException("Daftar gambar flag PES18 di luar batas.");
            Map<String, JSONObject> expected = new HashMap<>();
            for (int i = 0; i < entries.length(); i++) {
                JSONObject row = entries.optJSONObject(i);
                if (row == null) throw new IllegalArgumentException("Metadata gambar flag tidak valid.");
                String relative = row.optString("output_path", "");
                if (!isSafeEntryPath(relative) || expected.put(relative, row) != null)
                    throw new IllegalArgumentException("Path gambar flag duplikat/tidak aman.");
                long size = row.optLong("payload_size", -1);
                if (size <= 0 || size > MAX_FLAG_BYTES || !isSha256(row.optString("sha256", "")))
                    throw new IllegalArgumentException("Ukuran/hash gambar flag tidak valid: " + relative);
            }

            long totalBytes = 0;
            int extracted = 0;
            for (ZipEntry entry : java.util.Collections.list(zip.entries())) {
                String name = entry.getName();
                if (entry.isDirectory()) continue;
                if ("manifest.json".equals(name)) continue;
                JSONObject meta = expected.get(name);
                if (meta == null || !isSafeEntryPath(name))
                    throw new IllegalArgumentException("Isi ZIP flag tidak terdaftar: " + name);
                long size = entry.getSize();
                if (size <= 0 || size > MAX_FLAG_BYTES || size != meta.optLong("payload_size", -1))
                    throw new IllegalArgumentException("Ukuran gambar flag tidak cocok: " + name);
                totalBytes += size;
                if (totalBytes > MAX_TOTAL_FLAG_BYTES)
                    throw new IllegalArgumentException("Paket flag PES18 melampaui batas total.");
                File target = new File(staging, name);
                File folder = target.getParentFile();
                if (folder == null || (!folder.isDirectory() && !folder.mkdirs()))
                    throw new IllegalStateException("Folder gambar flag tidak dapat dibuat.");
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                long written = 0;
                try (InputStream in = zip.getInputStream(entry);
                     FileOutputStream out = new FileOutputStream(target)) {
                    byte[] buffer = new byte[16 * 1024];
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        written += n;
                        if (written > size || written > MAX_FLAG_BYTES)
                            throw new IllegalArgumentException("Gambar flag melebihi ukuran: " + name);
                        digest.update(buffer, 0, n);
                        out.write(buffer, 0, n);
                    }
                    out.getFD().sync();
                }
                if (written != size || !hex(digest.digest()).equalsIgnoreCase(meta.optString("sha256", ""))) {
                    //noinspection ResultOfMethodCallIgnored
                    target.delete();
                    throw new IllegalArgumentException("SHA-256 gambar flag tidak cocok: " + name);
                }
                if (!validPngHeader(target, meta.optInt("width", 0), meta.optInt("height", 0))) {
                    //noinspection ResultOfMethodCallIgnored
                    target.delete();
                    throw new IllegalArgumentException("Header PNG gambar flag tidak valid: " + name);
                }
                extracted++;
            }
            if (extracted != expected.size())
                throw new IllegalArgumentException("Jumlah gambar flag tidak lengkap: " + extracted + "/" + expected.size());

            File manifestFile = new File(staging, "manifest.json");
            try (InputStream in = zip.getInputStream(manifestEntry);
                 FileOutputStream out = new FileOutputStream(manifestFile)) {
                byte[] bytes = readBounded(in, MAX_MANIFEST_BYTES);
                out.write(bytes);
                out.getFD().sync();
            }
            Map<Long, String> selection = loadSelection(manifest);
            if (selection.isEmpty())
                throw new IllegalArgumentException("Manifest tidak memuat pemetaan Team ID.");
            File stamp = new File(staging, ".verified");
            try (FileOutputStream out = new FileOutputStream(stamp)) {
                out.write((SOURCE_ARCHIVE_SHA256 + "\n" + SOURCE_EMBLEMA_CPK_SHA256).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.getFD().sync();
            }
            selectedPaths = selection;
        }
    }

    private static Map<Long, String> loadSelection(JSONObject manifest) {
        Map<Long, String> result = new HashMap<>();
        JSONObject teams = manifest.optJSONObject("teams");
        if (teams == null) return result;
        Iterator<String> keys = teams.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            try {
                long teamId = Long.parseLong(key);
                if (teamId <= 0) continue;
                String relative = selectVariant(teams.optJSONObject(key));
                if (relative != null) result.put(teamId, relative);
            } catch (NumberFormatException ignored) { }
        }
        return result;
    }

    private static boolean markerValid(File root) {
        File marker = new File(root, ".verified");
        File manifest = new File(root, "manifest.json");
        if (!marker.isFile() || !manifest.isFile()) return false;
        try {
            String stamp = readText(marker, 256).trim();
            if (!stamp.equals(SOURCE_ARCHIVE_SHA256 + "\n" + SOURCE_EMBLEMA_CPK_SHA256)) return false;
            JSONObject json = new JSONObject(readText(manifest, MAX_MANIFEST_BYTES));
            if (!PACK_FORMAT.equals(json.optString("format", ""))
                    || !SOURCE_ARCHIVE_SHA256.equalsIgnoreCase(json.optString("source_archive_sha256", ""))
                    || !SOURCE_EMBLEMA_CPK_SHA256.equalsIgnoreCase(json.optString("source_inner_cpk_sha256", "")))
                return false;
            selectedPaths = loadSelection(json);
            return !selectedPaths.isEmpty();
        } catch (Exception ignored) {
            return false;
        }
    }

    private static void copyAsset(AssetManager assets, String assetPath, File target, long limit) throws Exception {
        long total = 0;
        try (InputStream in = assets.open(assetPath);
             FileOutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[32 * 1024];
            int n;
            while ((n = in.read(buffer)) != -1) {
                total += n;
                if (total > limit) throw new IllegalArgumentException("Paket flag PES18 terlalu besar.");
                out.write(buffer, 0, n);
            }
            out.getFD().sync();
        }
        if (total <= 0) throw new IllegalArgumentException("Paket flag PES18 kosong.");
    }

    private static boolean validPngHeader(File file, int expectedWidth, int expectedHeight) throws Exception {
        if (expectedWidth <= 0 || expectedHeight <= 0 || expectedWidth > 4096 || expectedHeight > 4096)
            return false;
        try (InputStream in = new FileInputStream(file)) {
            byte[] header = new byte[24];
            int offset = 0;
            while (offset < header.length) {
                int n = in.read(header, offset, header.length - offset);
                if (n < 0) return false;
                offset += n;
            }
            if (header[0] != (byte) 0x89 || header[1] != 'P' || header[2] != 'N'
                    || header[3] != 'G' || header[4] != 13 || header[5] != 10
                    || header[6] != 26 || header[7] != 10)
                return false;
            int width = readInt(header, 16);
            int height = readInt(header, 20);
            return width == expectedWidth && height == expectedHeight;
        }
    }

    private static int readInt(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xff) << 24) | ((bytes[offset + 1] & 0xff) << 16)
                | ((bytes[offset + 2] & 0xff) << 8) | (bytes[offset + 3] & 0xff);
    }

    private static boolean isSha256(String value) {
        return value != null && value.matches("(?i)[0-9a-f]{64}");
    }

    private static byte[] readBounded(InputStream in, int limit) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (out.size() + n > limit) throw new IllegalArgumentException("Metadata paket flag terlalu besar.");
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    private static String readText(File file, int limit) throws Exception {
        try (InputStream in = new FileInputStream(file)) {
            return new String(readBounded(in, limit), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) out.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return out.toString();
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursively(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
