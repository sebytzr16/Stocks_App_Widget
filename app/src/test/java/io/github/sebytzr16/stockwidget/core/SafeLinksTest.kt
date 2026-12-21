package io.github.sebytzr16.stockwidget.core

import io.github.sebytzr16.stockwidget.core.news.NewsDedupe
import io.github.sebytzr16.stockwidget.core.news.NewsJson
import io.github.sebytzr16.stockwidget.core.news.NewsRss
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeLinksTest {

    @Test
    fun onlyHttpAndHttpsWithAHostAreAllowed() {
        assertTrue(SafeLinks.isWebUrl("https://example.com/story?id=1"))
        assertTrue(SafeLinks.isWebUrl(" http://reuters.com/a "))
        assertTrue(SafeLinks.isWebUrl("HTTPS://Example.COM"))
        listOf(
            "javascript:alert(1)",
            "file:///etc/passwd",
            "intent://scan/#Intent;scheme=zxing;end",
            "data:text/html,<script>",
            "mailto:a@b.com",
            "example.com/story",
            "https://",
            "https://exa mple.com",
            "",
        ).forEach { url -> assertFalse(url, SafeLinks.isWebUrl(url)) }
    }

    @Test
    fun parserDropsNewsItemsWithUnsafeLinks() {
        val json = """
            {"news":[
              {"title":"Good","publisher":"Reuters","link":"https://reuters.com/a","providerPublishTime":1},
              {"title":"Bad","publisher":"X","link":"javascript:alert(1)","providerPublishTime":2}
            ]}
        """.trimIndent()
        val parsed = YahooParser.parseNews(json)
        assertEquals(listOf("Good"), parsed.map { it.title })
    }

    @Test
    fun newsCacheDropsUnsafeLinks() {
        val json = """
            [{"title":"Bad","publisher":"X","link":"javascript:alert(1)","time":1},
             {"title":"Good","publisher":"AP","link":"https://apnews.com/a","time":2}]
        """.trimIndent()
        val cached = NewsJson.decode(json)!!
        assertEquals(listOf("Good"), cached.items.map { it.title })
    }

    @Test
    fun rssAndCompactCacheRejectUnsafeLinks() {
        val rss = """<rss><channel>
            <item><title>Unsafe</title><link>intent://open</link></item>
            <item><title>Safe</title><link>https://example.org/story</link></item>
        </channel></rss>"""
        assertEquals(listOf("Safe"), NewsRss.parse(rss).map { it.title })
        val cache = """{"items":[{"t":"Unsafe","l":"content://private"},{"t":"Safe","l":"http://example.org/"}]}"""
        assertEquals(listOf("Safe"), NewsJson.decode(cache)!!.items.map { it.title })
    }

    @Test
    fun cleanLinkRejectsNonWebSchemes() {
        assertEquals("", NewsDedupe.cleanLink("javascript:alert(1)"))
        assertEquals("", NewsDedupe.cleanLink("file:///tmp/x"))
        assertEquals("https://example.com/a", NewsDedupe.cleanLink("https://example.com/a#top"))
    }
}
