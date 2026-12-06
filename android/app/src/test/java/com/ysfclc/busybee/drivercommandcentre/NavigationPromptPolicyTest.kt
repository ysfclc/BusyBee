package com.ysfclc.busybee.drivercommandcentre

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationPromptPolicyTest {
    @Test
    fun turnModifiersMapToDistinctReadableArrows() {
        assertEquals("↰", NavigationPromptPolicy.turnGlyph("left"))
        assertEquals("↱", NavigationPromptPolicy.turnGlyph("right"))
        assertEquals("↖", NavigationPromptPolicy.turnGlyph("slight left"))
        assertEquals("↗", NavigationPromptPolicy.turnGlyph("slight right"))
        assertEquals("↶", NavigationPromptPolicy.turnGlyph("uturn"))
        assertEquals("⟳", NavigationPromptPolicy.turnGlyph("roundabout"))
        assertEquals("↑", NavigationPromptPolicy.turnGlyph("straight"))
    }

    @Test
    fun distanceLabelsUseDriverFriendlyUnitsAndNowThreshold() {
        assertEquals("NOW", NavigationPromptPolicy.distanceLabel(15.0))
        assertEquals("IN 150 M", NavigationPromptPolicy.distanceLabel(149.6))
        assertEquals("IN 1.3 KM", NavigationPromptPolicy.distanceLabel(1250.0))
    }
}