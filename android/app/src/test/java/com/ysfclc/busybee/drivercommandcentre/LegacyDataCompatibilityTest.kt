package com.ysfclc.busybee.drivercommandcentre

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LegacyDataCompatibilityTest {
    private val context: Application get() = RuntimeEnvironment.getApplication()

    @Test
    fun legacyProviderProjectionHandlesPayoutOfferAndUnknownRows() {
        context.deleteDatabase("busybee_command_centre.db")
        context.deleteDatabase("busybee_driver_mirror.db")
        val commands = DriverCommandStore(context)
        val mirror = DriverMirrorStore(context)
        try {
            mirror.importRows("mixed-legacy.csv", listOf(
                mapOf(
                    "platform" to "Uber", "record_type" to "payout",
                    "pickup" to "A", "dropoff" to "B", "distance_km" to "4.2",
                    "gross" to "30.0", "fees" to "5.0", "bonus" to "2.0", "currency" to "PLN"
                ),
                mapOf(
                    "platform" to "Bolt", "record_type" to "offer",
                    "pickup" to "C", "dropoff" to "D", "distance_km" to "3.1",
                    "gross" to "18.0", "fees" to "1.0", "bonus" to "0.5", "currency" to "PLN"
                ),
                mapOf(
                    "platform" to "Uber", "record_type" to "unclassified",
                    "pickup" to "E", "dropoff" to "F", "distance_km" to "2.0"
                )
            ))

            val events = LegacyProviderActivityProjector(commands, mirror).project()
            assertEquals(3, events.size)
            events.forEach { event ->
                assertTrue(event.completeness.presentFields.all { it in event.completeness.expectedFields })
            }
            val payout = events.single { it.type == ProviderEventType.PAYOUT }
            assertEquals(setOf("amount"), payout.completeness.expectedFields)
            assertEquals(setOf("amount"), payout.completeness.presentFields)

            val offer = events.single { it.type == ProviderEventType.OFFER }
            assertEquals(setOf("pickup", "dropoff", "gross"), offer.completeness.expectedFields)
            assertTrue(offer.completeness.presentFields.all { it in offer.completeness.expectedFields })

            val unknown = events.single { it.type == ProviderEventType.SOURCE_OBSERVATION }
            assertEquals(setOf("sourceRecord"), unknown.completeness.expectedFields)
            assertEquals(setOf("sourceRecord"), unknown.completeness.presentFields)
        } finally {
            commands.close()
            mirror.close()
            context.deleteDatabase("busybee_command_centre.db")
            context.deleteDatabase("busybee_driver_mirror.db")
        }
    }

    @Test
    fun commandStoreDowngradePreservesRoadReportsSettingsAndUnknownNewerTables() {
        context.deleteDatabase("busybee_command_centre.db")
        val initial = DriverCommandStore(context)
        try {
            initial.addRoadReport("roadworks", "Existing report", 50.0614, 19.9366)
            initial.setSetting("map_style", "dark")
            initial.writableDatabase.execSQL(
                "CREATE TABLE IF NOT EXISTS future_extension(id INTEGER PRIMARY KEY, payload TEXT NOT NULL)"
            )
            initial.writableDatabase.execSQL(
                "INSERT INTO future_extension(id,payload) VALUES(1,'keep-me')"
            )
        } finally {
            initial.close()
        }

        // Simulate a database written by a newer app/schema version.
        context.openOrCreateDatabase("busybee_command_centre.db", 0, null).use { db ->
            db.version = 4
        }

        val downgraded = DriverCommandStore(context)
        try {
            assertEquals(1, downgraded.roadReports().size)
            assertEquals("Existing report", downgraded.roadReports().single().description)
            assertEquals("dark", downgraded.setting("map_style", "light"))
            downgraded.readableDatabase.rawQuery(
                "SELECT payload FROM future_extension WHERE id=1", null
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("keep-me", cursor.getString(0))
            }
        } finally {
            downgraded.close()
            context.deleteDatabase("busybee_command_centre.db")
        }
    }
}
