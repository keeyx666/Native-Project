package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlayerPhotoFetcherTest {
    @Test public void acceptsOnlyPesdbHttpsHosts() {
        assertTrue(PlayerPhotoFetcher.allowed("https://pesdb.net/assets/img/card/f123456.png"));
        assertTrue(PlayerPhotoFetcher.allowed("https://www.pesdb.net/assets/img/card/f123456.png"));
        assertFalse(PlayerPhotoFetcher.allowed("http://pesdb.net/assets/img/card/f123456.png"));
        assertFalse(PlayerPhotoFetcher.allowed("https://pesdb.net.evil.example/f123456.png"));
        assertFalse(PlayerPhotoFetcher.allowed("https://example.com/f123456.png"));
    }

    @Test public void cardIdMustMatchAsWholeNumericToken() {
        assertTrue(PlayerPhotoFetcher.containsCardId("https://pesdb.net/assets/card/f123456.png", "123456"));
        assertFalse(PlayerPhotoFetcher.containsCardId("https://pesdb.net/assets/card/f1234567.png", "123456"));
        assertFalse(PlayerPhotoFetcher.containsCardId("https://pesdb.net/assets/card/f99123456.png", "123456"));
    }

    @Test public void doesNotBorrowAnotherPlayersCardImage() {
        String html = "<img src='/assets/img/card/f1234567.png'>";
        assertEquals(PlayerPhotoFetcher.cardImageUrl("123456"),
                PlayerPhotoFetcher.findImageUrl(html, "123456", "https://pesdb.net/player/"));
    }

    @Test public void prefersExactCardImageAndLargestSrcset() {
        String html = "<img src='/assets/img/card/f123456.png' srcset='/assets/img/card/f123456-small.png 1x, /assets/img/card/f123456-large.png 2x'>";
        assertEquals("https://pesdb.net/assets/img/card/f123456-large.png",
                PlayerPhotoFetcher.findImageUrl(html, "123456", "https://pesdb.net/player/"));
    }

    @Test public void rejectsMissingProviderIdentity() {
        assertNull(PlayerPhotoFetcher.findImageUrl("<img src='/assets/img/card/f123456.png'>", "", "https://pesdb.net/"));
    }
}
