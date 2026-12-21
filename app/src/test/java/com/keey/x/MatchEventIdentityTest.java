package com.keey.x;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MatchEventIdentityTest {
    @Test public void preservesDistinctPlayerNamespaces() {
        assertEquals("c123", MatchEventIdentity.normalize("c123"));
        assertEquals("n123", MatchEventIdentity.normalize("n123"));
        assertEquals("w123", MatchEventIdentity.normalize("w123"));
        assertTrue(!MatchEventIdentity.normalize("n123").equals(MatchEventIdentity.normalize("w123")));
    }

    @Test public void legacyNumericWorldIdsNormalizeToNativeCatalogIds() {
        assertEquals("n123", MatchEventIdentity.normalize("123"));
        assertEquals("42:n123", MatchEventIdentity.key(42L, "123"));
        assertEquals("42:c123", MatchEventIdentity.key(42L, "c123"));
    }

    @Test public void invalidIdsAreIgnored() {
        assertEquals("", MatchEventIdentity.normalize(null));
        assertEquals("", MatchEventIdentity.normalize(" "));
        assertEquals("", MatchEventIdentity.key(42L, "null"));
    }
}
