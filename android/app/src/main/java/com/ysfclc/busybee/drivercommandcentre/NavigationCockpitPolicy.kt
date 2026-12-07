package com.ysfclc.busybee.drivercommandcentre

/**
 * Pure presentation decisions for the three BusyBee map modes.
 * Explore and route preview keep the workspace; active navigation prioritises
 * the road view and hides secondary workspace controls until expanded.
 */
internal object NavigationCockpitLayoutPolicy {
    fun bottomSheetHeightDp(navigating: Boolean, expanded: Boolean): Int = when {
        expanded -> 378
        navigating -> 224
        else -> 232
    }

    fun workspaceDockVisible(navigating: Boolean, expanded: Boolean): Boolean =
        !navigating || expanded

    fun exploreChromeVisible(navigating: Boolean, editingStop: Boolean): Boolean =
        !navigating || editingStop

    fun mapPlacesVisible(navigating: Boolean): Boolean = !navigating

    fun alertSummaryMaxLines(navigating: Boolean): Int = if (navigating) 1 else 3

    fun actionReportBottomMarginDp(navigating: Boolean, expanded: Boolean): Int = when {
        expanded -> 410
        navigating -> bottomSheetHeightDp(true, false) + 28
        else -> 270
    }

    fun floatingControlsBottomMarginDp(navigating: Boolean, expanded: Boolean): Int = when {
        expanded -> 168
        navigating -> bottomSheetHeightDp(true, false) + 22
        else -> 116
    }
}

internal data class NavigationTripSummary(
    val remainingDistanceMeters: Double,
    val remainingDurationMinutes: Double,
    val estimatedArrivalTimeMillis: Long
)

/**
 * Scales the route provider's original duration estimate by remaining route
 * distance. This is deliberately an estimate: OSRM route duration does not
 * include live congestion, traffic incidents or dynamically observed delays.
 */
internal object NavigationSummaryMath {
    fun calculate(
        totalDistanceMeters: Double,
        totalDurationMinutes: Double,
        progressMeters: Double,
        nowMillis: Long
    ): NavigationTripSummary? {
        if (!totalDistanceMeters.isFinite() || totalDistanceMeters <= 0.0) return null
        if (!totalDurationMinutes.isFinite() || totalDurationMinutes < 0.0) return null
        if (!progressMeters.isFinite() || nowMillis < 0L) return null

        val remaining = (totalDistanceMeters - progressMeters).coerceIn(0.0, totalDistanceMeters)
        val remainingRatio = remaining / totalDistanceMeters
        val remainingMinutes = totalDurationMinutes * remainingRatio
        if (!remainingMinutes.isFinite()) return null

        val etaDeltaMillis = (remainingMinutes * 60_000.0)
            .coerceIn(0.0, Long.MAX_VALUE.toDouble()).toLong()
        val eta = if (Long.MAX_VALUE - nowMillis < etaDeltaMillis) {
            Long.MAX_VALUE
        } else {
            nowMillis + etaDeltaMillis
        }
        return NavigationTripSummary(
            remainingDistanceMeters = remaining,
            remainingDurationMinutes = remainingMinutes,
            estimatedArrivalTimeMillis = eta
        )
    }
}
