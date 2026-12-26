package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class KxPes18X360FaceAnimationSourceTest {
    @Test public void sourceReleaseAssetIsPinnedAndDownloadable() {
        ReleaseAssetManager.Asset asset = KxPes18X360FaceAnimationSource.sourceAsset();
        assertNotNull(asset);
        assertEquals(KxPes18X360FaceAnimationSource.SOURCE_FILE_NAME, asset.name);
        assertEquals(KxPes18X360FaceAnimationSource.SOURCE_BYTES, asset.size);
        assertEquals(KxPes18X360FaceAnimationSource.SOURCE_SHA256, asset.sha256);
        assertTrue(asset.downloadUrl().endsWith("/dt13_x36.cpk"));
    }

    @Test public void clipAndRigCountsMatchRecoveredSource() {
        assertEquals(181, KxPes18X360FaceAnimationSource.CLIP_COUNT);
        assertEquals(166, KxPes18X360FaceAnimationSource.BASE_CLIP_COUNT);
        assertEquals(15, KxPes18X360FaceAnimationSource.ADD_CLIP_COUNT);
        assertEquals(31, KxPes18X360FaceAnimationSource.FACE_BONE_COUNT);
        assertEquals(32, KxPes18X360FaceAnimationSource.FRIG_UNIT_COUNT);
        assertEquals(59, KxPes18X360FaceAnimationSource.FRIG_CHANNEL_COUNT);
        assertEquals("asset-packs/pes18-x360-face-animation-frig-units.csv",
                KxPes18X360FaceAnimationSource.FRIG_UNIT_GRAPH_ASSET);
    }

    @Test public void playbackGateRemainsClosedUntilSourceDrivenSkinningPasses() {
        assertFalse(KxPes18X360FaceAnimationSource.isPlaybackReady());
        assertTrue(KxPes18X360FaceAnimationSource.playbackGateReason().contains("unvalidated"));
    }
}
