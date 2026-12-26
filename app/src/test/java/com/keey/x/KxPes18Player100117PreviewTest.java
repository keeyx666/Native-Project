package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class KxPes18Player100117PreviewTest {
    @Test public void previewArmExtendedBodyFaceHairAssemblyIsPinnedToAuditedSources() {
        assertEquals("100117", KxPes18Player100117Preview.PLAYER_ID);
        assertEquals("pes18-player-100117-polo-face-hair-with-arms-diagnostic.glb",
                KxPes18Player100117Preview.FILE_NAME);
        assertEquals("c1f7e680dddaa4a4f9c97835e991aa30bcc27780e4bfbc751252d3c867be8c75",
                KxPes18Player100117Preview.SOURCE_POLO_SHA256);
        assertEquals("cf39acedbcdb2cb55182dd30c467c740ea0d5fb971bd9ebb602e476af80e578b",
                KxPes18Player100117Preview.SOURCE_ARM_SHA256);
        assertEquals("07f29557ac96266899582f1c6d778378b590aacf5b2f122ef5d360803e1d882d",
                KxPes18Player100117Preview.SOURCE_SKIN_DIFFUSE_SHA256);
        assertEquals("a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7",
                KxPes18Player100117Preview.SOURCE_FACE_SHA256);
        assertEquals("8ed8e801db641084cf6f5c215860d136776d67d913a597a4b2ed4c66d0baea5d",
                KxPes18Player100117Preview.SOURCE_HAIR_SHA256);
        assertEquals("polo-arms-face-hair-skinned-diagnostic-v2", KxPes18Player100117Preview.FORMAT);
        assertEquals("0d3a8a7de86947979101bfa1c6168fa4e920bfb3b33c7d8a8fece0190efc38f9",
                KxPes18Player100117Preview.PREVIEW_SHA256);
    }

    @Test public void diagnosticAssemblyDoesNotUnlockPlayerRegistryOrAnimation() {
        KxGlbPlayerRegistry.Assignment assignment =
                KxGlbPlayerRegistry.resolve("100117", false, KxGlbPlayerRegistry.Detail.HIGH);
        assertEquals("individual_player_glb_not_yet_verified", assignment.status);
        assertFalse(assignment.identityMatched);
        assertEquals(4110, KxPes18Player100117Preview.REQUEST_CODE);
        assertTrue(KxPes18Player100117Preview.statusDescription().contains("pergelangan"));
    }
}
