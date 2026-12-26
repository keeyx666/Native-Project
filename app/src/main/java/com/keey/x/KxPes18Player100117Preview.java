package com.keey.x;

import org.json.JSONObject;

/**
 * Asset integrity contract for PES18 Player Appearance 100117 diagnostics and editor preview.
 * Diagnostic assets are not eligible for production player assignment until all gates pass.
 */
public final class KxPes18Player100117Preview {
    public static final String PLAYER_ID = "100117";
    public static final String FILE_NAME = "player100117-body-face-hair-diagnostic.glb";
    public static final String ASSET_PATH =
            "asset-packs/pes18-player100117/models/player100117-body-face-hair-diagnostic.glb";
    public static final String FORMAT = "diagnostic-body-face-hair-assembly-v2";
    public static final long PREVIEW_BYTES = 791352L;
    public static final int PREVIEW_MESH_COUNT = 8;
    public static final int PREVIEW_SKIN_COUNT = 3;
    public static final String SOURCE_FACE_SHA256 =
            "a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7";
    public static final String SOURCE_HAIR_SHA256 =
            "8ed8e801db641084cf6f5c215860d136776d67d913a597a4b2ed4c66d0baea5d";
    public static final String PREVIEW_SHA256 =
            "d07c7a9826de160c3c6ac2cf958c746d9ec3f19c3c6fb562f56d401af5fa7ced";

    public static final String UNIFORM_STACK_FILE_NAME =
            "player100117-uniform-stack-static-preview.glb";
    public static final String UNIFORM_STACK_ASSET_PATH =
            "asset-packs/pes18-player100117/models/player100117-uniform-stack-static-preview.glb";
    public static final String UNIFORM_STACK_SHA256 =
            "eb5395a34053314ede3e75da204b516d34a281a4f01fdc20dbb7ef2031ace858";
    public static final String UNIFORM_STACK_FORMAT = "pes18-static-uniform-stack-preview-v1";
    public static final long UNIFORM_STACK_BYTES = 1163996L;
    public static final int UNIFORM_STACK_MESH_COUNT = 15;
    public static final int UNIFORM_STACK_NODE_COUNT = 107;
    public static final int UNIFORM_STACK_SKIN_COUNT = 3;
    public static final int UNIFORM_STACK_VERTEX_COUNT = 19907;
    public static final int UNIFORM_STACK_TRIANGLE_COUNT = 27478;

    public static final String HYBRID_CANDIDATE_PLAYER_ID = "3214";
    public static final String HYBRID_CANDIDATE_SOURCE_FILE =
            "face-hybrid-player-3214-trial.glb";
    public static final String HYBRID_CANDIDATE_SOURCE_SHA256 =
            "688eb43fc71fdfff6b3b3520b8fd9bb2ea1a709aaff3fbe5d684ab6a3ae784d4";
    public static final String HYBRID_CANDIDATE_FILE_NAME =
            "player3214-hybrid-face-body-uniform-static-preview.glb";
    public static final String HYBRID_CANDIDATE_SHA256 =
            "40c666524bbeba9f71315efd1c37c942cbdee9781c1dacb2c5cb9ae8f5082e07";
    public static final long HYBRID_CANDIDATE_BYTES = 1522168L;
    public static final int HYBRID_CANDIDATE_MESH_COUNT = 10;
    public static final int HYBRID_CANDIDATE_NODE_COUNT = 100;
    public static final boolean HYBRID_CANDIDATE_STATIC_BOOTS_INCLUDED = false;
    public static final int HYBRID_CANDIDATE_SKIN_COUNT = 2;
    public static final int HYBRID_CANDIDATE_VERTEX_COUNT = 16966;
    public static final int HYBRID_CANDIDATE_TRIANGLE_COUNT = 23802;

    private KxPes18Player100117Preview() { }

    /** True only when the currently edited save row maps to PES18 appearance ID 100117. */
    public static boolean matchesPlayer(JSONObject player) {
        if (player == null) return false;
        JSONObject gameplayerId = player.optJSONObject("gameplayer_id");
        return gameplayerId != null
                && gameplayerId.optLong("id", Long.MIN_VALUE) == 100117L;
    }

    /** The supplied FACE source filename identifies player 3214, not 100117. */
    public static boolean matchesHybridCandidatePlayer(JSONObject player) {
        if (player == null) return false;
        JSONObject gameplayerId = player.optJSONObject("gameplayer_id");
        return gameplayerId != null
                && gameplayerId.optLong("id", Long.MIN_VALUE) == 3214L;
    }

    public static String hybridCandidateStatusDescription() {
        return "Preview gabungan diagnostik. FACE hybrid 3214 terhubung ke 10 tulang jangkar BODY "
                + "dan 35 tulang wajah privat; BODY/seragam/sepatu masih referensi generik/statis, "
                + "tanpa rambut, tanpa GANI runtime. Overlay BOOTS statis dilepas karena BODY sudah memiliki shell kaki. "
                + "Graph GLB bersih tanpa child ganda atau node terlepas. "
                + "Rig crosswalk kandidat: 29 nama exact, 1 alias head, 1 unit belum terpetakan. Pilih GLB paket integrasi. "
                + "Bukan model produksi atau bukti identitas pemain.";
    }

    public static boolean isUniformStackAsset(String assetPath) {
        return UNIFORM_STACK_ASSET_PATH.equals(assetPath);
    }

    public static String uniformStackStatusDescription() {
        return "Preview statis diagnostik • 15 mesh. BODY masih generik; pakaian dan sepatu belum "
                + "memiliki skinning runtime; mapping kit, animasi wajah GANI, dan validasi Android "
                + "belum lulus. Tidak dipakai sebagai model pemain produksi.";
    }

    public static boolean isDiagnosticOnly() {
        return true;
    }

    public static boolean productionReady() {
        return false;
    }

    public static String statusDescription() {
        return "1 mesh BODY playersuit PES18 generik + 4 mesh FACE + 3 mesh HAIR sumber Player Appearance 100117. "
                + "Tiga source skin palettes dipertahankan terpisah dalam GLB diagnostik; "
                + "parent/attachment FACE-HAIR, renderer parity, dan animasi GANI belum tervalidasi. "
                + "Bukan aset pemain produksi.";
    }
}
