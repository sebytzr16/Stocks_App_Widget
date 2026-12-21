package io.github.sebytzr16.stockwidget.system

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.Intent
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import io.github.sebytzr16.stockwidget.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class AppLockAuthenticatorTest {

    private lateinit var activity: FragmentActivity
    private lateinit var request: AppLockAuthenticator.Request
    private lateinit var authenticator: AppLockAuthenticator
    private val authenticated = mutableListOf<AppLockAuthenticator.Purpose>()
    private val prompts = mutableListOf<BiometricPrompt.PromptInfo>()

    @Before
    fun setUp() {
        // Created, not started, so the activity-result registry accepts the registration.
        val controller = Robolectric.buildActivity(FragmentActivity::class.java).create()
        activity = controller.get()
        shadowOf(activity.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        request = AppLockAuthenticator.Request()
        authenticator = AppLockAuthenticator(
            activity, request,
            promptLauncher = { prompts += it },
            credentialIntent = { Intent("test.confirm.credential") },
        ) { authenticated += it }
        controller.start().resume()
    }

    @Test
    fun successfulAuthenticationCompletesThePendingPurpose() {
        authenticator.authenticate(AppLockAuthenticator.Purpose.UNLOCK)
        assertEquals(1, prompts.size)
        assertEquals(AppLockAuthenticator.Purpose.UNLOCK, request.pending)

        authenticator.handleAuthenticationSucceeded()

        assertEquals(listOf(AppLockAuthenticator.Purpose.UNLOCK), authenticated)
        assertNull(request.pending)
    }

    @Test
    fun cancellationFailsQuietlyWithoutAuthenticatingOrToasting() {
        request.pending = AppLockAuthenticator.Purpose.UNLOCK

        authenticator.handleAuthenticationError(BiometricPrompt.ERROR_USER_CANCELED, "Cancelled")

        assertTrue(authenticated.isEmpty())
        assertNull(request.pending)
        assertNull(ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun lockoutShowsTheSystemMessageAndDoesNotAuthenticate() {
        request.pending = AppLockAuthenticator.Purpose.UNLOCK

        authenticator.handleAuthenticationError(BiometricPrompt.ERROR_LOCKOUT, "Too many attempts")

        assertTrue(authenticated.isEmpty())
        assertNull(request.pending)
        assertEquals("Too many attempts", ShadowToast.getTextOfLatestToast())
    }

    @Test
    @Config(sdk = [29])
    fun api29BiometricFailureFallsBackToDeviceCredential() {
        request.pending = AppLockAuthenticator.Purpose.UNLOCK

        authenticator.handleAuthenticationError(BiometricPrompt.ERROR_LOCKOUT, "Too many attempts")

        assertTrue(authenticated.isEmpty())
        assertEquals(AppLockAuthenticator.Purpose.UNLOCK, request.pending)
        val shadow = shadowOf(activity)
        val launched = shadow.nextStartedActivityForResult
        assertEquals("test.confirm.credential", launched.intent.action)
        shadow.receiveResult(launched.intent, Activity.RESULT_OK, Intent())
        assertEquals(listOf(AppLockAuthenticator.Purpose.UNLOCK), authenticated)
        assertNull(request.pending)
    }

    @Test
    fun insecureDeviceRefusesBeforeShowingBiometrics() {
        shadowOf(activity.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(false)
        request.pending = null

        authenticator.authenticate(AppLockAuthenticator.Purpose.ENABLE)

        assertTrue(prompts.isEmpty())
        assertNull(request.pending)
        assertTrue(authenticated.isEmpty())
        assertEquals(activity.getString(R.string.app_lock_needs_screen_lock), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun duplicateAuthenticateWhileAPromptIsPendingIsIgnored() {
        authenticator.authenticate(AppLockAuthenticator.Purpose.UNLOCK)
        authenticator.authenticate(AppLockAuthenticator.Purpose.ENABLE)

        assertEquals(1, prompts.size)
        assertEquals(AppLockAuthenticator.Purpose.UNLOCK, request.pending)

        authenticator.handleAuthenticationSucceeded()
        assertEquals(listOf(AppLockAuthenticator.Purpose.UNLOCK), authenticated)
    }

    @Test
    fun legacyCredentialMappingOnlyAppliesBelowApi30() {
        assertTrue(AppLockAuthenticator.shouldUseLegacyCredential(BiometricPrompt.ERROR_NEGATIVE_BUTTON, 29))
        assertTrue(AppLockAuthenticator.shouldUseLegacyCredential(BiometricPrompt.ERROR_LOCKOUT, 28))
        assertTrue(AppLockAuthenticator.shouldUseLegacyCredential(BiometricPrompt.ERROR_NO_BIOMETRICS, 29))
        assertFalse(AppLockAuthenticator.shouldUseLegacyCredential(BiometricPrompt.ERROR_LOCKOUT, 30))
        assertFalse(AppLockAuthenticator.shouldUseLegacyCredential(BiometricPrompt.ERROR_USER_CANCELED, 29))
    }
}
