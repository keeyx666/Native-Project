package com.keey.x;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public class PlayerNamesTest {
    @Test public void parsesLinesAndSkipsBadOnes() throws Exception {
        String tsv = "105822441022657\tEllyes Skhiri\n\nabc\tBukan ID\n123\n52891448640608\tJoško Gvardiol\n99999999\t \n";
        Map<String, String> m = PlayerNames.parse(new ByteArrayInputStream(tsv.getBytes(StandardCharsets.UTF_8)));
        assertEquals(2, m.size());
        assertEquals("Ellyes Skhiri", m.get("105822441022657"));
        assertEquals("Joško Gvardiol", m.get("52891448640608"));
    }

    @Test public void bundledAssetIsValid() throws Exception {
        try (InputStream in = new FileInputStream("src/main/assets/player_names.tsv")) {
            Map<String, String> m = PlayerNames.parse(in);
            assertTrue("minimal 4000 nama", m.size() >= 4000);
            assertEquals("Peter Schmeichel", m.get("88046292835047"));
        }
    }

    @Test public void formatsAllCapsNamesForDisplayWithoutChangingMixedCaseSource() {
        assertEquals("A. Hughes", PlayerNames.formatDisplayName("A. HUGHES"));
        assertEquals("Lionel Messi", PlayerNames.formatDisplayName("LIONEL MESSI"));
        assertEquals("Ángel Di María", PlayerNames.formatDisplayName("ÁNGEL DI MARÍA"));
        assertEquals("Jean-Pierre O'Neil", PlayerNames.formatDisplayName("JEAN-PIERRE O'NEIL"));
        assertEquals("McKay", PlayerNames.formatDisplayName("MCKAY"));
        assertEquals("Joško Gvardiol", PlayerNames.formatDisplayName("Joško Gvardiol"));
        assertEquals("", PlayerNames.formatDisplayName("  "));
    }
}
