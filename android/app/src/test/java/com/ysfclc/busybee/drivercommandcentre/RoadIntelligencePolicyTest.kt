package com.ysfclc.busybee.drivercommandcentre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.android.geometry.LatLng

class RoadIntelligencePolicyTest {
    @Test fun noActiveRouteUsesOnlyTheMapCentre() {
        val centre = LatLng(50.0614, 19.9366)
        assertEquals(listOf(centre), RoadIntelligencePolicy.queryCentres(emptyList(), centre))
    }

    @Test fun routeLookupSamplesAtMostFiveCentresAndKeepsRouteEndpoints() {
        val points = (0..100).map { LatLng(50.0 + it * 0.001, 19.0 + it * 0.001) }
        val centres = RoadIntelligencePolicy.queryCentres(points, LatLng(0.0, 0.0))
        assertEquals(5, centres.size)
        assertEquals(points.first(), centres.first())
        assertEquals(points.last(), centres.last())
    }

    @Test fun shortRouteKeepsItsDistinctRoutePoints() {
        val points = listOf(
            LatLng(50.0, 19.0),
            LatLng(50.01, 19.01),
            LatLng(50.02, 19.02)
        )
        assertEquals(points, RoadIntelligencePolicy.queryCentres(points, LatLng(0.0, 0.0)))
    }

    @Test fun overpassQueryLooksForConstructionAndHazardsAroundEachCentre() {
        val query = RoadIntelligencePolicy.overpassQuery(listOf(LatLng(50.0614, 19.9366)))
        assertTrue(query.contains("node(around:1200,50.061400,19.936600)[\"highway\"=\"construction\"]"))
        assertTrue(query.contains("way(around:1200,50.061400,19.936600)[\"hazard\"]"))
        assertTrue(query.endsWith("out meta center tags;"))
    }

    @Test fun routeDistanceLabelUsesMetresThenKilometres() {
        assertEquals("850 m from planned route", RoadIntelligencePolicy.routeDistanceLabel(850.0))
        assertEquals("1.2 km from planned route", RoadIntelligencePolicy.routeDistanceLabel(1200.0))
        assertFalse(RoadIntelligencePolicy.routeDistanceLabel(1200.0).contains("live"))
    }
}
