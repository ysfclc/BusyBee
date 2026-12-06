package com.ysfclc.busybee.drivercommandcentre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class NavigationAlertClassifierTest {
    @Test
    fun classifiesWazePoliceAheadAsAReportWithoutInventingLocation() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            val signal = NavigationAlertClassifier.classify(
                sourceLabel = "Waze",
                title = "Police reported ahead",
                body = "Police reported on your route",
                observedAt = 10_000L
            )
            assertNotNull(signal)
            assertEquals(NavigationAlertKind.POLICE_REPORTED, signal!!.kind)
            assertTrue(signal.aheadHint)
            assertTrue(signal.headline.contains("according to Waze"))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun classifiesGoogleMapsCrashAndRoadClosureSignals() {
        val crash = NavigationAlertClassifier.classify("Google Maps", "Crash ahead", "", 10L)
        val closure = NavigationAlertClassifier.classify("Google Maps", "", "Road closed ahead", 11L)
        assertEquals(NavigationAlertKind.CRASH_REPORTED, crash?.kind)
        assertEquals(NavigationAlertKind.ROAD_CLOSURE_REPORTED, closure?.kind)
    }

    @Test
    fun ignoresUnselectedOrUnrelatedNotificationSources() {
        assertNull(NavigationAlertClassifier.classify("WhatsApp", "Police ahead", "", 10L))
        assertNull(NavigationAlertClassifier.classify("Waze", "Navigation started", "Drive safely", 10L))
        assertNull(NavigationAlertClassifier.classify("Waze", "Police station nearby", "", 10L))
        assertNull(NavigationAlertClassifier.classify("Google Maps", "", "", 10L))
    }

    @Test
    fun recognisesPolishRoadReportsAndKeepsTheAheadHint() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pl-PL"))
            val police = NavigationAlertClassifier.classify(
                "Waze", "Policja zgłoszona przed tobą", "", 100L
            )
            val camera = NavigationAlertClassifier.classify(
                "Waze", "", "Fotoradar przed nami", 101L
            )
            val crash = NavigationAlertClassifier.classify(
                "Mapy Google", "Wypadek na drodze", "", 102L
            )
            assertEquals(NavigationAlertKind.POLICE_REPORTED, police?.kind)
            assertTrue(police?.aheadHint == true)
            assertTrue(police?.headline?.contains("Policja zgłoszona") == true)
            assertEquals(NavigationAlertKind.SPEED_CAMERA_REPORTED, camera?.kind)
            assertEquals(NavigationAlertKind.CRASH_REPORTED, crash?.kind)
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun freshnessExpiresOldAndFutureSignals() {
        val signal = NavigationAlertClassifier.classify("Waze", "Police ahead", "", 1_000L)!!
        assertTrue(NavigationAlertClassifier.isFresh(signal, 2_000L))
        assertFalse(NavigationAlertClassifier.isFresh(signal, 1_000L + 16 * 60 * 1000L))
        assertFalse(NavigationAlertClassifier.isFresh(signal, 999L))
    }
}
