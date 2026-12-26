package com.keey.x;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;

/** Opens a user-downloaded PES18 Player 100117 body+FACE+HAIR diagnostic assembly in the native Filament viewer. */
public final class KxPes18Player100117Preview {
    public static final int REQUEST_CODE = 4110;
    public static final String FILE_NAME = "pes18-player-100117-body-face-hair-diagnostic-assembly.glb";
    public static final String PLAYER_ID = "100117";
    public static final String FORMAT = "diagnostic-body-face-hair-assembly-v1";
    public static final String SOURCE_FACE_SHA256 =
            "a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7";
    public static final String SOURCE_HAIR_SHA256 =
            "8ed8e801db641084cf6f5c215860d136776d67d913a597a4b2ed4c66d0baea5d";
    public static final String PREVIEW_SHA256 =
            "3cae8e5c100cdb20b6aeb45b9931385f96b211bdbcf08162d3a8be7afea9f837";

    private KxPes18Player100117Preview() { }

    public static void pickAndPreview(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("*/*");
        picker.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {
                "model/gltf-binary", "application/octet-stream"
        });
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        activity.startActivityForResult(picker, REQUEST_CODE);
    }

    public static Intent viewerIntent(Activity activity, Uri uri) {
        if (activity == null || uri == null || !"content".equalsIgnoreCase(uri.getScheme())) {
            throw new IllegalArgumentException("Pilih file GLB lokal terlebih dahulu.");
        }
        return new Intent(activity, KxGlbViewerActivity.class)
                .setDataAndType(uri, "model/gltf-binary")
                .putExtra(KxGlbViewerActivity.EXTRA_DOCUMENT_URI, uri.toString())
                .putExtra(KxGlbViewerActivity.EXTRA_LABEL,
                        "PES 2018 • Player 100117 • BODY + FACE + HAIR • diagnostik statis");
    }

    public static String statusDescription() {
        return "1 mesh playersuit PES18 generik + 7 mesh FACE/HAIR dari direktori Player Appearance 100117. Skinning 51 tulang hanya untuk body diagnostic; FACE/HAIR masih statis. Belum ada head-parent binding, boots terverifikasi, atau animasi pertandingan.";
    }
}
