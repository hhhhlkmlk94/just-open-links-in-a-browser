package io.github.rastislavpapp.justopenlinksinabrowser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UrlExtractorTest {

    @Test
    fun extractsSingleUrlFromSharedText() {
        val urls = UrlExtractor.extractHttpUrls("Check out https://example.com/path?a=1&b=2!")
        assertEquals(listOf("https://example.com/path?a=1&b=2"), urls)
    }

    @Test
    fun extractsMultipleDistinctUrlsAndTrimsChinesePunctuation() {
        val urls = UrlExtractor.extractHttpUrls(
            "参考 https://example.org/a，以及 http://foo.bar/b）。重复 https://example.org/a"
        )
        assertEquals(listOf("https://example.org/a", "http://foo.bar/b"), urls)
    }

    @Test
    fun preservesBalancedParenthesesInWikipediaUrls() {
        val urls = UrlExtractor.extractHttpUrls("See https://en.wikipedia.org/wiki/Java_(programming_language)")
        assertEquals(listOf("https://en.wikipedia.org/wiki/Java_(programming_language)"), urls)
    }

    @Test
    fun normalizesHostLowercase() {
        assertEquals("example.com", UrlExtractor.normalizeHost("HTTPS://Example.COM:8443/test"))
        assertNull(UrlExtractor.normalizeHost("not a url"))
    }
}
