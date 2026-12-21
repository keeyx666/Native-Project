package com.keey.x;

import org.junit.Test;
import java.net.URL;
import static org.junit.Assert.*;

public class ClubImageValidationTest {
    @Test public void acceptsReasonableImageBounds() {
        assertTrue(ClubImageValidation.validBounds(512, 512));
        assertTrue(ClubImageValidation.validBounds(8192, 4096));
    }

    @Test public void rejectsInvalidOrExcessiveImageBounds() {
        assertFalse(ClubImageValidation.validBounds(0, 512));
        assertFalse(ClubImageValidation.validBounds(-1, 512));
        assertFalse(ClubImageValidation.validBounds(8193, 1));
        assertFalse(ClubImageValidation.validBounds(8192, 8192));
    }

    @Test public void onlyAllowsHttpsFootyLogosHosts() throws Exception {
        assertTrue(ClubImageValidation.isAllowedImageUrl(new URL("https://assets.footylogos.com/logo.png")));
        assertTrue(ClubImageValidation.isAllowedImageUrl(new URL("https://cdn.footylogos.com/logo.png")));
        assertFalse(ClubImageValidation.isAllowedImageUrl(new URL("http://assets.footylogos.com/logo.png")));
        assertFalse(ClubImageValidation.isAllowedImageUrl(new URL("https://evil-footylogos.com/logo.png")));
        assertFalse(ClubImageValidation.isAllowedImageUrl(new URL("https://footylogos.com.evil.test/logo.png")));
    }
}
