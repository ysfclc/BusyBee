package com.ysfclc.busybee.drivercommandcentre

import android.content.Context
import java.security.MessageDigest

internal data class DriverCaptureHealthSnapshot(
    val accessibilityEvents: Int = 0,
    val readableScreens: Int = 0,
    val savedScreens: Int = 0,
    val lastEventAt: Long? = null,
    val lastReadableAt: Long? = null,
    val lastSavedAt: Long? = null,
    val lastOutcome: String = "not_seen"
)

/**
 * Small, privacy-preserving capture diagnostics. It stores counters, timestamps and
 * machine-readable outcomes only; never screen text, addresses, earnings or screenshots.
 */
internal object DriverCaptureHealth {
    private const val PREFS = "busybee_driver_capture_health"

    private fun prefix(packageName: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(packageName.toByteArray(Charsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "app:$digest:"
    }

    fun recordAccessibilityEvent(context: Context, packageName: String, at: Long = System.currentTimeMillis()) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val p = prefix(packageName)
        prefs.edit()
            .putInt(p + "events", prefs.getInt(p + "events", 0) + 1)
            .putLong(p + "last_event", at)
            .putString(p + "outcome", "event_received")
            .apply()
    }

    fun recordReadableScreen(context: Context, packageName: String, at: Long = System.currentTimeMillis()) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val p = prefix(packageName)
        prefs.edit()
            .putInt(p + "readable", prefs.getInt(p + "readable", 0) + 1)
            .putLong(p + "last_readable", at)
            .putString(p + "outcome", "text_read")
            .apply()
    }

    fun recordSaved(context: Context, packageName: String, at: Long = System.currentTimeMillis()) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val p = prefix(packageName)
        prefs.edit()
            .putInt(p + "saved", prefs.getInt(p + "saved", 0) + 1)
            .putLong(p + "last_saved", at)
            .putString(p + "outcome", "saved")
            .apply()
    }

    fun recordOutcome(context: Context, packageName: String, outcome: String) {
        val safeOutcome = outcome.takeIf { it in KNOWN_OUTCOMES } ?: "other"
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(prefix(packageName) + "outcome", safeOutcome).apply()
    }

    fun snapshot(context: Context, packageName: String): DriverCaptureHealthSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val p = prefix(packageName)
        fun timestamp(key: String): Long? = prefs.getLong(p + key, 0L).takeIf { it > 0L }
        return DriverCaptureHealthSnapshot(
            accessibilityEvents = prefs.getInt(p + "events", 0),
            readableScreens = prefs.getInt(p + "readable", 0),
            savedScreens = prefs.getInt(p + "saved", 0),
            lastEventAt = timestamp("last_event"),
            lastReadableAt = timestamp("last_readable"),
            lastSavedAt = timestamp("last_saved"),
            lastOutcome = prefs.getString(p + "outcome", "not_seen") ?: "not_seen"
        )
    }

    private val KNOWN_OUTCOMES = setOf(
        "event_received", "throttled", "no_active_window", "wrong_active_package",
        "no_readable_text", "text_read", "unclassified_saved", "duplicate",
        "saved", "database_error", "other"
    )
}

/** Pending offers are live signals, not permanent work items. Older offers remain in history. */
internal object DriverOfferFreshnessPolicy {
    const val FRESHNESS_WINDOW_MS = 15L * 60L * 1000L

    fun isFresh(capturedAt: Long, nowEpochMs: Long): Boolean {
        if (capturedAt <= 0L || nowEpochMs < 0L) return false
        val age = nowEpochMs - capturedAt
        return age in 0 until FRESHNESS_WINDOW_MS
    }
}
