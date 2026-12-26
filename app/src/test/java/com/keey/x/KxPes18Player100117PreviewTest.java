package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class KxPes18Player100117PreviewTest {
    @Test public void uniformStackFaceHairAssemblyIsPinnedToAuditedSources() {
        assertEquals("100117", KxPes18Player100117Preview.PLAYER_ID);
        assertEquals("pes18-player-100117-uniform-stack-pantsbase-face-hair-diagnostic.glb",
                KxPes18Player100117Preview.FILE_NAME);
        assertEquals("03e97c501c10d52e38d869107834014c93c52f5a56ae295141b31294d9a4c564",
                KxPes18Player100117Preview.SOURCE_SHIRT_SHA256);
        assertEquals("620fad7071a1fc5268ef1ed37a2e02bfcc5a5f774b6e93584fa4e03acd8b24fc",
                KxPes18Player100117Preview.SOURCE_PANTS_BASE_SHA256);
        assertEquals("4e38ac433d7c623499d84810520892a65afc11780c9cbc31754d7b2310554207",
                KxPes18Player100117Preview.SOURCE_PANTS_SUB_SHA256);
        assertEquals("59f62394114b57ab7f3ec3d08f09e9c4e29c5f299602c820f079fc9a174cf23a",
                KxPes18Player100117Preview.SOURCE_SOCKS_SHA256);
        assertEquals("cf39acedbcdb2cb55182dd30c467c740ea0d5fb971bd9ebb602e476af80e578b",
                KxPes18Player100117Preview.SOURCE_ARM_SHA256);
        assertEquals("07f29557ac96266899582f1c6d778378b590aacf5b2f122ef5d360803e1d882d",
                KxPes18Player100117Preview.SOURCE_SKIN_DIFFUSE_SHA256);
        assertEquals("a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7",
                KxPes18Player100117Preview.SOURCE_FACE_SHA256);
        assertEquals("8ed8e801db641084cf6f5c215860d136776d67d913a597a4b2ed4c66d0baea5d",
                KxPes18Player100117Preview.SOURCE_HAIR_SHA256);
        assertEquals("uniform-pantsbase-face-hair-skinned-diagnostic-v3",
                KxPes18Player100117Preview.FORMAT);
        assertEquals("c6a0735e90410e1cf4405351f8345a87d642820f1ed7f2f1cdd5bca1622602a0",
                KxPes18Player100117Preview.PREVIEW_SHA256);
    }

    @Test public void diagnosticAssemblyDoesNotUnlockPlayerRegistryOrAnimation() {
        KxGlbPlayerRegistry.Assignment assignment =
                KxGlbPlayerRegistry.resolve("100117", false, KxGlbPlayerRegistry.Detail.HIGH);
        assertEquals("individual_player_glb_not_yet_verified", assignment.status);
        assertFalse(assignment.identityMatched);
        assertEquals(4110, KxPes18Player100117Preview.REQUEST_CODE);
        assertTrue(KxPes18Player100117Preview.statusDescription().contains("pants_014"));
        assertTrue(KxPes18Player100117Preview.statusDescription().contains("boots"));
        assertTrue(KxPes18Player100117Preview.statusDescription().contains("GANI"));
    }
}
