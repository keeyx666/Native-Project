package com.keey.x;

import java.io.IOException;

/**
 * Promote a fully copied mod staging directory without sacrificing the last working install.
 * The storage adapter uses SAF document URIs; JVM tests use an in-memory adapter.
 */
final class ModInstallTransaction {
    interface Store {
        String find(String displayName) throws IOException;
        String rename(String documentUri, String displayName) throws IOException;
        void delete(String documentUri) throws IOException;
    }

    private ModInstallTransaction() { }

    static String promote(Store store, String stagingUri, String targetName, String backupName)
            throws IOException {
        if (store == null || blank(stagingUri) || blank(targetName) || blank(backupName)) {
            throw new IllegalArgumentException("Mod promotion arguments must not be empty.");
        }

        String existing = store.find(targetName);
        String backup = null;
        if (existing != null) {
            backup = store.rename(existing, backupName);
            if (blank(backup)) {
                throw new IOException("Folder mod lama tidak dapat diamankan; pemasangan dibatalkan.");
            }
        }

        final String installed;
        try {
            installed = store.rename(stagingUri, targetName);
            if (blank(installed)) throw new IOException("Folder mod baru tidak dapat dipasang.");
        } catch (IOException failure) {
            if (backup != null) {
                try {
                    String restored = store.rename(backup, targetName);
                    if (blank(restored)) throw new IOException("Penyedia penyimpanan menolak pemulihan folder lama.");
                } catch (IOException restoreFailure) {
                    IOException recovery = new IOException(
                            "Pemasangan gagal. Versi mod lama masih berada di folder cadangan '" + backupName + "'.",
                            failure);
                    recovery.addSuppressed(restoreFailure);
                    throw recovery;
                }
            }
            throw failure;
        }

        // Cleanup is best effort. A leftover backup is safer than treating a successful
        // installation as failed or deleting the newly installed folder.
        if (backup != null) {
            try { store.delete(backup); } catch (IOException ignored) { }
        }
        return installed;
    }

    private static boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
