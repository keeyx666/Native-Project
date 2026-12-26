package com.keey.x;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import org.json.JSONArray;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import android.util.JsonReader;
import android.util.JsonToken;
import android.util.JsonWriter;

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
        try (OutputStream out = c.getContentResolver().openOutputStream(destination, "wt")) {
            if (out == null) throw new java.io.IOException("File backup tidak dapat ditulis.");
            JsonWriter writer = new JsonWriter(new OutputStreamWriter(out, java.nio.charset.StandardCharsets.UTF_8));
            writer.setIndent("  ");
            writer.beginObject();
            writer.name("format").value(FORMAT);
            writer.name("version").value(VERSION);
            writer.name("createdAt").value(System.currentTimeMillis());
            writer.name("localUris"); writeJsonArray(writer, p.getString("local_queue_json", "[]"));
            writer.name("localNames"); writeJsonArray(writer, p.getString("local_queue_names", "[]"));
            writer.name("onlineUris"); writeJsonArray(writer, p.getString("online_queue_json", "[]"));
            writer.name("onlineNames"); writeJsonArray(writer, p.getString("online_queue_names", "[]"));
            writer.endObject();
            writer.flush();
        }
    }

    /** Writes playlist references incrementally. No product-level song or backup-size ceiling. */
    private static void writeJsonArray(JsonWriter writer, String raw) throws Exception {
        writer.beginArray();
        try {
            JSONArray values = new JSONArray(raw == null ? "[]" : raw);
            for (int i = 0; i < values.length(); i++) writer.value(values.optString(i, ""));
        } catch (org.json.JSONException ignored) {
            // A malformed local list is exported as an empty array rather than corrupt JSON.
        }
        writer.endArray();
    }

    private static ArrayList<String> readJsonArray(JsonReader reader) throws Exception {
        ArrayList<String> values = new ArrayList<>();
        if (reader.peek() == JsonToken.NULL) {
            reader.nextNull();
            return values;
        }
        reader.beginArray();
        while (reader.hasNext()) {
            if (reader.peek() == JsonToken.NULL) {
                reader.nextNull();
                values.add("");
            } else {
                String value = reader.nextString();
                values.add(value == null ? "" : value);
            }
        }
        reader.endArray();
        return values;
    }

    private static int[] restoreBackup(Context c, Uri source) throws Exception {
        String format = "";
        int version = -1;
        ArrayList<String> localIn = null, localNamesIn = null, onlineIn = null, onlineNamesIn = null;
        try (InputStream in = c.getContentResolver().openInputStream(source)) {
            if (in == null) throw new java.io.IOException("File backup tidak dapat dibuka.");
            JsonReader reader = new JsonReader(new InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
            reader.beginObject();
            while (reader.hasNext()) {
                String key = reader.nextName();
                switch (key) {
                    case "format": format = reader.nextString(); break;
                    case "version": version = reader.nextInt(); break;
                    case "localUris": localIn = readJsonArray(reader); break;
                    case "localNames": localNamesIn = readJsonArray(reader); break;
                    case "onlineUris": onlineIn = readJsonArray(reader); break;
                    case "onlineNames": onlineNamesIn = readJsonArray(reader); break;
                    default: reader.skipValue(); break;
                }
            }
            reader.endObject();
        }
        if (!FORMAT.equals(format) || version != VERSION)
            throw new java.io.IOException("Format backup playlist tidak dikenal.");
        if (localIn == null || onlineIn == null)
            throw new java.io.IOException("Daftar lagu tidak lengkap.");

        android.content.SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        ArrayList<String> local = strings(p.getString("local_queue_json", "[]"));
        ArrayList<String> localNames = strings(p.getString("local_queue_names", "[]"));
        ArrayList<String> online = strings(p.getString("online_queue_json", "[]"));
        ArrayList<String> onlineNames = strings(p.getString("online_queue_names", "[]"));
        alignNames(local, localNames);
        alignNames(online, onlineNames);
        HashSet<String> seenLocal = new HashSet<>(local), seenOnline = new HashSet<>(online);
        int addedLocal = 0, addedOnline = 0, skipped = 0;

        for (int i = 0; i < localIn.size(); i++) {
            String value = localIn.get(i) == null ? "" : localIn.get(i).trim();
            if (value.isEmpty() || seenLocal.contains(value)) continue;
            Uri u = Uri.parse(value);
            if (!isReadableLocal(c, u)) { skipped++; continue; }
            local.add(value); localNames.add(nameAt(localNamesIn, i));
            seenLocal.add(value); addedLocal++;
        }
        for (int i = 0; i < onlineIn.size(); i++) {
            String value = onlineIn.get(i) == null ? "" : onlineIn.get(i).trim();
            if (value.isEmpty() || seenOnline.contains(value)) continue;
            Uri u = Uri.parse(value);
            if (!isAudius(u)) { skipped++; continue; }
            online.add(value); onlineNames.add(nameAt(onlineNamesIn, i));
            seenOnline.add(value); addedOnline++;
        }
        boolean saved = p.edit().putString("local_queue_json", new JSONArray(local).toString())
                .putString("local_queue_names", new JSONArray(localNames).toString())
                .putString("online_queue_json", new JSONArray(online).toString())
                .putString("online_queue_names", new JSONArray(onlineNames).toString()).commit();
        if (!saved) throw new java.io.IOException("Playlist tidak dapat disimpan. Periksa ruang penyimpanan perangkat.");

        // Use the saved queue reference instead of sending the whole playlist through Binder.
        if (addedLocal > 0 && !"online".equals(p.getString("queue_source", "local"))) {
            Intent queue = new Intent(c, MusicPlaybackService.class)
                    .setAction(MusicPlaybackService.ACTION_QUEUE)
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
        try { return new JSONArray(raw == null ? "[]" : raw); }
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

    private static String nameAt(ArrayList<String> names, int index) {
        String name = names == null || index < 0 || index >= names.size() ? "" : names.get(index);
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
