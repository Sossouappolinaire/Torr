package com.example.videograbber;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SearchTargetTest {
    @Test public void opensChosenSiteWithoutAddingTitle() {
        assertEquals("https://yts.gg/", SearchTarget.urlFor("Inception", "https://yts.gg/"));
    }
    @Test public void fallsBackToDefaultSite() {
        assertEquals(SearchTarget.URLS[SearchTarget.DEFAULT_SITE], SearchTarget.urlFor("Breaking Bad", null));
    }
    @Test public void customAddressGetsHttps() {
        assertEquals("https://monsite.org", SearchTarget.urlFor("Film", "monsite.org"));
    }
    @Test public void sitesAndNamesMatch() {
        assertEquals(SearchTarget.NAMES.length, SearchTarget.URLS.length);
        assertTrue(SearchTarget.URLS.length >= 3);
    }
    @Test(expected = IllegalArgumentException.class)
    public void emptyTitleIsRejected() { SearchTarget.urlFor("   ", null); }
}
