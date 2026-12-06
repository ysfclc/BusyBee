package com.ysfclc.busybee.drivercommandcentre

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationLocationPolicyTest {
    private val now = 1_800_000L

    private fun fix(
        latitude: Double = 50.0647,
        longitude: Double = 19.9450,
        secondsAgo: Long = 1L,
        accuracy: Double = 5.0,
        speed: Double? = 0.0
    ) = NavigationLocationSample(
        latitude = latitude,
        longitude = longitude,
        fixElapsedRealtimeMs = now - secondsAgo * 1_000L,
        accuracyMeters = accuracy,
        speedMetersPerSecond = speed
    )

    @Test
    fun acceptsFreshAccurateFirstNavigationFix() {
        assertTrue(
            NavigationLocationPolicy.shouldAccept(
                previous = null,
                candidate = fix(secondsAgo = 1L, accuracy = 8.0),
                nowElapsedRealtimeMs = now,
                navigationMode = true
            )
        )
    }

    @Test
    fun rejectsStaleNavigationFix() {
        assertFalse(
            NavigationLocationPolicy.shouldAccept(
                previous = null,
                candidate = fix(secondsAgo = 16L),
                nowElapsedRealtimeMs = now,
                navigationMode = true
            )
        )
    }

    @Test
    fun rejectsCoarseNetworkFixWhileAccurateFixIsStillFresh() {
        val previous = fix(secondsAgo = 2L, accuracy = 5.0)
        val coarse = fix(secondsAgo = 1L, latitude = 50.0650, accuracy = 55.0)

        assertFalse(
            NavigationLocationPolicy.shouldAccept(
                previous, coarse, now, navigationMode = true
            )
        )
    }

    @Test
    fun acceptsMeaningfullyBetterFixFromAnotherProvider() {
        val previous = fix(secondsAgo = 2L, accuracy = 55.0)
        val better = fix(secondsAgo = 1L, latitude = 50.06472, accuracy = 8.0)

        assertTrue(
            NavigationLocationPolicy.shouldAccept(
                previous, better, now, navigationMode = true
            )
        )
    }

    @Test
    fun rejectsOutOfOrderFixEvenWhenItsAccuracyIsBetter() {
        val previous = fix(secondsAgo = 1L, accuracy = 25.0)
        val older = fix(secondsAgo = 3L, accuracy = 4.0)

        assertFalse(
            NavigationLocationPolicy.shouldAccept(
                previous, older, now, navigationMode = true
            )
        )
    }

    @Test
    fun rejectsPhysicallyImplausiblePositionJump() {
        val previous = fix(secondsAgo = 2L, accuracy = 4.0)
        val jump = fix(
            secondsAgo = 1L,
            latitude = 50.0660,
            accuracy = 4.0,
            speed = 0.0
        )

        assertFalse(
            NavigationLocationPolicy.shouldAccept(
                previous, jump, now, navigationMode = true
            )
        )
    }

    @Test
    fun allowsRealisticHighwayMovementBetweenFreshFixes() {
        val previous = fix(secondsAgo = 2L, accuracy = 8.0, speed = 32.0)
        // Approximately 33 metres north in one second (about 119 km/h).
        val next = fix(
            secondsAgo = 1L,
            latitude = 50.0650,
            accuracy = 8.0,
            speed = 33.0
        )

        assertTrue(
            NavigationLocationPolicy.shouldAccept(
                previous, next, now, navigationMode = true
            )
        )
    }

    @Test
    fun permitsUsableFallbackAfterPreviousFixBecomesStale() {
        val previous = fix(secondsAgo = 12L, accuracy = 5.0)
        val fallback = fix(
            secondsAgo = 1L,
            latitude = 50.0648,
            accuracy = 50.0
        )

        assertTrue(
            NavigationLocationPolicy.shouldAccept(
                previous, fallback, now, navigationMode = true
            )
        )
    }

    @Test
    fun exploreModeAllowsOlderCachedFixButStillRejectsVeryOldFix() {
        assertTrue(
            NavigationLocationPolicy.shouldAccept(
                null, fix(secondsAgo = 60L, accuracy = 80.0), now, navigationMode = false
            )
        )
        assertFalse(
            NavigationLocationPolicy.shouldAccept(
                null, fix(secondsAgo = 91L, accuracy = 80.0), now, navigationMode = false
            )
        )
    }
}
