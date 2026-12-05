package com.ysfclc.busybee.drivercommandcentre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.geometry.LatLng
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MapSpatialDataTest {
    @Test
    fun polishRoadLabelsPreferLocalNamesBeforeEnglishAliases() {
        assertEquals(
            listOf("name:pl", "name", "name:latin", "name_en"),
            RoadNamePolicy.fields("pl")
        )
        assertEquals(
            listOf("name", "name:latin", "name_en"),
            RoadNamePolicy.fields("en")
        )
    }

    @Test
    fun parsesNamedBuildingsAndAddressedBuildings() {
        val result = MapPlaceLookup.parse(
            """{"elements":[
                {"type":"way","id":101,"center":{"lat":50.061,"lon":19.937},"tags":{"building":"apartments","name:pl":"Kamienica Pod Aniołem","addr:street":"Świętego Jana","addr:housenumber":"12","building:levels":"4"}},
                {"type":"way","id":102,"center":{"lat":50.062,"lon":19.938},"tags":{"building":"residential","addr:street":"Długa","addr:housenumber":"8"}},
                {"type":"relation","id":103,"center":{"lat":50.063,"lon":19.939},"tags":{"building":"retail","name:pl":"Pasaż Miejski"}}
            ]}"""
        )
        assertEquals(3, result.size)
        assertEquals("Kamienica Pod Aniołem", result[0].label)
        assertTrue(result[0].detail.contains("Świętego Jana 12"))
        assertEquals("Długa 8", result[1].label)
        assertEquals("Pasaż Miejski", result[2].label)
    }

    @Test
    fun entranceLabelsUseMappedTagsAndDoNotInventStairwellLetters() {
        val result = MapPlaceLookup.parse(
            """{"elements":[
                {"type":"node","id":201,"lat":50.061,"lon":19.937,"tags":{"entrance":"staircase","ref":"A","level":"0"}},
                {"type":"node","id":202,"lat":50.062,"lon":19.938,"tags":{"entrance":"staircase","level":"1"}},
                {"type":"node","id":203,"lat":50.063,"lon":19.939,"tags":{"entrance":"yes","ref":"B"}},
                {"type":"node","id":204,"lat":50.064,"lon":19.940,"tags":{"entrance":"main","name:pl":"Wejście od ulicy","name":"Front entrance"}}
            ]}"""
        )
        assertEquals(listOf("Klatka A", "Klatka schodowa", "Wejście · B", "Wejście od ulicy"), result.map { it.label })
        assertTrue(result[0].detail.contains("Reference A"))
        assertTrue(result[0].detail.contains("Level 0"))
    }

    @Test
    fun ignoresUnnamedUnaddressedBuildingsAndUnmappedNodes() {
        val result = MapPlaceLookup.parse(
            """{"elements":[
                {"type":"way","id":301,"center":{"lat":50.061,"lon":19.937},"tags":{"building":"yes"}},
                {"type":"node","id":302,"lat":50.062,"lon":19.938,"tags":{"amenity":"bench"}}
            ]}"""
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun parsesDriverRelevantPlacesWithTheirOwnLayerCategories() {
        val result = MapPlaceLookup.parse(
            """{"elements":[
                {"type":"way","id":401,"center":{"lat":50.061,"lon":19.937},"tags":{"amenity":"fuel","name":"Fuel Station"}},
                {"type":"node","id":402,"lat":50.062,"lon":19.938,"tags":{"amenity":"parking","name":"Car Park","fee":"yes"}},
                {"type":"node","id":403,"lat":50.063,"lon":19.939,"tags":{"amenity":"charging_station","operator":"Green Charge"}},
                {"type":"node","id":404,"lat":50.064,"lon":19.940,"tags":{"amenity":"restaurant","name":"Lunch Stop","opening_hours":"Mo-Su 08:00-20:00"}},
                {"type":"node","id":405,"lat":50.065,"lon":19.941,"tags":{"amenity":"pharmacy","name":"Apteka"}},
                {"type":"node","id":406,"lat":50.066,"lon":19.942,"tags":{"amenity":"toilets"}},
                {"type":"way","id":407,"center":{"lat":50.067,"lon":19.943},"tags":{"shop":"convenience","brand":"Corner Shop"}}
            ]}"""
        )
        assertEquals(
            listOf(
                MapPlaceKind.FUEL, MapPlaceKind.PARKING, MapPlaceKind.CHARGING,
                MapPlaceKind.FOOD, MapPlaceKind.HEALTH, MapPlaceKind.TOILETS,
                MapPlaceKind.FOOD
            ),
            result.map { it.kind }
        )
        assertEquals("Fuel Station", result[0].label)
        assertEquals("Green Charge", result[2].label)
        assertTrue(result[1].detail.contains("Fee: yes"))
        assertTrue(result[3].detail.contains("Mo-Su 08:00-20:00"))
        assertEquals("Corner Shop", result[6].label)
    }

    @Test
    fun parsesTaxiRepairBankAndAccommodationPlaces() {
        val result = MapPlaceLookup.parse(
            """{"elements":[
                {"type":"node","id":501,"lat":50.061,"lon":19.937,"tags":{"amenity":"taxi","name":"Taxi Rank"}},
                {"type":"way","id":502,"center":{"lat":50.062,"lon":19.938},"tags":{"shop":"car_repair","name":"Auto Service"}},
                {"type":"node","id":503,"lat":50.063,"lon":19.939,"tags":{"amenity":"atm","operator":"Bankomat"}},
                {"type":"relation","id":504,"center":{"lat":50.064,"lon":19.940},"tags":{"tourism":"hotel","name":"Hotel Central"}}
            ]}"""
        )
        assertEquals(
            listOf(MapPlaceKind.TAXI, MapPlaceKind.CAR_REPAIR, MapPlaceKind.BANK, MapPlaceKind.HOTEL),
            result.map { it.kind }
        )
        assertEquals("Taxi Rank", result[0].label)
        assertEquals("Auto Service", result[1].label)
        assertEquals("Hotel Central", result[3].label)
    }

    @Test
    fun overpassQueryRequestsDriverRelevantAmenitiesAndShops() {
        val query = MapPlaceLookup.query(50.061, 19.937)
        assertTrue(query.contains("charging_station"))
        assertTrue(query.contains("parking"))
        assertTrue(query.contains("pharmacy"))
        assertTrue(query.contains("restaurant"))
        assertTrue(query.contains("supermarket"))
        assertTrue(query.contains("taxi"))
        assertTrue(query.contains("car_repair"))
        assertTrue(query.contains("tourism"))
        assertTrue(query.contains("out center tags"))
    }

    @Test
    fun cameraHeadingSmoothingTakesTheShortestPathAcrossNorth() {
        assertEquals(0.0, NavigationCameraMath.smoothBearing(350.0, 10.0, 0.5), 0.0001)
        assertEquals(0.0, NavigationCameraMath.smoothBearing(10.0, 350.0, 0.5), 0.0001)
    }

    @Test
    fun cameraTargetMovesForwardAlongBearing() {
        val origin = LatLng(50.0, 19.0)
        val north = NavigationCameraMath.aheadOf(origin, 0.0, 100.0)
        val east = NavigationCameraMath.aheadOf(origin, 90.0, 100.0)
        assertTrue(north.latitude > origin.latitude)
        assertEquals(origin.longitude, north.longitude, 0.00001)
        assertTrue(east.longitude > origin.longitude)
        assertEquals(origin.latitude, east.latitude, 0.00001)
    }

    @Test
    fun overpassQueryRequestsBuildingAddressesAndEntrances() {
        val query = MapPlaceLookup.query(50.061, 19.937)
        assertTrue(query.contains("""["building"]["name"]"""))
        assertTrue(query.contains("""["building"]["name:pl"]"""))
        assertTrue(query.contains("""["building"]["official_name"]"""))
        assertTrue(query.contains("relation(around:"))
        assertTrue(query.contains("""["addr:housenumber"]"""))
        assertTrue(query.contains("""["entrance"]"""))
        assertTrue(query.contains("""["amenity"~"""))
        assertTrue(query.contains("out center tags"))
    }
}
