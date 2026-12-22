package com.keey.x;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Locale;

/** Durable, encrypted staging area for a downloaded Cloud .Xsave awaiting local autosave commit. */
final class CloudRestoreJournal {
    private static final String PREFS = "kx_cloud_restore";
    private static final String ACCOUNT = "account";
    private static final String REVISION = "revision";
    private static final String DIGEST = "digest";

    static final class Pending {
        final String accountId;
        final long revision;
        final String json;
        Pending(String accountId, long revision, String json) {
            this.accountId = accountId; this.revision = revision; this.json = json;
        }
    }

    private CloudRestoreJournal() { }

    static synchronized void stage(Context context, String accountId, long revision, String json) throws IOException {
        if (context == null || accountId == null || accountId.trim().isEmpty()
                || accountId.length() > 256 || revision < 1 || json == null || json.isEmpty())
            throw new IllegalArgumentException("Cloud restore journal tidak valid");
        File dir = directory(context);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Folder pemulihan Cloud tidak dapat dibuat");
        String digest = sha256(json);
        File temp = new File(dir, "pending.tmp");
        // Immutable digest-named payload: never overwrite the file referenced by the
        // currently committed metadata before the replacement metadata is durable.
        File target = payloadFile(dir, digest);
        NativeAutosaveCodec.write(context.getApplicationContext(), temp, json);
        try {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        boolean committed = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(ACCOUNT, accountId).putLong(REVISION, revision).putString(DIGEST, digest).commit();
        if (!committed) throw new IOException("Metadata pemulihan Cloud gagal disimpan");
        // The new metadata now points at a complete immutable payload. Old payloads
        // are only garbage-collected after that commit succeeds.
        deleteStalePayloads(dir, target);
    }

    static synchronized Pending read(Context context) throws IOException {
        if (context == null) throw new IllegalArgumentException("Context kosong");
        android.content.SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String account = prefs.getString(ACCOUNT, null);
        long revision = prefs.getLong(REVISION, -1L);
        String expected = prefs.getString(DIGEST, null);
        File dir = directory(context);
        File file = payloadFile(dir, expected);
        // Backward compatibility for journals created before digest-named payloads.
        if (!file.isFile()) file = new File(dir, "pending.enc");
        if (account == null && revision == -1L && expected == null && !file.exists()) return null;
        if (account == null || account.trim().isEmpty() || revision < 1
                || expected == null || !expected.matches("[0-9a-f]{64}") || !file.isFile())
            throw new IOException("Jurnal pemulihan Cloud tidak lengkap; berkas dipertahankan");
        byte[] plain = NativeAutosaveCodec.read(context.getApplicationContext(), file);
        String json = new String(plain, StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                sha256(json).getBytes(StandardCharsets.US_ASCII)))
            throw new IOException("Integritas jurnal pemulihan Cloud tidak cocok");
        return new Pending(account, revision, json);
    }

    static boolean belongsToAccount(Pending pending, String activeAccountId) {
        return pending != null && activeAccountId != null && !activeAccountId.trim().isEmpty()
                && activeAccountId.equals(pending.accountId);
    }

    static synchronized boolean isPresent(Context context) {
        // Metadata is the commit marker. An orphaned encrypted file after a completed clear
        // is intentionally ignored and can be safely replaced by the next staged restore.
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(ACCOUNT);
    }

    static synchronized boolean clear(Context context) {
        boolean committed = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit();
        if (!committed) return false;
        File dir = directory(context);
        File temp = new File(dir, "pending.tmp");
        boolean ok = true;
        File[] candidates = dir.listFiles((parent, name) ->
                "pending.enc".equals(name) || (name.startsWith("pending-") && name.endsWith(".enc")));
        if (candidates != null) {
            for (File candidate : candidates) {
                if (candidate.exists() && !candidate.delete()) ok = false;
            }
        }
        if (temp.exists()) temp.delete();
        return ok;
    }

    private static File directory(Context context) {
        return new File(context.getFilesDir(), "cloud_restore");
    }

    private static File payloadFile(File directory, String digest) {
        return new File(directory, "pending-" + digest + ".enc");
    }

    private static void deleteStalePayloads(File directory, File keep) {
        File[] candidates = directory.listFiles((parent, name) ->
                "pending.enc".equals(name) || (name.startsWith("pending-") && name.endsWith(".enc")));
        if (candidates == null) return;
        for (File candidate : candidates) {
            if (!candidate.equals(keep) && candidate.exists()) candidate.delete();
        }
    }

    private static String sha256(String value) throws IOException {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(64);
            for (byte b : bytes) out.append(String.format(Locale.ROOT, "%02x", b & 255));
            return out.toString();
        } catch (java.security.GeneralSecurityException failure) {
            throw new IOException("SHA-256 tidak tersedia", failure);
        }
    }
}
