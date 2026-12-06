package com.ysfclc.busybee.drivercommandcentre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderTripStateReducerTest {
    @Test
    fun acceptedThenStartedBecomesOneActiveProviderTrip() {
        val events = listOf(
            event(ProviderId.UBER, ProviderEventType.OFFER_ACCEPTED, 1_000L),
            event(ProviderId.UBER, ProviderEventType.TRIP_STARTED, 2_000L)
        )

        val state = ProviderTripStateReducer.reduce(events, nowEpochMs = 3_000L).single()
        assertEquals(ProviderTripPhase.IN_PROGRESS, state.phase)
        assertEquals(ProviderEventType.TRIP_STARTED, state.event.type)
        assertFalse(state.isStale)
        assertTrue(ProviderTripStateReducer.decideFocus(listOf(state)) is ProviderFocusDecision.Focus)
    }

    @Test
    fun completedAndCancelledTripsReleaseFocus() {
        val completed = ProviderTripStateReducer.reduce(
            listOf(event(ProviderId.UBER, ProviderEventType.TRIP_STARTED, 1_000L), event(ProviderId.UBER, ProviderEventType.TRIP_COMPLETED, 2_000L)),
            nowEpochMs = 3_000L
        ).single()
        val cancelled = ProviderTripStateReducer.reduce(
            listOf(event(ProviderId.BOLT, ProviderEventType.OFFER_ACCEPTED, 1_000L), event(ProviderId.BOLT, ProviderEventType.TRIP_CANCELLED, 2_000L)),
            nowEpochMs = 3_000L
        ).single()

        assertEquals(ProviderTripPhase.COMPLETED, completed.phase)
        assertEquals(ProviderTripPhase.CANCELLED, cancelled.phase)
        assertEquals(ProviderFocusDecision.None, ProviderTripStateReducer.decideFocus(listOf(completed, cancelled)))
    }

    @Test
    fun acceptedRideIsNotReportedAsAnActiveTrip() {
        val state = ProviderTripStateReducer.reduce(
            listOf(event(ProviderId.UBER, ProviderEventType.OFFER_ACCEPTED, 1_000L)),
            nowEpochMs = 2_000L
        ).single()
        assertEquals(ProviderTripPhase.ACCEPTED, state.phase)
        assertTrue(ProviderTripStateReducer.decideFocus(listOf(state)) is ProviderFocusDecision.Accepted)
    }

    @Test
    fun ambiguousObservationsDoNotCreateTripState() {
        val observation = event(ProviderId.UBER, ProviderEventType.SOURCE_OBSERVATION, 1_000L)
        val offer = event(ProviderId.BOLT, ProviderEventType.OFFER, 2_000L)
        assertTrue(ProviderTripStateReducer.reduce(listOf(observation, offer), nowEpochMs = 3_000L).isEmpty())
    }

    @Test
    fun simultaneousAcceptedOrActiveProvidersProduceConflictInsteadOfChoosingOne() {
        val states = ProviderTripStateReducer.reduce(
            listOf(
                event(ProviderId.UBER, ProviderEventType.TRIP_STARTED, 1_000L),
                event(ProviderId.BOLT, ProviderEventType.OFFER_ACCEPTED, 2_000L)
            ),
            nowEpochMs = 3_000L
        )
        val decision = ProviderTripStateReducer.decideFocus(states)
        assertTrue(decision is ProviderFocusDecision.Conflict)
        assertEquals(2, (decision as ProviderFocusDecision.Conflict).states.size)
    }

    @Test
    fun staleActiveTripDoesNotClaimCurrentFocus() {
        val state = ProviderTripStateReducer.reduce(
            listOf(event(ProviderId.UBER, ProviderEventType.TRIP_STARTED, 1_000L)),
            nowEpochMs = ProviderTripStateReducer.DEFAULT_MAX_AGE_MS + 2_000L
        ).single()
        assertTrue(state.isStale)
        assertEquals(ProviderFocusDecision.None, ProviderTripStateReducer.decideFocus(listOf(state)))
    }

    @Test
    fun outOfOrderEventsAreSortedAndLateAcceptanceDoesNotDowngradeAnActiveTrip() {
        val events = listOf(
            event(ProviderId.UBER, ProviderEventType.TRIP_STARTED, 2_000L),
            event(ProviderId.UBER, ProviderEventType.OFFER_ACCEPTED, 3_000L),
            event(ProviderId.UBER, ProviderEventType.OFFER_ACCEPTED, 1_000L)
        )
        val state = ProviderTripStateReducer.reduce(events, nowEpochMs = 4_000L).single()
        assertEquals(ProviderTripPhase.IN_PROGRESS, state.phase)
        assertEquals(ProviderEventType.TRIP_STARTED, state.event.type)
    }

    @Test
    fun aNewAcceptanceAfterCompletionStartsANewAcceptedState() {
        val state = ProviderTripStateReducer.reduce(
            listOf(
                event(ProviderId.UBER, ProviderEventType.TRIP_STARTED, 1_000L),
                event(ProviderId.UBER, ProviderEventType.TRIP_COMPLETED, 2_000L),
                event(ProviderId.UBER, ProviderEventType.OFFER_ACCEPTED, 3_000L)
            ),
            nowEpochMs = 4_000L
        ).single()
        assertEquals(ProviderTripPhase.ACCEPTED, state.phase)
    }

    private fun event(provider: ProviderId, type: ProviderEventType, time: Long) = ProviderEvent(
        eventId = "${provider.name}:$type:$time",
        provider = provider,
        adapter = AdapterIdentity("test.${provider.name.lowercase()}", "1"),
        type = type,
        sourceMethod = SourceMethod.ANDROID_ACCESSIBILITY_UI,
        occurredAtEpochMs = time,
        receivedAtEpochMs = time,
        payload = when (type) {
            ProviderEventType.OFFER, ProviderEventType.OFFER_ACCEPTED -> ProviderEventPayload.Offer()
            ProviderEventType.TRIP_STARTED, ProviderEventType.TRIP_COMPLETED, ProviderEventType.TRIP_CANCELLED -> ProviderEventPayload.Trip()
            else -> ProviderEventPayload.Observation("test", "observation")
        },
        completeness = FieldCompleteness(setOf("screen"), setOf("screen"), 1.0),
        evidence = EvidenceReference("fingerprint-$time"),
        dedupeKey = "dedupe-$provider-$type-$time"
    )
}