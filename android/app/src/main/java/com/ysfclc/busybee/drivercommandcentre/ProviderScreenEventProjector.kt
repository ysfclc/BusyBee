package com.ysfclc.busybee.drivercommandcentre

import java.security.MessageDigest
import java.util.Locale

/**
 * Converts only package-scoped accessibility observations from explicitly supported
 * driver apps into provider-neutral ledger events. It never interprets generic OCR
 * or ambiguous trip screens as accepted/completed trips.
 */
internal object ProviderScreenEventProjector {
    fun project(
        observation: ParsedDriverScreen,
        observationId: Long,
        packageName: String,
        receivedAtEpochMs: Long = System.currentTimeMillis()
    ): ProviderEvent? {
        if (observationId <= 0L || observation.sourceType != "ACCESSIBILITY_UI") return null
        val platform = RidePlatformPackages.platformFor(packageName) ?: return null
        if (platform != observation.platform) return null
        val provider = when (platform) {
            "Uber" -> ProviderId.UBER
            "Bolt" -> ProviderId.BOLT
            "FreeNow" -> ProviderId.FREENOW
            else -> return null
        }
        val type = classify(observation) ?: return null
        val payload = payloadFor(type, observation)
        val completeness = completenessFor(type, observation)
        val fingerprint = sha256(observation.visibleText)
        return ProviderEvent(
            eventId = "accessibility-ui:${provider.name.lowercase(Locale.ROOT)}:$observationId",
            provider = provider,
            adapter = AdapterIdentity("busybee.android.accessibility.${provider.name.lowercase(Locale.ROOT)}", "1"),
            type = type,
            sourceMethod = SourceMethod.ANDROID_ACCESSIBILITY_UI,
            occurredAtEpochMs = observation.capturedAt,
            receivedAtEpochMs = receivedAtEpochMs,
            payload = payload,
            completeness = completeness,
            evidence = EvidenceReference(
                fingerprint = fingerprint,
                reference = "driver-screen:$observationId",
                retention = EvidenceRetention.LIMITED,
                redacted = true
            ),
            dedupeKey = "accessibility-ui:${provider.name.lowercase(Locale.ROOT)}:${type.name.lowercase(Locale.ROOT)}:$fingerprint:${observation.capturedAt / 30_000L}"
        )
    }

    private fun classify(observation: ParsedDriverScreen): ProviderEventType? {
        val text = normalize(observation.visibleText)
        return when {
            containsAny(text, "trip cancelled", "trip canceled", "ride cancelled", "ride canceled", "przejazd anulowany", "kurs anulowany") -> ProviderEventType.TRIP_CANCELLED
            containsAny(text, "trip complete", "trip completed", "ride complete", "ride completed", "drop-off complete", "przejazd zakończony", "przejazd zakonczony", "kurs zakończony", "kurs zakonczony") -> ProviderEventType.TRIP_COMPLETED
            containsAny(text, "active trip", "trip in progress", "ride in progress", "passenger on board", "w trakcie przejazdu", "przejazd w trakcie", "pasażer w samochodzie", "pasazer w samochodzie") -> ProviderEventType.TRIP_STARTED
            containsAny(text, "ride accepted", "trip accepted", "accepted ride", "accepted trip", "zaakceptowano przejazd", "przyjęto przejazd", "przyjeto przejazd") -> ProviderEventType.OFFER_ACCEPTED
            containsAny(text, "offer declined", "request declined", "ride declined", "przejazd odrzucony", "oferta odrzucona") -> ProviderEventType.OFFER_REJECTED
            containsAny(text, "offer expired", "request expired", "oferta wygasła", "oferta wygasla") -> ProviderEventType.OFFER_EXPIRED
            containsAny(text, "offer cancelled", "offer canceled", "request cancelled", "request canceled", "oferta anulowana") -> ProviderEventType.OFFER_CANCELLED
            observation.screenType.equals("OFFER", ignoreCase = true) -> ProviderEventType.OFFER
            observation.screenType.equals("TRIP", ignoreCase = true) || observation.screenType.equals("EARNINGS", ignoreCase = true) -> ProviderEventType.SOURCE_OBSERVATION
            else -> null
        }
    }

    private fun payloadFor(type: ProviderEventType, observation: ParsedDriverScreen): ProviderEventPayload {
        val fare = observation.detectedAmount?.takeIf { it.isFinite() && it >= 0.0 }?.let { Money(it, "PLN") }
        return when (type) {
            ProviderEventType.OFFER, ProviderEventType.OFFER_ACCEPTED, ProviderEventType.OFFER_REJECTED,
            ProviderEventType.OFFER_EXPIRED, ProviderEventType.OFFER_CANCELLED -> ProviderEventPayload.Offer(
                pickup = observation.pickup,
                destination = observation.dropoff,
                fare = fare,
                // The current screen parser cannot reliably distinguish pickup distance from trip distance.
                // Keep both fields unknown rather than feeding an ambiguous number into offer ranking.
                pickupDistanceKm = null,
                tripDistanceKm = null,
                durationMinutes = observation.durationMinutes?.takeIf { it.isFinite() && it >= 0.0 }
            )
            ProviderEventType.TRIP_STARTED, ProviderEventType.TRIP_COMPLETED, ProviderEventType.TRIP_CANCELLED -> ProviderEventPayload.Trip(
                pickup = observation.pickup,
                destination = observation.dropoff,
                distanceKm = classifiedTripDistance(observation),
                durationMinutes = observation.durationMinutes?.takeIf { it.isFinite() && it >= 0.0 },
                gross = fare
            )
            else -> ProviderEventPayload.Observation(
                title = "${observation.screenType} screen observed",
                detail = "Visible UI evidence stored; no additional lifecycle or distance meaning inferred."
            )
        }
    }

    private fun completenessFor(type: ProviderEventType, observation: ParsedDriverScreen): FieldCompleteness {
        val expected = when (type) {
            ProviderEventType.OFFER, ProviderEventType.OFFER_ACCEPTED, ProviderEventType.OFFER_REJECTED,
            ProviderEventType.OFFER_EXPIRED, ProviderEventType.OFFER_CANCELLED -> setOf(
                "pickup", "destination", "fare", "pickupDistanceKm", "tripDistanceKm", "durationMinutes"
            )
            ProviderEventType.TRIP_STARTED, ProviderEventType.TRIP_COMPLETED, ProviderEventType.TRIP_CANCELLED -> setOf(
                "pickup", "destination", "distanceKm", "durationMinutes", "gross"
            )
            else -> setOf("screenType")
        }
        val present = when (type) {
            ProviderEventType.OFFER, ProviderEventType.OFFER_ACCEPTED, ProviderEventType.OFFER_REJECTED,
            ProviderEventType.OFFER_EXPIRED, ProviderEventType.OFFER_CANCELLED -> buildSet {
                if (!observation.pickup.isNullOrBlank()) add("pickup")
                if (!observation.dropoff.isNullOrBlank()) add("destination")
                if (observation.detectedAmount?.let { it.isFinite() && it >= 0.0 } == true) add("fare")
                if (observation.durationMinutes?.let { it.isFinite() && it >= 0.0 } == true) add("durationMinutes")
            }
            ProviderEventType.TRIP_STARTED, ProviderEventType.TRIP_COMPLETED, ProviderEventType.TRIP_CANCELLED -> buildSet {
                if (!observation.pickup.isNullOrBlank()) add("pickup")
                if (!observation.dropoff.isNullOrBlank()) add("destination")
                if (classifiedTripDistance(observation) != null) add("distanceKm")
                if (observation.durationMinutes?.let { it.isFinite() && it >= 0.0 } == true) add("durationMinutes")
                if (observation.detectedAmount?.let { it.isFinite() && it >= 0.0 } == true) add("gross")
            }
            else -> setOf("screenType")
        }
        return FieldCompleteness(expected, present, observation.parseConfidence.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.0)
    }

    private fun classifiedTripDistance(observation: ParsedDriverScreen): Double? {
        val text = normalize(observation.visibleText)
        val match = TRIP_DISTANCE_PATTERN.find(text) ?: return null
        return match.groupValues.getOrNull(1)?.replace(',', '.')?.toDoubleOrNull()
            ?.takeIf { it.isFinite() && it >= 0.0 }
    }

    private val TRIP_DISTANCE_PATTERN = Regex(
        "(?:(?:trip|ride)\\s+distance|distance\\s+of\\s+(?:the\\s+)?trip|dystans\\s+(?:przejazdu|kursu))" +
            "\\s*[:=–-]?\\s*([0-9]+(?:[,.][0-9]+)?)\\s*km",
        RegexOption.IGNORE_CASE
    )

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT).replace('\u00a0', ' ').replace(Regex("\\s+"), " ").trim()

    private fun containsAny(text: String, vararg phrases: String): Boolean =
        phrases.any { phrase -> text.contains(phrase.lowercase(Locale.ROOT)) }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}