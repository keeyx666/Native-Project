package com.keey.x;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;

/**
 * Native JSON backup for playlist references and display names.
 * Audio files remain in their original locations; restore verifies local URI access
 * and safely skips references whose Android permissions are no longer available.
 */
public final class MusicPlaylistBackup {
    public static final int REQUEST_EXPORT = 4211;
    public static final int REQUEST_IMPORT = 4212;
    private static final String PREF = "keeyx_native_music";
    private static final String FORMAT = "KeeyXPlaylistBackup";
    private static final int VERSION = 1;
    private static final int MAX_TRACKS = 1000;
    private static final int MAX_BYTES = 4 * 1024 * 1024;

    private MusicPlaylistBackup() { }

    public static void launchExport(Activity activity) {
        if (activity == null || !VipStatus.active(activity)) return;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, "KeeyX-Playlist-Backup.json");
        try { activity.startActivityForResult(i, REQUEST_EXPORT); }
        catch (RuntimeException e) { toast(activity, "Penyimpanan backup tidak tersedia."); }
    }

    public static void launchImport(Activity activity) {
        if (activity == null || !VipStatus.active(activity)) return;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { activity.startActivityForResult(i, REQUEST_IMPORT); }
        catch (RuntimeException e) { toast(activity, "Pemilih backup tidak tersedia."); }
    }

    /** Returns true when the request belongs to this helper, including a cancelled picker. */
    public static boolean handleActivityResult(Activity activity, int request, int result, Intent data) {
        if (request != REQUEST_EXPORT && request != REQUEST_IMPORT) return false;
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) return true;
        if (!VipStatus.active(activity)) { toast(activity, "Backup playlist hanya tersedia untuk VIP."); return true; }
        try {
            if (request == REQUEST_EXPORT) {
                writeBackup(activity, data.getData());
                toast(activity, "Backup playlist berhasil disimpan.");
            } else {
                int[] counts = restoreBackup(activity, data.getData());
                toast(activity, "Restore selesai: " + counts[0] + " lokal dan " + counts[1]
                        + " online ditambahkan. " + counts[2] + " referensi tidak dapat diakses dilewati.");
            }
        } catch (Exception e) {
            toast(activity, "Backup playlist gagal: " + safeMessage(e));
        }
        return true;
    }

    private static void writeBackup(Context c, Uri destination) throws Exception {
        android.content.SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        JSONObject root = new JSONObject();
        root.put("format", FORMAT);
        root.put("version", VERSION);
        root.put("createdAt", System.currentTimeMillis());
        root.put("localUris", safeArray(p.getString("local_queue_json", "[]")));
        root.put("localNames", safeArray(p.getString("local_queue_names", "[]")));
        root.put("onlineUris", safeArray(p.getString("online_queue_json", "[]")));
        root.put("onlineNames", safeArray(p.getString("online_queue_names", "[]")));
        try (OutputStream out = c.getContentResolver().openOutputStream(destination, "wt")) {
            if (out == null) throw new java.io.IOException("File backup tidak dapat ditulis.");
            out.write(root.toString(2).getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
    }

    private static int[] restoreBackup(Context c, Uri source) throws Exception {
        byte[] bytes;
        try (InputStream in = c.getContentResolver().openInputStream(source)) {
            if (in == null) throw new java.io.IOException("File backup tidak dapat dibuka.");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) {
                if (out.size() + n > MAX_BYTES) throw new java.io.IOException("File backup terlalu besar.");
                out.write(buffer, 0, n);
            }
            bytes = out.toByteArray();
        }
        JSONObject root = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        if (!FORMAT.equals(root.optString("format")) || root.optInt("version", -1) != VERSION)
            throw new java.io.IOException("Format backup playlist tidak dikenal.");
        JSONArray localIn = root.optJSONArray("localUris");
        JSONArray localNamesIn = root.optJSONArray("localNames");
        JSONArray onlineIn = root.optJSONArray("onlineUris");
        JSONArray onlineNamesIn = root.optJSONArray("onlineNames");
        if (localIn == null || onlineIn == null) throw new java.io.IOException("Daftar lagu tidak lengkap.");
        if (localIn.length() > MAX_TRACKS || onlineIn.length() > MAX_TRACKS)
            throw new java.io.IOException("Jumlah lagu melebihi batas backup.");

        android.content.SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        ArrayList<String> local = strings(p.getString("local_queue_json", "[]"));
        ArrayList<String> localNames = strings(p.getString("local_queue_names", "[]"));
        ArrayList<String> online = strings(p.getString("online_queue_json", "[]"));
        ArrayList<String> onlineNames = strings(p.getString("online_queue_names", "[]"));
        alignNames(local, localNames);
        alignNames(online, onlineNames);
        HashSet<String> seenLocal = new HashSet<>(local), seenOnline = new HashSet<>(online);
        int addedLocal = 0, addedOnline = 0, skipped = 0;

        for (int i = 0; i < localIn.length(); i++) {
            String value = localIn.optString(i, "").trim();
            if (value.isEmpty() || seenLocal.contains(value)) continue;
            Uri u = Uri.parse(value);
            if (!isReadableLocal(c, u)) { skipped++; continue; }
            local.add(value); localNames.add(nameAt(localNamesIn, i));
            seenLocal.add(value); addedLocal++;
        }
        for (int i = 0; i < onlineIn.length(); i++) {
            String value = onlineIn.optString(i, "").trim();
            if (value.isEmpty() || seenOnline.contains(value)) continue;
            Uri u = Uri.parse(value);
            if (!isAudius(u)) { skipped++; continue; }
            online.add(value); onlineNames.add(nameAt(onlineNamesIn, i));
            seenOnline.add(value); addedOnline++;
        }
        p.edit().putString("local_queue_json", new JSONArray(local).toString())
                .putString("local_queue_names", new JSONArray(localNames).toString())
                .putString("online_queue_json", new JSONArray(online).toString())
                .putString("online_queue_names", new JSONArray(onlineNames).toString()).apply();

        // Keep the current source. Refresh a local queue through the service only when
        // local playback currently owns it; Audius is never substituted for local tracks.
        if (addedLocal > 0 && !"online".equals(p.getString("queue_source", "local"))) {
            Intent queue = new Intent(c, MusicPlaybackService.class)
                    .setAction(MusicPlaybackService.ACTION_QUEUE)
                    .putStringArrayListExtra(MusicPlaybackService.EXTRA_URIS, local)
                    .putStringArrayListExtra(MusicPlaybackService.EXTRA_NAMES, localNames)
                    .putExtra(MusicPlaybackService.EXTRA_INDEX, 0);
            MusicPlaybackService.startQueue(c, queue);
        }
        return new int[]{addedLocal, addedOnline, skipped};
    }

    private static boolean isReadableLocal(Context c, Uri uri) {
        String scheme = uri.getScheme();
        if (!"content".equalsIgnoreCase(scheme) && !"file".equalsIgnoreCase(scheme)) return false;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) { return in != null; }
        catch (Exception e) { return false; }
    }

    private static boolean isAudius(Uri uri) {
        if (!"https".equalsIgnoreCase(uri.getScheme())) return false;
        String host = uri.getHost();
        return host != null && (host.equalsIgnoreCase("audius.co")
                || host.toLowerCase(java.util.Locale.ROOT).endsWith(".audius.co"));
    }

    private static JSONArray safeArray(String raw) {
        try { JSONArray a = new JSONArray(raw); return a.length() <= MAX_TRACKS ? a : new JSONArray(); }
        catch (Exception e) { return new JSONArray(); }
    }

    private static ArrayList<String> strings(String raw) {
        ArrayList<String> out = new ArrayList<>();
        JSONArray a = safeArray(raw);
        for (int i = 0; i < a.length(); i++) {
            String value = a.optString(i, "");
            out.add(value == null ? "" : value);
        }
        return out;
    }

    private static void alignNames(ArrayList<String> uris, ArrayList<String> names) {
        while (names.size() < uris.size()) names.add("Lagu");
        while (names.size() > uris.size()) names.remove(names.size() - 1);
    }

    private static String nameAt(JSONArray names, int index) {
        String name = names == null ? "" : names.optString(index, "");
        name = name == null ? "" : name.trim();
        if (name.length() > 180) name = name.substring(0, 180);
        return name.isEmpty() ? "Lagu" : name;
    }

    private static void toast(Context c, String message) {
        Toast.makeText(c, message, Toast.LENGTH_LONG).show();
    }

    private static String safeMessage(Exception e) {
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? "terjadi kesalahan." : m;
    }
}
