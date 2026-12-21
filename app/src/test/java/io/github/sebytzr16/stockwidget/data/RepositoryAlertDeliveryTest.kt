package io.github.sebytzr16.stockwidget.data

import io.github.sebytzr16.stockwidget.core.AlertHit
import io.github.sebytzr16.stockwidget.core.AlertHistoryEntry
import io.github.sebytzr16.stockwidget.core.AlertKind
import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.FileStore
import io.github.sebytzr16.stockwidget.core.MarketData
import io.github.sebytzr16.stockwidget.core.PriceAlert
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.Settings
import io.github.sebytzr16.stockwidget.core.UserData
import io.github.sebytzr16.stockwidget.core.alerts.AlertDelivery
import io.github.sebytzr16.stockwidget.core.provider.MarketDataProvider
import io.github.sebytzr16.stockwidget.core.provider.ProviderError
import io.github.sebytzr16.stockwidget.core.provider.ProviderResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class RepositoryAlertDeliveryTest {

    private val exchangeZone = ZoneId.of("America/New_York")
    private val fixedNow = localClock(12, 0)

    @get:Rule
    val temp = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @After
    fun tearDown() = scope.cancel()

    private class RecordingEffects : RepositoryEffects {
        val notified = mutableListOf<AlertHit>()
        override fun updateWidgets() = Unit
        override fun updateShortcuts(user: UserData) = Unit
        override fun scheduleRefresh(minutes: Int) = Unit
        override fun notifyAlert(hit: AlertHit) {
            notified += hit
        }
    }

    private object UnavailableProvider : MarketDataProvider {
        private val failure = ProviderResult.Failure(ProviderError.Unavailable)
        override suspend fun quote(symbol: String, name: String?, previous: Quote?) = failure
        override suspend fun history(symbol: String, range: ChartRange) = failure
        override suspend fun search(query: String) = failure
        override suspend fun news(symbol: String, includeRss: Boolean) = failure
    }

    private fun repository(
        effects: RecordingEffects,
        settings: Settings = Settings(),
        alert: PriceAlert = PriceAlert(1L, "AAPL", AlertKind.EARNINGS, 0.0, periodDays = 2),
        history: List<AlertHistoryEntry> = emptyList(),
        now: Long = fixedNow,
    ): Repository {
        val store = FileStore(temp.root)
        store.saveUser(UserData(alerts = listOf(alert), settings = settings, alertHistory = history))
        store.saveMarket(
            MarketData(
                quotes = mapOf(
                    "AAPL" to Quote(
                        symbol = "AAPL",
                        price = 100.0,
                        currency = "USD",
                        fetchedAt = now,
                        marketTime = now,
                        exchangeZone = exchangeZone.id,
                        earningsDate = Instant.ofEpochMilli(now).atZone(exchangeZone)
                            .toLocalDate().plusDays(1).atStartOfDay(exchangeZone).toInstant().toEpochMilli(),
                    ),
                ),
            ),
            now = now,
        )
        return Repository(store, UnavailableProvider, scope, effects, Dispatchers.Unconfined, null, clock = { now })
    }

    private fun localClock(hour: Int, minute: Int): Long =
        LocalDateTime.of(2026, 12, 20, hour, minute)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    @Test(timeout = 10_000)
    fun firedAlertIsRecordedInBoundedPersistedHistoryAndNotified() {
        val effects = RecordingEffects()
        val old = AlertHistoryEntry(99L, "MSFT", AlertKind.ABOVE, 50.0, firedAt = 1L)
        val repo = repository(
            effects,
            // A full history is already present, so the new entry pushes the oldest row out.
            history = (1 until AlertDelivery.HISTORY_LIMIT).reversed().map {
                AlertHistoryEntry(100L + it, "MSFT", AlertKind.ABOVE, 50.0, firedAt = 1L + it)
            } + old,
        )

        repo.checkDateReminders()

        val hit = effects.notified.single()
        assertEquals(1L, hit.alert.id)
        assertEquals(AlertKind.EARNINGS, hit.alert.kind)
        assertEquals("AAPL", hit.alert.symbol)
        assertEquals(0.0, hit.alert.value, 0.0)
        assertEquals("AAPL", hit.quote.symbol)
        assertEquals(100.0, hit.quote.price, 0.0)
        assertEquals("USD", hit.quote.currency)
        val saved = repo.user.value.alertHistory
        assertEquals(AlertDelivery.HISTORY_LIMIT, saved.size)
        assertEquals(1L, saved.first().alertId)
        assertEquals(AlertKind.EARNINGS, saved.first().kind)
        assertEquals(fixedNow, saved.first().firedAt)
        assertTrue("oldest entry drops out", saved.none { it.alertId == 99L })
        val reloaded = FileStore(temp.root).loadUser()
        assertEquals(saved, reloaded.alertHistory)
    }

    @Test(timeout = 10_000)
    fun quietHoursSuppressTheNotificationButStillRecordHistory() {
        assertQuietHoursSuppress(
            now = localClock(23, 30),
            settings = Settings(
                quietHoursEnabled = true,
                quietStartMinutes = 23 * 60 + 30,
                quietEndMinutes = 30,
            ),
        )
        assertQuietHoursSuppress(
            now = fixedNow,
            settings = Settings(
                quietHoursEnabled = true,
                quietStartMinutes = 11 * 60 + 30,
                quietEndMinutes = 12 * 60 + 30,
            ),
        )
    }

    private fun assertQuietHoursSuppress(now: Long, settings: Settings) {
        val effects = RecordingEffects()
        val repo = repository(effects, settings = settings, now = now)

        repo.checkDateReminders()

        assertTrue("quiet hours must suppress notifications", effects.notified.isEmpty())
        val history = repo.user.value.alertHistory
        assertEquals(1, history.size)
        assertEquals(1L, history.single().alertId)
        assertEquals(now, history.single().firedAt)
    }

    @Test(timeout = 10_000)
    fun snoozedAlertSuppressesTheNotificationButStillRecordsHistory() {
        val effects = RecordingEffects()
        val alert = PriceAlert(
            1L, "AAPL", AlertKind.EARNINGS, 0.0,
            periodDays = 2,
            snoozedUntil = fixedNow + 3_600_000L,
        )
        val repo = repository(effects, alert = alert)

        repo.checkDateReminders()

        assertTrue(effects.notified.isEmpty())
        assertEquals(fixedNow, repo.user.value.alertHistory.single().firedAt)
    }

    @Test(timeout = 10_000)
    fun snoozeIsStoredOnTheAlertAndSurvivesReload() {
        val effects = RecordingEffects()
        val repo = repository(effects)
        val until = fixedNow + 7_200_000L

        repo.snoozeAlert(1L, until)

        assertEquals(until, repo.user.value.alerts.single().snoozedUntil)
        assertEquals(until, FileStore(temp.root).loadUser().alerts.single().snoozedUntil)
        repo.snoozeAlert(1L, 0L)
        assertEquals(0L, repo.user.value.alerts.single().snoozedUntil)
    }
}
