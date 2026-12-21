package io.github.sebytzr16.stockwidget.system

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockSessionTest {

    @Test
    fun startStopAndAuthenticateDriveTheLockState() {
        var clock = 1_000L
        val session = AppLockSession { clock }
        assertFalse(session.authenticated)
        session.activityStarted()
        session.authenticate()
        assertTrue(session.authenticated)

        session.activityStopped()
        clock += 59_999L
        session.activityStarted()
        assertTrue("short backgrounding keeps the session", session.authenticated)
    }

    @Test
    fun backgroundingForSixtySecondsLocksAgain() {
        var clock = 1_000L
        val session = AppLockSession { clock }
        session.activityStarted()
        session.authenticate()
        session.activityStopped()

        clock += 60_001L
        session.activityStarted()
        assertFalse("over 60s in the background expires the session", session.authenticated)
    }

    @Test
    fun nestedActivitiesDoNotStartTheTimeoutUntilTheLastStops() {
        var clock = 1_000L
        val session = AppLockSession { clock }
        session.activityStarted()
        session.activityStarted()
        session.authenticate()
        session.activityStopped()

        clock += 120_000L
        assertTrue("still foregrounded while one activity remained", session.authenticated)
        session.activityStarted()
        assertTrue("starting another activity while one is active keeps the session", session.authenticated)
        session.activityStopped()
        session.activityStopped()

        session.activityStarted()
        assertTrue("timeout starts at the last stop, not the first", session.authenticated)
        session.activityStopped()
        clock += 60_001L
        session.activityStarted()
        assertFalse("over 60s in the background expires the session", session.authenticated)
    }

    @Test
    fun authenticationBeforeStartExpiresAfterSixtySecondsAwayFromTheActivity() {
        var clock = 1_000L
        val session = AppLockSession { clock }
        session.authenticate()
        assertTrue("authenticate marks the session before an activity starts", session.authenticated)
        clock += 59_999L
        session.activityStarted()
        assertTrue("under 60s away keeps the pre-start authentication", session.authenticated)

        clock = 1_000L
        val expired = AppLockSession { clock }
        expired.authenticate()
        assertTrue(expired.authenticated)
        clock += 60_001L
        expired.activityStarted()
        assertFalse("over 60s away expires the pre-start authentication", expired.authenticated)
    }
}
