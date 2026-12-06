package com.ysfclc.busybee.drivercommandcentre

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationGuidanceTest {
    @Test
    fun approachStageStartsAtFourHundredFiftyMetresAndDoesNotRepeat() {
        assertEquals(0, NavigationGuidance.nextAnnouncementStage(451.0, 0))
        assertEquals(1, NavigationGuidance.nextAnnouncementStage(450.0, 0))
        assertEquals(1, NavigationGuidance.nextAnnouncementStage(300.0, 1))
    }

    @Test
    fun nearStageStartsAtOneHundredTwentyMetres() {
        assertEquals(2, NavigationGuidance.nextAnnouncementStage(120.0, 1))
        assertEquals(2, NavigationGuidance.nextAnnouncementStage(80.0, 2))
    }

    @Test
    fun nowStageStartsAtThirtyFiveMetres() {
        assertEquals(3, NavigationGuidance.nextAnnouncementStage(35.0, 2))
        assertEquals(3, NavigationGuidance.nextAnnouncementStage(10.0, 3))
    }

    @Test
    fun gpsFixAlreadyNearTurnSkipsEarlierAnnouncementBands() {
        assertEquals(2, NavigationGuidance.nextAnnouncementStage(100.0, 0))
        assertEquals(3, NavigationGuidance.nextAnnouncementStage(20.0, 0))
    }

    @Test
    fun announcementTextChangesByApproachStage() {
        assertEquals(
            "In 310 metres, turn left onto Długa",
            NavigationGuidance.announcement(310.0, "Turn left onto Długa", 1)
        )
        assertEquals(
            "Now, turn left onto Długa",
            NavigationGuidance.announcement(12.0, "Turn left onto Długa", 3)
        )
    }
    
    @Test
    fun multiLegProgressSkipsArrivalAndDepartureBoundariesAtWaypoints() {
        val point=org.maplibre.android.geometry.LatLng(50.0,19.0)
        fun step(type:String, distance:Double)=RouteStep(type,type,"","",0.0,0.0,point,distance)
        val steps=listOf(
            step("depart",0.0),
            step("turn",500.0),
            step("arrive",1200.0),
            step("depart",1200.0),
            step("turn",1800.0),
            step("arrive",2400.0)
        )
        assertEquals(1,NavigationGuidance.initialStepIndex(steps,0.0))
        assertEquals(4,NavigationGuidance.advanceStepIndex(steps,1,550.0))
        assertEquals(4,NavigationGuidance.advanceStepIndex(steps,1,1500.0))
        assertEquals(5,NavigationGuidance.advanceStepIndex(steps,4,1850.0))
    }

    @Test
    fun noisyGpsCannotMoveNavigationProgressBackwards() {
        assertEquals(520.0, NavigationGuidance.monotonicProgress(520.0, 488.0), 0.0)
        assertEquals(545.0, NavigationGuidance.monotonicProgress(520.0, 545.0), 0.0)
        assertEquals(0.0, NavigationGuidance.monotonicProgress(-1.0, -4.0), 0.0)
    }
}

