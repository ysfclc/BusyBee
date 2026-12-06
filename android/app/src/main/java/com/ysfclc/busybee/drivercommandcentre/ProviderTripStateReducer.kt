package com.ysfclc.busybee.drivercommandcentre

internal enum class ProviderTripPhase { ACCEPTED, IN_PROGRESS, COMPLETED, CANCELLED }

internal data class ProviderTripState(
    val provider: ProviderId,
    val phase: ProviderTripPhase,
    val event: ProviderEvent,
    val observedAtEpochMs: Long,
    val isStale: Boolean
)

internal sealed class ProviderFocusDecision {
    data class Accepted(val state: ProviderTripState) : ProviderFocusDecision()
    data class Focus(val state: ProviderTripState) : ProviderFocusDecision()
    data class Conflict(val states: List<ProviderTripState>) : ProviderFocusDecision()
    object None : ProviderFocusDecision()
}

/**
 * Derives provider trip state only from explicit lifecycle events. Offers, generic
 * trip screens and other observations cannot silently become an active trip.
 */
internal object ProviderTripStateReducer {
    const val DEFAULT_MAX_AGE_MS = 4L * 60L * 60L * 1000L

    fun reduce(
        events: List<ProviderEvent>,
        nowEpochMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = DEFAULT_MAX_AGE_MS
    ): List<ProviderTripState> {
        require(maxAgeMs >= 0L)
        return events.groupBy { it.provider }.mapNotNull { (provider, providerEvents) ->
            var latest: Pair<ProviderTripPhase, ProviderEvent>? = null
            providerEvents
                .filter { it.type in LIFECYCLE_TYPES }
                .sortedBy { it.occurredAtEpochMs ?: it.receivedAtEpochMs }
                .forEach { event ->
                    val current = latest?.first
                    val keepActiveTrip = event.type == ProviderEventType.OFFER_ACCEPTED && current == ProviderTripPhase.IN_PROGRESS
                    val nextPhase = when (event.type) {
                        ProviderEventType.OFFER_ACCEPTED -> if (keepActiveTrip) current else ProviderTripPhase.ACCEPTED
                        ProviderEventType.TRIP_STARTED -> ProviderTripPhase.IN_PROGRESS
                        ProviderEventType.TRIP_COMPLETED -> ProviderTripPhase.COMPLETED
                        ProviderEventType.TRIP_CANCELLED -> ProviderTripPhase.CANCELLED
                        else -> current
                    }
                    if (nextPhase != null && !keepActiveTrip) latest = nextPhase to event
                }
            val (phase, event) = latest ?: return@mapNotNull null
            val observedAt = event.occurredAtEpochMs ?: event.receivedAtEpochMs
            ProviderTripState(
                provider = provider,
                phase = phase,
                event = event,
                observedAtEpochMs = observedAt,
                isStale = event.isStale(nowEpochMs, maxAgeMs)
            )
        }.sortedByDescending { it.observedAtEpochMs }
    }

    fun decideFocus(states: List<ProviderTripState>): ProviderFocusDecision {
        val current = states.filter {
            !it.isStale && it.phase in setOf(ProviderTripPhase.ACCEPTED, ProviderTripPhase.IN_PROGRESS)
        }
        if (current.size > 1) return ProviderFocusDecision.Conflict(current)
        val only = current.singleOrNull() ?: return ProviderFocusDecision.None
        return when (only.phase) {
            ProviderTripPhase.ACCEPTED -> ProviderFocusDecision.Accepted(only)
            ProviderTripPhase.IN_PROGRESS -> ProviderFocusDecision.Focus(only)
            else -> ProviderFocusDecision.None
        }
    }

    private val LIFECYCLE_TYPES = setOf(
        ProviderEventType.OFFER_ACCEPTED,
        ProviderEventType.TRIP_STARTED,
        ProviderEventType.TRIP_COMPLETED,
        ProviderEventType.TRIP_CANCELLED
    )
}