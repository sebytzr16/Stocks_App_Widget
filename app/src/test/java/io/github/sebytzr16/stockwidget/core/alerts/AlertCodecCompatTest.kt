package io.github.sebytzr16.stockwidget.core.alerts

import io.github.sebytzr16.stockwidget.core.AlertHistoryEntry
import io.github.sebytzr16.stockwidget.core.AlertKind
import io.github.sebytzr16.stockwidget.core.Codec
import io.github.sebytzr16.stockwidget.core.MAX_ALERT_HISTORY
import io.github.sebytzr16.stockwidget.core.PORTFOLIO_SYMBOL
import io.github.sebytzr16.stockwidget.core.PriceAlert
import io.github.sebytzr16.stockwidget.core.UserData
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertCodecCompatTest {

    @Test
    fun oldAlertJsonStillDecodesAndKeepsItsState() {
        val json = """
            {"v":1,"items":[],"alerts":[
              {"id":7,"s":"AAPL","k":"MOVE","v":3.0,"on":true,"d":"2026-10-26"},
              {"id":8,"s":"MSFT","k":"ABOVE","v":200.0,"on":false}
            ]}
        """.trimIndent()
        val decoded = Codec.decodeUser(json)
        val alerts = decoded.alerts
        assertEquals(2, alerts.size)
        assertTrue(decoded.alertHistory.isEmpty())
        val move = alerts[0]
        assertEquals(AlertKind.MOVE, move.kind)
        assertEquals("2026-10-26", move.lastFiredDay)
        assertEquals(0, move.periodDays)
        assertTrue(move.armed)
        assertEquals(0L, move.lastFiredAt)
        assertNull(move.baseline)

        val above = alerts[1]
        assertEquals(AlertKind.ABOVE, above.kind)
        assertFalse(above.enabled)
        assertFalse(above.armed)
        assertNull(above.lastFiredDay)
    }

    @Test
    fun descriptiveKindsFromTheSpecDecodeToThisBuildsKinds() {
        val json = """
            {"alerts":[
              {"id":1,"s":"AAPL","k":"PRICE_ABOVE","v":1.0},
              {"id":2,"s":"AAPL","k":"PRICE_BELOW","v":1.0},
              {"id":3,"s":"AAPL","k":"PCT_CHANGE_DAY","v":1.0},
              {"id":4,"s":"AAPL","k":"NEW_52W_HIGH","v":0.0},
              {"id":5,"s":"AAPL","k":"NEW_52W_LOW","v":0.0},
              {"id":6,"s":"AAPL","k":"EARNINGS_REMINDER","v":1.0,"n":3},
              {"id":7,"s":"AAPL","k":"DIVIDEND_REMINDER","v":1.0,"n":2}
            ]}
        """.trimIndent()
        assertEquals(
            listOf(
                AlertKind.ABOVE, AlertKind.BELOW, AlertKind.MOVE, AlertKind.HIGH_52W,
                AlertKind.LOW_52W, AlertKind.EARNINGS, AlertKind.DIVIDEND,
            ),
            Codec.decodeUser(json).alerts.map { it.kind },
        )
        assertEquals(3, Codec.decodeUser(json).alerts[5].periodDays)
    }

    @Test
    fun newAlertFieldsRoundTrip() {
        val alert = PriceAlert(
            id = 9, symbol = "AAPL", kind = AlertKind.PCT_PERIOD, value = 5.0,
            enabled = true, lastFiredDay = "2026-11-27", periodDays = 7,
            armed = false, lastFiredAt = 1_798_000_000_000L, baseline = 199.5,
            remindedEventDays = setOf(20_820L, 20_825L),
        )
        val json = Codec.encodeUser(io.github.sebytzr16.stockwidget.core.UserData(alerts = listOf(alert)))
        val decoded = Codec.decodeUser(json).alerts.single()
        assertEquals(alert, decoded)
    }

    @Test
    fun periodMoveSpecNameAndReminderDaysInValueDecode() {
        val json = """
            {"alerts":[
              {"id":1,"s":"AAPL","k":"PCT_MOVE_PERIOD","v":5.0,"n":7},
              {"id":2,"s":"AAPL","k":"EARNINGS_REMINDER","v":3},
              {"id":3,"s":"AAPL","k":"DIVIDEND_REMINDER","v":2,"n":4}
            ]}
        """.trimIndent()
        val alerts = Codec.decodeUser(json).alerts
        assertEquals(AlertKind.PCT_PERIOD, alerts[0].kind)
        assertEquals(7, alerts[0].periodDays)
        assertEquals(AlertKind.EARNINGS, alerts[1].kind)
        assertEquals(3, alerts[1].periodDays)
        assertEquals(AlertKind.DIVIDEND, alerts[2].kind)
        assertEquals(4, alerts[2].periodDays)
        assertTrue(alerts.all { it.enabled && it.armed })
    }

    @Test
    fun unknownAlertKindSurvivesRoundTripWithoutBecomingAnActiveRule() {
        val json = """
            {"alerts":[
              {"id":4,"s":"AAPL","k":"SOME_FUTURE_KIND","v":5.0,"on":true,"futureOption":"kept"},
              {"id":5,"s":"AAPL","k":"ABOVE","v":150.0,"on":true}
            ]}
        """.trimIndent()
        val decoded = Codec.decodeUser(json)
        val alerts = decoded.alerts
        assertEquals(1, alerts.size)
        assertEquals(5L, alerts.single().id)
        assertEquals(AlertKind.ABOVE, alerts.single().kind)
        assertTrue(alerts.single().enabled)
        val roundTrip = Codec.decodeUser(Codec.encodeUser(decoded))
        assertEquals(alerts, roundTrip.alerts)
        val raw = org.json.JSONObject(roundTrip.unknownAlerts.single { it.id == 4L }.json)
        assertEquals("SOME_FUTURE_KIND", raw.getString("k"))
        assertEquals("kept", raw.getString("futureOption"))
        assertTrue(raw.getBoolean("on"))
    }

    @Test
    fun oldAlertJsonWithoutNewFieldsLoadsWithDefaults() {
        // user.json written before fire-once and ladders existed.
        val json = """
            {"v":1,"items":[],"alerts":[
              {"id":7,"s":"AAPL","k":"ABOVE","v":200.0,"on":true,"d":"2026-10-26"},
              {"id":8,"s":"MSFT","k":"MOVE","v":3.0,"on":true,"a":true,"t":1798000000000}
            ]}
        """.trimIndent()
        val alerts = Codec.decodeUser(json).alerts
        assertEquals(2, alerts.size)
        for (alert in alerts) {
            assertFalse(alert.fireOnce)
            assertNull(alert.ladderFrom)
            assertNull(alert.ladderTo)
            assertNull(alert.ladderStep)
            assertNull(alert.lastPrice)
            assertEquals(0L, alert.lastSampleAt)
        }
        // Existing state is untouched.
        assertEquals("2026-10-26", alerts[0].lastFiredDay)
        assertEquals(1_798_000_000_000L, alerts[1].lastFiredAt)
    }

    @Test
    fun fireOnceAndLadderFieldsRoundTrip() {
        val alert = PriceAlert(
            id = 11, symbol = "AAPL", kind = AlertKind.LADDER, value = 0.0,
            fireOnce = true, ladderFrom = 90.0, ladderTo = 110.0, ladderStep = 5.0,
            lastPrice = 103.0, lastSampleAt = 1_798_000_000_000L,
        )
        val json = Codec.encodeUser(io.github.sebytzr16.stockwidget.core.UserData(alerts = listOf(alert)))
        val decoded = Codec.decodeUser(json).alerts.single()
        assertEquals(alert, decoded)
        assertEquals(AlertKind.LADDER, decoded.kind)
        assertTrue(decoded.fireOnce)
    }

    @Test
    fun volumeSpikeAndPortfolioKindsRoundTrip() {
        val portfolioSymbol = io.github.sebytzr16.stockwidget.core.PORTFOLIO_SYMBOL
        val alerts = listOf(
            PriceAlert(20, "AAPL", AlertKind.VOLUME_SPIKE, 2.5, lastFiredDay = "2026-12-01"),
            PriceAlert(21, portfolioSymbol, AlertKind.PORTFOLIO_ABOVE, 12_500.0, armed = false, lastFiredAt = 1_798_000_000_000L),
            PriceAlert(22, portfolioSymbol, AlertKind.PORTFOLIO_BELOW, 9_000.0),
            PriceAlert(23, portfolioSymbol, AlertKind.PORTFOLIO_MOVE, 3.0, lastFiredDay = "2026-12-01"),
        )
        val json = Codec.encodeUser(io.github.sebytzr16.stockwidget.core.UserData(alerts = alerts))
        val decoded = Codec.decodeUser(json).alerts
        assertEquals(alerts, decoded)
        assertTrue(decoded[1].kind.isPortfolio)
    }

    @Test
    fun descriptiveVolumeAndPortfolioNamesDecode() {
        val json = """
            {"alerts":[
              {"id":1,"s":"AAPL","k":"VOLUME_SPIKE","v":2.0},
              {"id":2,"s":"__portfolio__","k":"PORTFOLIO_VALUE_ABOVE","v":1000.0},
              {"id":3,"s":"__portfolio__","k":"PORTFOLIO_VALUE_BELOW","v":500.0},
              {"id":4,"s":"__portfolio__","k":"PORTFOLIO_DAILY_MOVE","v":5.0}
            ]}
        """.trimIndent()
        val alerts = Codec.decodeUser(json).alerts
        assertEquals(
            listOf(
                AlertKind.VOLUME_SPIKE, AlertKind.PORTFOLIO_ABOVE,
                AlertKind.PORTFOLIO_BELOW, AlertKind.PORTFOLIO_MOVE,
            ),
            alerts.map { it.kind },
        )
        assertTrue(alerts.all { it.enabled && it.armed })
    }

    @Test
    fun oldFilesWithoutAverageVolumeStillLoad() {
        val json = """
            {"quotes":{"AAPL":{"n":"Apple","p":100.0,"vol":5000,"cur":"USD","type":"EQUITY"}}}
        """.trimIndent()
        val quote = Codec.decodeMarket(json).quotes.getValue("AAPL")
        assertEquals(5000L, quote.volume)
        assertNull(quote.averageVolume)
    }

    @Test
    fun averageVolumeRoundTripsInTheQuote() {
        val quote = io.github.sebytzr16.stockwidget.core.Quote(
            symbol = "AAPL", price = 100.0, volume = 2_000_000L, averageVolume = 1_000_000L,
            currency = "USD",
        )
        val json = Codec.encodeMarket(io.github.sebytzr16.stockwidget.core.MarketData(quotes = mapOf("AAPL" to quote)))
        val decoded = Codec.decodeMarket(json).quotes.getValue("AAPL")
        assertEquals(1_000_000L, decoded.averageVolume)
        assertEquals(2_000_000L, decoded.volume)
    }

    @Test
    fun trailingAndCostKindAliasesDecode() {
        val json = """
            {"alerts":[
              {"id":1,"s":"AAPL","k":"TRAILING_STOP_PCT","v":10.0},
              {"id":2,"s":"AAPL","k":"TRAILING_RISE_PCT","v":8.0},
              {"id":3,"s":"AAPL","k":"GAIN_VS_COST","v":20.0},
              {"id":4,"s":"AAPL","k":"LOSS_VS_COST","v":15.0},
              {"id":5,"s":"AAPL","k":"TRAILING_STOP","v":10.0},
              {"id":6,"s":"AAPL","k":"COST_GAIN","v":20.0},
              {"id":7,"s":"AAPL","k":"TRAILING_RISE","v":8.0},
              {"id":8,"s":"AAPL","k":"COST_LOSS","v":15.0}
            ]}
        """.trimIndent()
        val alerts = Codec.decodeUser(json).alerts
        assertEquals(
            listOf(
                AlertKind.TRAILING_STOP, AlertKind.TRAILING_RISE, AlertKind.COST_GAIN,
                AlertKind.COST_LOSS, AlertKind.TRAILING_STOP, AlertKind.COST_GAIN,
                AlertKind.TRAILING_RISE, AlertKind.COST_LOSS,
            ),
            alerts.map { it.kind },
        )
        assertTrue(alerts[0].kind.isTrailing && alerts[1].kind.isTrailing)
        assertFalse(alerts[0].kind.isCost)
        assertTrue(alerts[2].kind.isCost && alerts[3].kind.isCost)
        assertFalse(alerts[2].kind.isTrailing)
        assertFalse(alerts[2].kind.isPortfolio)
    }

    @Test
    fun trailingAndCostAlertsRoundTripWithTheirBaseline() {
        val alerts = listOf(
            PriceAlert(1, "AAPL", AlertKind.TRAILING_STOP, 10.0, baseline = 112.5, armed = false, lastFiredAt = 123L),
            PriceAlert(2, "AAPL", AlertKind.TRAILING_RISE, 8.0, baseline = 87.25),
            PriceAlert(3, "AAPL", AlertKind.COST_GAIN, 20.0, armed = false),
            PriceAlert(4, "AAPL", AlertKind.COST_LOSS, 15.0),
        )
        val decoded = Codec.decodeUser(Codec.encodeUser(UserData(alerts = alerts))).alerts
        assertEquals(alerts, decoded)
    }

    @Test
    fun alertHistoryRoundTripsNewestFirstAndEmptyIsOmitted() {
        val history = listOf(
            AlertHistoryEntry(7, "AAPL", AlertKind.COST_GAIN, 20.0, 130.0, 1_798_000_000_000L),
            AlertHistoryEntry(8, "MSFT", AlertKind.TRAILING_STOP, 10.0, null, 1_797_999_000_000L),
            AlertHistoryEntry(9, PORTFOLIO_SYMBOL, AlertKind.PORTFOLIO_MOVE, 3.0, 10_500.0, 1_797_998_000_000L),
        )
        val json = Codec.encodeUser(
            UserData(
                alerts = listOf(PriceAlert(7, "AAPL", AlertKind.COST_GAIN, 20.0, baseline = 60.0)),
                alertHistory = history,
            ),
        )
        val decoded = Codec.decodeUser(json)
        assertEquals(history, decoded.alertHistory)
        assertEquals(PORTFOLIO_SYMBOL, decoded.alertHistory[2].symbol)
        assertEquals(60.0, decoded.alerts.single().baseline!!, 0.0)
        // An empty history is omitted, so builds without the feature see the same user object.
        val emptyJson = Codec.encodeUser(UserData())
        assertFalse(JSONObject(emptyJson).has("alertHistory"))
    }

    @Test
    fun alertHistoryDecodeSortsNewestFirstDropsInvalidRowsAndCaps() {
        val json = """
            {"alertHistory":[
              {"id":1,"s":"AAPL","k":"ABOVE","v":100.0,"t":1000,"p":101.0},
              {"id":2,"s":"MSFT","k":"UNKNOWN_KIND","v":1.0,"t":2000},
              {"id":3,"s":"","k":"MOVE","v":1.0,"t":3000},
              {"id":4,"s":"AAPL","k":"MOVE","v":1.0,"t":0},
              {"id":5,"s":"AAPL","k":"BELOW","v":90.0,"t":4000}
            ]}
        """.trimIndent()
        val history = Codec.decodeUser(json).alertHistory
        assertEquals(listOf(5L, 1L), history.map { it.alertId })
        assertEquals(90.0, history[0].threshold, 0.0)
        assertNull(history[0].price)
        assertEquals(101.0, history[1].price!!, 0.0)
        // A non-positive or non-finite stored price is treated as unknown.
        for (bad in listOf("0", "-5", "1e400", "-1e400")) {
            val row = """{"alertHistory":[{"id":6,"s":"AAPL","k":"ABOVE","v":100.0,"t":5000,"p":$bad}]}"""
            assertNull("p=$bad", Codec.decodeUser(row).alertHistory.single().price)
        }
        val many = (0 until MAX_ALERT_HISTORY + 5).joinToString(",", """{"alertHistory":[""", "]}") {
            """{"id":$it,"s":"AAPL","k":"ABOVE","v":100.0,"t":${1000 + it}}"""
        }
        val capped = Codec.decodeUser(many).alertHistory
        assertEquals(MAX_ALERT_HISTORY, capped.size)
        assertEquals((MAX_ALERT_HISTORY + 4).toLong(), capped.first().alertId)
        assertEquals(5L, capped.last().alertId)
        assertTrue(capped.zipWithNext().all { (a, b) -> a.at > b.at })
    }

    @Test
    fun alertHistoryCurrencyRoundTripsAndLegacyRowsLoadWithoutOne() {
        val entry = AlertHistoryEntry(
            12L, PORTFOLIO_SYMBOL, AlertKind.PORTFOLIO_ABOVE, 10_000.0, 10_500.0,
            1_798_000_000_000L, currency = "EUR",
        )
        val json = JSONObject(Codec.encodeUser(UserData(alertHistory = listOf(entry))))
        assertEquals("EUR", json.getJSONArray("alertHistory").getJSONObject(0).getString("cur"))
        assertEquals(listOf(entry), Codec.decodeUser(json.toString()).alertHistory)

        val legacy = Codec.decodeUser(
            """{"alertHistory":[{"id":12,"s":"__portfolio__","k":"PORTFOLIO_ABOVE","v":10000.0,"t":1000,"p":10500.0}]}""",
        ).alertHistory.single()
        assertEquals("", legacy.currency)
    }

    @Test
    fun zeroPortfolioTotalRoundTripsThroughCodec() {
        val history = listOf(
            AlertHistoryEntry(9, PORTFOLIO_SYMBOL, AlertKind.PORTFOLIO_BELOW, 100.0, 0.0, 1_798_000_000_000L),
            AlertHistoryEntry(10, "AAPL", AlertKind.ABOVE, 10.0, 0.0, 1_797_999_000_000L),
        )
        val json = JSONObject(Codec.encodeUser(UserData(alertHistory = history)))
        val rows = json.getJSONArray("alertHistory")
        assertEquals(0.0, rows.getJSONObject(0).getDouble("p"), 0.0)
        assertFalse(rows.getJSONObject(1).has("p"))

        val decoded = Codec.decodeUser(json.toString()).alertHistory
        assertEquals(0.0, decoded.first { it.alertId == 9L }.price!!, 0.0)
        assertNull(decoded.first { it.alertId == 10L }.price)

        val legacy = Codec.decodeUser(
            """{"alertHistory":[{"id":9,"s":"__portfolio__","k":"PORTFOLIO_BELOW","v":100.0,"t":1000,"p":0}]}""",
        ).alertHistory
        assertEquals(0.0, legacy.single().price!!, 0.0)
    }

    @Test
    fun nonFiniteAlertHistoryThresholdIsSanitizedOnEncode() {
        val history = listOf(
            AlertHistoryEntry(1, "AAPL", AlertKind.ABOVE, Double.NaN, 100.0, 1000L),
            AlertHistoryEntry(2, "AAPL", AlertKind.MOVE, Double.POSITIVE_INFINITY, 100.0, 2000L),
        )
        val encoded = JSONObject(Codec.encodeUser(UserData(alertHistory = history)))
        val rows = encoded.getJSONArray("alertHistory")
        assertEquals(0.0, rows.getJSONObject(0).getDouble("v"), 0.0)
        assertEquals(0.0, rows.getJSONObject(1).getDouble("v"), 0.0)
        val decoded = Codec.decodeUser(Codec.encodeUser(UserData(alertHistory = history)))
        assertEquals(2, decoded.alertHistory.size)
        assertTrue(decoded.alertHistory.all { it.threshold == 0.0 })
    }
}
