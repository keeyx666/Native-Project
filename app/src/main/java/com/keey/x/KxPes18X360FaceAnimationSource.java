package com.keey.x;

import android.content.Context;
import java.io.File;

/** Verified source archive access for the PES2018 Xbox 360 facial-animation pack. */
public final class KxPes18X360FaceAnimationSource {
    public static final String PACK_ID = "pes18-x360-face-animation-v1";
    public static final String SOURCE_FILE_NAME = "dt13_x36.cpk";
    public static final long SOURCE_BYTES = 25397832L;
    public static final String SOURCE_SHA256 = "83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766";
    public static final int CLIP_COUNT = 181, BASE_CLIP_COUNT = 166, ADD_CLIP_COUNT = 15;
    public static final int FACE_BONE_COUNT = 31, FRIG_UNIT_COUNT = 32, FRIG_CHANNEL_COUNT = 59;
    public static final String MANIFEST_ASSET = "asset-packs/pes18-x360-face-animation-v1.json";
    public static final String CLIP_CATALOG_ASSET = "asset-packs/pes18-x360-face-animation-clips.csv";
    public static final String CHANNEL_MAP_ASSET = "asset-packs/pes18-x360-face-animation-channel-map.csv";
    public static final String FRIG_UNIT_GRAPH_ASSET = "asset-packs/pes18-x360-face-animation-frig-units.csv";

    private KxPes18X360FaceAnimationSource() { }

    public static ReleaseAssetManager.Asset sourceAsset() {
        return ReleaseAssetManager.findByName(SOURCE_FILE_NAME);
    }

    public static File sourceArchive(Context context) {
        ReleaseAssetManager.Asset asset = sourceAsset();
        return asset == null ? null : ReleaseAssetManager.installedFile(context, asset);
    }

    public static boolean isSourceVerified(Context context) {
        ReleaseAssetManager.Asset asset = sourceAsset();
        return asset != null && ReleaseAssetManager.isVerified(context, asset);
    }

    public static void download(Context context, ReleaseAssetManager.Listener listener) {
        ReleaseAssetManager.Asset asset = sourceAsset();
        if (asset == null) {
            listener.onError(null, "Source dt13_x36.cpk belum terdaftar.");
            return;
        }
        ReleaseAssetManager.download(context, asset, listener);
    }

    /** False until a real GANI clip drives validated deformation of the matching player mesh. */
    public static boolean isPlaybackReady() { return false; }

    public static String playbackGateReason() {
        return "FRIG parent graph is recovered, but GANI jaw/rotation basis, vector timebase/scale, unmatched face drivers, and player mesh skin binding remain unvalidated.";
    }
}
