package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class LangBrandingTest {
    @Test public void obsoleteNativeBrandLabelsAreCleanedBeforeDisplay() {
        assertEquals("KEEYX  /  OFFLINE", Lang.cleanLegacyBrandLabel("KEEYX NATIVE  /  OFFLINE"));
        assertEquals("EDISI KEEYX", Lang.cleanLegacyBrandLabel("EDISI NATIVE"));
    }

    @Test public void unrelatedTextAndInternalNamesArePreserved() {
        assertEquals("NativeCareerRepository", Lang.cleanLegacyBrandLabel("NativeCareerRepository"));
        assertEquals("KEEYX", Lang.cleanLegacyBrandLabel("KEEYX"));
    }
}
