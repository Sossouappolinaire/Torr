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

    @Test public void youtubeLinkBecomesSsyoutube() {
        String in = "https://m.youtube.com/watch?v=N1RM3R5F-G0&pp=ygUdYWRvYmUgY2hhcmFjdGVyIGFuaW1hdG9yIDIwMjM%3D";
        assertTrue(SocialDownloader.isYoutube(in));
        assertEquals("https://www.ssyoutube.com/watch?v=N1RM3R5F-G0", SocialDownloader.toSavefromUrl(in));
        assertEquals("https://www.ssyoutube.com/watch?v=dQw4w9WgXcQ", SocialDownloader.toSavefromUrl("https://youtu.be/dQw4w9WgXcQ"));
        assertEquals("https://www.ssyoutube.com/watch?v=dQw4w9WgXcQ", SocialDownloader.toSavefromUrl("https://www.youtube.com/shorts/dQw4w9WgXcQ"));
    }

    @Test public void ssyoutubePagesAreNotConvertedAgain() {
        assertFalse(SocialDownloader.isYoutube("https://www.ssyoutube.com/watch?v=N1RM3R5F-G0"));
        assertFalse(SocialDownloader.isSupportedUrl("https://fr.savefrom.net/351Dr/#url=x"));
    }

    @Test public void anyVideoMagnetAndTorrentLinksAreAccepted() {
        assertEquals("https://www.dailymotion.com/video/x8abc", SocialDownloader.extractAnyUrl("Regarde https://www.dailymotion.com/video/x8abc"));
        assertEquals("magnet:?xt=urn:btih:ABC&dn=Film", SocialDownloader.extractAnyUrl("lien : magnet:?xt=urn:btih:ABC&dn=Film merci"));
        assertTrue(SocialDownloader.isMagnet("magnet:?xt=urn:btih:ABC"));
        assertTrue(SocialDownloader.isTorrentFileUrl("https://site.org/get_torrent/123"));
        assertTrue(SocialDownloader.isTorrentFileUrl("https://site.org/a/film.torrent?x=1"));
        assertFalse(SocialDownloader.isTorrentFileUrl("https://site.org/film.mp4"));
        assertEquals("dailymotion.com", SocialDownloader.platformLabel("https://www.dailymotion.com/video/x8abc"));
    }

    @Test public void formatIs360() {
        assertTrue(SocialDownloader.FORMAT_360.startsWith("best[height<=?360]"));
    }
}
