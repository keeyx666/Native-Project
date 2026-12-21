package com.keey.x;

import java.net.URL;
import java.util.Locale;

/** Pure validation rules for downloaded and cached club crest images. */
final class ClubImageValidation {
    private ClubImageValidation() { }

    static boolean validBounds(int width, int height) {
        return width > 0 && height > 0 && width <= 8192 && height <= 8192
                && (long) width * (long) height <= 32L * 1024L * 1024L;
    }

    static boolean isAllowedImageUrl(URL url) {
        if (url == null || !"https".equalsIgnoreCase(url.getProtocol())) return false;
        String host = url.getHost();
        if (host == null) return false;
        String normalized = host.toLowerCase(Locale.ROOT);
        return normalized.equals("assets.footylogos.com") || normalized.equals("footylogos.com")
                || normalized.endsWith(".footylogos.com");
    }
}
