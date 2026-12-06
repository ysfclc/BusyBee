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
    fun everyInstalledAppSourceDefaultsOffUntilExplicitlyEnabled() {
        listOf(
            "com.ubercab.driver",
            "ee.mtakso.driver",
            "com.whatsapp",
            "com.whatsapp.w4b",
            "com.waze",
            "com.google.android.apps.maps",
            "com.example.other"
        ).forEach { packageName ->
            assertFalse("$packageName must not collect notifications by default",
                ConnectedAppStore.isNotificationCaptureEnabled(context, packageName))
        }
    }

    @Test
    fun explicitNotificationChoiceOverridesUpgradeDefaults() {
        ConnectedAppStore.setNotificationCaptureEnabled(context, "com.ubercab.driver", false)
        ConnectedAppStore.setNotificationCaptureEnabled(context, "com.waze", true)

        assertFalse(ConnectedAppStore.isNotificationCaptureEnabled(context, "com.ubercab.driver"))
        assertTrue(ConnectedAppStore.isNotificationCaptureEnabled(context, "com.waze"))
    }

    @Test
    fun whatsappGroupDiscoveryRequiresWhatsAppSourceOptInAndGroupBodiesRemainSeparatelyScoped() {
        assertFalse(ConnectedAppStore.isNotificationCaptureEnabled(context, "com.whatsapp"))
        assertFalse(ConnectedAppStore.isNotificationCaptureEnabled(context, "com.whatsapp.w4b"))
        ConnectedAppStore.setNotificationCaptureEnabled(context, "com.whatsapp", true)
        assertTrue(ConnectedAppStore.isNotificationCaptureEnabled(context, "com.whatsapp"))
        assertTrue(ConnectedAppStore.supportsGroupScopedNotifications("com.whatsapp"))
        assertFalse(ConnectedAppStore.supportsGroupScopedNotifications("com.waze"))
    }

    @Test
    fun liveTextObservationIsExplicitlyOptInAndLimitedToVerifiedRideApps() {
        assertFalse(ConnectedAppStore.isAccessibilityCaptureEnabled(context, "com.ubercab.driver"))
        assertFalse(ConnectedAppStore.isAccessibilityCaptureEnabled(context, "ee.mtakso.driver"))
        ConnectedAppStore.setAccessibilityCaptureEnabled(context, "com.ubercab.driver", true)
        assertTrue(ConnectedAppStore.isAccessibilityCaptureEnabled(context, "com.ubercab.driver"))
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
