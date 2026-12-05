package com.ysfclc.busybee.drivercommandcentre

import java.util.Locale

enum class NavigationAlertKind(val label: String) {
    POLICE_REPORTED("Police reported"),
    SPEED_CAMERA_REPORTED("Speed camera reported"),
    CRASH_REPORTED("Crash reported"),
    ROAD_CLOSURE_REPORTED("Road closure reported"),
    ROADWORKS_REPORTED("Roadworks reported"),
    ROAD_HAZARD_REPORTED("Road hazard reported"),
    CONGESTION_REPORTED("Traffic reported")
}

data class NavigationAlertSignal(
    val source: String,
    val kind: NavigationAlertKind,
    val headline: String,
    val evidence: String,
    val observedAt: Long,
    val aheadHint: Boolean
)

/**
 * Conservative first-pass classifier for explicitly enabled Waze/Google Maps
 * notification text. It never invents coordinates or upgrades a report to fact.
 */
object NavigationAlertClassifier {
    fun classify(
        sourceLabel: String,
        title: String,
        body: String,
        observedAt: Long
    ): NavigationAlertSignal? {
        val source = sourceLabel.trim()
        val normalizedSource = source.lowercase(Locale.ROOT)
        if (!normalizedSource.contains("waze") && !normalizedSource.contains("google maps")) return null

        val evidence = listOf(title, body)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" · ")
            .take(320)
        if (evidence.isBlank()) return null
        val text = evidence.lowercase(Locale.ROOT)

        val kind = when {
            (("police" in text) && "police station" !in text && "police department" !in text) ||
                "speed trap" in text -> NavigationAlertKind.POLICE_REPORTED
            "speed camera" in text || "camera ahead" in text -> NavigationAlertKind.SPEED_CAMERA_REPORTED
            "accident" in text || "crash" in text || "collision" in text -> NavigationAlertKind.CRASH_REPORTED
            "road closed" in text || "road closure" in text || "closed road" in text -> NavigationAlertKind.ROAD_CLOSURE_REPORTED
            "roadwork" in text || "road works" in text || "construction" in text -> NavigationAlertKind.ROADWORKS_REPORTED
            "hazard" in text || "object on road" in text || "vehicle stopped" in text -> NavigationAlertKind.ROAD_HAZARD_REPORTED
            "traffic jam" in text || "heavy traffic" in text || "slow traffic" in text -> NavigationAlertKind.CONGESTION_REPORTED
            else -> return null
        }
        val ahead = "ahead" in text || "up ahead" in text || "in front" in text
        val headline = kind.label + if (ahead) " · ahead according to " + source else " · " + source
        return NavigationAlertSignal(
            source = source,
            kind = kind,
            headline = headline,
            evidence = evidence,
            observedAt = observedAt,
            aheadHint = ahead
        )
    }

    fun isFresh(signal: NavigationAlertSignal, now: Long, maxAgeMillis: Long = 15 * 60 * 1000L): Boolean =
        now >= signal.observedAt && now - signal.observedAt <= maxAgeMillis
}
