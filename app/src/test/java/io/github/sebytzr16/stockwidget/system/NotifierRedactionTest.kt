package io.github.sebytzr16.stockwidget.system

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import io.github.sebytzr16.stockwidget.R
import io.github.sebytzr16.stockwidget.core.AlertHit
import io.github.sebytzr16.stockwidget.core.AlertKind
import io.github.sebytzr16.stockwidget.core.Fmt
import io.github.sebytzr16.stockwidget.core.PORTFOLIO_SYMBOL
import io.github.sebytzr16.stockwidget.core.PriceAlert
import io.github.sebytzr16.stockwidget.core.Privacy
import io.github.sebytzr16.stockwidget.core.Quote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class NotifierRedactionTest {

    private fun hit(id: Long) = AlertHit(
        alert = PriceAlert(id, PORTFOLIO_SYMBOL, AlertKind.PORTFOLIO_ABOVE, 100_000.0),
        quote = Quote(PORTFOLIO_SYMBOL, currency = "USD", marketTime = 1_000L, fetchedAt = 1_000L),
        percent = 2.5,
        portfolioValue = 123_456.78,
    )

    private fun posted(id: Long): Notification {
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(NotificationManager::class.java)
        return shadowOf(manager).getNotification(id.toInt())
    }

    @Test
    fun canNotifyRequiresSystemNotificationsToBeEnabled() {
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(NotificationManager::class.java)
        shadowOf(manager).setNotificationsEnabled(true)
        assertTrue(Notifier.canNotify(context))
        shadowOf(manager).setNotificationsEnabled(false)
        assertFalse(Notifier.canNotify(context))
    }

    @Test
    fun redactedPortfolioAlertMasksBalancesAndHidesFromLockScreen() {
        val context = RuntimeEnvironment.getApplication()
        Notifier.createChannel(context)
        Notifier.alert(context, hit(101L), redact = true)

        val notification = posted(101L)
        assertEquals(Notification.VISIBILITY_SECRET, notification.visibility)
        assertEquals(
            context.getString(R.string.alert_title_portfolio_above, Privacy.MASK),
            notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString(),
        )
        assertEquals(
            context.getString(R.string.alert_portfolio_text_move, Privacy.MASK),
            notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
    }

    @Test
    fun visiblePortfolioAlertShowsAmountsWithPrivateVisibility() {
        val context = RuntimeEnvironment.getApplication()
        Notifier.createChannel(context)
        Notifier.alert(context, hit(102L), redact = false)

        val notification = posted(102L)
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals(
            context.getString(R.string.alert_title_portfolio_above, Fmt.money(123_456.78, "USD")),
            notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString(),
        )
        assertEquals(
            context.getString(R.string.alert_portfolio_text_move, Fmt.percent(2.5, signed = true)),
            notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
    }
}
