package com.ysfclc.busybee.drivercommandcentre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.android.geometry.LatLng

class DriverWorkspaceStateBuilderTest {
    @Test
    fun separatesFreshOffersFromStaleAndNonPendingOffers() {
        val result = DriverWorkspaceStateBuilder.build(
            nowEpochMs = 1_000_000L,
            offers = listOf(
                offer(1, capturedAt = 999_000L, status = "pending"),
                offer(2, capturedAt = 1L, status = "pending"),
                offer(3, capturedAt = 999_500L, status = "accepted")
            ),
            providerEvents = emptyList(),
            navigation = null,
            sources = emptyList(),
            pendingEvidenceReviewCount = 0
        )

        assertEquals(listOf(1L), result.freshOffers.map { it.id })
        assertEquals(listOf(2L), result.staleOffers.map { it.id })
    }

    @Test
    fun acceptedOfferDoesNotBecomeActiveTripAndPlannedRouteDoesNotBecomeProviderTrip() {
        val accepted = event("accepted", ProviderEventType.OFFER_ACCEPTED, 990_000L)
        val route = DriveSessionSnapshot(
            phase = DriveSessionPhase.NAVIGATING,
            route = RoutePlan(
                destinationName = "Main Square",
                destination = LatLng(50.0614, 19.9366),
                distanceKm = 5.0,
                durationMinutes = 12.0,
                points = listOf(LatLng(50.0, 19.9), LatLng(50.0614, 19.9366)),
                steps = emptyList(),
                intermediateStops = emptyList()
            ),
            origin = LatLng(50.0, 19.9),
            progressMeters = 1_000.0,
            updatedAtMillis = 990_000L
        )

        val result = DriverWorkspaceStateBuilder.build(
            nowEpochMs = 1_000_000L,
            offers = emptyList(),
            providerEvents = listOf(accepted),
            navigation = route,
            sources = emptyList(),
            pendingEvidenceReviewCount = 0
        )

        assertNull(result.activeProviderTrip)
        assertFalse(result.hasActiveProviderTrip)
        assertTrue(result.hasNavigationSession)
        assertEquals("Main Square", result.navigation!!.destination)
        assertEquals(4_000.0, result.navigation.remainingMeters, 0.001)
        assertEquals(ProviderEventType.OFFER_ACCEPTED, result.focusedProviderEvent!!.type)
    }

    @Test
    fun onlyFreshExplicitTripStartedEvidenceCreatesActiveProviderTrip() {
        val active = event("trip", ProviderEventType.TRIP_STARTED, 999_000L)
        val stale = event("old-trip", ProviderEventType.TRIP_STARTED, 1L)
        val result = DriverWorkspaceStateBuilder.build(
            nowEpochMs = 1_000_000L,
            offers = emptyList(),
            providerEvents = listOf(active, stale),
            navigation = null,
            sources = listOf(
                DriverSourceStatus("uber-ui", "Uber visible UI", true, DriverSourceHealth.RECEIVING, 999_000L),
                DriverSourceStatus("bolt-notifications", "Bolt notifications", true, DriverSourceHealth.STALE)
            ),
            pendingEvidenceReviewCount = 2
        )

        assertEquals("trip", result.activeProviderTrip!!.eventId)
        assertEquals(2, result.pendingEvidenceReviewCount)
        assertEquals(2, result.enabledSourceCount)
        assertEquals(1, result.receivingSourceCount)
    }

    @Test
    fun futureOfferTimestampIsNotFreshAndDisabledSourceIsNotReceiving() {
        val result = DriverWorkspaceStateBuilder.build(
            nowEpochMs = 1_000L,
            offers = listOf(offer(4, capturedAt = 2_000L, status = "pending")),
            providerEvents = emptyList(),
            navigation = null,
            sources = listOf(DriverSourceStatus("uber", "Uber", false, DriverSourceHealth.RECEIVING)),
            pendingEvidenceReviewCount = 0
        )

        assertTrue(result.freshOffers.isEmpty())
        assertEquals(listOf(4L), result.staleOffers.map { it.id })
        assertEquals(0, result.receivingSourceCount)
    }

    private fun offer(id: Long, capturedAt: Long, status: String) = DriverOffer(
        id = id,
        platform = "Uber",
        fare = 20.0,
        pickupKm = 1.0,
        tripKm = 5.0,
        durationMin = 12.0,
        capturedAt = capturedAt,
        status = status,
        currency = "PLN"
    )

    private fun event(id: String, type: ProviderEventType, receivedAt: Long) = ProviderEvent(
        eventId = id,
        provider = ProviderId.UBER,
        adapter = AdapterIdentity("test.uber", "1"),
        type = type,
        sourceMethod = SourceMethod.ANDROID_ACCESSIBILITY_UI,
        occurredAtEpochMs = receivedAt,
        receivedAtEpochMs = receivedAt,
        payload = when (type) {
            ProviderEventType.TRIP_STARTED -> ProviderEventPayload.Trip()
            else -> ProviderEventPayload.Offer()
        },
        completeness = FieldCompleteness(setOf("screen"), setOf("screen"), 1.0),
        evidence = EvidenceReference("fingerprint-$id"),
        dedupeKey = "dedupe-$id"
    )
}
