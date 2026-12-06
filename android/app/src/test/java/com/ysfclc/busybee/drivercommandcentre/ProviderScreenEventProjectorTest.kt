package com.ysfclc.busybee.drivercommandcentre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderScreenEventProjectorTest {
    @Test
    fun scopedOfferBecomesAnUnrankedProviderEventWithExplicitMissingFields() {
        val parsed = screen(
            type = "OFFER",
            text = "New trip request\nPickup: Main Square\nDestination: Kazimierz\n25 PLN\n4.2 km\n12 min",
            amount = 25.0,
            distance = 4.2,
            duration = 12.0,
            pickup = "Main Square",
            dropoff = "Kazimierz"
        )

        val event = ProviderScreenEventProjector.project(parsed, 41L, "com.ubercab.driver", 9000L)

        assertNotNullEvent(event)
        assertEquals(ProviderId.UBER, event!!.provider)
        assertEquals(ProviderEventType.OFFER, event.type)
        assertEquals(SourceMethod.ANDROID_ACCESSIBILITY_UI, event.sourceMethod)
        assertEquals(ProviderEventPayload.Offer("Main Square", "Kazimierz", Money(25.0, "PLN"), null, null, null, 12.0), event.payload)
        assertTrue(event.completeness.presentFields.containsAll(setOf("pickup", "destination", "fare", "durationMinutes")))
        assertTrue(event.completeness.missingFields.containsAll(setOf("pickupDistanceKm", "tripDistanceKm")))
        assertTrue(event.evidence.redacted)
        assertEquals("driver-screen:41", event.evidence.reference)
        assertEquals(64, event.evidence.fingerprint.length)
        assertEquals(9000L, event.receivedAtEpochMs)
    }

    @Test
    fun acceptedActiveCompletedAndCancelledStatesRequireExplicitLifecyclePhrases() {
        assertEquals(ProviderEventType.OFFER_ACCEPTED, project("TRIP", "Ride accepted")!!.type)
        assertEquals(ProviderEventType.TRIP_STARTED, project("TRIP", "Trip in progress")!!.type)
        assertEquals(ProviderEventType.TRIP_COMPLETED, project("TRIP", "Trip completed")!!.type)
        assertEquals(ProviderEventType.TRIP_CANCELLED, project("TRIP", "Trip cancelled")!!.type)
    }

    @Test
    fun ambiguousTripAndEarningsScreensRemainObservations() {
        val trip = project("TRIP", "Trip details\nPickup: Main Square")!!
        val earnings = project("EARNINGS", "Weekly earnings\n120 PLN")!!
        assertEquals(ProviderEventType.SOURCE_OBSERVATION, trip.type)
        assertEquals(ProviderEventType.SOURCE_OBSERVATION, earnings.type)
        assertTrue((trip.payload as ProviderEventPayload.Observation).detail!!.contains("no additional lifecycle"))
    }

    @Test
    fun acceptButtonIsNotMistakenForAnAcceptedRide() {
        assertEquals(ProviderEventType.OFFER, project("OFFER", "New trip request\nAccept\n25 PLN")!!.type)
    }

    @Test
    fun tripDistanceIsOnlyTakenFromItsOwnExplicitLabel() {
        val parsed = screen(
            type = "TRIP",
            text = "Pickup distance: 1.2 km\nTrip distance: 5.2 km\nTrip in progress",
            distance = 1.2
        )
        val event = ProviderScreenEventProjector.project(parsed, 51L, "com.ubercab.driver", 9000L)!!
        assertEquals(ProviderEventType.TRIP_STARTED, event.type)
        assertEquals(5.2, (event.payload as ProviderEventPayload.Trip).distanceKm!!, 0.0001)
    }

    @Test
    fun repeatedIdenticalScreensShareAProviderDedupeKeyWithinTheCaptureWindow() {
        val first = screen("OFFER", "New trip request\\n25 PLN").copy(capturedAt = 8_000L)
        val repeated = first.copy(capturedAt = 35_000L)
        val later = first.copy(capturedAt = 125_000L)
        val firstEvent = ProviderScreenEventProjector.project(first, 1L, "com.ubercab.driver", 9000L)!!
        val repeatedEvent = ProviderScreenEventProjector.project(repeated, 2L, "com.ubercab.driver", 36000L)!!
        val laterEvent = ProviderScreenEventProjector.project(later, 3L, "com.ubercab.driver", 126000L)!!

        assertEquals(firstEvent.dedupeKey, repeatedEvent.dedupeKey)
        assertNotEquals(firstEvent.dedupeKey, laterEvent.dedupeKey)
        assertNotEquals(firstEvent.eventId, repeatedEvent.eventId)
    }

    @Test
    fun wholeDisplayOcrUnknownPackagesAndPlatformMismatchesAreRejected() {
        val legacy = screen("OFFER", "New trip request", source = "MEDIA_PROJECTION_OCR")
        assertNull(ProviderScreenEventProjector.project(legacy, 1L, "com.ubercab.driver"))
        assertNull(ProviderScreenEventProjector.project(screen("OFFER", "New trip request"), 1L, "com.example.unknown"))
        assertNull(ProviderScreenEventProjector.project(screen("OFFER", "New trip request", platform = "Bolt"), 1L, "com.ubercab.driver"))
        assertNull(ProviderScreenEventProjector.project(screen("OFFER", "New trip request"), -1L, "com.ubercab.driver"))
    }

    private fun project(type: String, text: String): ProviderEvent? =
        ProviderScreenEventProjector.project(screen(type, text), 77L, "com.ubercab.driver", 9000L)

    private fun screen(
        type: String,
        text: String,
        amount: Double? = null,
        distance: Double? = null,
        duration: Double? = null,
        source: String = "ACCESSIBILITY_UI",
        platform: String = "Uber",
        pickup: String? = null,
        dropoff: String? = null
    ) = ParsedDriverScreen(
        platform = platform,
        screenType = type,
        capturedAt = 8000L,
        visibleText = text,
        detectedAmount = amount,
        distanceKm = distance,
        durationMinutes = duration,
        sourceType = source,
        pickup = pickup,
        dropoff = dropoff,
        parseConfidence = 0.82
    )

    private fun assertNotNullEvent(event: ProviderEvent?) {
        assertTrue("Expected a source-scoped provider event", event != null)
    }
}