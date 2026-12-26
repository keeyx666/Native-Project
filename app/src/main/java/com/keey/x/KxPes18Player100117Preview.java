package com.keey.x;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;

/** Opens a user-downloaded PES18 uniform shirt/shorts/base-pants/socks assembly and source arm geometry with PlayerAppearance 100117 FACE+HAIR skinned diagnostic assembly in native Filament. */
public final class KxPes18Player100117Preview {
    public static final int REQUEST_CODE = 4110;
    public static final String FILE_NAME = "pes18-player-100117-uniform-stack-pantsbase-face-hair-diagnostic.glb";
    public static final String PLAYER_ID = "100117";
    public static final String FORMAT = "uniform-pantsbase-face-hair-skinned-diagnostic-v3";
    public static final String SOURCE_SHIRT_SHA256 =
            "03e97c501c10d52e38d869107834014c93c52f5a56ae295141b31294d9a4c564";
    public static final String SOURCE_PANTS_BASE_SHA256 =
            "620fad7071a1fc5268ef1ed37a2e02bfcc5a5f774b6e93584fa4e03acd8b24fc";
    public static final String SOURCE_PANTS_SUB_SHA256 =
            "4e38ac433d7c623499d84810520892a65afc11780c9cbc31754d7b2310554207";
    public static final String SOURCE_SOCKS_SHA256 =
            "59f62394114b57ab7f3ec3d08f09e9c4e29c5f299602c820f079fc9a174cf23a";
    public static final String SOURCE_ARM_SHA256 =
            "cf39acedbcdb2cb55182dd30c467c740ea0d5fb971bd9ebb602e476af80e578b";
    public static final String SOURCE_SKIN_DIFFUSE_SHA256 =
            "07f29557ac96266899582f1c6d778378b590aacf5b2f122ef5d360803e1d882d";
    public static final String SOURCE_FACE_SHA256 =
            "a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7";
    public static final String SOURCE_HAIR_SHA256 =
            "8ed8e801db641084cf6f5c215860d136776d67d913a597a4b2ed4c66d0baea5d";
    public static final String PREVIEW_SHA256 =
            "c6a0735e90410e1cf4405351f8345a87d642820f1ed7f2f1cdd5bca1622602a0";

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
                        "PES 2018 • Uniform stack + body arms + FACE/HAIR 100117 • skinned diagnostic preview");
    }

    public static String statusDescription() {
        return "Preview diagnostik: shirt_in DT32 + pants_014 DT35 sebagai celana dasar + pants_in_sub + socks_long + mesh lengan badan + FACE/HAIR Player Appearance 100117. Total 12 mesh, 12.077 vertex, 15.202 segitiga dan 7 skin palette. pants_014 dan pants_in_sub cocok pada 9 tulang bersama (delta inverse-bind maksimum 1,04e-7). Warna jersey/celana masih placeholder tanpa atlas klub; model badan/seragam generik, bukan identitas tubuh 100117. Lengan berhenti di pergelangan; boots dan aksesori belum ada; GANI belum divalidasi.";
    }
}
