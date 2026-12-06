package com.ysfclc.busybee.drivercommandcentre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.geometry.LatLng
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SavedDestinationStoreTest {
    @Test fun codecRoundTripsSavedPlacesAndCapsTheList() {
        val places=(0 until 24).map {
            DestinationCandidate("Place $it",LatLng(50.0+it*0.001,19.0+it*0.001))
        }
        val decoded=SavedDestinationCodec.decode(SavedDestinationCodec.encode(places))
        assertEquals(20,decoded.size)
        assertEquals("Place 4",decoded.first().displayName)
        assertEquals("Place 23",decoded.last().displayName)
    }

    @Test fun codecSkipsMalformedCoordinates() {
        val raw="""[
            {"name":"Valid","lat":50.0,"lon":19.0},
            {"name":"Duplicate","lat":50.000001,"lon":19.000001},
            {"name":"Bad latitude","lat":95.0,"lon":19.0},
            {"name":"Missing coordinates"},
            {"name":"","lat":50.1,"lon":19.1}
        ]"""
        val decoded=SavedDestinationCodec.decode(raw)
        assertEquals(1,decoded.size)
        assertTrue(decoded.any { it.displayName=="Valid" })
    }
}
