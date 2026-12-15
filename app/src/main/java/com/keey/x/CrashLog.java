package com.keey.x;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/** Menyimpan crash terakhir ke penyimpanan privat aplikasi. Tidak dikirim ke mana pun. */
public final class CrashLog {
    private static final String FILE = "crash_terakhir.txt";
    private static final int MAX_CHARS = 20000;
    private static boolean installed;

    private CrashLog() { }

    public static synchronized void install(Context context) {
        if (installed) return;
        installed = true;
        final File file = new File(context.getFilesDir(), FILE);
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                write(file, "Waktu: " + new Date()
                        + "\nHP: " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE
                        + "\n" + format(thread.getName(), error));
            } catch (Throwable ignored) {
                // pencatat tidak boleh menutupi crash asli
            }
            // Android tetap menutup aplikasi seperti biasa.
            if (previous != null) previous.uncaughtException(thread, error);
        });
    }

    static String format(String thread, Throwable error) {
        StringWriter s = new StringWriter();
        error.printStackTrace(new PrintWriter(s, true));
        String out = "Thread: " + thread + "\n" + s;
        return out.length() > MAX_CHARS ? out.substring(0, MAX_CHARS) : out;
    }

    private static void write(File file, String text) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String read(File file) throws IOException {
        try (InputStream in = new FileInputStream(file); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }

    /** Bila ada catatan crash dari sesi sebelumnya, tawarkan untuk disalin. */
    public static void showIfAny(final Activity a) {
        final File file = new File(a.getFilesDir(), FILE);
        if (!file.isFile()) return;
        final String text;
        try { text = read(file); } catch (IOException e) { return; }
        new KxDialog(a)
                .setTitle("KeeyX sempat tertutup mendadak")
                .setMessage("Salin laporan error lalu kirim ke pengembang.")
                .setPositiveButton("Salin", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm == null) return;
                    cm.setPrimaryClip(ClipData.newPlainText("KeeyX crash", text));
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                    Toast.makeText(a, "Laporan disalin", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Hapus", (d, w) -> file.delete())
                .setNegativeButton("Nanti", null)
                .show();
    }
}
