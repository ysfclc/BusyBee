package com.ysfclc.busybee.drivercommandcentre
import java.util.Locale
[object Promise]
internal object NavigationPromptPolicy {
    fun turnGlyph(modifier: String?): String {
        val value = modifier.orEmpty().trim().lowercase(Locale.ROOT)
        return when {
            "roundabout" in value -> "⟳"
            "uturn" in value || "u-turn" in value -> "↶"
            "sharp left" in value -> "↶"
            "sharp right" in value -> "↷"
            "slight left" in value -> "↖"
            "slight right" in value -> "↗"
            "left" in value -> "↰"
            "right" in value -> "↱"
            else -> "↑"
        }
    }
    fun distanceLabel(distanceMeters: Double): String {
        require(distanceMeters.isFinite() && distanceMeters >= 0.0)
        return when {
            distanceMeters <= 20.0 -> "NOW"
            distanceMeters < 1000.0 -> "IN ${kotlin.math.round(distanceMeters).toInt()} M"
            else -> "IN ${String.format(Locale.US, "%.1f", distanceMeters / 1000.0)} KM"
        }
    }
}