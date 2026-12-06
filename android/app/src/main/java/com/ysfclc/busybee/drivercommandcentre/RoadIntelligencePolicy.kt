package com.ysfclc.busybee.drivercommandcentre

import org.maplibre.android.geometry.LatLng
import java.util.Locale

/**
 * Selects a small, evenly distributed set of query centres along a planned
 * route. This is a mapped-OSM corridor lookup, not a live traffic feed.
 */
internal object RoadIntelligencePolicy {
    const val MAX_ROUTE_QUERY_CENTRES = 8
    const val ROUTE_QUERY_RADIUS_METERS = 2200
    const val MAP_QUERY_RADIUS_METERS = 6500

    fun queryCentres(routePoints: List<LatLng>, fallback: LatLng): List<LatLng> {
        if (routePoints.isEmpty()) return listOf(fallback)
        if (routePoints.size <= MAX_ROUTE_QUERY_CENTRES) return routePoints.distinctBy {
            coordinateKey(it)
        }
        val cumulative = DoubleArray(routePoints.size)
        for (index in 1 until routePoints.size) {
            cumulative[index] = cumulative[index - 1] +
                RoutePlanner.distanceMeters(routePoints[index - 1], routePoints[index])
        }
        val totalDistance = cumulative.last()
        if (totalDistance <= 0.0) return listOf(routePoints.first())
        return (0 until MAX_ROUTE_QUERY_CENTRES).map { slot ->
            val target = totalDistance * slot / (MAX_ROUTE_QUERY_CENTRES - 1)
            val index = cumulative.indexOfFirst { it >= target }.let {
                if (it < 0) routePoints.lastIndex else it
            }
            routePoints[index]
        }.distinctBy { coordinateKey(it) }
    }

    fun overpassQuery(centres: List<LatLng>, radiusMeters: Int = ROUTE_QUERY_RADIUS_METERS): String {
        require(radiusMeters > 0) { "Query radius must be positive" }
        require(centres.isNotEmpty()) { "At least one road-data query centre is required" }
        val statements = centres.flatMap { point ->
            val lat = String.format(Locale.US, "%.6f", point.latitude)
            val lon = String.format(Locale.US, "%.6f", point.longitude)
            val around = "(around:$radiusMeters,$lat,$lon)"
            listOf(
                "node$around[\"highway\"=\"construction\"];",
                "way$around[\"highway\"=\"construction\"];",
                "node$around[\"construction\"];",
                "way$around[\"construction\"];",
                "node$around[\"hazard\"];",
                "way$around[\"hazard\"];"
            )
        }
        return "[out:json][timeout:25];(${statements.joinToString("")});out meta center;"
    }

    fun routeDistanceMeters(point: LatLng, routePoints: List<LatLng>): Double? =
        if (routePoints.size < 2) null else RoutePlanner.distanceToRouteMeters(point, routePoints)

    fun routeDistanceLabel(distanceMeters: Double): String {
        require(distanceMeters.isFinite() && distanceMeters >= 0.0)
        return if (distanceMeters < 1000.0) {
            "${distanceMeters.toInt()} m from planned route"
        } else {
            String.format(Locale.US, "%.1f km from planned route", distanceMeters / 1000.0)
        }
    }

    private fun coordinateKey(point: LatLng): String =
        String.format(Locale.US, "%.5f:%.5f", point.latitude, point.longitude)
}
