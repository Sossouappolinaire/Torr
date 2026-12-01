package com.example.videograbber;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SocialDownloaderTest {
    @Test public void acceptsYoutubeFacebookTiktok() {
        assertTrue(SocialDownloader.isSupportedUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
        assertTrue(SocialDownloader.isSupportedUrl("https://youtu.be/dQw4w9WgXcQ"));
        assertTrue(SocialDownloader.isSupportedUrl("https://www.facebook.com/watch/?v=123456"));
        assertTrue(SocialDownloader.isSupportedUrl("https://fb.watch/abc123/"));
        assertTrue(SocialDownloader.isSupportedUrl("https://www.tiktok.com/@user/video/123456"));
        assertTrue(SocialDownloader.isSupportedUrl("https://vm.tiktok.com/ZM12345/"));
    }

    @Test public void rejectsOtherUrls() {
        assertFalse(SocialDownloader.isSupportedUrl("https://www.google.com"));
        assertFalse(SocialDownloader.isSupportedUrl(""));
        assertFalse(SocialDownloader.isSupportedUrl(null));
    }

    @Test public void extractsUrlFromSharedText() {
        assertEquals(
                "https://youtu.be/dQw4w9WgXcQ",
                SocialDownloader.extractUrl("Regarde cette vidéo https://youtu.be/dQw4w9WgXcQ")
        );
    }

    @Test public void shortErrorKeepsLastErrorLine() {
        String log = "WARNING: [youtube] HTTP Error 429\nWARNING: retry\nERROR: [youtube] abc: Please sign in";
        assertEquals("ERROR: [youtube] abc: Please sign in", SocialDownloader.shortError(log));
    }
}
