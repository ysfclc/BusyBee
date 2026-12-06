package com.ysfclc.busybee.drivercommandcentre

import android.app.Notification
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Verified ride-app identities. Notifications from any other package pass through
 * only when that exact package is enabled in ConnectedAppStore. Notification
 * capture remains a limited signal, not proof of a provider API connection.
 */
internal object RidePlatformPackages {
    fun platformFor(packageName: String): String? = when (packageName.lowercase()) {
        "com.ubercab.driver" -> "Uber"
        "ee.mtakso.driver" -> "Bolt"
        "taxi.android.driver" -> "FreeNow"
        else -> null
    }
}

internal object WhatsAppNotificationParser {
    data class GroupUpdate(
        val groupTitle: String,
        val messages: List<Triple<String, String, Long>>
    )

    /**
     * Uses only Android's public notification extras. WhatsApp does not expose
     * its private chat database to this listener. A message is available only
     * when WhatsApp places its group conversation title and message preview in
     * an Android notification.
     */
    fun parse(notification: Notification, postedAt: Long): GroupUpdate? {
        val extras = notification.extras ?: return null
        val isGroup = extras.getBoolean("android.isGroupConversation", false)
        if (!isGroup) return null

        val title = extras.getCharSequence("android.conversationTitle")
            ?.toString()?.trim()?.takeIf { it.isNotBlank() }
            ?: return null
        val body = (
            extras.getCharSequence("android.bigText")
                ?: extras.getCharSequence("android.text")
            )?.toString()?.trim()?.takeIf { it.isNotBlank() }
            ?: return GroupUpdate(title.take(160), emptyList())

        val sender = extras.getCharSequence("android.title")
            ?.toString()?.trim()?.takeIf { it.isNotBlank() }
            ?: "WhatsApp participant"
        return GroupUpdate(
            groupTitle = title.take(160),
            messages = listOf(Triple(sender.take(120), body.take(4000), postedAt))
        )
    }
}

class PlatformNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName ?: return
        if (!ConnectedAppStore.isNotificationCaptureEnabled(applicationContext, packageName)) return
        when {
            RidePlatformPackages.platformFor(packageName) != null -> captureRidePlatformNotice(sbn)
            packageName == "com.whatsapp" || packageName == "com.whatsapp.w4b" ->
                captureSelectedWhatsAppGroup(sbn)
            else -> captureSelectedAppNotification(sbn)
        }
    }

    private fun captureSelectedAppNotification(sbn: StatusBarNotification) {
        val packageName = sbn.packageName ?: return
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val body = listOf(
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
        ).filterNotNull().map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString("\n")
        if (title.isBlank() && body.isBlank()) return

        val appLabel = when(packageName) {
            "com.waze" -> "Waze"
            "com.google.android.apps.maps" -> "Google Maps"
            else -> ConnectedAppCatalog.labelFor(applicationContext, packageName)
        }
        val captured = DriverCommandStore(applicationContext).captureNotice(appLabel, title, body, sbn.postTime)
        if (captured) {
            applicationContext.sendBroadcast(
                Intent(ConnectedAppStore.ACTION_NOTIFICATION_CAPTURED).setPackage(applicationContext.packageName)
            )
        }
    }

    private fun captureRidePlatformNotice(sbn: StatusBarNotification) {
        val platform = RidePlatformPackages.platformFor(sbn.packageName) ?: return
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = listOf(
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
        ).filterNotNull().filter { it.isNotBlank() }.distinct().joinToString("\n")
        if (title.isBlank() && body.isBlank()) return
        val captured = DriverCommandStore(applicationContext).captureNotice(platform, title, body, sbn.postTime)
        if (captured) {
            val screenType = DriverAlertManager.classifyNotification(title, body)
            DriverAlertManager.notifyDriverAppUpdate(
                applicationContext,
                platform,
                screenType,
                "Android notification listener"
            )
        }
    }

    private fun captureSelectedWhatsAppGroup(sbn: StatusBarNotification) {
        val update = WhatsAppNotificationParser.parse(sbn.notification, sbn.postTime) ?: return
        val store = DriverCommandStore(applicationContext)
        val groupId = store.observeWhatsAppGroup(sbn.packageName, update.groupTitle, sbn.postTime) ?: return

        // Group discovery works while tracking is off, but message text is not
        // persisted until the driver enables this exact group.
        if (!store.isWhatsAppGroupTrackingEnabled(groupId)) return
        update.messages.forEach { (sender, body, timestamp) ->
            store.captureTrackedWhatsAppMessage(groupId, sender, body, timestamp)
        }
    }
}
