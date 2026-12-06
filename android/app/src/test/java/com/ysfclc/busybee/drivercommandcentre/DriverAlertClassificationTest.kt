package com.ysfclc.busybee.drivercommandcentre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DriverAlertClassificationTest {
    @Test
    fun identifiesEnglishOfferNotifications() {
        assertEquals("OFFER", DriverAlertManager.classifyNotification("New trip request", "Pickup in 2 min"))
    }

    @Test
    fun identifiesPolishOfferNotifications() {
        assertEquals("OFFER", DriverAlertManager.classifyNotification("Nowa oferta", "Nowy kurs · odbiór za 3 min"))
    }

    @Test
    fun identifiesEarningsAndPayoutNotifications() {
        assertEquals("EARNINGS", DriverAlertManager.classifyNotification("Weekly earnings", "Payout is ready"))
        assertEquals("EARNINGS", DriverAlertManager.classifyNotification("Wypłata", "Rozliczenie tygodniowe"))
    }

    @Test
    fun pickupAndAcceptWordsAloneDoNotCreateOfferAlerts() {
        assertEquals("UPDATE", DriverAlertManager.classifyNotification("Driver app", "Pickup in 2 min · Accept"))
    }

    @Test
    fun completedTripNotificationWinsOverPickupLanguage() {
        assertEquals("TRIP", DriverAlertManager.classifyNotification("Trip completed", "Pickup: Main Street · Fare 42.50 PLN"))
        assertEquals("TRIP", DriverAlertManager.classifyNotification("Ride details", "Drop-off: Old Town"))
    }

    @Test
    fun offerOutcomeNotificationIsNotANewOffer() {
        assertEquals("UPDATE", DriverAlertManager.classifyNotification("Offer accepted", "Your ride is confirmed"))
    }

    @Test
    fun explicitNewRideRequestRemainsAnOffer() {
        assertEquals("OFFER", DriverAlertManager.classifyNotification("New ride request", "Pickup in 2 min"))
    }

    @Test
    fun ignoresUnclassifiedUpdatesInsteadOfCreatingNoisyAlerts() {
        assertEquals("UPDATE", DriverAlertManager.classifyNotification("Driver app", "Settings were updated"))
    }

    @Test
    fun mapsOnlyKnownDriverPackages() {
        assertEquals("Uber", RidePlatformPackages.platformFor("com.ubercab.driver"))
        assertEquals("Bolt", RidePlatformPackages.platformFor("ee.mtakso.driver"))
        assertEquals("FreeNow", RidePlatformPackages.platformFor("taxi.android.driver"))
        assertNull(RidePlatformPackages.platformFor("com.ubercab.eats"))
        assertNull(RidePlatformPackages.platformFor("com.ubercab.passenger"))
        assertNull(RidePlatformPackages.platformFor("com.other.driver"))
    }
}
