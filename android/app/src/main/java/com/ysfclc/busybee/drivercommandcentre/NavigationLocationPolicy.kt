package com.ysfclc.busybee.drivercommandcentre

import android.location.Location
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A provider-neutral GPS sample used to decide whether a location update is safe
 * to move the navigation marker and advance route guidance.
 */
internal data class NavigationLocationSample(
    val latitude: Double,
    val longitude: Double,
    val fixElapsedRealtimeMs: Long,
    val accuracyMeters: Double?,
    val speedMetersPerSecond: Double? = null
)

/**
 * Rejects stale, out-of-order, low-quality and physically implausible fixes.
 *
 * LocationManager can deliver GPS and network fixes through the same listener.
 * Without a shared quality gate, a newer but much less accurate network fix can
 * pull the vehicle marker away from a good GPS fix.
 */
internal object NavigationLocationPolicy {
    private const val NAVIGATION_MAX_AGE_MS = 15_000L
    private const val EXPLORE_MAX_AGE_MS = 90_000L
    private const val NAVIGATION_MAX_ACCURACY_METERS = 80.0
    private const val EXPLORE_MAX_ACCURACY_METERS = 120.0
    private const val STALE_PREVIOUS_FIX_MS = 10_000L

    fun shouldAccept(
        previous: NavigationLocationSample?,
        candidate: NavigationLocationSample,
        nowElapsedRealtimeMs: Long,
        navigationMode: Boolean
    ): Boolean {
        if (!candidate.latitude.isFinite() || candidate.latitude !in -90.0..90.0) return false
        if (!candidate.longitude.isFinite() || candidate.longitude !in -180.0..180.0) return false
        if (candidate.fixElapsedRealtimeMs <= 0L) return false

        val ageMillis = nowElapsedRealtimeMs - candidate.fixElapsedRealtimeMs
        val maxAge = if (navigationMode) NAVIGATION_MAX_AGE_MS else EXPLORE_MAX_AGE_MS
        if (ageMillis < -5_000L || ageMillis > maxAge) return false

        val accuracy = candidate.accuracyMeters
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?: return false
        val maxAccuracy = if (navigationMode) {
            NAVIGATION_MAX_ACCURACY_METERS
        } else {
            EXPLORE_MAX_ACCURACY_METERS
        }
        if (accuracy > maxAccuracy) return false

        if (previous == null) return true
        if (candidate.fixElapsedRealtimeMs < previous.fixElapsedRealtimeMs) return false

        val previousAccuracy = previous.accuracyMeters
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?: EXPLORE_MAX_ACCURACY_METERS
        val previousAgeMillis = nowElapsedRealtimeMs - previous.fixElapsedRealtimeMs
        val previousIsStale = previousAgeMillis > STALE_PREVIOUS_FIX_MS

        // Do not let a coarse network fix replace a still-fresh, high-quality GPS fix.
        // Once the last accepted fix is stale, a weaker but usable fallback may take over.
        if (!previousIsStale) {
            val acceptableAccuracy = maxOf(previousAccuracy * 2.0, previousAccuracy + 25.0)
            if (accuracy > acceptableAccuracy) return false
        }

        // Equal-time provider duplicates are ignored unless they materially improve accuracy.
        if (candidate.fixElapsedRealtimeMs == previous.fixElapsedRealtimeMs && accuracy >= previousAccuracy) {
            return false
        }

        val elapsedSeconds = ((candidate.fixElapsedRealtimeMs - previous.fixElapsedRealtimeMs) / 1_000.0)
            .coerceAtLeast(0.25)
        val distanceMeters = distanceMeters(
            previous.latitude,
            previous.longitude,
            candidate.latitude,
            candidate.longitude
        )
        val reportedSpeed = maxOf(
            previous.speedMetersPerSecond?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
            candidate.speedMetersPerSecond?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        )
        // 70 m/s is deliberately permissive for fast road travel while still rejecting jumps.
        val plausibleSpeed = maxOf(70.0, reportedSpeed)
        val accuracyAllowance = min(55.0, (previousAccuracy + accuracy) * 0.45)
        val maximumDisplacement = plausibleSpeed * elapsedSeconds + accuracyAllowance + 15.0
        if (distanceMeters > maximumDisplacement) return false

        return true
    }

    private fun distanceMeters(
        latitude1: Double,
        longitude1: Double,
        latitude2: Double,
        longitude2: Double
    ): Double {
        val earthRadiusMeters = 6_371_000.0
        val deltaLatitude = Math.toRadians(latitude2 - latitude1)
        val deltaLongitude = Math.toRadians(longitude2 - longitude1)
        val firstLatitude = Math.toRadians(latitude1)
        val secondLatitude = Math.toRadians(latitude2)
        val haversine = sin(deltaLatitude / 2.0) * sin(deltaLatitude / 2.0) +
            cos(firstLatitude) * cos(secondLatitude) *
            sin(deltaLongitude / 2.0) * sin(deltaLongitude / 2.0)
        return earthRadiusMeters * 2.0 * atan2(sqrt(haversine), sqrt(1.0 - haversine))
    }
}

internal fun Location.toNavigationLocationSample(): NavigationLocationSample =
    NavigationLocationSample(
        latitude = latitude,
        longitude = longitude,
        fixElapsedRealtimeMs = elapsedRealtimeNanos / 1_000_000L,
        accuracyMeters = if (hasAccuracy()) accuracy.toDouble() else null,
        speedMetersPerSecond = if (hasSpeed()) speed.toDouble() else null
    )
