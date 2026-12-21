package com.keey.x;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Durable tombstone preventing stale autosave candidates from being offered after discard. */
final class AutosaveDiscardMarker {
    private AutosaveDiscardMarker() { }

    static File fileIn(File directory) {
        return new File(directory, "session.discarded");
    }

    static boolean isPresent(File directory) {
        return directory != null && fileIn(directory).isFile();
    }

    /** Persist the tombstone before attempting best-effort deletion of any candidates. */
    static void write(File directory) throws IOException {
        if (directory == null) throw new IOException("Direktori autosave tidak tersedia");
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Direktori autosave tidak dapat dibuat");
        }
        File marker = fileIn(directory);
        try (FileOutputStream out = new FileOutputStream(marker, false)) {
            out.write(new byte[]{'K', 'X', 'D', '1'});
            out.flush();
            out.getFD().sync();
        }
        if (!marker.isFile() || marker.length() != 4) {
            throw new IOException("Penanda Buang tidak dapat diverifikasi");
        }
    }

    /** Call only after a replacement autosave has passed full validation. */
    static boolean clear(File directory) {
        if (directory == null) return false;
        File marker = fileIn(directory);
        return !marker.exists() || marker.delete();
    }
}
