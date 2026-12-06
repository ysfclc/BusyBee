package com.ysfclc.busybee.drivercommandcentre

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DriverCommandStoreDowngradeTest {
    private val context = RuntimeEnvironment.getApplication()
    private var store: DriverCommandStore? = null

    @Before
    fun setUp() {
        context.deleteDatabase("busybee_command_centre.db")
    }

    @After
    fun tearDown() {
        store?.close()
        context.deleteDatabase("busybee_command_centre.db")
    }

    @Test
    fun newerDatabaseVersionIsOpenedWithoutDeletingExistingOrUnknownData() {
        val original = DriverCommandStore(context)
        original.saveOffer(
            DriverOffer(
                platform = "bolt",
                fare = 24.5,
                pickupKm = 1.2,
                tripKm = 8.4,
                durationMin = 22.0,
                currency = "PLN"
            )
        )
        original.close()

        // Simulate a prior app build that advanced SQLite user_version and added
        // an unrelated table. A downgrade must preserve both, not reset the DB.
        val futureDb = context.openOrCreateDatabase(
            "busybee_command_centre.db",
            Context.MODE_PRIVATE,
            null
        )
        futureDb.execSQL("CREATE TABLE future_build_data(id INTEGER PRIMARY KEY, payload TEXT)")
        futureDb.execSQL("INSERT INTO future_build_data(payload) VALUES('keep-me')")
        futureDb.version = 5
        futureDb.close()

        store = DriverCommandStore(context)
        val current = store!!

        assertEquals(1, current.offers().size)
        assertEquals("bolt", current.offers().single().platform)
        assertEquals("PLN", current.offers().single().currency)
        assertEquals(4, current.readableDatabase.version)

        current.readableDatabase.rawQuery(
            "SELECT payload FROM future_build_data",
            null
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("keep-me", cursor.getString(0))
        }

        // All tables used by the current map-first screen remain queryable.
        assertTrue(current.roadReports().isEmpty())
        assertTrue(current.notices().isEmpty())
        assertTrue(current.items().isEmpty())
        assertTrue(current.whatsappGroups().isEmpty())
    }


    @Test
    fun versionThreeOffersGainNullableCurrencyWithoutLosingExistingRows() {
        val legacy = context.openOrCreateDatabase(
            "busybee_command_centre.db",
            Context.MODE_PRIVATE,
            null
        )
        legacy.execSQL(
            """CREATE TABLE offers(
                id INTEGER PRIMARY KEY AUTOINCREMENT, platform TEXT NOT NULL, pickup TEXT, destination TEXT,
                fare REAL NOT NULL, bonus REAL NOT NULL, pickup_km REAL NOT NULL, trip_km REAL NOT NULL,
                duration_min REAL NOT NULL, passenger_rating REAL, captured_at INTEGER NOT NULL,
                source TEXT NOT NULL, raw TEXT, status TEXT NOT NULL)"""
        )
        legacy.execSQL(
            """INSERT INTO offers(platform,pickup,destination,fare,bonus,pickup_km,trip_km,duration_min,
               passenger_rating,captured_at,source,raw,status)
               VALUES('uber','A','B',40,0,2,8,20,NULL,1700000000000,'legacy','', 'pending')"""
        )
        legacy.execSQL(
            """INSERT INTO offers(platform,pickup,destination,fare,bonus,pickup_km,trip_km,duration_min,
               passenger_rating,captured_at,source,raw,status)
               VALUES('bolt','C','D',25,0,1,6,18,NULL,1700000001000,'manual','', 'pending')"""
        )
        legacy.version = 3
        legacy.close()

        store = DriverCommandStore(context)
        val offers = store!!.offers()
        assertEquals(2, offers.size)
        assertEquals(4, store!!.readableDatabase.version)
        val captured = offers.single { it.platform == "uber" }
        val manual = offers.single { it.platform == "bolt" }
        assertEquals(40.0, captured.fare, 0.0)
        assertTrue(captured.currency == null)
        assertEquals("PLN", manual.currency)
    }

    @Test
    fun partiallyAppliedVersionOneMigrationPreservesExistingColumnAndRow() {
        val legacy = context.openOrCreateDatabase(
            "busybee_command_centre.db",
            Context.MODE_PRIVATE,
            null
        )
        legacy.execSQL(
            """CREATE TABLE driver_items(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                kind TEXT NOT NULL,
                title TEXT NOT NULL,
                details TEXT,
                due_at INTEGER,
                amount REAL,
                uri TEXT,
                done INTEGER NOT NULL DEFAULT 0,
                recurrence TEXT
            )"""
        )
        legacy.execSQL(
            """INSERT INTO driver_items(kind,title,details,due_at,amount,uri,done,recurrence)
               VALUES('insurance','Renew policy','Existing record',1800000000000,125.0,NULL,0,'yearly')"""
        )
        // Schema version 1 normally predates both v2 columns, but this fixture
        // represents an interrupted/experimental migration that already added one.
        legacy.version = 1
        legacy.close()

        store = DriverCommandStore(context)
        val current = store!!
        val item = current.items().single()

        assertEquals(4, current.readableDatabase.version)
        assertEquals("insurance", item.kind)
        assertEquals("Renew policy", item.title)
        assertEquals("Existing record", item.details)
        assertEquals(1_800_000_000_000L, item.dueAt)
        assertEquals(125.0, item.amount!!, 0.0)
        assertEquals("yearly", item.recurrence)
        assertTrue(item.completedAt == null)
    }
}
