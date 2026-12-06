package com.ysfclc.busybee.drivercommandcentre

import java.util.Locale

/**
 * A view of the latest explicit provider lifecycle evidence. This is derived from
 * the durable event ledger; it is not a second source of truth and does not infer
 * links between events that do not share an explicit external/correlation ID.
 */
data class ProviderActivityState(
    val provider: ProviderId,
    val latestOfferEvent: ProviderEvent?,
    val latestTripEvent: ProviderEvent?
) {
    val latestEvent: ProviderEvent?
        get() = listOfNotNull(latestOfferEvent, latestTripEvent)
            .maxWithOrNull(ProviderJourneyStateReducer.eventOrder)

    val providerLabel: String
        get() = ProviderJourneyStateReducer.providerLabel(provider)
}

object ProviderJourneyStateReducer {
    const val DEFAULT_FRESHNESS_WINDOW_MS = 10 * 60 * 1000L

    fun providerLabel(provider: ProviderId): String = when (provider) {
        ProviderId.UBER -> "Uber"
        ProviderId.BOLT -> "Bolt"
        ProviderId.FREENOW -> "FreeNow"
        ProviderId.OTHER -> "Other"
    }

    internal val eventOrder = compareBy<ProviderEvent> { it.receivedAtEpochMs }
        .thenBy { it.occurredAtEpochMs ?: Long.MIN_VALUE }
        .thenBy { it.eventId }

    private val offerEvents = setOf(
        ProviderEventType.OFFER,
        ProviderEventType.OFFER_ACCEPTED,
        ProviderEventType.OFFER_REJECTED,
        ProviderEventType.OFFER_EXPIRED,
        ProviderEventType.OFFER_CANCELLED
    )

    private val tripEvents = setOf(
        ProviderEventType.TRIP_STARTED,
        ProviderEventType.TRIP_COMPLETED,
        ProviderEventType.TRIP_CANCELLED
    )

    /**
     * Keeps the latest offer lifecycle and latest trip lifecycle separately per
     * provider. A later offer does not erase the last trip state, and an accepted
     * offer is not promoted to a started trip.
     */
    fun reduce(
        events: Iterable<ProviderEvent>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<ProviderActivityState> {
        require(nowEpochMs >= 0L)
        return events.asSequence()
            .filter { it.provider != ProviderId.OTHER && it.type in offerEvents + tripEvents }
            .groupBy { it.provider }
            .mapNotNull { (provider, providerEvents) ->
                val latestOffer = providerEvents.asSequence()
                    .filter { it.type in offerEvents }
                    .maxWithOrNull(eventOrder)
                val latestTrip = providerEvents.asSequence()
                    .filter { it.type in tripEvents }
                    .maxWithOrNull(eventOrder)
                if (latestOffer == null && latestTrip == null) null
                else ProviderActivityState(provider, latestOffer, latestTrip)
            }
            .sortedBy { it.provider.name }
    }

    /**
     * Drive focus favours a recently observed active trip over a newer unaccepted
     * offer from another app. If no fresh started-trip evidence exists, it shows
     * the most recently received provider lifecycle event, marked stale when needed.
     */
    fun focusEvent(states: Iterable<ProviderActivityState>, nowEpochMs: Long): ProviderEvent? {
        require(nowEpochMs >= 0L)
        val materialized=states.toList()
        val freshActiveTrip=materialized.asSequence()
            .mapNotNull { it.latestTripEvent }
            .filter { it.type==ProviderEventType.TRIP_STARTED && isFresh(it,nowEpochMs) }
            .maxByOrNull { it.receivedAtEpochMs }
        return freshActiveTrip ?: materialized.asSequence()
            .flatMap { listOfNotNull(it.latestOfferEvent,it.latestTripEvent).asSequence() }
            .maxByOrNull { it.receivedAtEpochMs }
    }
    /** Freshness is based on when BusyBee received the evidence, not provider UI time. */
    fun isFresh(
        event: ProviderEvent,
        nowEpochMs: Long,
        maxAgeMs: Long = DEFAULT_FRESHNESS_WINDOW_MS
    ): Boolean {
        require(nowEpochMs >= 0L && maxAgeMs >= 0L)
        val age = nowEpochMs - event.receivedAtEpochMs
        return age in 0..maxAgeMs &&
            (event.expiresAtEpochMs == null || event.expiresAtEpochMs >= nowEpochMs)
    }

    fun statusLabel(event: ProviderEvent, isFresh: Boolean): String {
        val status = when (event.type) {
            ProviderEventType.OFFER -> "OFFER OBSERVED · NOT RANKED"
            ProviderEventType.OFFER_ACCEPTED -> "RIDE ACCEPTED · TRIP NOT YET OBSERVED"
            ProviderEventType.OFFER_REJECTED -> "OFFER REJECTED"
            ProviderEventType.OFFER_EXPIRED -> "OFFER EXPIRED"
            ProviderEventType.OFFER_CANCELLED -> "OFFER CANCELLED"
            ProviderEventType.TRIP_STARTED -> "TRIP IN PROGRESS · OBSERVED"
            ProviderEventType.TRIP_COMPLETED -> "TRIP COMPLETED · OBSERVED"
            ProviderEventType.TRIP_CANCELLED -> "TRIP CANCELLED · OBSERVED"
            else -> "SOURCE OBSERVATION"
        }
        return if (isFresh) status else "LAST SEEN · $status"
    }

    fun detailLabel(event: ProviderEvent): String = when (val payload = event.payload) {
        is ProviderEventPayload.Offer -> buildList {
            payload.pickup?.takeIf { it.isNotBlank() }?.let { add("Pickup: $it") }
            payload.destination?.takeIf { it.isNotBlank() }?.let { add("Destination: $it") }
            payload.fare?.let { add("Fare: ${formatMoney(it)}") }
            payload.bonus?.let { add("Bonus: ${formatMoney(it)}") }
            payload.pickupDistanceKm?.let { add("Pickup ${formatDistance(it)}") }
            payload.tripDistanceKm?.let { add("Trip ${formatDistance(it)}") }
            payload.durationMinutes?.let { add("${it.toInt()} min") }
        }.joinToString(" · ").ifBlank { "Provider screen did not expose offer details" }
        is ProviderEventPayload.Trip -> buildList {
            payload.pickup?.takeIf { it.isNotBlank() }?.let { add("Pickup: $it") }
            payload.destination?.takeIf { it.isNotBlank() }?.let { add("Destination: $it") }
            payload.distanceKm?.let { add("${formatDistance(it)} trip distance") }
            payload.durationMinutes?.let { add("${it.toInt()} min") }
            payload.gross?.let { add("Gross: ${formatMoney(it)}") }
        }.joinToString(" · ").ifBlank { "Provider screen did not expose trip details" }
        is ProviderEventPayload.Earnings -> "${payload.category ?: "Earnings"}: ${formatMoney(payload.amount)}"
        is ProviderEventPayload.Observation -> listOfNotNull(payload.title, payload.detail).joinToString(" · ")
    }

    fun sourceLabel(event: ProviderEvent): String = when (event.sourceMethod) {
        SourceMethod.ANDROID_ACCESSIBILITY_UI -> "READ-ONLY APP UI"
        SourceMethod.ANDROID_NOTIFICATION -> "ANDROID NOTIFICATION"
        SourceMethod.OFFICIAL_API -> "OFFICIAL API"
        SourceMethod.USER_EXPORT -> "USER EXPORT"
        SourceMethod.USER_SELECTED_IMPORT -> "USER IMPORT"
        SourceMethod.MANUAL -> "MANUAL ENTRY"
        SourceMethod.ANDROID_MEDIA_PROJECTION_OCR -> "LEGACY SCREEN OCR"
        SourceMethod.OWNED_TEST_FIXTURE -> "TEST FIXTURE"
        SourceMethod.OTHER -> "OTHER SOURCE"
    }

    fun receivedLabel(event: ProviderEvent): String = String.format(
        Locale.US,
        "Received %tH:%tM",
        event.receivedAtEpochMs,
        event.receivedAtEpochMs
    )

    private fun formatMoney(money: Money): String =
        String.format(Locale.US, "%.2f %s", money.amount, money.currency)

    private fun formatDistance(km: Double): String =
        String.format(Locale.US, "%.1f km", km)
}