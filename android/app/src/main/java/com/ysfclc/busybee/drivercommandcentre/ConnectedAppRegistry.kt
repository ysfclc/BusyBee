package com.ysfclc.busybee.drivercommandcentre

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.util.Locale

data class InstalledConnectedApp(
    val packageName: String,
    val label: String
)

/**
 * Discovers launchable apps only. Discovery is not consent and does not enable
 * any observation adapter.
 */
object ConnectedAppCatalog {
    @Suppress("DEPRECATION")
    fun installedLaunchableApps(
        context: Context,
        packageManager: PackageManager = context.packageManager
    ): List<InstalledConnectedApp> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(0L)
            )
        } else {
            packageManager.queryIntentActivities(launcherIntent, 0)
        }

        return resolved.mapNotNull { result ->
            val activity = result.activityInfo ?: return@mapNotNull null
            val packageName = activity.packageName?.trim().orEmpty()
            if (packageName.isBlank() || packageName == context.packageName) return@mapNotNull null
            val label = runCatching { activity.loadLabel(packageManager).toString() }
                .getOrDefault(packageName)
                .trim()
                .ifBlank { packageName }
            InstalledConnectedApp(packageName, label)
        }.distinctBy { it.packageName }
            .sortedWith(compareBy<InstalledConnectedApp> { it.label.lowercase(Locale.ROOT) }.thenBy { it.packageName })
    }

    @Suppress("DEPRECATION")
    fun labelFor(context: Context, packageName: String): String {
        val packageManager = context.packageManager
        val applicationInfo = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(0L)
                )
            } else {
                packageManager.getApplicationInfo(packageName, 0)
            }
        }.getOrNull() ?: return packageName
        return runCatching { packageManager.getApplicationLabel(applicationInfo).toString() }
            .getOrDefault(packageName)
            .trim()
            .ifBlank { packageName }
    }
}

/**
 * Per-app source consent. Android notification/accessibility permissions are
 * still granted separately at OS level; these switches provide BusyBee's own
 * narrower package-level gate.
 */
object ConnectedAppStore {
    const val ACTION_NOTIFICATION_CAPTURED = "com.ysfclc.busybee.ACTION_NOTIFICATION_CAPTURED"
    private const val PREFS = "busybee_connected_apps"
    private const val NOTIFICATIONS_PREFIX = "notifications:"
    private const val ACCESSIBILITY_PREFIX = "accessibility:"

    private val whatsappPackages = setOf("com.whatsapp", "com.whatsapp.w4b")

    fun isNotificationCaptureEnabled(context: Context, packageName: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = NOTIFICATIONS_PREFIX + packageName
        if (prefs.contains(key)) return prefs.getBoolean(key, false)

        // Preserve the existing, explicitly scoped production paths on upgrade.
        // WhatsApp's group message bodies remain separately gated per group.
        return RidePlatformPackages.platformFor(packageName) != null ||
            packageName in whatsappPackages
    }

    fun setNotificationCaptureEnabled(context: Context, packageName: String, enabled: Boolean) {
        require(packageName.isNotBlank())
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(NOTIFICATIONS_PREFIX + packageName, enabled)
            .apply()
    }

    fun isAccessibilityCaptureEnabled(context: Context, packageName: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = ACCESSIBILITY_PREFIX + packageName
        if (prefs.contains(key)) return prefs.getBoolean(key, false)
        // The current production text parser only supports these two providers.
        return RidePlatformPackages.platformFor(packageName) != null
    }

    fun setAccessibilityCaptureEnabled(context: Context, packageName: String, enabled: Boolean) {
        require(packageName.isNotBlank())
        require(RidePlatformPackages.platformFor(packageName) != null) {
            "Live text observation is not yet supported for this app."
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(ACCESSIBILITY_PREFIX + packageName, enabled)
            .apply()
    }

    fun clearApp(context: Context, packageName: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(NOTIFICATIONS_PREFIX + packageName)
            .remove(ACCESSIBILITY_PREFIX + packageName)
            .apply()
    }

    fun supportsLiveTextObservation(packageName: String): Boolean =
        RidePlatformPackages.platformFor(packageName) != null

    fun supportsGroupScopedNotifications(packageName: String): Boolean =
        packageName in whatsappPackages
}
