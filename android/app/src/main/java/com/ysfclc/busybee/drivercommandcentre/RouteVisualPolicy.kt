package com.ysfclc.busybee.drivercommandcentre

/** Contrast layer that separates the active route from the basemap in each lighting style. */
internal object RouteVisualPolicy {
    const val CASING_WIDTH_DP = 12f
    const val ROUTE_WIDTH_DP = 5f

    fun casingColor(phase: DaylightPhase): Int = when (phase) {
        DaylightPhase.DAY -> 0xFF173944.toInt()
        DaylightPhase.DUSK -> 0xFFFFE8C8.toInt()
        DaylightPhase.NIGHT -> 0xFFDDF7EC.toInt()
    }
}