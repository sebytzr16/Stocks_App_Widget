package io.github.sebytzr16.stockwidget.data

import io.github.sebytzr16.stockwidget.core.AlertHit
import io.github.sebytzr16.stockwidget.core.ChartRange
import io.github.sebytzr16.stockwidget.core.FileStore
import io.github.sebytzr16.stockwidget.core.Quote
import io.github.sebytzr16.stockwidget.core.UserData
import io.github.sebytzr16.stockwidget.core.ledger.Cadence
import io.github.sebytzr16.stockwidget.core.ledger.HolidayPolicy
import io.github.sebytzr16.stockwidget.core.ledger.Ledger
import io.github.sebytzr16.stockwidget.core.ledger.OccurrenceKey
import io.github.sebytzr16.stockwidget.core.ledger.OccurrenceState
import io.github.sebytzr16.stockwidget.core.ledger.RecurringPlan
import io.github.sebytzr16.stockwidget.core.ledger.Transaction
import io.github.sebytzr16.stockwidget.core.ledger.TransactionDraft
import io.github.sebytzr16.stockwidget.core.ledger.TransactionSource
import io.github.sebytzr16.stockwidget.core.ledger.TransactionStatus
import io.github.sebytzr16.stockwidget.core.ledger.TransactionType
import io.github.sebytzr16.stockwidget.core.provider.MarketDataProvider
import io.github.sebytzr16.stockwidget.core.provider.ProviderError
import io.github.sebytzr16.stockwidget.core.provider.ProviderResult
import io.github.sebytzr16.stockwidget.core.recurring.id
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID

class RepositoryFxTargetTest {
    @get:Rule val temp = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @After fun stopScope() = scope.cancel()

    @Test
    fun editingANoteAfterHomeCurrencyChangePreservesTheOriginalFxTarget() = runBlocking {
        val store = FileStore(temp.root)
        val repo = repository(store)
        repo.updateSettings { it.copy(homeCurrency = "EUR") }
        val draft = TransactionDraft(
            symbol = "ABC", type = TransactionType.BUY, tradeTime = 1_700_000_000_000L,
            quantity = BigDecimal.ONE, unitPrice = BigDecimal.TEN, currency = "USD",
            fxRate = BigDecimal("1.4"),
        )
        assertEquals(TransactionSaveResult.SAVED, repo.addTransaction(draft).result)
        val original = repo.ledgerSnapshot()!!.transactions.single()
        assertEquals("EUR", original.fxCurrency)

        repo.updateSettings { it.copy(homeCurrency = "CAD") }
        val noteEdit = TransactionDraft(
            symbol = original.symbol, type = original.type, tradeTime = original.tradeTime,
            quantity = original.quantity, unitPrice = original.unitPrice, currency = original.currency,
            fees = original.fees, fxRate = original.fxRate, note = "edited",
        )
        val noteSave = repo.editTransaction(original.id, noteEdit)
        assertEquals(TransactionSaveResult.SAVED, noteSave.result)
        val edited = repo.ledgerSnapshot()!!.transactions.single { it.id == noteSave.transactionId }
        assertEquals("EUR", edited.fxCurrency)

        val rateSave = repo.editTransaction(edited.id, noteEdit.copy(fxRate = BigDecimal("1.5")))
        assertEquals(TransactionSaveResult.SAVED, rateSave.result)
        val rated = repo.ledgerSnapshot()!!.transactions.single { it.id == rateSave.transactionId }
        assertEquals("CAD", rated.fxCurrency)
    }

    @Test
    fun correctingARecurringPurchaseRetainsTheFxTargetForAnUnchangedRate() = runBlocking {
        val store = FileStore(temp.root)
        val key = OccurrenceKey("plan", LocalDateTime.parse("2026-01-10T12:00"))
        val plan = RecurringPlan(
            id = "plan", symbol = "ABC", cadence = Cadence.Monthly, startDate = LocalDate.parse("2026-01-10"),
            zone = ZoneOffset.UTC, expectedTime = LocalTime.NOON, amountCash = BigDecimal.TEN,
            fundingCurrency = "USD", fractionalScale = 2, holidayPolicy = HolidayPolicy.NEXT,
        )
        val estimate = Transaction(
            id = "recurring:${key.id}", symbol = "ABC", type = TransactionType.BUY,
            tradeTime = 1_767_000_000_000L, quantity = BigDecimal.ONE, unitPrice = BigDecimal.TEN,
            currency = "USD", fxRate = BigDecimal("1.4"), fxCurrency = "EUR",
            source = TransactionSource.ESTIMATED, status = TransactionStatus.ESTIMATED, occurrenceId = key.id,
        )
        store.saveLedger(
            Ledger(
                transactions = listOf(estimate), plans = listOf(plan),
                occurrences = listOf(OccurrenceState(key, TransactionStatus.ESTIMATED, estimate.id, true)),
            ),
        )
        val repo = repository(store)
        repo.updateSettings { it.copy(homeCurrency = "CAD") }
        val actual = estimate.copy(
            id = UUID.randomUUID().toString(), quantity = BigDecimal("2"), unitPrice = BigDecimal("20"),
            fxCurrency = "", source = TransactionSource.MANUAL, status = TransactionStatus.CONFIRMED,
            note = null,
        )
        assertTrue(repo.reviewRecurring(key.id, actual = actual))
        val corrected = repo.ledgerSnapshot()!!.transactions.single { it.id == actual.id }
        assertEquals("EUR", corrected.fxCurrency)
    }

    private fun repository(store: FileStore) = Repository(
        store, OfflineProvider, scope, SilentEffects, Dispatchers.Unconfined,
    )

    private object SilentEffects : RepositoryEffects {
        override fun updateWidgets() = Unit
        override fun updateShortcuts(user: UserData) = Unit
        override fun scheduleRefresh(minutes: Int) = Unit
        override fun notifyAlert(hit: AlertHit) = Unit
    }

    private object OfflineProvider : MarketDataProvider {
        private val unavailable = ProviderResult.Failure(ProviderError.Unavailable)
        override suspend fun quote(symbol: String, name: String?, previous: Quote?) = unavailable
        override suspend fun history(symbol: String, range: ChartRange) = unavailable
        override suspend fun search(query: String) = unavailable
        override suspend fun news(symbol: String, includeRss: Boolean) = unavailable
    }
}
