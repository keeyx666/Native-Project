package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class PlayerNameFormatTest {
    @Test public void convertsOnlyAllUppercaseNames() {
        assertEquals("Lionel Messi", PlayerNameFormat.display("LIONEL MESSI"));
        assertEquals("K. Mbappe", PlayerNameFormat.display("K. MBAPPE"));
        assertEquals("O'Neill", PlayerNameFormat.display("O'NEILL"));
        assertEquals("Jean-Pierre", PlayerNameFormat.display("JEAN-PIERRE"));
    }

    @Test public void preservesMixedCaseAndHandlesEmptyValues() {
        assertEquals("Jude Bellingham", PlayerNameFormat.display("Jude Bellingham"));
        assertEquals("van Dijk", PlayerNameFormat.display("van Dijk"));
        assertEquals("", PlayerNameFormat.display("  "));
        assertEquals("", PlayerNameFormat.display(null));
    }
}
