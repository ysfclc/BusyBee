package com.ysfclc.busybee.drivercommandcentre

import java.util.Locale

enum class NavigationAlertKind(val label: String, val polishLabel: String) {
    POLICE_REPORTED("Police reported", "Policja zgłoszona"),
    SPEED_CAMERA_REPORTED("Speed camera reported", "Fotoradar zgłoszony"),
    CRASH_REPORTED("Crash reported", "Wypadek zgłoszony"),
    ROAD_CLOSURE_REPORTED("Road closure reported", "Zamknięcie drogi zgłoszone"),
    ROADWORKS_REPORTED("Roadworks reported", "Roboty drogowe zgłoszone"),
    ROAD_HAZARD_REPORTED("Road hazard reported", "Zagrożenie na drodze zgłoszone"),
    CONGESTION_REPORTED("Traffic reported", "Utrudnienia w ruchu zgłoszone");

    fun labelFor(language: String): String =
        if (language.equals("pl", ignoreCase = true)) polishLabel else label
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
 * Conservative classifier for explicitly enabled Waze/Google Maps notification text.
 * English and Polish wording is recognised; evidence is retained and a report is
 * never upgraded to a verified incident or assigned invented coordinates.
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
        if (!normalizedSource.contains("waze") &&
            !normalizedSource.contains("google maps") &&
            !normalizedSource.contains("mapy google")
        ) return null

        val evidence = listOf(title, body)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" · ")
            .take(320)
        if (evidence.isBlank()) return null
        val text = evidence.lowercase(Locale.ROOT)

        fun containsAny(vararg phrases: String): Boolean = phrases.any { phrase -> text.contains(phrase) }

        val kind = when {
            containsAny("speed camera", "camera ahead", "fotoradar", "kamera odcinkowa") ->
                NavigationAlertKind.SPEED_CAMERA_REPORTED
            (containsAny("police", "policja", "patrol policji", "kontrola policji", "speed trap") &&
                !containsAny("police station", "police department", "posterunek policji", "komenda policji", "komisariat")) ->
                NavigationAlertKind.POLICE_REPORTED
            containsAny("accident", "crash", "collision", "wypadek", "kolizja", "stłuczka", "stluczka") ->
                NavigationAlertKind.CRASH_REPORTED
            containsAny(
                "road closed", "road closure", "closed road",
                "zamknięta droga", "zamknieta droga", "droga zamknięta", "droga zamknieta"
            ) -> NavigationAlertKind.ROAD_CLOSURE_REPORTED
            containsAny(
                "roadwork", "road works", "construction",
                "roboty drogowe", "prace drogowe", "remont drogi", "utrudnienia drogowe"
            ) -> NavigationAlertKind.ROADWORKS_REPORTED
            containsAny(
                "hazard", "object on road", "vehicle stopped",
                "zagrożenie", "zagrozenie", "przeszkoda na drodze", "pojazd zatrzymany"
            ) -> NavigationAlertKind.ROAD_HAZARD_REPORTED
            containsAny(
                "traffic jam", "heavy traffic", "slow traffic",
                "korek", "korki", "duży ruch", "duzy ruch", "spowolnienie", "zator"
            ) -> NavigationAlertKind.CONGESTION_REPORTED
            else -> return null
        }

        val ahead = containsAny("ahead", "up ahead", "in front", "przed tobą", "przed toba", "przed nami", "z przodu")
        val language = Locale.getDefault().language
        val label = kind.labelFor(language)
        val qualifier = when {
            language.equals("pl", ignoreCase = true) && ahead -> " · przed Tobą według "
            language.equals("pl", ignoreCase = true) -> " · źródło: "
            ahead -> " · ahead according to "
            else -> " · "
        }
        val headline = label + qualifier + source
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
