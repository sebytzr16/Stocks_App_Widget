package io.github.sebytzr16.stockwidget

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import io.github.sebytzr16.stockwidget.core.SafeLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class BackupAndLinksTest {
    @Test
    @Config(sdk = [26, 27, 28])
    fun backupRequiresSupportForEncryptionFlags() {
        val app = RuntimeEnvironment.getApplication()
        val expectedAllowBackup = Build.VERSION.SDK_INT >= 28
        assertEquals(expectedAllowBackup, app.resources.getBoolean(R.bool.allow_backup))
        assertEquals(
            "ApplicationInfo.FLAG_ALLOW_BACKUP must follow @bool/allow_backup",
            expectedAllowBackup,
            (app.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0,
        )
        val root = listOf(File("src/main/res/xml"), File("app/src/main/res/xml")).first { it.isDirectory }
        val rules = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(root.resolve("backup_rules.xml")).documentElement.getElementsByTagName("include")
        assertTrue("backup_rules.xml must include the user data files", rules.length > 0)
        for (i in 0 until rules.length) {
            assertEquals("clientSideEncryption", (rules.item(i) as Element).getAttribute("requireFlags"))
        }
    }

    @Test
    fun unsafeLinksNeverStartAnActivity() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        assertFalse(SafeLinks.open(activity, "intent://example.org/story"))
        assertNull(shadowOf(activity).nextStartedActivity)
        assertTrue(SafeLinks.open(activity, " HTTPS://example.org/story "))
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://example.org/story", intent.dataString)
    }
}
