package com.ysfclc.busybee.drivercommandcentre

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ConnectedAppStoreTest {
    private val context = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        context.getSharedPreferences("busybee_connected_apps", 0).edit().clear().commit()
    }

    @After
    fun tearDown() {
        context.getSharedPreferences("busybee_connected_apps", 0).edit().clear().commit()
    }

    @Test
    fun preservesExistingUberAndBoltNotificationAdaptersButDoesNotEnableUnselectedApps() {
        assertTrue(ConnectedAppStore.isNotificationCaptureEnabled(context, "com.ubercab.driver"))
        assertTrue(ConnectedAppStore.isNotificationCaptureEnabled(context, "ee.mtakso.driver"))
        assertFalse(ConnectedAppStore.isNotificationCaptureEnabled(context, "com.waze"))
        assertFalse(ConnectedAppStore.isNotificationCaptureEnabled(context, "com.google.android.apps.maps"))
        assertFalse(ConnectedAppStore.isNotificationCaptureEnabled(context, "com.example.other"))
    }

    @Test
    fun explicitNotificationChoiceOverridesUpgradeDefaults() {
        ConnectedAppStore.setNotificationCaptureEnabled(context, "com.ubercab.driver", false)
        ConnectedAppStore.setNotificationCaptureEnabled(context, "com.waze", true)

        assertFalse(ConnectedAppStore.isNotificationCaptureEnabled(context, "com.ubercab.driver"))
        assertTrue(ConnectedAppStore.isNotificationCaptureEnabled(context, "com.waze"))
    }

    @Test
    fun whatsappDiscoveryIsEnabledForUpgradeButGroupBodiesRemainSeparatelyScoped() {
        assertTrue(ConnectedAppStore.isNotificationCaptureEnabled(context, "com.whatsapp"))
        assertTrue(ConnectedAppStore.isNotificationCaptureEnabled(context, "com.whatsapp.w4b"))
        assertTrue(ConnectedAppStore.supportsGroupScopedNotifications("com.whatsapp"))
        assertFalse(ConnectedAppStore.supportsGroupScopedNotifications("com.waze"))
    }

    @Test
    fun liveTextObservationIsLimitedToTheTwoVerifiedRideApps() {
        assertTrue(ConnectedAppStore.isAccessibilityCaptureEnabled(context, "com.ubercab.driver"))
        assertTrue(ConnectedAppStore.isAccessibilityCaptureEnabled(context, "ee.mtakso.driver"))
        assertFalse(ConnectedAppStore.isAccessibilityCaptureEnabled(context, "com.waze"))
        assertFalse(ConnectedAppStore.isAccessibilityCaptureEnabled(context, "com.google.android.apps.maps"))
        assertFalse(ConnectedAppStore.supportsLiveTextObservation("com.whatsapp"))
    }

    @Test
    fun disablingAnAppRemovesOnlyItsBusyBeeSourceChoices() {
        ConnectedAppStore.setNotificationCaptureEnabled(context, "com.waze", true)
        ConnectedAppStore.setNotificationCaptureEnabled(context, "com.google.android.apps.maps", true)
        ConnectedAppStore.setAccessibilityCaptureEnabled(context, "com.ubercab.driver", false)

        ConnectedAppStore.clearApp(context, "com.waze")

        assertFalse(ConnectedAppStore.isNotificationCaptureEnabled(context, "com.waze"))
        assertTrue(ConnectedAppStore.isNotificationCaptureEnabled(context, "com.google.android.apps.maps"))
        assertFalse(ConnectedAppStore.isAccessibilityCaptureEnabled(context, "com.ubercab.driver"))
    }
}
