package com.saif.classbuzz.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.saif.classbuzz.log.EventLog

/**
 * What newer Android versions want from the user before a buzz can be seen: the notification permission (13+)
 * and full-screen access (14+). Each is asked for once; older versions, such as the Watch 3's Android 10, ask nothing.
 */
class AlertPermissions(private val activity: Activity) {
    private val prefs = activity.getPreferences(Activity.MODE_PRIVATE)

    fun ask() {
        if (needsNotificationPrompt()) {
            activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        } else {
            offerFullScreen()
        }
    }

    /** Empty [grantResults] means the prompt was interrupted, so it is asked again next time. */
    fun onResult(requestCode: Int, grantResults: IntArray) {
        if (requestCode != REQUEST_NOTIFICATIONS || grantResults.isEmpty()) return
        prefs.edit().putBoolean(KEY_ASKED_NOTIFICATIONS, true).apply()
        val isGranted = grantResults[0] == PackageManager.PERMISSION_GRANTED
        EventLog.add(activity, "notifications ${if (isGranted) "allowed" else "denied"}")
        if (isGranted) offerFullScreen()
    }

    private fun needsNotificationPrompt(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !prefs.getBoolean(KEY_ASKED_NOTIFICATIONS, false) &&
            !hasNotificationPermission()

    private fun hasNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Without this access Android shows the buzz as an ordinary notification instead of the ring. */
    private fun offerFullScreen() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        if (!hasNotificationPermission() || prefs.getBoolean(KEY_OFFERED_FULL_SCREEN, false)) return
        if (activity.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()) return

        prefs.edit().putBoolean(KEY_OFFERED_FULL_SCREEN, true).apply()
        AlertDialog.Builder(activity)
            .setTitle("Show buzzes full screen?")
            .setMessage("Android is blocking the full-screen countdown. You can allow it in Settings.")
            .setPositiveButton("Open settings") { _, _ -> openFullScreenSettings() }
            .setNegativeButton("Not now", null)
            .show()
    }

    private fun openFullScreenSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val settings = Intent(
            Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
            Uri.fromParts("package", activity.packageName, null),
        )
        try {
            activity.startActivity(settings)
        } catch (e: ActivityNotFoundException) {
            EventLog.add(activity, "no full-screen settings page: $e")
        }
    }

    private companion object {
        const val REQUEST_NOTIFICATIONS = 1
        const val KEY_ASKED_NOTIFICATIONS = "asked_notifications"
        const val KEY_OFFERED_FULL_SCREEN = "offered_full_screen"
    }
}
