package com.keey.x;

import static org.junit.Assert.*;

import org.json.JSONObject;
import org.junit.Test;

public class KxPes18Player100117PreviewTest {
    @Test public void editorOnlyMatchesTheTargetAppearanceId() throws Exception {
        JSONObject target = new JSONObject()
                .put("gameplayer_id", new JSONObject().put("id", 100117));
        JSONObject other = new JSONObject()
                .put("gameplayer_id", new JSONObject().put("id", 100118));
        assertTrue(KxPes18Player100117Preview.matchesPlayer(target));
        assertFalse(KxPes18Player100117Preview.matchesPlayer(other));
        assertFalse(KxPes18Player100117Preview.matchesPlayer(new JSONObject()));
        assertFalse(KxPes18Player100117Preview.matchesPlayer(null));
    }

    @Test public void uniformStackAssetContractMatchesPackManifest() {
        assertEquals("player100117-uniform-stack-static-preview.glb",
                KxPes18Player100117Preview.UNIFORM_STACK_FILE_NAME);
        assertEquals("asset-packs/pes18-player100117/models/player100117-uniform-stack-static-preview.glb",
                KxPes18Player100117Preview.UNIFORM_STACK_ASSET_PATH);
        assertEquals(1163996L, KxPes18Player100117Preview.UNIFORM_STACK_BYTES);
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
}
