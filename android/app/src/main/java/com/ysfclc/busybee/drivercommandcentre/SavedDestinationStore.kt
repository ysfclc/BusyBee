package com.ysfclc.busybee.drivercommandcentre

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.geometry.LatLng

/**
 * Small local-only store for places the driver chooses to keep.
 * Saved destinations never leave the device and are not provider ride stops.
 */
class SavedDestinationStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("busybee_saved_destinations", Context.MODE_PRIVATE)

    fun all(): List<DestinationCandidate> =
        SavedDestinationCodec.decode(preferences.getString(KEY, "[]").orEmpty())

    @Synchronized
    fun save(candidate: DestinationCandidate): Boolean {
        if (candidate.displayName.isBlank() ||
            !candidate.location.latitude.isFinite() || !candidate.location.longitude.isFinite() ||
            candidate.location.latitude !in -90.0..90.0 || candidate.location.longitude !in -180.0..180.0
        ) return false
        val current = all()
        if (current.any {
                RoutePlanner.distanceMeters(it.location, candidate.location) < 35.0
            }
        ) return false
        preferences.edit().putString(KEY, SavedDestinationCodec.encode((current + candidate).takeLast(MAX_SAVED))).apply()
        return true
    }

    fun remove(candidate: DestinationCandidate) {
        val remaining = all().filterNot {
            RoutePlanner.distanceMeters(it.location, candidate.location) < 35.0
        }
        preferences.edit().putString(KEY, SavedDestinationCodec.encode(remaining)).apply()
    }

    companion object {
        private const val KEY = "places_v1"
        private const val MAX_SAVED = 20
    }
}

internal object SavedDestinationCodec {
    fun encode(destinations: List<DestinationCandidate>): String {
        val array = JSONArray()
        destinations.takeLast(20).forEach { place ->
            array.put(JSONObject()
                .put("name", place.displayName)
                .put("lat", place.location.latitude)
                .put("lon", place.location.longitude))
        }
        return array.toString()
    }

    fun decode(raw: String): List<DestinationCandidate> {
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<DestinationCandidate>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val name = item.optString("name").trim()
            val lat = item.optDouble("lat", Double.NaN)
            val lon = item.optDouble("lon", Double.NaN)
            if (name.isBlank() || !lat.isFinite() || !lon.isFinite() ||
                lat !in -90.0..90.0 || lon !in -180.0..180.0
            ) continue
            out.add(DestinationCandidate(name, LatLng(lat, lon)))
        }
        return out.distinctBy { "%.5f:%.5f".format(java.util.Locale.US, it.location.latitude, it.location.longitude) }
            .takeLast(20)
    }
}
