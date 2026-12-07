package com.ysfclc.busybee.drivercommandcentre

/**
 * A UI-ready, read-only projection of the driver's current working context.
 *
 * This deliberately composes existing stores/reducers; it does not persist a
 * second copy of provider or navigation state and never infers a provider trip
 * from a planned route or an accepted offer.
 */
enum class DriverSourceHealth { DISABLED, NEEDS_PERMISSION, READY_NO_SIGNAL, RECEIVING, STALE, UNAVAILABLE }

data class DriverSourceStatus(
    val id: String,
    val label: String,
    val enabled: Boolean,
    val health: DriverSourceHealth,
    val lastSignalAtEpochMs: Long? = null,
    val detail: String? = null
) {
    init {
        require(id.isNotBlank())
        require(label.isNotBlank())
        require(lastSignalAtEpochMs == null || lastSignalAtEpochMs >= 0L)
    }
}

data class DriverNavigationSummary(
    val phase: DriveSessionPhase,
    val destination: String,
    val progressMeters: Double,
    val routeDistanceMeters: Double
) {
    init {
        require(destination.isNotBlank())
        require(progressMeters.isFinite() && progressMeters >= 0.0)
        require(routeDistanceMeters.isFinite() && routeDistanceMeters >= 0.0)
    }

    val remainingMeters: Double
        get() = (routeDistanceMeters - progressMeters).coerceAtLeast(0.0)
}

data class DriverWorkspaceSnapshot(
    val generatedAtEpochMs: Long,
    val freshOffers: List<DriverOffer>,
    val staleOffers: List<DriverOffer>,
    val providerActivity: List<ProviderActivityState>,
    val focusedProviderEvent: ProviderEvent?,
    val activeProviderTrip: ProviderEvent?,
    val navigation: DriverNavigationSummary?,
    val sources: List<DriverSourceStatus>,
    val pendingEvidenceReviewCount: Int
) {
    val hasFreshOffers: Boolean get() = freshOffers.isNotEmpty()
    val hasActiveProviderTrip: Boolean get() = activeProviderTrip != null
    val hasNavigationSession: Boolean get() = navigation != null
    val enabledSourceCount: Int get() = sources.count { it.enabled }
    val receivingSourceCount: Int get() = sources.count { it.enabled && it.health == DriverSourceHealth.RECEIVING }
}

/**
 * Deterministic composition boundary for Drive, Work and Sources screens.
 * Callers provide snapshots from the existing stores; the builder performs no I/O.
 */
object DriverWorkspaceStateBuilder {
    fun build(
        nowEpochMs: Long,
        offers: Iterable<DriverOffer>,
        providerEvents: Iterable<ProviderEvent>,
        navigation: DriveSessionSnapshot?,
        sources: Iterable<DriverSourceStatus>,
        pendingEvidenceReviewCount: Int
    ): DriverWorkspaceSnapshot {
        require(nowEpochMs >= 0L)
        require(pendingEvidenceReviewCount >= 0)

        val pendingOffers = offers.filter { it.status.equals("pending", ignoreCase = true) }
        val freshOffers = pendingOffers.filter {
            DriverOfferFreshnessPolicy.isFresh(it.capturedAt, nowEpochMs)
        }.sortedByDescending { it.capturedAt }
        val staleOffers = pendingOffers.filterNot {
            DriverOfferFreshnessPolicy.isFresh(it.capturedAt, nowEpochMs)
        }.sortedByDescending { it.capturedAt }

        val events = providerEvents.toList()
        val providerStates = ProviderJourneyStateReducer.reduce(events, nowEpochMs)
        val activeTrip = providerStates.asSequence()
            .mapNotNull { it.latestTripEvent }
            .filter {
                it.type == ProviderEventType.TRIP_STARTED &&
                    ProviderJourneyStateReducer.isFresh(it, nowEpochMs)
            }
            .maxByOrNull { it.receivedAtEpochMs }

        val navigationSummary = navigation?.let {
            DriverNavigationSummary(
                phase = it.phase,
                destination = it.route.destinationName,
                progressMeters = it.progressMeters,
                routeDistanceMeters = it.route.distanceKm * 1000.0
            )
        }

        return DriverWorkspaceSnapshot(
            generatedAtEpochMs = nowEpochMs,
            freshOffers = freshOffers,
            staleOffers = staleOffers,
            providerActivity = providerStates,
            focusedProviderEvent = ProviderJourneyStateReducer.focusEvent(providerStates, nowEpochMs),
            activeProviderTrip = activeTrip,
            navigation = navigationSummary,
            sources = sources.toList(),
            pendingEvidenceReviewCount = pendingEvidenceReviewCount
        )
    }
}
