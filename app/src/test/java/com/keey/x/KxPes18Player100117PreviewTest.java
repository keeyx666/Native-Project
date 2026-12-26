package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class KxPes18Player100117PreviewTest {
    @Test public void previewAssemblyIsPinnedToAuditedBodyFaceAndHairSources() {
        assertEquals("100117", KxPes18Player100117Preview.PLAYER_ID);
        assertEquals("pes18-player-100117-body-face-hair-diagnostic-assembly.glb",
                KxPes18Player100117Preview.FILE_NAME);
        assertEquals("a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7",
                KxPes18Player100117Preview.SOURCE_FACE_SHA256);
        assertEquals("8ed8e801db641084cf6f5c215860d136776d67d913a597a4b2ed4c66d0baea5d",
                KxPes18Player100117Preview.SOURCE_HAIR_SHA256);
        assertEquals("3cae8e5c100cdb20b6aeb45b9931385f96b211bdbcf08162d3a8be7afea9f837",
                KxPes18Player100117Preview.PREVIEW_SHA256);
        assertTrue(KxPes18Player100117Preview.isDiagnosticOnly());
        assertFalse(KxPes18Player100117Preview.productionReady());
    }

    @Test public void diagnosticAssemblyDoesNotUnlockPlayerRegistryOrAnimation() {
        KxGlbPlayerRegistry.Assignment assignment =
                KxGlbPlayerRegistry.resolve("100117", false, KxGlbPlayerRegistry.Detail.HIGH);
        assertEquals("individual_player_glb_not_yet_verified", assignment.status);
        assertFalse(assignment.identityMatched);
        assertTrue(KxPes18Player100117Preview.statusDescription().contains("FACE/HAIR masih statis"));
    }
}
