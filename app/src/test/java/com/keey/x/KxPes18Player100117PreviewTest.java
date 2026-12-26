package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class KxPes18Player100117PreviewTest {
    @Test public void previewPoloBodyFaceHairAssemblyIsPinnedToAuditedSources() {
        assertEquals("100117", KxPes18Player100117Preview.PLAYER_ID);
        assertEquals("pes18-player-100117-polo-face-hair-skinned-diagnostic.glb",
                KxPes18Player100117Preview.FILE_NAME);
        assertEquals("c1f7e680dddaa4a4f9c97835e991aa30bcc27780e4bfbc751252d3c867be8c75",
                KxPes18Player100117Preview.SOURCE_POLO_SHA256);
        assertEquals("a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7",
                KxPes18Player100117Preview.SOURCE_FACE_SHA256);
        assertEquals("8ed8e801db641084cf6f5c215860d136776d67d913a597a4b2ed4c66d0baea5d",
                KxPes18Player100117Preview.SOURCE_HAIR_SHA256);
        assertEquals("polo-face-hair-skinned-diagnostic-v1", KxPes18Player100117Preview.FORMAT);
        assertEquals("aa1afe882b696fef259d084e64c2625260dd8455fd9d52a44393f8c3811a84c4",
                KxPes18Player100117Preview.PREVIEW_SHA256);
    }

    @Test public void diagnosticAssemblyDoesNotUnlockPlayerRegistryOrAnimation() {
        KxGlbPlayerRegistry.Assignment assignment =
                KxGlbPlayerRegistry.resolve("100117", false, KxGlbPlayerRegistry.Detail.HIGH);
        assertEquals("individual_player_glb_not_yet_verified", assignment.status);
        assertFalse(assignment.identityMatched);
        assertEquals(4110, KxPes18Player100117Preview.REQUEST_CODE);
        assertTrue(KxPes18Player100117Preview.statusDescription().contains("satu hierarki tulang kandidat"));
    }
}
