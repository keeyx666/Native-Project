package com.keey.x;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;

/** Opens a user-downloaded PES18 generic polo body with PlayerAppearance 100117 FACE+HAIR skinned diagnostic assembly in native Filament. */
public final class KxPes18Player100117Preview {
    public static final int REQUEST_CODE = 4110;
    public static final String FILE_NAME = "pes18-player-100117-polo-face-hair-skinned-diagnostic.glb";
    public static final String PLAYER_ID = "100117";
    public static final String FORMAT = "polo-face-hair-skinned-diagnostic-v1";
    public static final String SOURCE_POLO_SHA256 =
            "c1f7e680dddaa4a4f9c97835e991aa30bcc27780e4bfbc751252d3c867be8c75";
    public static final String SOURCE_FACE_SHA256 =
            "a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7";
    public static final String SOURCE_HAIR_SHA256 =
            "8ed8e801db641084cf6f5c215860d136776d67d913a597a4b2ed4c66d0baea5d";
    public static final String PREVIEW_SHA256 =
            "aa1afe882b696fef259d084e64c2625260dd8455fd9d52a44393f8c3811a84c4";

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
                        "PES 2018 • Polo body + FACE/HAIR 100117 • skinned diagnostic preview");
    }

    public static String statusDescription() {
        return "1 mesh polo_shirt PES18 generik (38 tulang) + 4 mesh FACE dan 3 mesh HAIR dari Player Appearance 100117. FACE/HAIR memiliki skin weight sumber dan terhubung ke hierarki kandidat yang sama. Satu mesh rambut 4 vertex tetap statis karena sumber tidak menyediakan bobot. Ini bukan kit pertandingan atau body khusus 100117; GANI belum diputar dan boots belum dipasangkan.";
    }
}
