package com.keey.x;

import org.json.JSONObject;

import java.text.Normalizer;
import java.util.Locale;

/** Resolves only club artwork explicitly stored with a club record.
 * It never guesses a crest from a club name or mutates save data. */
public final class ClubAssetResolver {
    private static final String[] ART_KEYS = {
            "logo", "logo_url", "crest", "badge", "emblem", "image"
    };

    private ClubAssetResolver() { }

    public static Descriptor resolve(long clubId, JSONObject club) {
        return resolve(clubId, club, null);
    }

    /** Resolves explicit save artwork first, then a separately curated ID manifest. */
    public static Descriptor resolve(long clubId, JSONObject club, JSONObject manifest) {
        if (clubId < 0 || club == null) return new Descriptor(clubId, "", "", false);
        String name = clean(club.optString("name", ""));
        String artwork = "";
        for (String key : ART_KEYS) {
            Object raw = club.opt(key);
            if (raw instanceof String) {
                String candidate = clean((String) raw);
                if (isSupportedReference(candidate)) { artwork = candidate; break; }
            }
        }
        if (artwork.isEmpty() && manifest != null) {
            Object mapped = manifest.opt(manifestKey(clubId));
            if (mapped instanceof String) {
                String candidate = clean((String) mapped);
                if (isSafeManifestAsset(candidate)) artwork = candidate;
            }
        }
        return new Descriptor(clubId, name, artwork, !artwork.isEmpty());
    }

    /** Returns manifest mappings only after an explicit rights approval marker. */
    static JSONObject approvedMappings(JSONObject root) {
        if (root == null || !"approved".equalsIgnoreCase(root.optString("_rights_review", "pending"))) return null;
        return root.optJSONObject("_mappings");
    }

    /** Accepts only relative image paths inside the packaged assets tree. */
    static boolean isSafePackagedAssetPath(String value) {
        return value != null && value.matches("[a-zA-Z0-9_./-]+\\.(png|webp|jpg|jpeg)")
                && !value.startsWith("/") && !value.contains("..")
                && !value.toLowerCase(Locale.ROOT).startsWith("http");
    }

    /** Stable lookup key for a separately verified asset manifest, never a guessed filename. */
    public static String manifestKey(long clubId) {
        return clubId < 0 ? "" : "club_" + clubId;
    }

    /** Initials are a neutral fallback, not a substitute crest. */
    public static String initials(String name) {
        String value = clean(name);
        if (value.isEmpty()) return "KX";
        String[] words = value.split("\\s+");
        if (words.length == 1) return value.substring(0, Math.min(2, value.length())).toUpperCase(Locale.ROOT);
        return (words[0].substring(0, 1) + words[1].substring(0, 1)).toUpperCase(Locale.ROOT);
    }

    private static boolean isSafeManifestAsset(String value) {
        // Manifest entries are packaged local assets only; remote URLs are deliberately excluded.
        return value.matches("[a-zA-Z0-9_./-]+\\.(png|webp|jpg|jpeg)")
                && !value.startsWith("/") && !value.contains("..")
                && !value.toLowerCase(Locale.ROOT).startsWith("http");
    }

    private static boolean isSupportedReference(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        return lower.startsWith("https://") || lower.startsWith("http://")
                || lower.startsWith("content://") || lower.startsWith("android.resource://")
                || lower.matches("[a-z0-9_./-]+\\.(png|webp|jpg|jpeg|svg)");
    }

    private static String clean(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value.trim(), Normalizer.Form.NFC);
    }

    public static final class Descriptor {
        public final long clubId;
        public final String name;
        public final String artworkReference;
        public final boolean hasVerifiedArtworkReference;

        private Descriptor(long clubId, String name, String artworkReference, boolean hasArtwork) {
            this.clubId = clubId;
            this.name = name;
            this.artworkReference = artworkReference;
            this.hasVerifiedArtworkReference = hasArtwork;
        }

        public String getManifestKey() { return ClubAssetResolver.manifestKey(clubId); }
        public String getFallbackInitials() { return ClubAssetResolver.initials(name); }
    }
}
