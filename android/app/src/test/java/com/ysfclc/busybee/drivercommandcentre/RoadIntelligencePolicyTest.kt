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

    @Test fun routeLookupSamplesAtMostEightCentresAndKeepsRouteEndpoints() {
        val points = (0..100).map { LatLng(50.0 + it * 0.001, 19.0 + it * 0.001) }
        val centres = RoadIntelligencePolicy.queryCentres(points, LatLng(0.0, 0.0))
        assertEquals(8, centres.size)
        assertEquals(points.first(), centres.first())
        assertEquals(points.last(), centres.last())
    }

    @Test fun routeSamplingUsesDistanceRatherThanUnevenGeometryVertexDensity() {
        val points = (0..100).map { index ->
            if (index <= 90) LatLng(50.0 + index * 0.00001, 19.0)
            else LatLng(50.0009 + (index - 90) * 0.01, 19.0)
        }
        val centres = RoadIntelligencePolicy.queryCentres(points, LatLng(0.0, 0.0))
        assertEquals(8, centres.size)
        assertTrue(centres[1].latitude > points[90].latitude)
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
        assertTrue(query.contains("node(around:2200,50.061400,19.936600)[\"highway\"=\"construction\"]"))
        assertTrue(query.contains("way(around:1200,50.061400,19.936600)[\"hazard\"]"))
        assertTrue(query.endsWith("out meta center;"))
    }

    @Test fun mapCentreLookupRetainsItsOriginalWiderCoverageRadius() {
        val query = RoadIntelligencePolicy.overpassQuery(
            listOf(LatLng(50.0614, 19.9366)),
            RoadIntelligencePolicy.MAP_QUERY_RADIUS_METERS
        )
        assertTrue(query.contains("around:6500,50.061400,19.936600"))
    }

    @Test fun routeDistanceLabelUsesMetresThenKilometres() {
        assertEquals("850 m from planned route", RoadIntelligencePolicy.routeDistanceLabel(850.0))
        assertEquals("1.2 km from planned route", RoadIntelligencePolicy.routeDistanceLabel(1200.0))
        assertFalse(RoadIntelligencePolicy.routeDistanceLabel(1200.0).contains("live"))
    }
}
