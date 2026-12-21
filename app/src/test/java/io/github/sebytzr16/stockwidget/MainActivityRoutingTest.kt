package io.github.sebytzr16.stockwidget

import android.app.Application
import android.content.Intent
import android.net.Uri
import io.github.sebytzr16.stockwidget.ui.Routes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class MainActivityRoutingTest {

    private lateinit var activity: MainActivity

    @Before
    fun setUp() {
        // Attached but not created, so the Compose UI and repository are not started here.
        activity = Robolectric.buildActivity(MainActivity::class.java).get()
    }

    @Test
    fun widgetActionsRouteToTheirScreens() {
        assertEquals(Routes.SEARCH, activity.routeFor(Intent(MainActivity.ACTION_SEARCH)))
        assertEquals(Routes.PORTFOLIO, activity.routeFor(Intent(MainActivity.ACTION_PORTFOLIO)))
        assertEquals(Routes.detail("AAPL"), activity.routeFor(Intent(MainActivity.ACTION_OPEN).putExtra("symbol", "AAPL")))
        assertNull(activity.routeFor(Intent(MainActivity.ACTION_OPEN).putExtra("symbol", " ")))
    }

    @Test
    fun deepLinksRouteOnlyValidTickers() {
        val good = Intent(Intent.ACTION_VIEW, Uri.parse("stockwidget://symbol/AAPL"))
        assertEquals(Routes.detail("AAPL"), activity.routeFor(good))
        val bad = Intent(Intent.ACTION_VIEW, Uri.parse("stockwidget://symbol/AAPL/extra"))
        assertNull(activity.routeFor(bad))
        val wrongHost = Intent(Intent.ACTION_VIEW, Uri.parse("https://symbol/AAPL"))
        assertNull(activity.routeFor(wrongHost))
    }

    @Test
    fun sharedTextRoutesToTheExtractedTicker() {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "NVDA is at \$180.00 (+1.5% today)")
        assertEquals(Routes.detail("NVDA"), activity.routeFor(send))
        assertNull(activity.routeFor(send.setType("image/png")))
        val noTicker = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "hello there")
        assertNull(activity.routeFor(noTicker))
    }

    @Test
    fun symbolIntentBuiltForWidgetsRoutesBackToTheSameDetail() {
        val intent = MainActivity.openSymbolIntent(RuntimeEnvironment.getApplication(), "BRK.B")
        assertEquals(Routes.detail("BRK.B"), activity.routeFor(intent))
    }

    @Test
    fun unrelatedOrMissingIntentsRouteNowhere() {
        assertNull(activity.routeFor(null))
        assertNull(activity.routeFor(Intent(Intent.ACTION_DIAL)))
    }
}
