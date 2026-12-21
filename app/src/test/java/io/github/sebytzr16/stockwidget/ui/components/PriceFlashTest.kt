package io.github.sebytzr16.stockwidget.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class PriceFlashTest {

    @Test
    fun firstPriceNeverFlashes() {
        assertEquals(PriceFlashDirection.NONE, PriceFlashMath.direction(null, 100.0))
    }

    @Test
    fun higherPriceFlashesUp() {
        assertEquals(PriceFlashDirection.UP, PriceFlashMath.direction(100.0, 100.01))
        assertEquals(PriceFlashDirection.UP, PriceFlashMath.direction(-2.0, 0.0))
    }

    @Test
    fun lowerPriceFlashesDown() {
        assertEquals(PriceFlashDirection.DOWN, PriceFlashMath.direction(100.0, 99.99))
        assertEquals(PriceFlashDirection.DOWN, PriceFlashMath.direction(0.0, -2.0))
    }

    @Test
    fun unchangedPriceDoesNotFlash() {
        assertEquals(PriceFlashDirection.NONE, PriceFlashMath.direction(100.0, 100.0))
        assertEquals(PriceFlashDirection.NONE, PriceFlashMath.direction(-0.0, 0.0))
    }

    @Test
    fun missingOrInvalidPricesDoNotFlash() {
        assertEquals(PriceFlashDirection.NONE, PriceFlashMath.direction(100.0, null))
        assertEquals(PriceFlashDirection.NONE, PriceFlashMath.direction(null, null))
        assertEquals(PriceFlashDirection.NONE, PriceFlashMath.direction(Double.NaN, 100.0))
        assertEquals(PriceFlashDirection.NONE, PriceFlashMath.direction(100.0, Double.POSITIVE_INFINITY))
    }

    @Test
    fun trackerFirstPriceSeedsTheBaselineWithoutFlashing() {
        val tracker = PriceFlashTracker()
        val first = tracker.observe(100.0)
        assertEquals(PriceFlashDirection.NONE, first.direction)
        assertEquals(PriceFlashAction.RESET, first.action)

        val next = tracker.observe(100.5)
        assertEquals(PriceFlashDirection.UP, next.direction)
        assertEquals(PriceFlashAction.START, next.action)
    }

    @Test
    fun trackerNullGapStartsAFreshBaseline() {
        val tracker = PriceFlashTracker()
        tracker.observe(100.0)
        assertEquals(PriceFlashAction.START, tracker.observe(101.0).action)

        val gap = tracker.observe(null)
        assertEquals(PriceFlashDirection.NONE, gap.direction)
        assertEquals(PriceFlashAction.RESET, gap.action)

        // The price after a gap is a first price again, so a change from the pre-gap value is quiet.
        val afterGap = tracker.observe(105.0)
        assertEquals(PriceFlashDirection.NONE, afterGap.direction)
        assertEquals(PriceFlashAction.NONE, afterGap.action)
        assertEquals(PriceFlashAction.START, tracker.observe(106.0).action)
    }

    @Test
    fun trackerInvalidPricesActLikeAGap() {
        val tracker = PriceFlashTracker()
        tracker.observe(100.0)
        assertEquals(PriceFlashAction.RESET, tracker.observe(Double.NaN).action)
        assertEquals(PriceFlashAction.NONE, tracker.observe(90.0).action)
        assertEquals(PriceFlashAction.START, tracker.observe(89.0).action)
    }

    @Test
    fun trackerResetKeyRestartsTheBaseline() {
        val tracker = PriceFlashTracker()
        assertEquals(PriceFlashAction.RESET, tracker.observe(100.0, resetKey = "AAA").action)
        assertEquals(PriceFlashAction.START, tracker.observe(101.0, resetKey = "AAA").action)

        // A new symbol's first price never flashes against the old symbol's last price.
        val switched = tracker.observe(105.0, resetKey = "BBB")
        assertEquals(PriceFlashDirection.NONE, switched.direction)
        assertEquals(PriceFlashAction.RESET, switched.action)
        assertEquals(PriceFlashAction.START, tracker.observe(104.0, resetKey = "BBB").action)
    }

    @Test
    fun trackerReducedMotionStopsTheFlashButKeepsTracking() {
        val tracker = PriceFlashTracker()
        tracker.observe(100.0)
        val reduced = tracker.observe(101.0, reducedMotion = true)
        assertEquals(PriceFlashDirection.NONE, reduced.direction)
        assertEquals(PriceFlashAction.RESET, reduced.action)

        // Motion returning on the same price does not replay a change made while reduced.
        val still = tracker.observe(101.0, reducedMotion = false)
        assertEquals(PriceFlashDirection.NONE, still.direction)
        assertEquals(PriceFlashAction.NONE, still.action)
        assertEquals(PriceFlashAction.START, tracker.observe(102.0, reducedMotion = false).action)
    }

    @Test
    fun trackerRepeatedTicksStartOrKeepFading() {
        val tracker = PriceFlashTracker()
        tracker.observe(100.0)
        val up = tracker.observe(101.0)
        assertEquals(PriceFlashDirection.UP, up.direction)
        assertEquals(PriceFlashAction.START, up.action)

        // An unchanged quote must not restart or cancel the fade already running.
        val same = tracker.observe(101.0)
        assertEquals(PriceFlashDirection.NONE, same.direction)
        assertEquals(PriceFlashAction.NONE, same.action)

        val down = tracker.observe(99.0)
        assertEquals(PriceFlashDirection.DOWN, down.direction)
        assertEquals(PriceFlashAction.START, down.action)
    }
}
