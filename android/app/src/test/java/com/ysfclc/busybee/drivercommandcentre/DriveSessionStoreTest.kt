package com.ysfclc.busybee.drivercommandcentre

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.geometry.LatLng
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DriveSessionStoreTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val preferences get() = context.getSharedPreferences(DriveSessionStore.PREFERENCES, 0)

    @Before
    fun setUp() { preferences.edit().clear().commit() }

    @After
    fun tearDown() { preferences.edit().clear().commit() }

    @Test
    fun routePreviewRoundTripsGeometryStepsAndOrderedStops() {
        val route = sampleRoute()
        val origin = LatLng(50.0614, 19.9366)
        val store = DriveSessionStore(context) { 1234L }

        store.saveRoute(route, origin)
        val restored = store.load()

        assertNotNull(restored)
        assertEquals(DriveSessionPhase.ROUTE_PREVIEW, restored!!.phase)
        assertEquals(route.destinationName, restored.route.destinationName)
        assertEquals(route.destination, restored.route.destination)
        assertEquals(route.points, restored.route.points)
        assertEquals(route.steps, restored.route.steps)
        assertEquals(route.intermediateStops, restored.route.intermediateStops)
        assertEquals(origin, restored.origin)
        assertEquals(1234L, restored.updatedAtMillis)
    }

    @Test
    fun processRestorationDemotesNavigationToExplicitlyResumableInterruptedState() {
        val store = DriveSessionStore(context) { 2000L }
        store.saveRoute(sampleRoute(), LatLng(50.0, 19.0))
        store.markNavigating(450.0)

        val restored = store.load()

        assertNotNull(restored)
        assertEquals(DriveSessionPhase.INTERRUPTED, restored!!.phase)
        assertEquals(450.0, restored.progressMeters, 0.0001)
        assertEquals(sampleRoute().points, restored.route.points)
        assertEquals(sampleRoute().steps, restored.route.steps)
        assertEquals(DriveSessionPhase.INTERRUPTED, store.load()!!.phase)
    }

    @Test
    fun stoppingKeepsRoutePreviewAndArrivalIsASeparateTerminalPhase() {
        val store = DriveSessionStore(context) { 3000L }
        store.saveRoute(sampleRoute(), LatLng(50.0, 19.0))
        store.markNavigating(900.0)
        store.markRoutePreview()
        assertEquals(DriveSessionPhase.ROUTE_PREVIEW, store.load()!!.phase)

        store.markArrived()
        val arrived = store.load()!!
        assertEquals(DriveSessionPhase.ARRIVED, arrived.phase)
        assertTrue(arrived.progressMeters >= arrived.route.distanceKm * 1000.0)
    }

    @Test
    fun malformedOrUnsupportedSessionDoesNotBecomeAUsableRoute() {
        preferences.edit().putString("active_drive_v1", "not-json").commit()
        assertNull(DriveSessionStore(context).load())

        preferences.edit().putString("active_drive_v1", "{\"version\":99}").commit()
        assertNull(DriveSessionStore(context).load())
    }

    @Test
    fun restoredProgressIsBoundedByRouteLength() {
        val store = DriveSessionStore(context) { 4000L }
        store.saveRoute(sampleRoute(), LatLng(50.0, 19.0))
        preferences.edit().putString("active_drive_progress_m", "9999999").commit()

        val restored = store.load()!!
        assertEquals(sampleRoute().distanceKm * 1000.0, restored.progressMeters, 0.0001)
    }

    @Test
    fun clearRemovesPersistedDriveSession() {
        val store = DriveSessionStore(context)
        store.saveRoute(sampleRoute(), LatLng(50.0, 19.0))
        store.clear()
        assertNull(store.load())
        assertFalse(preferences.contains("active_drive_v1"))
    }

    private fun sampleRoute() = RoutePlan(
        destinationName = "Kraków Main Station, Poland",
        destination = LatLng(50.0672, 19.9470),
        points = listOf(LatLng(50.0614, 19.9366), LatLng(50.0640, 19.9410), LatLng(50.0672, 19.9470)),
        distanceKm = 1.8,
        durationMinutes = 7.0,
        steps = listOf(
            RouteStep(
                instruction = "Turn right onto Pawia",
                type = "turn",
                modifier = "right",
                roadName = "Pawia",
                distanceMeters = 120.0,
                durationSeconds = 25.0,
                maneuverPoint = LatLng(50.0640, 19.9410),
                distanceAlongRouteMeters = 800.0
            )
        ),
        intermediateStops = listOf(DestinationCandidate("Parking stop", LatLng(50.0650, 19.9440)))
    )
}