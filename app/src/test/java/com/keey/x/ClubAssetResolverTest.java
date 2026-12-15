package com.keey.x;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ClubAssetResolverTest {
    @Test public void resolvesExplicitClubLogoReference() throws Exception {
        ClubAssetResolver.Descriptor d = ClubAssetResolver.resolve(42,
                new JSONObject("{\"name\":\"Example FC\",\"logo_url\":\"https://assets.example/42.png\"}"));
        assertTrue(d.hasVerifiedArtworkReference);
        assertEquals("https://assets.example/42.png", d.artworkReference);
        assertEquals("club_42", d.getManifestKey());
    }
    @Test public void doesNotInventLogoFromClubName() throws Exception {
        ClubAssetResolver.Descriptor d = ClubAssetResolver.resolve(7,
                new JSONObject("{\"name\":\"Manchester Example\"}"));
        assertFalse(d.hasVerifiedArtworkReference);
        assertEquals("ME", d.getFallbackInitials());
    }
    @Test public void rejectsUnsupportedReferenceAndInvalidId() throws Exception {
        ClubAssetResolver.Descriptor d = ClubAssetResolver.resolve(7,
                new JSONObject("{\"name\":\"Club\",\"logo\":\"javascript:alert(1)\"}"));
        assertFalse(d.hasVerifiedArtworkReference);
        assertEquals("", ClubAssetResolver.manifestKey(-1));
        assertEquals("", ClubAssetResolver.resolve(-1, new JSONObject()).name);
    }
    @Test public void resolvesVerifiedPackagedAssetByStableClubId() throws Exception {
        JSONObject manifest = new JSONObject("{\"club_42\":\"club-logos/club_42.png\"}");
        ClubAssetResolver.Descriptor d = ClubAssetResolver.resolve(42,
                new JSONObject("{\"name\":\"Example FC\"}"), manifest);
        assertTrue(d.hasVerifiedArtworkReference);
        assertEquals("club-logos/club_42.png", d.artworkReference);
    }
    @Test public void rejectsUnsafeManifestPathsAndPrefersSaveReference() throws Exception {
        JSONObject manifest = new JSONObject("{\"club_42\":\"../outside.png\"}");
        ClubAssetResolver.Descriptor unsafe = ClubAssetResolver.resolve(42,
                new JSONObject("{\"name\":\"Example FC\"}"), manifest);
        assertFalse(unsafe.hasVerifiedArtworkReference);
        JSONObject safeManifest = new JSONObject("{\"club_42\":\"club-logos/club_42.png\"}");
        ClubAssetResolver.Descriptor preferred = ClubAssetResolver.resolve(42,
                new JSONObject("{\"name\":\"Example FC\",\"logo\":\"https://club.example/crest.png\"}"), safeManifest);
        assertEquals("https://club.example/crest.png", preferred.artworkReference);
    }
    @Test public void supportsNeutralSingleWordFallback() {
        assertEquals("FC", ClubAssetResolver.initials("FC"));
        assertEquals("KX", ClubAssetResolver.initials(" "));
    }
}
