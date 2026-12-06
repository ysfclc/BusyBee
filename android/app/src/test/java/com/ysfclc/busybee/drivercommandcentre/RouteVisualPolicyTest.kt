package com.ysfclc.busybee.drivercommandcentre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class RouteVisualPolicyTest {
    @Test
    fun routeCasingAndActiveLineUseAReadableLayerHierarchy() {
        assertEquals(12f, RouteVisualPolicy.CASING_WIDTH_DP)
        assertEquals(5f, RouteVisualPolicy.ROUTE_WIDTH_DP)
        assertNotEquals(RouteVisualPolicy.CASING_WIDTH_DP, RouteVisualPolicy.ROUTE_WIDTH_DP)
    }

    @Test
    fun routeCasingAdaptsToDayDuskAndNightBasemaps() {
        val day = RouteVisualPolicy.casingColor(DaylightPhase.DAY)
        val dusk = RouteVisualPolicy.casingColor(DaylightPhase.DUSK)
        val night = RouteVisualPolicy.casingColor(DaylightPhase.NIGHT)
        assertNotEquals(day, dusk)
        assertNotEquals(dusk, night)
        assertNotEquals(day, night)
    }
}