package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class KxPes18Player100117PreviewTest {
    @Test public void previewAssemblyIsPinnedToAuditedBodyFaceAndHairSources() {
        assertEquals("100117", KxPes18Player100117Preview.PLAYER_ID);
        assertEquals("player100117-body-face-hair-diagnostic.glb",
                KxPes18Player100117Preview.FILE_NAME);
        assertEquals("asset-packs/pes18-player100117/models/player100117-body-face-hair-diagnostic.glb",
                KxPes18Player100117Preview.ASSET_PATH);
        assertEquals("diagnostic-body-face-hair-assembly-v2",
                KxPes18Player100117Preview.FORMAT);
        assertEquals(791352L, KxPes18Player100117Preview.PREVIEW_BYTES);
        assertEquals(8, KxPes18Player100117Preview.PREVIEW_MESH_COUNT);
        assertEquals(3, KxPes18Player100117Preview.PREVIEW_SKIN_COUNT);
        assertEquals("a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7",
                KxPes18Player100117Preview.SOURCE_FACE_SHA256);
        assertEquals("8ed8e801db641084cf6f5c215860d136776d67d913a597a4b2ed4c66d0baea5d",
                KxPes18Player100117Preview.SOURCE_HAIR_SHA256);
        assertEquals("d07c7a9826de160c3c6ac2cf958c746d9ec3f19c3c6fb562f56d401af5fa7ced",
                KxPes18Player100117Preview.PREVIEW_SHA256);
        assertTrue(KxPes18Player100117Preview.isDiagnosticOnly());
        assertFalse(KxPes18Player100117Preview.productionReady());
    }

    @Test public void diagnosticAssemblyDoesNotUnlockPlayerRegistryOrAnimation() {
        KxGlbPlayerRegistry.Assignment assignment =
                KxGlbPlayerRegistry.resolve("100117", false, KxGlbPlayerRegistry.Detail.HIGH);
        assertEquals("individual_player_glb_not_yet_verified", assignment.status);
        assertFalse(assignment.identityMatched);
        assertTrue(KxPes18Player100117Preview.statusDescription()
                .contains("parent/attachment FACE-HAIR"));
        assertTrue(KxPes18Player100117Preview.statusDescription()
                .contains("belum tervalidasi"));
    }

    @Test public void editorOnlyMatchesTheTargetAppearanceId() throws Exception {
        org.json.JSONObject target = new org.json.JSONObject()
                .put("gameplayer_id", new org.json.JSONObject().put("id", 100117));
        org.json.JSONObject other = new org.json.JSONObject()
                .put("gameplayer_id", new org.json.JSONObject().put("id", 100118));
        assertTrue(KxPes18Player100117Preview.matchesPlayer(target));
        assertFalse(KxPes18Player100117Preview.matchesPlayer(other));
        assertFalse(KxPes18Player100117Preview.matchesPlayer(new org.json.JSONObject()));
        assertFalse(KxPes18Player100117Preview.matchesPlayer(null));
    }

    @Test public void uniformStackAssetContractMatchesPackManifest() {
        assertEquals("player100117-uniform-stack-static-preview.glb",
                KxPes18Player100117Preview.UNIFORM_STACK_FILE_NAME);
        assertEquals("asset-packs/pes18-player100117/models/player100117-uniform-stack-static-preview.glb",
                KxPes18Player100117Preview.UNIFORM_STACK_ASSET_PATH);
        assertEquals(1163996L, KxPes18Player100117Preview.UNIFORM_STACK_BYTES);
        assertEquals("eb5395a34053314ede3e75da204b516d34a281a4f01fdc20dbb7ef2031ace858",
                KxPes18Player100117Preview.UNIFORM_STACK_SHA256);
        assertEquals(15, KxPes18Player100117Preview.UNIFORM_STACK_MESH_COUNT);
        assertEquals(107, KxPes18Player100117Preview.UNIFORM_STACK_NODE_COUNT);
        assertEquals(3, KxPes18Player100117Preview.UNIFORM_STACK_SKIN_COUNT);
        assertEquals(19907, KxPes18Player100117Preview.UNIFORM_STACK_VERTEX_COUNT);
        assertEquals(27478, KxPes18Player100117Preview.UNIFORM_STACK_TRIANGLE_COUNT);
        assertTrue(KxPes18Player100117Preview.isUniformStackAsset(
                KxPes18Player100117Preview.UNIFORM_STACK_ASSET_PATH));
        assertFalse(KxPes18Player100117Preview.productionReady());
        assertTrue(KxPes18Player100117Preview.uniformStackStatusDescription().contains("diagnostik"));
    }

    @Test public void hybridCandidateEditorGateUsesOnlyPlayer3214() throws Exception {
        org.json.JSONObject target = new org.json.JSONObject()
                .put("gameplayer_id", new org.json.JSONObject().put("id", 3214));
        org.json.JSONObject oldPlayer = new org.json.JSONObject()
                .put("gameplayer_id", new org.json.JSONObject().put("id", 100117));
        org.json.JSONObject other = new org.json.JSONObject()
                .put("gameplayer_id", new org.json.JSONObject().put("id", 100118));
        assertTrue(KxPes18Player100117Preview.matchesHybridCandidatePlayer(target));
        assertFalse(KxPes18Player100117Preview.matchesHybridCandidatePlayer(oldPlayer));
        assertFalse(KxPes18Player100117Preview.matchesHybridCandidatePlayer(other));
        assertFalse(KxPes18Player100117Preview.matchesHybridCandidatePlayer(null));
    }

    @Test public void hybridCandidateAssemblyContractIsExplicitlyDiagnostic() {
        assertEquals("3214", KxPes18Player100117Preview.HYBRID_CANDIDATE_PLAYER_ID);
        assertEquals("face-hybrid-player-3214-trial.glb",
                KxPes18Player100117Preview.HYBRID_CANDIDATE_SOURCE_FILE);
        assertEquals(1522168L, KxPes18Player100117Preview.HYBRID_CANDIDATE_BYTES);
        assertEquals("40c666524bbeba9f71315efd1c37c942cbdee9781c1dacb2c5cb9ae8f5082e07",
                KxPes18Player100117Preview.HYBRID_CANDIDATE_SHA256);
        assertEquals(10, KxPes18Player100117Preview.HYBRID_CANDIDATE_MESH_COUNT);
        assertEquals(100, KxPes18Player100117Preview.HYBRID_CANDIDATE_NODE_COUNT);
        assertFalse(KxPes18Player100117Preview.HYBRID_CANDIDATE_STATIC_BOOTS_INCLUDED);
        assertEquals(2, KxPes18Player100117Preview.HYBRID_CANDIDATE_SKIN_COUNT);
        assertEquals(16966, KxPes18Player100117Preview.HYBRID_CANDIDATE_VERTEX_COUNT);
        assertEquals(23802, KxPes18Player100117Preview.HYBRID_CANDIDATE_TRIANGLE_COUNT);
        assertTrue(KxPes18Player100117Preview.hybridCandidateStatusDescription().contains("diagnostik"));
        assertTrue(KxPes18Player100117Preview.hybridCandidateStatusDescription().contains("tanpa GANI"));
        assertTrue(KxPes18Player100117Preview.hybridCandidateStatusDescription().contains("shell kaki"));
        assertFalse(KxPes18Player100117Preview.productionReady());
    }

}
