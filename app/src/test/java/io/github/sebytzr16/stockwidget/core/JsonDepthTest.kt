package io.github.sebytzr16.stockwidget.core

import io.github.sebytzr16.stockwidget.core.fundamentals.QuoteSummaryParser
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class JsonDepthTest {

    private fun nested(depth: Int): String = "[".repeat(depth) + "0" + "]".repeat(depth)

    private val deep = nested(20_000)

    @Test
    fun decodeUserRejectsDeepNestingAsJsonExceptionNotStackOverflow() {
        assertThrows(JSONException::class.java) { Codec.decodeUser("""{"v":1,"notes":{"A":$deep}}""") }
        val valid = Codec.decodeUser("""{"v":1,"notes":{"A":"${"[".repeat(200)}"}}""")
        assertEquals("[".repeat(200), valid.notes["A"])
        val shallow = Codec.decodeUser("""{"v":1,"notes":{"A":"kept"}}""")
        assertEquals("kept", shallow.notes["A"])
    }

    @Test
    fun decodeMarketRejectsDeepNestingAsJsonException() {
        assertThrows(JSONException::class.java) {
            Codec.decodeMarket("""{"v":6,"quotes":{},"fx":{},"extra":$deep}""")
        }
        val shallow = Codec.decodeMarket("""{"v":6,"quotes":{},"fx":{},"extra":[0,0]}""")
        assertNotNull(shallow)
    }

    @Test
    fun yahooParsersRejectDeepNestingAsJsonException() {
        assertThrows(JSONException::class.java) { YahooParser.parseChart("""{"chart":$deep}""") }
        assertThrows(JSONException::class.java) { YahooParser.parseSearch("""{"quotes":$deep}""") }
        assertThrows(JSONException::class.java) { YahooParser.parseNews("""{"news":$deep}""") }
        assertThrows(JSONException::class.java) { QuoteSummaryParser.parse("""{"quoteSummary":{"result":$deep}}""", "AAPL", 1L) }

        val chart = YahooParser.parseChart("""{"chart":{"result":[{"meta":{"symbol":"AAPL"}}]}}""")
        assertEquals("AAPL", chart.symbol)
        assertEquals(
            1,
            YahooParser.parseSearch("""{"quotes":[{"symbol":"aapl","quoteType":"EQUITY","shortname":"Apple"}]}""").size,
        )
        assertTrue(YahooParser.parseNews("""{"news":[]}""").isEmpty())
        val summary = QuoteSummaryParser.parse(
            """{"quoteSummary":{"result":[{"price":{"quoteType":"EQUITY","currency":"USD"}}]}}""",
            "AAPL",
            1L,
        )
        assertNotNull(summary)
        assertEquals("EQUITY", summary?.type)
    }

    @Test
    fun stackOverflowInsideGuardIsReportedAsJsonException() {
        assertThrows(JSONException::class.java) {
            JsonDepth.guard("{}") { throw StackOverflowError("deep") }
        }
    }

    @Test
    fun fileStoreRecoversFromDeeplyNestedUserFile() {
        val dir = Files.createTempDirectory("json-depth").toFile()
        try {
            val file = File(dir, "user.json")
            file.writeText("""{"v":1,"notes":{"A":$deep}}""")
            val load = FileStore(dir).loadUserState(now = 123L)
            assertEquals(UserData(), load.user)
            assertEquals(StorageNoticeKind.USER_RECOVERED, load.notice?.kind)
            assertThrows(JSONException::class.java) { Codec.decodeUser("""{"v":1,"notes":{"A":$deep}}""") }

            file.writeText("""{"v":1,"notes":{"A":"kept"}}""")
            val valid = FileStore(dir).loadUserState(now = 123L)
            assertEquals("kept", valid.user.notes["A"])
        } finally {
            dir.deleteRecursively()
        }
    }
}
