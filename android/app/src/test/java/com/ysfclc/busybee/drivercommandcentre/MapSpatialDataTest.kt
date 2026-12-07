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
    fun renderedMapFeatureResolverNamesPlacesAndProvidesUsefulDetails() {
        val place = MapRenderedFeaturePolicy.describe(
            mapOf(
                "name:pl" to "Apteka Pod Orłem",
                "name" to "Eagle Pharmacy",
                "amenity" to "pharmacy",
                "addr:street" to "Floriańska",
                "addr:housenumber" to "4",
                "addr:city" to "Kraków",
                "opening_hours" to "Mo-Fr 08:00-20:00"
            )
        )
        assertEquals("Apteka Pod Orłem", place?.title)
        assertTrue(place?.detail?.contains("Pharmacy") == true)
        assertTrue(place?.detail?.contains("Floriańska 4") == true)
        assertTrue(place?.detail?.contains("OpenStreetMap") == true)

        val building = MapRenderedFeaturePolicy.describe(
            mapOf("building" to "apartments", "addr:street" to "Długa", "addr:housenumber" to "8")
        )
        assertEquals("Building · Długa 8", building?.title)
        assertEquals("MAP FEATURE · BUILDING", building?.category)
    }

    @Test
    fun renderedMapFeatureResolverIgnoresUnidentifiedBackground() {
        assertEquals(null, MapRenderedFeaturePolicy.describe(mapOf("class" to "", "subclass" to "")))
        assertEquals(null, MapRenderedFeaturePolicy.describe(emptyMap()))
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
    fun overpassQueryRequestsDriverRelevantAmenitiesAndShops() {
        val query = MapPlaceLookup.query(50.061, 19.937)
        assertTrue(query.contains("charging_station"))
        assertTrue(query.contains("parking"))
        assertTrue(query.contains("pharmacy"))
        assertTrue(query.contains("restaurant"))
        assertTrue(query.contains("supermarket"))
        assertTrue(query.contains("out center tags"))
    }

    @Test
    fun cameraHeadingSmoothingTakesTheShortestPathAcrossNorth() {
        assertEquals(0.0, NavigationCameraMath.smoothBearing(350.0, 10.0, 0.5), 0.0001)
        assertEquals(0.0, NavigationCameraMath.smoothBearing(10.0, 350.0, 0.5), 0.0001)
    }

    @Test
    fun vehicleHeadingIgnoresStationaryBearingAndSmoothsAcrossNorth() {
        assertEquals(350.0, VehicleMarkerMath.nextHeading(350.0, 0.2f, true, 10f)!!, 0.0001)
        assertEquals(0.0, VehicleMarkerMath.nextHeading(350.0, 5.0f, true, 10f, smoothingWeight = 0.5)!!, 0.0001)
        assertEquals(90.0, VehicleMarkerMath.nextHeading(null, 5.0f, true, 450f)!!, 0.0001)
    }

    @Test
    fun vehicleMarkerRotationTracksHeadingRelativeToCamera() {
        assertEquals(0.0, VehicleMarkerMath.screenRotation(0.0, 0.0), 0.0001)
        assertEquals(0.0, VehicleMarkerMath.screenRotation(90.0, 90.0), 0.0001)
        assertEquals(270.0, VehicleMarkerMath.screenRotation(0.0, 90.0), 0.0001)
        assertEquals(0.0, VehicleMarkerMath.screenRotation(null, 90.0), 0.0001)
        assertEquals(0, VehicleMarkerMath.rotationBucket(359.0))
        assertEquals(90, VehicleMarkerMath.rotationBucket(88.0))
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
    fun overpassQueryRequestsDriverPlacesWithoutDuplicatingBasemapBuildingGeometry() {
        val query = MapPlaceLookup.query(50.061, 19.937)
        assertTrue(query.contains("charging_station"))
        assertTrue(query.contains("parking"))
        assertTrue(query.contains("pharmacy"))
        assertTrue(query.contains("restaurant"))
        assertTrue(query.contains("supermarket"))
        assertTrue(query.contains("out center tags"))
        assertTrue(!query.contains("building"))
        assertTrue(!query.contains("entrance"))
    }

    @Test
    fun placeRenderPolicyUsesBasemapForBuildingsAndOnlyShowsEnabledPoiGlyphs() {
        val enabled = setOf("Fuel", "Parking")
        assertTrue(MapPlaceRenderPolicy.isVisible(MapPlaceKind.FUEL, 14.0, enabled))
        assertTrue(!MapPlaceRenderPolicy.isVisible(MapPlaceKind.FOOD, 14.0, enabled))
        assertTrue(!MapPlaceRenderPolicy.isVisible(MapPlaceKind.BUILDING, 18.0, enabled))
        assertTrue(!MapPlaceRenderPolicy.isVisible(MapPlaceKind.ENTRANCE, 18.0, enabled))
        assertTrue(!MapPlaceRenderPolicy.isVisible(MapPlaceKind.FUEL, 12.0, enabled))
        assertEquals(18, MapPlaceRenderPolicy.markerLimit(14.0))
        assertEquals(36, MapPlaceRenderPolicy.markerLimit(15.0))
        assertEquals(64, MapPlaceRenderPolicy.markerLimit(17.0))
    }

    @Test
    fun dayUsesBrightAndLowLightUsesOpenFreeMapDarkStyle() {
        assertEquals("https://tiles.openfreemap.org/styles/bright", BusyBeePalettes.forPhase(DaylightPhase.DAY).mapStyleUri)
        assertEquals("https://tiles.openfreemap.org/styles/dark", BusyBeePalettes.forPhase(DaylightPhase.DUSK).mapStyleUri)
        assertEquals("https://tiles.openfreemap.org/styles/dark", BusyBeePalettes.forPhase(DaylightPhase.NIGHT).mapStyleUri)
    }

    @Test
    fun bundledNightStyleKeepsDetailedLibertyVectorLayersAndBuildingExtrusion() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val json = org.json.JSONObject(app.assets.open("busybee-night.json").bufferedReader().use { it.readText() })
        assertEquals("BusyBee Night", json.getString("name"))
        assertTrue(json.getJSONObject("sources").getJSONObject("openmaptiles").getString("url").contains("tiles.openfreemap.org/planet"))
        val layers = json.getJSONArray("layers")
        val backgroundIndex = (0 until layers.length()).first { layers.getJSONObject(it).getString("id") == "background" }
        val background = layers.getJSONObject(backgroundIndex)
        assertEquals("#121e27", background.getJSONObject("paint").getString("background-color"))
        val ids = (0 until layers.length()).map { layers.getJSONObject(it).getString("id") }.toSet()
        assertTrue(ids.contains("building-3d"))
        assertTrue(ids.contains("road_minor"))
        assertTrue(ids.contains("highway-name-major"))
    }
    
    @Test
    fun navigationCameraAdaptsLookAheadAndZoomToDrivingSpeed() {
        assertEquals(28.0, NavigationCameraMath.lookAheadMeters(0f), 0.0)
        assertEquals(105.0, NavigationCameraMath.lookAheadMeters(25f), 0.0)
        assertTrue(NavigationCameraMath.navigationZoom(25f) < NavigationCameraMath.navigationZoom(0f))
    }

    @Test
    fun navigationCameraUsesResponsiveBearingAndBoundedAnimationDurations() {
        assertTrue(NavigationCameraMath.bearingSmoothingWeight(18f) > NavigationCameraMath.bearingSmoothingWeight(2f))
        assertEquals(420L, NavigationCameraMath.cameraAnimationDurationMs(100L))
        assertEquals(900L, NavigationCameraMath.cameraAnimationDurationMs(2000L))
    }

    @Test
    fun markerInterpolationMovesAlongGpsSegmentWithoutJumping() {
        val midpoint = NavigationCameraMath.interpolate(LatLng(50.0, 19.0), LatLng(50.2, 19.4), 0.5)
        assertEquals(50.1, midpoint.latitude, 0.000001)
        assertEquals(19.2, midpoint.longitude, 0.000001)
    }
    @Test
    fun foodLayerIsEnabledByDefaultAndAddedOnceToExistingPreferences() {
        val defaults=setOf("Roadworks","Fuel",MapLayerPreferencePolicy.FOOD_LAYER)
        assertEquals(defaults,MapLayerPreferencePolicy.restore(null,false,defaults))
        assertTrue(MapLayerPreferencePolicy.FOOD_LAYER in MapLayerPreferencePolicy.restore(setOf("Roadworks"),false,defaults))
        assertEquals(setOf("Roadworks"),MapLayerPreferencePolicy.restore(setOf("Roadworks"),true,defaults))
    }
}


