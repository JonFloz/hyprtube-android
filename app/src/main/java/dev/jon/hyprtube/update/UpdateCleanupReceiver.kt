package dev.jon.hyprtube.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Triggered automatically by Android immediately after HyprTube finishes updating itself.
 * Deletes the downloaded installer APK from `cacheDir/updates/` right away so zero storage
 * is wasted even before the user reopens the app.
 */
class UpdateCleanupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            AppUpdateManager.cleanupAllUpdateFiles(context)
        }
    }
}
