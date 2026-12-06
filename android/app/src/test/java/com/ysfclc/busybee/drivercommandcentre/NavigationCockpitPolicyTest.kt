package com.ysfclc.busybee.drivercommandcentre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationCockpitPolicyTest {
    @Test
    fun activeNavigationUsesCompactSheetButKeepsFullSheetOnExpansion() {
        assertEquals(224, NavigationCockpitLayoutPolicy.bottomSheetHeightDp(true, false))
        assertEquals(378, NavigationCockpitLayoutPolicy.bottomSheetHeightDp(true, true))
        assertEquals(232, NavigationCockpitLayoutPolicy.bottomSheetHeightDp(false, false))
        assertEquals(378, NavigationCockpitLayoutPolicy.bottomSheetHeightDp(false, true))
    }

    @Test
    fun secondaryWorkspaceDockIsHiddenOnlyDuringCollapsedNavigation() {
        assertFalse(NavigationCockpitLayoutPolicy.workspaceDockVisible(true, false))
        assertTrue(NavigationCockpitLayoutPolicy.workspaceDockVisible(true, true))
        assertTrue(NavigationCockpitLayoutPolicy.workspaceDockVisible(false, false))
    }

    @Test
    fun exploreChromeCanTemporarilyReturnForAddingAStop() {
        assertFalse(NavigationCockpitLayoutPolicy.exploreChromeVisible(true, false))
        assertTrue(NavigationCockpitLayoutPolicy.exploreChromeVisible(true, true))
        assertTrue(NavigationCockpitLayoutPolicy.exploreChromeVisible(false, false))
    }

    @Test
    fun pointOfInterestMarkersStayOutOfActiveDrivingView() {
        assertFalse(NavigationCockpitLayoutPolicy.mapPlacesVisible(true))
        assertTrue(NavigationCockpitLayoutPolicy.mapPlacesVisible(false))
    }

    @Test
    fun activeAlertsStayGlanceableWhileExploreKeepsMoreText() {
        assertEquals(1, NavigationCockpitLayoutPolicy.alertSummaryMaxLines(true))
        assertEquals(3, NavigationCockpitLayoutPolicy.alertSummaryMaxLines(false))
    }

    @Test
    fun reportAndRecenterControlsStayAboveTheCollapsedOrExpandedSheet() {
        assertEquals(252, NavigationCockpitLayoutPolicy.actionReportBottomMarginDp(true, false))
        assertEquals(410, NavigationCockpitLayoutPolicy.actionReportBottomMarginDp(true, true))
        assertEquals(246, NavigationCockpitLayoutPolicy.floatingControlsBottomMarginDp(true, false))
    }

    @Test
    fun remainingTripSummaryScalesDistanceAndDurationTogether() {
        val summary = NavigationSummaryMath.calculate(
            totalDistanceMeters = 10_000.0,
            totalDurationMinutes = 20.0,
            progressMeters = 2_500.0,
            nowMillis = 1_000_000L
        )!!
        assertEquals(7_500.0, summary.remainingDistanceMeters, 0.001)
        assertEquals(15.0, summary.remainingDurationMinutes, 0.001)
        assertEquals(1_900_000L, summary.estimatedArrivalTimeMillis)
    }

    @Test
    fun tripSummaryClampsProgressAtRouteEnds() {
        val beforeStart = NavigationSummaryMath.calculate(10_000.0, 20.0, -50.0, 10_000L)!!
        assertEquals(10_000.0, beforeStart.remainingDistanceMeters, 0.0)
        assertEquals(20.0, beforeStart.remainingDurationMinutes, 0.0)

        val afterArrival = NavigationSummaryMath.calculate(10_000.0, 20.0, 12_000.0, 10_000L)!!
        assertEquals(0.0, afterArrival.remainingDistanceMeters, 0.0)
        assertEquals(0.0, afterArrival.remainingDurationMinutes, 0.0)
        assertEquals(10_000L, afterArrival.estimatedArrivalTimeMillis)
    }

    @Test
    fun tripSummaryRejectsMissingOrInvalidRouteEstimates() {
        assertNull(NavigationSummaryMath.calculate(0.0, 20.0, 0.0, 1_000L))
        assertNull(NavigationSummaryMath.calculate(Double.NaN, 20.0, 0.0, 1_000L))
        assertNull(NavigationSummaryMath.calculate(1_000.0, Double.NaN, 0.0, 1_000L))
        assertNull(NavigationSummaryMath.calculate(1_000.0, -1.0, 0.0, 1_000L))
        assertNull(NavigationSummaryMath.calculate(1_000.0, 10.0, Double.NaN, 1_000L))
    }
}
