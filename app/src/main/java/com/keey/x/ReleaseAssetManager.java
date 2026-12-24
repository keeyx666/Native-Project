package com.keey.x;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Verified on-demand access to the current assets published in Release leeyx-body-v11. */
public final class ReleaseAssetManager {
    public static final String RELEASE_TAG = "leeyx-body-v11";
    public static final int TOTAL_ASSETS = 35;
    public static final long TOTAL_BYTES = 20058098481L;

    public enum Category {
  GAME_DATA("FILE DATA GAME", "CPK dan file data game. Setelah SHA-256 cocok, file dapat dipasang ke folder patch yang dipilih melalui sistem pemasang mod KeeyX."),
  PATCH_ARCHIVE("PAKET PATCH ZIP", "ZIP dapat dibuka lewat pemasang Mod PES KeeyX. Isi diperiksa dulu dan setiap rencana pemasangan tetap memerlukan konfirmasi."),
  SPLIT_ARCHIVE("ARSIP CONTENT RAR TERPECAH", "Unduh semua bagian dengan nama part1 sampai part7. Satu bagian tidak dapat dipasang sendiri; penggabungan dan ekstraksi otomatis belum diaktifkan."),
  METADATA("METADATA ARSIP", "File pendamping untuk menjelaskan set arsip terpecah; tidak diterapkan sebagai data game."),
  SAVE_BACKUP("CADANGAN SAVE", "File cadangan. Hanya KeeyX .Xsave yang dapat dimuat melalui editor; format .imlsave dan .efsave.zip hanya disimpan sebagai arsip."),
  SOUNDTRACK("PAKET SOUNDTRACK", "Arsip soundtrack opsional. Diunduh dan diverifikasi saja; tidak diaktifkan otomatis atau mengubah aturan VIP."),
  ARCHIVE_REFERENCE("ARSIP REFERENSI", "0.zip dipertahankan sebagai arsip referensi. Tidak dianalisis atau diterapkan sebagai patch."),
  REFERENCE_APK("APK REFERENSI", "File APK hanya disimpan dan diverifikasi sebagai referensi. KeeyX tidak memasang atau menjalankan APK Release.");
        public final String title;
        public final String usage;
        Category(String title, String usage) { this.title = title; this.usage = usage; }
    }

    private static final List<Asset> ASSETS = Collections.unmodifiableList(Arrays.asList(
        new Asset(23, "0.zip", 2798624L, "04d642ba059d6912b5e0423793b9fcc8fb56e2b6f87938f4fab1c52bbd661699", 927355906L, Category.ARCHIVE_REFERENCE),
        new Asset(24, "73efootball-V9-20261206-171710.efsave.zip", 7470682L, "96e45fafba1ae6248a60840170cf922c245f431b5d618007aafbb30bbe195142", 919840176L, Category.SAVE_BACKUP),
        new Asset(25, "73ML-S7-20261205-0145-v4-cadangan-sebelum-kompres-120235-cadangan-sebelum-kompres-133120.imlsave", 2440461L, "b7e80e15591cfc87b75535310098aa1d41d0164d8db4e4057f7de77b98d3c114", 919842867L, Category.SAVE_BACKUP),
        new Asset(26, "bahasa_indo.zip", 442197L, "38823c4d46f95286823ba593c384045533b9e254fe149c54f64a98f9fff0c07a", 926668361L, Category.PATCH_ARCHIVE),
        new Asset(1, "COACH-MANAGER.MASTERLEAGUE.zip", 237506420L, "ac97cc961bef71db2f12835555c2e25b482d53a815e26ff9d82a2d3ae9e49398", 898474431L, Category.PATCH_ARCHIVE),
        new Asset(27, "content.rar.part1", 1680218709L, "474c9efd22c89915a74699dc4a4956f8ccd012330dfce99fb2f541451a7db68c", 926766253L, Category.SPLIT_ARCHIVE),
        new Asset(28, "content.rar.part2", 1680218709L, "f7615c57d25bfb6137d0251826346399835c3c63abc8a5f71eccf6760881c927", 926780121L, Category.SPLIT_ARCHIVE),
        new Asset(29, "content.rar.part3", 1680218709L, "ce78f3fe9248e5c893811ebf51db5708da86afe102e15d25ee17716af285fc0f", 926789386L, Category.SPLIT_ARCHIVE),
        new Asset(30, "content.rar.part4", 1680218709L, "b6d25ccbdc6eeafcf7cc11210b414d7e7313c31901c9090a167d814a93b3d014", 926803566L, Category.SPLIT_ARCHIVE),
        new Asset(31, "content.rar.part5", 1680218709L, "cd66a398258ace0a86f0171b759684e7b6a457a8700fec1122743e8ca5326101", 926812625L, Category.SPLIT_ARCHIVE),
        new Asset(32, "content.rar.part6", 1680218709L, "c558b991e1ec13f539cb7c9fd33607d8607f97d62628a5176a43e3df884a1284", 926823535L, Category.SPLIT_ARCHIVE),
        new Asset(33, "content.rar.part7", 1680218710L, "ef3619afc6352decfc2440df8304e39ecfe2d1d73183080b93d5f3541cb0a214", 926833260L, Category.SPLIT_ARCHIVE),
        new Asset(34, "content.rar.split_metadata.json", 1699L, "1b5027d09acd0ada9d338ad2afd2efde626732bc03472a7e5322c16d04cae67c", 926842304L, Category.METADATA),
        new Asset(2, "dt32_x36.cpk", 267567962L, "4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b", 897214392L, Category.GAME_DATA),
        new Asset(3, "dt33_x36.cpk", 43335503L, "9d84d3424795a5326be1c34e275a1bef730aafec3800d3f6ae155a1c58e18032", 897214041L, Category.GAME_DATA),
        new Asset(4, "dt34_x36.cpk", 210993034L, "bbddf961362c7984a7301b4baa58aa17eb80a719bfec3aeac057c974e58a80f4", 897212015L, Category.GAME_DATA),
        new Asset(5, "dt35_x36.cpk", 101075947L, "39facce84f3c92eb4e59d317291b47cc5843d0253d0829079bf8f9dd2304fd51", 897213449L, Category.GAME_DATA),
        new Asset(6, "dt36_x36.cpk", 1720875070L, "182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347", 897201581L, Category.GAME_DATA),
        new Asset(7, "dt40_all.cpk", 156810330L, "d47885e08f2f356f3397722fa2804fb5694d93975369afc936ba63b5fed61f7b", 897200603L, Category.GAME_DATA),
        new Asset(9, "dt41_eng_all.cpk", 564536076L, "fb5acc5f17c96b8b23ce0215cbc1ecf62750c4ee7b0c95b1a4c74876aa7b44cb", 897195604L, Category.GAME_DATA),
        new Asset(10, "dt42_x36.cpk", 68122L, "caf501f13f72f86cec5be8a56abb70ad5912a5c287b156e8d2cb80bec86a2807", 897195454L, Category.GAME_DATA),
        new Asset(12, "dt43_eng_x36.cpk", 264302L, "bfdef6cb5b1bad2bfff78fe3fd348d92e0300daa839ba7da3495442078671629", 897195525L, Category.GAME_DATA),
        new Asset(13, "dt44_all.cpk", 881862840L, "e4ef242f511dab103804ed4e2e62ff464840b8ba402a7e043e748568a6f5e87e", 897191478L, Category.GAME_DATA),
        new Asset(14, "dt70_x36.cpk", 416431776L, "6bc70f45d0f3bad14b5b67c86eb5de917ccabbb7e95843944da0da4e62daa095", 897188404L, Category.GAME_DATA),
        new Asset(15, "dt90_x36.cpk", 1819080L, "2900002264f39493102116593be050b882a8099c588d661dee216963ab39b786", 897191133L, Category.GAME_DATA),
        new Asset(35, "KeeyX-NonVIP-Soundtrack-Pack.zip", 40367204L, "b8479104fff4e1cad41a284d4066474f6d80eab343a47840adc298204fb455ab", 910989527L, Category.SOUNDTRACK),
        new Asset(36, "KeeyX-save-updated-nopass.Xsave", 1409492L, "413646985ce178371b77731e61be647a4d2211aa9a432e3ac374a303c120b6c3", 919841731L, Category.SAVE_BACKUP),
        new Asset(16, "MINI.PATCH.PES18.V1.zip", 2074976814L, "992fad397b15a97729b64dc69d4ae2413da05d164caa45aba91ff6e122644f2d", 895265278L, Category.PATCH_ARCHIVE),
        new Asset(18, "nxeart", 729088L, "964ace6be4f0ffb757a25f4a0c957fbb138027a8b19ae471f45831ad53c20b7f", 897191271L, Category.GAME_DATA),
        new Asset(19, "PATCH.TURF_PITCH_RUMPUT.zip", 348932442L, "2f915196c03339f6304bf4308383c95e53e6cc9213ddd3456d6593e72097f720", 898467406L, Category.PATCH_ARCHIVE),
        new Asset(37, "pes18_elitevippatch_upd2627_callname.1.zip", 807992368L, "d837a165edfe96986b4586605269c99205b3000b6be66971ad28e0a35b9cb4ab", 926657623L, Category.PATCH_ARCHIVE),
        new Asset(38, "PES_2018_P_com.pes2018.port_V_v1.0-22.12.1905.apk", 182558222L, "afbe04a59c89dfb414fa46ee54523b8619a0c80c7a35c65c4681ec55fc20a167", 926654929L, Category.REFERENCE_APK),
        new Asset(20, "ROOM.PRESS.CONFERENCE.MASTERLEAGUE.zip", 62552154L, "e0c3d27f6583246f2209e8bde257263d751b7a2fb05fa82d3df63c2852268ed7", 898479012L, Category.PATCH_ARCHIVE),
        new Asset(21, "SCOREBOARD.PES2018.PORT.zip", 152328232L, "e6f7c562af6bd147a57072b38860b7fd5cbbc5eebf85f7f063e35b0c83593d19", 898481292L, Category.PATCH_ARCHIVE),
        new Asset(22, "su2008d200_00000000", 8421376L, "bf678be98ecddee752748927c59d0d86f72d920ff48efc88b2e5eaf8d9d7c8dd", 897191341L, Category.GAME_DATA)
    ));

    public static final class Asset {
        public final int id;
        public final String name;
        public final long size;
        public final String sha256;
        public final long githubAssetId;
        public final Category category;

        private Asset(int id, String name, long size, String sha256, long githubAssetId, Category category) {
            this.id = id;
            this.name = name;
            this.size = size;
            this.sha256 = sha256;
            this.githubAssetId = githubAssetId;
            this.category = category;
        }

        public String downloadUrl() {
            return "https://github.com/keeyx666/Native-Project/releases/download/"
                    + RELEASE_TAG + "/" + name;
        }
        public boolean canAnalyzeAsModZip() { return category == Category.PATCH_ARCHIVE; }
        public boolean canInstallGameFile() { return category == Category.GAME_DATA && PesMods.isGameFile(name); }
        public boolean canImportKeeyXSave() { return name.toLowerCase(Locale.ROOT).endsWith(".xsave"); }
        public boolean isReferenceOnly() { return category == Category.REFERENCE_APK || category == Category.ARCHIVE_REFERENCE; }
        public String verifiedActionLabel() {
            if (canInstallGameFile()) return "Pasang ke folder patch";
            if (canAnalyzeAsModZip()) return "Analisis & pasang";
            if (canImportKeeyXSave()) return "Impor save";
            return "Tersimpan terverifikasi";
        }
    }

    public interface Listener {
        void onProgress(Asset asset, long done, long total);
        void onComplete(Asset asset, File file);
        void onError(Asset asset, String message);
    }

    private ReleaseAssetManager() { }

    public static List<Asset> assets() { return ASSETS; }
    public static List<Asset> assets(Category category) {
        java.util.ArrayList<Asset> out = new java.util.ArrayList<>();
        for (Asset asset : ASSETS) if (asset.category == category) out.add(asset);
        return Collections.unmodifiableList(out);
    }
    public static Asset find(int id) {
        for (Asset asset : ASSETS) if (asset.id == id) return asset;
        return null;
    }
    public static Asset findByName(String name) {
        if (name != null) for (Asset asset : ASSETS) if (asset.name.equals(name)) return asset;
        return null;
    }
    public static File directory(Context context) {
        return new File(context.getApplicationContext().getFilesDir(), "release-v11");
    }
    public static File installedFile(Context context, Asset asset) {
        return new File(directory(context), asset.name);
    }
    public static boolean hasExpectedSize(Context context, Asset asset) {
        if (asset == null) return false;
        File file = installedFile(context, asset);
        return file.isFile() && file.length() == asset.size;
    }

    public static boolean isVerified(Context context, Asset asset) {
        if (asset == null) return false;
        File file = installedFile(context, asset);
        if (!file.isFile() || file.length() != asset.size) return false;
        try { return asset.sha256.equalsIgnoreCase(hash(file)); }
        catch (Exception ignored) { return false; }
    }

    /** Verify an already stored file only when the user selects it; avoid rehashing multi-GB assets on screen entry. */
    public static void verifyStored(Context context, Asset asset, Listener listener) {
        if (asset == null) {
            listener.onError(null, "Aset tidak dikenal.");
            return;
        }
        final Context app = context.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            File file = installedFile(app, asset);
            try {
                if (!file.isFile() || file.length() != asset.size)
                    throw new IOException("File tersimpan tidak ada atau ukurannya berubah.");
                if (!asset.sha256.equalsIgnoreCase(hash(file)))
                    throw new IOException("SHA-256 file tersimpan tidak cocok.");
                main.post(() -> listener.onComplete(asset, file));
            } catch (Exception error) {
                String message = error.getMessage() == null ? "Verifikasi gagal." : error.getMessage();
                main.post(() -> listener.onError(asset, message));
            }
        }, "keeyx-release-verify-" + asset.id).start();
    }
    public static String humanSize(long bytes) {
        if (bytes >= 1000000000L) return String.format(Locale.ROOT, "%.2f GB", bytes / 1000000000.0);
        if (bytes >= 1000000L) return String.format(Locale.ROOT, "%.1f MB", bytes / 1000000.0);
        return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
    }

    /** Download only the selected item. Partial transfers resume and accepted files require exact size + SHA-256. */
    public static void download(Context context, Asset asset, Listener listener) {
        if (asset == null) {
            listener.onError(null, "Aset tidak dikenal.");
            return;
        }
        final Context app = context.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            File dir = directory(app);
            File partial = new File(dir, asset.name + ".part");
            File target = installedFile(app, asset);
            try {
                if (!dir.exists() && !dir.mkdirs()) throw new IOException("Folder data tidak dapat dibuat.");
                long partialBytes = partial.isFile() ? partial.length() : 0L;
                long required = Math.max(0L, asset.size - partialBytes) + (32L << 20);
                if (new StatFs(dir.getAbsolutePath()).getAvailableBytes() < required)
                    throw new IOException("Ruang penyimpanan tidak cukup untuk aset ini dan file sementara.");

                if (target.isFile() && target.length() == asset.size
                        && asset.sha256.equalsIgnoreCase(hash(target))) {
                    main.post(() -> listener.onComplete(asset, target));
                    return;
                }
                if (target.exists() && !target.delete())
                    throw new IOException("File lama tidak dapat diganti.");

                transfer(asset, partial, main, listener);
                if (!partial.isFile() || partial.length() != asset.size)
                    throw new IOException("Ukuran file tidak cocok; unduhan dapat dicoba lagi.");
                if (!asset.sha256.equalsIgnoreCase(hash(partial))) {
                    partial.delete();
                    throw new IOException("SHA-256 tidak cocok; file ditolak.");
                }
                if (!partial.renameTo(target)) copyMove(partial, target);
                main.post(() -> listener.onComplete(asset, target));
            } catch (Exception error) {
                String message = error.getMessage() == null
                        ? error.getClass().getSimpleName() : error.getMessage();
                main.post(() -> listener.onError(asset, message));
            }
        }, "keeyx-release-" + asset.id).start();
    }

    private static void transfer(Asset asset, File partial, Handler main, Listener listener) throws IOException {
        long offset = partial.isFile() ? partial.length() : 0L;
        if (offset > asset.size) {
            if (!partial.delete()) throw new IOException("Unduhan parsial tidak dapat dihapus.");
            offset = 0L;
        }

        HttpURLConnection connection = openDownloadConnection(asset.downloadUrl(), offset);
        try {
            int code = connection.getResponseCode();
            if (offset > 0L && code == HttpURLConnection.HTTP_OK) {
                try (RandomAccessFile file = new RandomAccessFile(partial, "rw")) { file.setLength(0L); }
                offset = 0L;
            } else if (offset > 0L && code != HttpURLConnection.HTTP_PARTIAL) {
                throw new IOException("Server menolak resume (HTTP " + code + ").");
            } else if (offset == 0L && code != HttpURLConnection.HTTP_OK) {
                throw new IOException("Unduhan gagal (HTTP " + code + ").");
            }

            try (InputStream input = connection.getInputStream();
                 FileOutputStream output = new FileOutputStream(partial, offset > 0L)) {
                byte[] buffer = new byte[256 * 1024];
                int count;
                long done = offset;
                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                    done += count;
                    final long progress = done;
                    main.post(() -> listener.onProgress(asset, progress, asset.size));
                }
                output.getFD().sync();
            }
        } finally {
            connection.disconnect();
        }
    }

    /** Follow only HTTPS redirects to GitHub's published release-asset hosts. */
    private static HttpURLConnection openDownloadConnection(String address, long offset) throws IOException {
        String current = address;
        for (int redirect = 0; redirect <= 6; redirect++) {
            URL url = new URL(current);
            String host = url.getHost() == null ? "" : url.getHost().toLowerCase(Locale.ROOT);
            if (!"https".equalsIgnoreCase(url.getProtocol())
                    || !(host.equals("github.com")
                    || host.equals("release-assets.githubusercontent.com")
                    || host.equals("objects.githubusercontent.com"))) {
                throw new IOException("Pengalihan unduhan ditolak: host HTTPS tidak tepercaya.");
            }
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(30000);
            connection.setReadTimeout(60000);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("User-Agent", "KeeyX-Native");
            connection.setRequestProperty("Accept", "application/octet-stream,*/*");
            connection.setRequestProperty("Accept-Encoding", "identity");
            if (offset > 0L) connection.setRequestProperty("Range", "bytes=" + offset + "-");
            int code = connection.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String location = connection.getHeaderField("Location");
                connection.disconnect();
                if (location == null || location.trim().isEmpty())
                    throw new IOException("Server memberi pengalihan tanpa alamat tujuan.");
                current = new URL(url, location).toString();
                continue;
            }
            return connection;
        }
        throw new IOException("Terlalu banyak pengalihan dari server unduhan.");
    }

    private static String hash(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[256 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        StringBuilder output = new StringBuilder(64);
        for (byte b : digest.digest()) output.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        return output.toString();
    }

    private static void copyMove(File source, File target) throws IOException {
        try (InputStream input = new FileInputStream(source);
             FileOutputStream output = new FileOutputStream(target)) {
            byte[] buffer = new byte[256 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            output.getFD().sync();
        }
        if (!source.delete()) throw new IOException("File sementara tidak dapat dibersihkan.");
    }
}
