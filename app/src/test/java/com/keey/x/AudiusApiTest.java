package com.keey.x;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class AudiusApiTest {
    @Test public void urls() {
        assertEquals("https://api.audius.co/v1/tracks/search?query=lo+fi+beat&limit=20&app_name=KeeyX", AudiusApi.searchUrl("  lo fi beat "));
        assertTrue(AudiusApi.trendingUrl().startsWith("https://api.audius.co/v1/tracks/trending"));
    }

    @Test public void queueUriCarriesTitleInFragment() {
        AudiusApi.Track t = new AudiusApi.Track("D7KyD", "Satu & Dua", "Band X", 100, "https://cdn.audius.co/a/480x480.jpg");
        String u = AudiusApi.queueUri(t);
        assertTrue(u.startsWith("https://api.audius.co/v1/tracks/D7KyD/stream?app_name=KeeyX#"));
        assertEquals("Band X – Satu & Dua", AudiusApi.titleFromFragment(u.substring(u.indexOf('#') + 1)));
        assertNull(AudiusApi.titleFromFragment(null));
        String[] parts = AudiusApi.fragmentParts(u.substring(u.indexOf('#') + 1));
        assertEquals("Satu & Dua", parts[0]);
        assertEquals("Band X", parts[1]);
        assertEquals("https://cdn.audius.co/a/480x480.jpg", parts[2]);
        assertEquals("", AudiusApi.fragmentParts(null)[2]);
    }

    @Test public void onlyAudiusHttps() {
        assertTrue(AudiusApi.isAllowedHost("https", "api.audius.co"));
        assertTrue(AudiusApi.isAllowedHost("HTTPS", "audius.co"));
        assertFalse(AudiusApi.isAllowedHost("http", "api.audius.co"));
        assertFalse(AudiusApi.isAllowedHost("https", "evil-audius.co"));
        assertFalse(AudiusApi.isAllowedHost("https", "audius.co.evil.com"));
        assertFalse(AudiusApi.isAllowedHost("https", null));
        assertTrue(AudiusApi.isAllowedArtworkUrl("https://cdn.audius.co/a/cover.jpg"));
        assertTrue(AudiusApi.isAllowedArtworkUrl("https://audius.co/cover.jpg"));
        assertFalse(AudiusApi.isAllowedArtworkUrl("http://cdn.audius.co/cover.jpg"));
        assertFalse(AudiusApi.isAllowedArtworkUrl("https://audius.co.evil.com/cover.jpg"));
        assertFalse(AudiusApi.isAllowedArtworkUrl("https://evil.com/cover.jpg"));
        assertFalse(AudiusApi.isAllowedArtworkUrl("https://user@audius.co/cover.jpg"));
        assertFalse(AudiusApi.isAllowedArtworkUrl("not a url"));
    }

    @Test public void parseSkipsGatedAndBroken() {
        String j = "{\"data\":[{\"id\":\"a\",\"title\":\"Ok\",\"duration\":125,\"user\":{\"name\":\"Ann\"},\"artwork\":{\"150x150\":\"https://x/s.jpg\",\"480x480\":\"https://x/m.jpg\"}},"
                + "{\"id\":\"b\",\"title\":\"Gated\",\"access\":{\"stream\":false}},"
                + "{\"id\":\"c\",\"title\":\"NoStream\",\"is_streamable\":false},"
                + "{\"title\":\"NoId\"},{\"id\":\"d\"}]}";
        List<AudiusApi.Track> l = AudiusApi.parse(j);
        assertEquals(2, l.size());
        assertEquals("Ann – Ok", l.get(0).label());
        assertEquals(125, l.get(0).seconds);
        assertEquals("https://x/m.jpg", l.get(0).art);
        assertEquals("Tanpa judul", l.get(1).title);
        assertTrue(AudiusApi.parse("bukan json").isEmpty());
    }
}
