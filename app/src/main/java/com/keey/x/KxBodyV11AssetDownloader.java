package com.keey.x;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Downloads the verified Body Global Model v11 source archive into app-private storage.
 * This deliberately does not extract or activate PES assets: runtime format conversion,
 * model assembly, and in-game deformation still require separate validation.
 */
public final class KxBodyV11AssetDownloader {
    public static final String PACK_ID = "body-global-model-v11";
    public static final String FILE_NAME = "New.Body.Global.Model.v11.zip";
    public static final long EXPECTED_BYTES = 62480376L;
    public static final String EXPECTED_SHA256 =
            "177d7350c27326b4b0f42c0d35ed165babb029cc16d6824985c3ed63fb6ca84a";
    public static final String DOWNLOAD_URL =
            "https://github.com/keeyx666/Native-Project/releases/download/leeyx-body-v11/New.Body.Global.Model.v11.zip";

    public interface Listener {
        void onProgress(long downloadedBytes, long totalBytes);
        void onComplete(File verifiedArchive);
        void onError(String message);
    }

    private static volatile boolean running;
    private KxBodyV11AssetDownloader() { }

    public static boolean isRunning() { return running; }

    public static File getArchive(Context context) {
        return new File(new File(new File(context.getNoBackupFilesDir(), "body-packs"), PACK_ID), FILE_NAME);
    }

    public static boolean isVerified(Context context) {
        File archive = getArchive(context);
        if (!archive.isFile() || archive.length() != EXPECTED_BYTES) return false;
        try { return EXPECTED_SHA256.equals(sha256(archive)); }
        catch (Exception ignored) { return false; }
    }

    /** Starts one background download. Listener callbacks are delivered on the main thread. */
    public static synchronized void download(Context context, Listener listener) {
        if (running) {
            postError(listener, "Unduhan paket Body sedang berjalan.");
            return;
        }
        final Context app = context.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        if (isVerified(app)) {
            main.post(() -> listener.onComplete(getArchive(app)));
            return;
        }
        running = true;
        new Thread(() -> {
            File target = getArchive(app);
            File parent = target.getParentFile();
            File partial = new File(parent, FILE_NAME + ".part");
            HttpURLConnection connection = null;
            try {
                if (!parent.isDirectory() && !parent.mkdirs()) throw new Exception("Folder paket tidak dapat dibuat.");
                long free = parent.getUsableSpace();
                if (free < EXPECTED_BYTES + (8L << 20)) throw new Exception("Ruang penyimpanan tidak cukup untuk paket Body v11.");
                connection = (HttpURLConnection) new URL(DOWNLOAD_URL).openConnection();
                connection.setInstanceFollowRedirects(true);
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(30000);
                connection.setRequestMethod("GET");
                connection.setRequestProperty("User-Agent", "KeeyX-Asset-Downloader/1");
                int status = connection.getResponseCode();
                if (status != HttpURLConnection.HTTP_OK) throw new Exception("Server mengembalikan HTTP " + status + ".");
                long contentLength = connection.getContentLengthLong();
                if (contentLength > 0 && contentLength != EXPECTED_BYTES) throw new Exception("Ukuran paket dari server tidak sesuai manifest.");
                long done = 0;
                byte[] buffer = new byte[64 * 1024];
                try (InputStream in = connection.getInputStream(); FileOutputStream out = new FileOutputStream(partial, false)) {
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        done += n;
                        if (done > EXPECTED_BYTES) throw new Exception("Ukuran unduhan melebihi ukuran manifest.");
                        out.write(buffer, 0, n);
                        if (done == n || done % (512 * 1024) < n) {
                            final long progress = done;
                            main.post(() -> listener.onProgress(progress, EXPECTED_BYTES));
                        }
                    }
                    out.getFD().sync();
                }
                if (done != EXPECTED_BYTES) throw new Exception("Unduhan belum lengkap (" + done + "/" + EXPECTED_BYTES + " byte).");
                if (!EXPECTED_SHA256.equals(sha256(partial))) throw new Exception("SHA-256 tidak cocok. Paket ditolak.");
                if (target.exists() && !target.delete()) throw new Exception("Paket lama tidak dapat diganti.");
                if (!partial.renameTo(target)) throw new Exception("Tidak dapat menyimpan paket terverifikasi.");
                main.post(() -> listener.onComplete(target));
            } catch (Exception e) {
                // Keep no corrupt partial archive; a later retry starts from a clean file.
                //noinspection ResultOfMethodCallIgnored
                partial.delete();
                String message = e.getMessage() == null ? "Unduhan gagal." : e.getMessage();
                main.post(() -> listener.onError(message));
            } finally {
                if (connection != null) connection.disconnect();
                running = false;
            }
        }, "keeyx-body-v11-download").start();
    }

    private static void postError(Listener listener, String message) {
        new Handler(Looper.getMainLooper()).post(() -> listener.onError(message));
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int n;
            while ((n = in.read(buffer)) != -1) digest.update(buffer, 0, n);
        }
        StringBuilder out = new StringBuilder(64);
        for (byte b : digest.digest()) out.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        return out.toString();
    }
}
