package com.ysfclc.busybee.drivercommandcentre

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DriverCaptureAndOfferPolicyTest {
    @Test
    fun offerFreshnessRejectsOldAndFutureCapturesWithoutDeletingThem() {
        val now = 1_800_000_000_000L
        assertTrue(DriverOfferFreshnessPolicy.isFresh(now, now))
        assertTrue(DriverOfferFreshnessPolicy.isFresh(now - 14 * 60_000L, now))
        assertFalse(DriverOfferFreshnessPolicy.isFresh(now - 15 * 60_000L, now))
        assertFalse(DriverOfferFreshnessPolicy.isFresh(now - 2 * 24 * 60 * 60_000L, now))
        assertFalse(DriverOfferFreshnessPolicy.isFresh(now + 1_000L, now))
        assertFalse(DriverOfferFreshnessPolicy.isFresh(0L, now))
    }

    @Test
    fun captureHealthStoresCountersAndTimestampsWithoutScreenContent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val packageName = "com.ubercab.driver"
        context.getSharedPreferences("busybee_driver_capture_health", Context.MODE_PRIVATE)
            .edit().clear().commit()

        DriverCaptureHealth.recordAccessibilityEvent(context, packageName, 1000L)
        DriverCaptureHealth.recordReadableScreen(context, packageName, 1100L)
        DriverCaptureHealth.recordSaved(context, packageName, 1200L)

        val state = DriverCaptureHealth.snapshot(context, packageName)
        assertEquals(1, state.accessibilityEvents)
        assertEquals(1, state.readableScreens)
        assertEquals(1, state.savedScreens)
        assertEquals(1000L, state.lastEventAt)
        assertEquals(1100L, state.lastReadableAt)
        assertEquals(1200L, state.lastSavedAt)
        assertEquals("saved", state.lastOutcome)
    }
}
