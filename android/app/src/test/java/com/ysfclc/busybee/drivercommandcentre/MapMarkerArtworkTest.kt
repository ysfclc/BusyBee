package com.ysfclc.busybee.drivercommandcentre

import android.graphics.Color
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MapMarkerArtworkTest {
    @Test
    fun vehicleMarkerHasTransparentCornersAndVisibleVehicleArtwork() {
        val context = RuntimeEnvironment.getApplication()
        val bitmap = MapMarkerArtwork.vehicle(context, "Compact / sedan")
        try {
            val expectedSize = (76f * context.resources.displayMetrics.density).toInt()
            assertTrue("Vehicle marker must remain prominent at normal map zoom", bitmap.width >= expectedSize - 1)
            assertTrue(bitmap.height >= expectedSize - 1)
            assertTrue(bitmap.hasAlpha())
            assertTrue("Marker corners must remain transparent", Color.alpha(bitmap.getPixel(0, 0)) == 0)
            val bodyPixelY = (bitmap.height * 40f / 72f).toInt()
            assertTrue("Vehicle body/glass must be visible", Color.alpha(bitmap.getPixel(bitmap.width / 2, bodyPixelY)) > 0)
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun vehicleMarkerHasAVisibleForwardDirectionCue() {
        val context = RuntimeEnvironment.getApplication()
        val bitmap = MapMarkerArtwork.vehicle(context, "Compact / sedan")
        try {
            val x = bitmap.width / 2
            val y = (bitmap.height * 5f / 72f).toInt().coerceIn(0, bitmap.height - 1)
            val forwardCue = bitmap.getPixel(x, y)
            assertTrue("Forward cue must be fully visible", Color.alpha(forwardCue) > 0)
            assertTrue("Forward cue must use the navigation accent, not blend into the body",
                Color.green(forwardCue) > Color.red(forwardCue))
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun vehicleCategoriesProduceDifferentSilhouettes() {
        val context = RuntimeEnvironment.getApplication()
        val compact = MapMarkerArtwork.vehicle(context, "Compact / sedan")
        val van = MapMarkerArtwork.vehicle(context, "Van")
        try {
            assertFalse("Van silhouette must not reuse compact car artwork", compact.sameAs(van))
        } finally {
            compact.recycle()
            van.recycle()
        }
    }

    @Test
    fun vehicleArtworkSupportsHeadingRotationWithoutChangingCanvasSize() {
        val context = RuntimeEnvironment.getApplication()
        val north = MapMarkerArtwork.vehicle(context, "SUV", 0f)
        val east = MapMarkerArtwork.vehicle(context, "SUV", 90f)
        try {
            assertTrue(north.width == east.width && north.height == east.height)
            assertFalse("Heading must rotate the vehicle artwork", north.sameAs(east))
        } finally {
            north.recycle()
            east.recycle()
        }
    }
}
