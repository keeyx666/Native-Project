package com.keey.x;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * Crash-safe replacement for the encrypted local autosave.
 *
 * A valid candidate is never intentionally discarded until the replacement has
 * been authenticated and parsed successfully. The caller must hold its autosave
 * file lock for the whole transaction.
 */
final class AutosaveFileTransaction {
    interface Validator {
        boolean isValid(File file);
    }

    interface FileOps {
        void move(File from, File to) throws IOException;
        void delete(File file);
    }

    private static final FileOps SYSTEM_FILE_OPS = new FileOps() {
        @Override public void move(File from, File to) throws IOException {
            try {
                Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        }

        @Override public void delete(File file) {
            if (file != null && file.exists()) {
                // A stale recovery candidate is harmless; failed deletion must not
                // turn a successfully committed target into a failed transaction.
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }
    };

    private AutosaveFileTransaction() { }

    static void install(File target, File temp, File previous, File invalid,
                        Validator validator) throws IOException {
        install(target, temp, previous, invalid, validator, SYSTEM_FILE_OPS);
    }

    /** Package-visible overload keeps filesystem fault injection deterministic in JVM tests. */
    static void install(File target, File temp, File previous, File invalid,
                        Validator validator, FileOps files) throws IOException {
        if (target == null || temp == null || previous == null || invalid == null
                || validator == null || files == null) {
            throw new IllegalArgumentException("Autosave transaction arguments must not be null");
        }
        if (!validator.isValid(temp)) {
            throw new IOException("Snapshot autosave sementara tidak valid");
        }

        boolean targetValid = validator.isValid(target);
        boolean previousValid = validator.isValid(previous);

        // If the current target is valid, it is safe to rotate it into the backup.
        // Track that newly-created backup as valid too, so a failed install restores it.
        boolean backupValid = previousValid;
        if (targetValid) {
            files.move(target, previous);
            backupValid = true;
        } else if (target.exists()) {
            // Never replace a valid previous backup with a corrupt target.
            files.move(target, invalid);
        }

        try {
            files.move(temp, target);
        } catch (IOException | RuntimeException installFailure) {
            // A failed move can leave target absent. Restore a validated backup when
            // possible; otherwise leave previous untouched for startup recovery.
            if (!target.exists() && backupValid && previous.isFile()) {
                try {
                    files.move(previous, target);
                } catch (IOException | RuntimeException restoreFailure) {
                    installFailure.addSuppressed(restoreFailure);
                }
            }
            throw installFailure;
        }

        if (!validator.isValid(target)) {
            // Do not destroy the previous candidate if the installed target fails
            // post-move verification (e.g. storage corruption).
            if (target.exists()) {
                try { files.move(target, invalid); }
                catch (IOException | RuntimeException moveFailure) {
                    // Leave the target in place; startup validation will reject it.
                }
            }
            if (backupValid && previous.isFile() && !target.exists()) {
                try { files.move(previous, target); }
                catch (IOException | RuntimeException ignored) { }
            }
            throw new IOException("Snapshot autosave gagal diverifikasi setelah dipasang");
        }

        // The new target is now authenticated and parseable. Cleanup is best-effort;
        // stale previous/invalid files are independently validated at next startup.
        files.delete(previous);
        files.delete(invalid);
    }
}
