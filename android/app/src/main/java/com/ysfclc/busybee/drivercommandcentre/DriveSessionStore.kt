package com.ysfclc.busybee.drivercommandcentre

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.geometry.LatLng

/**
 * A planned route is durable local driver state, not an ephemeral MapView detail.
 * An interrupted navigation is restored as a resumable route preview; guidance is
 * never silently resumed after Android recreates the process.
 */
enum class DriveSessionPhase { ROUTE_PREVIEW, NAVIGATING, INTERRUPTED, ARRIVED }

data class DriveSessionSnapshot(
    val phase: DriveSessionPhase,
    val route: RoutePlan,
    val origin: LatLng,
    val progressMeters: Double = 0.0,
    val updatedAtMillis: Long
) {
    init {
        require(progressMeters.isFinite() && progressMeters >= 0.0)
        require(updatedAtMillis >= 0L)
    }
}

class DriveSessionStore(
    context: Context,
    private val now: () -> Long = System::currentTimeMillis
) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    @Synchronized
    fun saveRoute(route: RoutePlan, origin: LatLng) {
        require(DriveSessionCodec.validCoordinate(origin))
        require(route.destinationName.isNotBlank())
        persist(DriveSessionSnapshot(DriveSessionPhase.ROUTE_PREVIEW, route, origin, 0.0, now()))
    }

    /**
     * A process-restored NAVIGATING state is deliberately downgraded to INTERRUPTED.
     * The driver must explicitly resume after checking the current GPS fix.
     */
    @Synchronized
    fun load(): DriveSessionSnapshot? {
        val raw = preferences.getString(KEY, null) ?: return null
        val decoded = DriveSessionCodec.decode(raw) ?: return null
        val phase = preferences.getString(PHASE_KEY, decoded.phase.name)
            ?.let { runCatching { DriveSessionPhase.valueOf(it) }.getOrNull() } ?: decoded.phase
        val progress = preferences.getString(PROGRESS_KEY, null)?.toDoubleOrNull()
            ?.takeIf { it.isFinite() && it >= 0.0 } ?: decoded.progressMeters
        val updatedAt = preferences.getLong(UPDATED_AT_KEY, decoded.updatedAtMillis)
        val current = decoded.copy(phase = phase, progressMeters = progress, updatedAtMillis = updatedAt)
        if (current.phase == DriveSessionPhase.NAVIGATING) {
            return current.copy(phase = DriveSessionPhase.INTERRUPTED, updatedAtMillis = now())
                .also(::persistMetadata)
        }
        return current
    }

    @Synchronized
    fun markNavigating(progressMeters: Double) = update(DriveSessionPhase.NAVIGATING, progressMeters)

    @Synchronized
    fun updateProgress(progressMeters: Double) = update(null, progressMeters)

    @Synchronized
    fun markRoutePreview() = update(DriveSessionPhase.ROUTE_PREVIEW, null)

    @Synchronized
    fun markArrived() {
        val current = readRaw() ?: return
        persistMetadata(current.copy(
            phase = DriveSessionPhase.ARRIVED,
            progressMeters = (current.route.distanceKm * 1000.0).coerceAtLeast(current.progressMeters),
            updatedAtMillis = now()
        ))
    }

    @Synchronized
    fun clear() {
        preferences.edit().remove(KEY).remove(PHASE_KEY).remove(PROGRESS_KEY).remove(UPDATED_AT_KEY).apply()
    }

    private fun update(phase: DriveSessionPhase?, progressMeters: Double?) {
        val current = readRaw() ?: return
        val progress = progressMeters ?: current.progressMeters
        require(progress.isFinite() && progress >= 0.0)
        persistMetadata(current.copy(
            phase = phase ?: current.phase,
            progressMeters = progress.coerceAtMost((current.route.distanceKm * 1000.0).coerceAtLeast(0.0)),
            updatedAtMillis = now()
        ))
    }

    private fun readRaw(): DriveSessionSnapshot? {
        val decoded = preferences.getString(KEY, null)?.let(DriveSessionCodec::decode) ?: return null
        val phase = preferences.getString(PHASE_KEY, decoded.phase.name)
            ?.let { runCatching { DriveSessionPhase.valueOf(it) }.getOrNull() } ?: decoded.phase
        val maxProgress = (decoded.route.distanceKm * 1000.0).coerceAtLeast(0.0)
        val progress = (preferences.getString(PROGRESS_KEY, null)?.toDoubleOrNull()
            ?.takeIf { it.isFinite() && it >= 0.0 } ?: decoded.progressMeters).coerceAtMost(maxProgress)
        return decoded.copy(
            phase = phase,
            progressMeters = progress,
            updatedAtMillis = preferences.getLong(UPDATED_AT_KEY, decoded.updatedAtMillis)
        )
    }

    private fun persist(snapshot: DriveSessionSnapshot) {
        preferences.edit().putString(KEY, DriveSessionCodec.encode(snapshot)).apply()
        persistMetadata(snapshot)
    }

    private fun persistMetadata(snapshot: DriveSessionSnapshot) {
        preferences.edit()
            .putString(PHASE_KEY, snapshot.phase.name)
            .putString(PROGRESS_KEY, snapshot.progressMeters.toString())
            .putLong(UPDATED_AT_KEY, snapshot.updatedAtMillis)
            .apply()
    }

    companion object {
        internal const val PREFERENCES = "busybee_drive_session"
        private const val KEY = "active_drive_v1"
        private const val PHASE_KEY = "active_drive_phase"
        private const val PROGRESS_KEY = "active_drive_progress_m"
        private const val UPDATED_AT_KEY = "active_drive_updated_at"
    }
}

internal object DriveSessionCodec {
    private const val VERSION = 1
    private const val MAX_ROUTE_POINTS = 30_000
    private const val MAX_ROUTE_STEPS = 2_000
    private const val MAX_STOPS = 6

    fun encode(snapshot: DriveSessionSnapshot): String {
        val route = snapshot.route
        require(route.points.size in 2..MAX_ROUTE_POINTS)
        require(route.steps.size <= MAX_ROUTE_STEPS)
        require(route.intermediateStops.size <= MAX_STOPS)
        val points = JSONArray().apply {
            route.points.forEach { point ->
                require(validCoordinate(point))
                put(JSONArray().put(point.latitude).put(point.longitude))
            }
        }
        val steps = JSONArray().apply {
            route.steps.forEach { step ->
                require(validCoordinate(step.maneuverPoint))
                put(JSONObject()
                    .put("instruction", step.instruction)
                    .put("type", step.type)
                    .put("modifier", step.modifier)
                    .put("roadName", step.roadName)
                    .put("distanceMeters", step.distanceMeters)
                    .put("durationSeconds", step.durationSeconds)
                    .put("maneuverLat", step.maneuverPoint.latitude)
                    .put("maneuverLon", step.maneuverPoint.longitude)
                    .put("distanceAlongRouteMeters", step.distanceAlongRouteMeters))
            }
        }
        val stops = JSONArray().apply {
            route.intermediateStops.forEach { stop ->
                require(stop.displayName.isNotBlank() && validCoordinate(stop.location))
                put(JSONObject()
                    .put("name", stop.displayName)
                    .put("lat", stop.location.latitude)
                    .put("lon", stop.location.longitude))
            }
        }
        return JSONObject()
            .put("version", VERSION)
            .put("phase", snapshot.phase.name)
            .put("originLat", snapshot.origin.latitude)
            .put("originLon", snapshot.origin.longitude)
            .put("progressMeters", snapshot.progressMeters)
            .put("updatedAtMillis", snapshot.updatedAtMillis)
            .put("route", JSONObject()
                .put("destinationName", route.destinationName)
                .put("destinationLat", route.destination.latitude)
                .put("destinationLon", route.destination.longitude)
                .put("distanceKm", route.distanceKm)
                .put("durationMinutes", route.durationMinutes)
                .put("points", points)
                .put("steps", steps)
                .put("stops", stops))
            .toString()
    }

    fun decode(raw: String): DriveSessionSnapshot? = runCatching {
        val root = JSONObject(raw)
        require(root.optInt("version", -1) == VERSION)
        val phase = DriveSessionPhase.valueOf(root.getString("phase"))
        val origin = LatLng(root.getDouble("originLat"), root.getDouble("originLon"))
        require(validCoordinate(origin))
        val progress = root.getDouble("progressMeters")
        val updatedAt = root.getLong("updatedAtMillis")
        require(progress.isFinite() && progress >= 0.0 && updatedAt >= 0L)

        val routeJson = root.getJSONObject("route")
        val destination = LatLng(routeJson.getDouble("destinationLat"), routeJson.getDouble("destinationLon"))
        require(validCoordinate(destination))
        val pointsJson = routeJson.getJSONArray("points")
        require(pointsJson.length() in 2..MAX_ROUTE_POINTS)
        val points = (0 until pointsJson.length()).map { index ->
            val pair = pointsJson.getJSONArray(index)
            LatLng(pair.getDouble(0), pair.getDouble(1)).also { require(validCoordinate(it)) }
        }
        val stepsJson = routeJson.getJSONArray("steps")
        require(stepsJson.length() <= MAX_ROUTE_STEPS)
        val steps = (0 until stepsJson.length()).map { index ->
            val item = stepsJson.getJSONObject(index)
            val maneuver = LatLng(item.getDouble("maneuverLat"), item.getDouble("maneuverLon"))
            require(validCoordinate(maneuver))
            RouteStep(
                instruction = item.optString("instruction"),
                type = item.optString("type"),
                modifier = item.optString("modifier"),
                roadName = item.optString("roadName"),
                distanceMeters = item.getDouble("distanceMeters"),
                durationSeconds = item.getDouble("durationSeconds"),
                maneuverPoint = maneuver,
                distanceAlongRouteMeters = item.getDouble("distanceAlongRouteMeters")
            ).also {
                require(it.distanceMeters.isFinite() && it.distanceMeters >= 0.0)
                require(it.durationSeconds.isFinite() && it.durationSeconds >= 0.0)
                require(it.distanceAlongRouteMeters.isFinite() && it.distanceAlongRouteMeters >= 0.0)
            }
        }
        val stopsJson = routeJson.getJSONArray("stops")
        require(stopsJson.length() <= MAX_STOPS)
        val stops = (0 until stopsJson.length()).map { index ->
            val item = stopsJson.getJSONObject(index)
            val point = LatLng(item.getDouble("lat"), item.getDouble("lon"))
            val name = item.getString("name")
            require(name.isNotBlank() && validCoordinate(point))
            DestinationCandidate(name, point)
        }
        val distanceKm = routeJson.getDouble("distanceKm")
        val durationMinutes = routeJson.getDouble("durationMinutes")
        require(distanceKm.isFinite() && distanceKm >= 0.0)
        require(durationMinutes.isFinite() && durationMinutes >= 0.0)
        val name = routeJson.getString("destinationName")
        require(name.isNotBlank())
        DriveSessionSnapshot(
            phase = phase,
            route = RoutePlan(name, destination, points, distanceKm, durationMinutes, steps, stops),
            origin = origin,
            progressMeters = progress,
            updatedAtMillis = updatedAt
        )
    }.getOrNull()

    fun validCoordinate(point: LatLng): Boolean =
        point.latitude.isFinite() && point.latitude in -90.0..90.0 &&
            point.longitude.isFinite() && point.longitude in -180.0..180.0
}