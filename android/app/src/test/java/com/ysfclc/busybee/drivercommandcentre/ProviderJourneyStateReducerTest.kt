package com.ysfclc.busybee.drivercommandcentre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderJourneyStateReducerTest {
    @Test
    fun latestOfferAndLatestTripAreKeptAsSeparateProviderStateLanes() {
        val events = listOf(
            event("uber-offer", ProviderId.UBER, ProviderEventType.OFFER, receivedAt = 100L),
            event("uber-accepted", ProviderId.UBER, ProviderEventType.OFFER_ACCEPTED, receivedAt = 200L),
            event("uber-started", ProviderId.UBER, ProviderEventType.TRIP_STARTED, receivedAt = 250L),
            event("bolt-offer", ProviderId.BOLT, ProviderEventType.OFFER, receivedAt = 300L)
        )

        val state = ProviderJourneyStateReducer.reduce(events, nowEpochMs = 400L)

        assertEquals(2, state.size)
        val uber = state.single { it.provider == ProviderId.UBER }
        assertEquals("uber-accepted", uber.latestOfferEvent!!.eventId)
        assertEquals("uber-started", uber.latestTripEvent!!.eventId)
        assertEquals("bolt-offer", state.single { it.provider == ProviderId.BOLT }.latestOfferEvent!!.eventId)
    }

    @Test
    fun acceptedOfferDoesNotBecomeAStartedTrip() {
        val state = ProviderJourneyStateReducer.reduce(
            listOf(event("accepted", ProviderId.UBER, ProviderEventType.OFFER_ACCEPTED, receivedAt = 100L)),
            nowEpochMs = 200L
        ).single()

        assertEquals(ProviderEventType.OFFER_ACCEPTED, state.latestOfferEvent!!.type)
        assertNull(state.latestTripEvent)
        assertEquals("RIDE ACCEPTED · TRIP NOT YET OBSERVED", ProviderJourneyStateReducer.statusLabel(state.latestOfferEvent!!, true))
    }

    @Test
    fun laterOfferDoesNotErasePreviouslyObservedTripLane() {
        val state = ProviderJourneyStateReducer.reduce(
            listOf(
                event("trip-started", ProviderId.BOLT, ProviderEventType.TRIP_STARTED, receivedAt = 100L),
                event("new-offer", ProviderId.BOLT, ProviderEventType.OFFER, receivedAt = 200L)
            ),
            nowEpochMs = 250L
        ).single()

        assertEquals("new-offer", state.latestOfferEvent!!.eventId)
        assertEquals("trip-started", state.latestTripEvent!!.eventId)
    }

    @Test
    fun sourceObservationsAndUnsupportedProviderDoNotCreateLifecycleState() {
        val state = ProviderJourneyStateReducer.reduce(
            listOf(
                event("observation", ProviderId.UBER, ProviderEventType.SOURCE_OBSERVATION, receivedAt = 100L),
                event("other", ProviderId.OTHER, ProviderEventType.TRIP_STARTED, receivedAt = 110L)
            ),
            nowEpochMs = 200L
        )
        assertTrue(state.isEmpty())
    }

    @Test
    fun receivedTimeControlsFreshnessAndStaleEvidenceIsNotPresentedAsCurrent() {
        val fresh = event("fresh", ProviderId.UBER, ProviderEventType.TRIP_STARTED, receivedAt = 900L, occurredAt = 100L)
        val stale = event("stale", ProviderId.BOLT, ProviderEventType.TRIP_STARTED, receivedAt = 100L, occurredAt = 90L)

        assertTrue(ProviderJourneyStateReducer.isFresh(fresh, nowEpochMs = 1000L, maxAgeMs = 500L))
        assertFalse(ProviderJourneyStateReducer.isFresh(stale, nowEpochMs = 1000L, maxAgeMs = 500L))
        assertEquals("LAST SEEN · TRIP IN PROGRESS · OBSERVED", ProviderJourneyStateReducer.statusLabel(stale, false))
    }

    @Test
    fun freshActiveTripKeepsDriveFocusAheadOfANewerUnacceptedOffer() {
        val states=ProviderJourneyStateReducer.reduce(listOf(
            event("active-trip",ProviderId.UBER,ProviderEventType.TRIP_STARTED,receivedAt=1500L),
            event("new-offer",ProviderId.BOLT,ProviderEventType.OFFER,receivedAt=1900L)
        ),nowEpochMs=2000L)

        assertEquals("active-trip",ProviderJourneyStateReducer.focusEvent(states,2000L)!!.eventId)
    }

    @Test
    fun staleActiveTripDoesNotOverrideANewerProviderOffer() {
        val states=ProviderJourneyStateReducer.reduce(listOf(
            event("old-trip",ProviderId.UBER,ProviderEventType.TRIP_STARTED,receivedAt=100_000L),
            event("new-offer",ProviderId.BOLT,ProviderEventType.OFFER,receivedAt=1_999_000L)
        ),nowEpochMs=2_000_000L)

        assertEquals("new-offer",ProviderJourneyStateReducer.focusEvent(states,2_000_000L)!!.eventId)
    }
    @Test
    fun futureReceivedTimestampIsNotTreatedAsFresh() {
        val future = event("future", ProviderId.UBER, ProviderEventType.OFFER, receivedAt = 1100L)
        assertFalse(ProviderJourneyStateReducer.isFresh(future, nowEpochMs = 1000L))
    }

    @Test
    fun observedOffersAreNeverLabelledAsRankedByThisStateProjection() {
        val offer = event("offer", ProviderId.UBER, ProviderEventType.OFFER, receivedAt = 100L)
        assertEquals("OFFER OBSERVED · NOT RANKED", ProviderJourneyStateReducer.statusLabel(offer, true))
    }

    @Test
    fun incompleteOfferDetailsKeepMissingFieldsExplicit() {
        val offer = event(
            "offer", ProviderId.UBER, ProviderEventType.OFFER, receivedAt = 100L,
            payload = ProviderEventPayload.Offer(pickup = "Main Square", fare = Money(24.5, "PLN"))
        )

        val detail = ProviderJourneyStateReducer.detailLabel(offer)
        assertTrue(detail.contains("Pickup: Main Square"))
        assertTrue(detail.contains("Fare: 24.50 PLN"))
        assertFalse(detail.contains("km"))
    }

    private fun event(
        id: String,
        provider: ProviderId,
        type: ProviderEventType,
        receivedAt: Long,
        occurredAt: Long? = receivedAt,
        payload: ProviderEventPayload = when (type) {
            ProviderEventType.TRIP_STARTED, ProviderEventType.TRIP_COMPLETED, ProviderEventType.TRIP_CANCELLED -> ProviderEventPayload.Trip()
            else -> ProviderEventPayload.Offer()
        }
    ) = ProviderEvent(
        eventId = id,
        provider = provider,
        adapter = AdapterIdentity("fixture.$provider", "1"),
        type = type,
        sourceMethod = SourceMethod.ANDROID_ACCESSIBILITY_UI,
        occurredAtEpochMs = occurredAt,
        receivedAtEpochMs = receivedAt,
        payload = payload,
        completeness = FieldCompleteness(setOf("source"), setOf("source"), 1.0),
        evidence = EvidenceReference("fingerprint-$id", reference = "fixture:$id"),
        dedupeKey = "dedupe-$id"
    )
}