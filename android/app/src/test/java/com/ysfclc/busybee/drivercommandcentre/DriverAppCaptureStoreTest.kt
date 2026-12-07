package com.ysfclc.busybee.drivercommandcentre

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DriverAppCaptureStoreTest {
    private val context = RuntimeEnvironment.getApplication()
    private lateinit var store: DriverAppCaptureStore

    @Before
    fun setUp() {
        context.deleteDatabase("busybee_native_app_capture.db")
        store = DriverAppCaptureStore(context)
    }

    @After
    fun tearDown() {
        store.close()
        context.deleteDatabase("busybee_native_app_capture.db")
    }

    @Test
    fun storesLiveUiSourcePickupDropoffAndParserConfidence() {
        val parsed = DriverScreenTextParser.parse(
            platform = "Uber",
            text = "TRIP DETAILS\nPickup\nMain Street 12, Kraków\nDrop-off: Rynek Główny, Kraków\nFare 42.50 PLN\nDistance 8.4 km\nDuration 23 min",
            capturedAt = 1_800_000_000_000L,
            sourceType = "ACCESSIBILITY_UI"
        )!!

        val id = store.save(parsed)
        assertTrue(id > 0L)

        val observation = store.recent().single()
        assertEquals("ACCESSIBILITY_UI", observation.sourceType)
        assertEquals("PACKAGE_SCOPED", observation.captureScope)
        assertEquals("Main Street 12, Kraków", observation.pickup)
        assertEquals("Rynek Główny, Kraków", observation.dropoff)
        assertEquals(0.92, observation.parseConfidence, 0.001)
        assertTrue(observation.visibleText.contains("TRIP DETAILS"))
    }

    @Test
    fun upgradeMarksPreviouslyStoredFullDisplayOcrAsUnscoped() {
        store.close()
        context.deleteDatabase("busybee_native_app_capture.db")
        val legacy = context.openOrCreateDatabase("busybee_native_app_capture.db", 0, null)
        legacy.execSQL(
            """CREATE TABLE observations(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                fingerprint TEXT NOT NULL UNIQUE,
                platform TEXT NOT NULL,
                screen_type TEXT NOT NULL,
                captured_at INTEGER NOT NULL,
                visible_text TEXT NOT NULL,
                detected_amount REAL,
                distance_km REAL,
                duration_minutes REAL,
                source_type TEXT NOT NULL DEFAULT 'MEDIA_PROJECTION_OCR',
                pickup TEXT,
                dropoff TEXT,
                parse_confidence REAL NOT NULL DEFAULT 0.0
            )"""
        )
        legacy.execSQL(
            """INSERT INTO observations(
                fingerprint,platform,screen_type,captured_at,visible_text,source_type,parse_confidence
            ) VALUES('legacy-fingerprint','Uber','offer',1800000000000,'Offer 42 PLN','MEDIA_PROJECTION_OCR',0.56)"""
        )
        legacy.version = 3
        legacy.close()

        store = DriverAppCaptureStore(context)
        val observation = store.recent().single()
        assertEquals("UNSCOPED_LEGACY_FULL_DISPLAY", observation.captureScope)
    }

    @Test
    fun downgradeFromNewerSchemaKeepsRowsAndUnknownColumns() {
        store.close()
        context.deleteDatabase("busybee_native_app_capture.db")
        val newer = context.openOrCreateDatabase("busybee_native_app_capture.db", 0, null)
        newer.execSQL(
            """CREATE TABLE observations(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                fingerprint TEXT,
                platform TEXT NOT NULL,
                screen_type TEXT NOT NULL,
                captured_at INTEGER NOT NULL,
                visible_text TEXT NOT NULL,
                future_payload TEXT
            )"""
        )
        newer.execSQL(
            """INSERT INTO observations(
                fingerprint,platform,screen_type,captured_at,visible_text,future_payload
            ) VALUES('future-fingerprint','Uber','EARNINGS',1800000000000,'Weekly earnings','keep-me')"""
        )
        newer.version = 9
        newer.close()

        store = DriverAppCaptureStore(context)
        val observation = store.recent().single()

        assertEquals("Uber", observation.platform)
        assertEquals("EARNINGS", observation.screenType)
        assertEquals("Weekly earnings", observation.visibleText)
        assertEquals("MEDIA_PROJECTION_OCR", observation.sourceType)
        assertEquals("UNSCOPED_LEGACY_FULL_DISPLAY", observation.captureScope)
        val retainedFutureValue = store.readableDatabase.rawQuery(
            "SELECT future_payload FROM observations WHERE id=?",
            arrayOf(observation.id.toString())
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            cursor.getString(0)
        }
        assertEquals("keep-me", retainedFutureValue)
        assertEquals(4, store.readableDatabase.version)
    }

    @Test
    fun manualOcrObservationKeepsItsSourceAndLowerHeuristicConfidence() {
        val parsed = DriverScreenTextParser.parse(
            platform = "Bolt",
            text = "Weekly earnings\nToday total\n42.50",
            capturedAt = 1_800_000_000_000L
        )!!

        store.save(parsed)
        val observation = store.recent().single()
        assertEquals("MEDIA_PROJECTION_OCR", observation.sourceType)
        assertEquals("UNSCOPED_LEGACY_FULL_DISPLAY", observation.captureScope)
        assertEquals(0.56, observation.parseConfidence, 0.001)
    }
}
