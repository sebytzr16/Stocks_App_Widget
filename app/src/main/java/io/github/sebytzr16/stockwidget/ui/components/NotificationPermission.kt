package io.github.sebytzr16.stockwidget.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import io.github.sebytzr16.stockwidget.system.Notifier

/**
 * One notification-permission entry point for every alert path. Asks on API 33+ only when the
 * permission is not granted yet, and reports whether notifications are actually available.
 */
@Composable
fun rememberNotificationPermissionRequest(onResult: (Boolean) -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val callback by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Re-check availability: the permission can be granted while notifications stay blocked.
        callback(Notifier.canNotify(context))
    }
    return {
        when {
            Notifier.canNotify(context) -> callback(true)
            Build.VERSION.SDK_INT < 33 -> callback(false)
            else -> launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
