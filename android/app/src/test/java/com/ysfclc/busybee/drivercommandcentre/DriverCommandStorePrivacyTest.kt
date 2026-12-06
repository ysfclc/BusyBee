package com.ysfclc.busybee.drivercommandcentre

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DriverCommandStorePrivacyTest {
    private val context = RuntimeEnvironment.getApplication()
    private lateinit var store: DriverCommandStore

    @Before
    fun setUp() {
        context.deleteDatabase("busybee_command_centre.db")
        store = DriverCommandStore(context)
    }

    @After
    fun tearDown() {
        store.close()
        context.deleteDatabase("busybee_command_centre.db")
    }

    @Test
    fun clearingOneAppNotificationHistoryDoesNotClearOtherSources() {
        store.captureNotice("Waze", "Police reported", "Police reported ahead", 1000L)
        store.captureNotice("Google Maps", "Route changed", "New route", 2000L)
        store.captureNotice("Uber", "Trip offer", "12 PLN", 3000L)

        assertEquals(3, store.notices().size)
        assertEquals(1, store.deleteNoticesForPlatform("Waze"))
        assertEquals(setOf("Google Maps", "Uber"), store.notices().map { it.platform }.toSet())
    }
}
