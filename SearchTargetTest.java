package com.example.videograbber;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class SearchTargetTest {
    @Test public void filmOpensExactRequestedPage() {
        assertEquals("https://www7.torrent9.to/torrents_films.html", SearchTarget.urlFor("Inception"));
    }
    @Test public void seriesOpensSameRequestedPage() {
        assertEquals("https://www7.torrent9.to/torrents_films.html", SearchTarget.urlFor("Breaking Bad"));
    }
    @Test(expected = IllegalArgumentException.class)
    public void emptyTitleIsRejected() { SearchTarget.urlFor("   "); }
}
