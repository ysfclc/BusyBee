package com.ysfclc.busybee.drivercommandcentre

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DriverMirrorStoreTest {
    private val databaseName = "busybee_driver_mirror.db"

    private fun newStore(): DriverMirrorStore {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(databaseName)
        return DriverMirrorStore(context)
    }

    @Test
    fun downgradeFromNewerSchemaPreservesMirrorEvidenceAndUnknownColumns() {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(databaseName)
        val newer = context.openOrCreateDatabase(databaseName, 0, null)
        newer.execSQL(
            """CREATE TABLE imports(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                source_name TEXT NOT NULL,
                imported_at INTEGER NOT NULL,
                row_count INTEGER NOT NULL,
                inserted_count INTEGER NOT NULL,
                future_import TEXT
            )"""
        )
        newer.execSQL(
            """CREATE TABLE raw_evidence(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                import_id INTEGER NOT NULL,
                row_number INTEGER NOT NULL,
                fingerprint TEXT NOT NULL,
                raw TEXT NOT NULL,
                source_name TEXT NOT NULL,
                future_evidence TEXT
            )"""
        )
        newer.execSQL(
            """CREATE TABLE records(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                fingerprint TEXT NOT NULL UNIQUE,
                import_id INTEGER NOT NULL,
                platform TEXT NOT NULL,
                record_type TEXT NOT NULL,
                external_id TEXT,
                occurred_at TEXT,
                pickup TEXT,
                dropoff TEXT,
                distance_km REAL,
                gross REAL,
                fees REAL,
                bonus REAL,
                currency TEXT NOT NULL,
                status TEXT,
                raw TEXT NOT NULL,
                source_name TEXT NOT NULL,
                future_record TEXT
            )"""
        )
        newer.execSQL(
            """CREATE TABLE provider_events(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                provider TEXT NOT NULL,
                dedupe_key TEXT NOT NULL,
                event_time INTEGER NOT NULL,
                received_at INTEGER NOT NULL,
                event_blob TEXT NOT NULL,
                future_event TEXT,
                UNIQUE(provider,dedupe_key)
            )"""
        )
        newer.execSQL(
            """INSERT INTO imports(id,source_name,imported_at,row_count,inserted_count,future_import)
               VALUES(1,'uber-export.csv',1800000000000,1,1,'keep-import')"""
        )
        newer.execSQL(
            """INSERT INTO raw_evidence(id,import_id,row_number,fingerprint,raw,source_name,future_evidence)
               VALUES(1,1,1,'trip-fingerprint','pickup=Old Town','uber-export.csv','keep-evidence')"""
        )
        newer.execSQL(
            """INSERT INTO records(
                id,fingerprint,import_id,platform,record_type,occurred_at,pickup,dropoff,distance_km,
                gross,fees,bonus,currency,status,raw,source_name,future_record
            ) VALUES(
                1,'trip-fingerprint',1,'Uber','trip','2026-12-01T10:00:00Z',
                'Old Town','Kazimierz',8.4,42.50,8.50,2.00,'PLN','driver-reviewed',
                'Original trip evidence','uber-export.csv','keep-record'
            )"""
        )
        newer.execSQL(
            """INSERT INTO provider_events(id,provider,dedupe_key,event_time,received_at,event_blob,future_event)
               VALUES(1,'UBER','event-1',1800000000000,1800000000100,'event-json','keep-event')"""
        )
        newer.version = 9
        newer.close()

        val store = DriverMirrorStore(context)
        try {
            val record = store.recent().single()
            assertEquals("Uber", record.platform)
            assertEquals("trip", record.type)
            assertEquals(42.50, record.gross!!, 0.001)
            assertEquals(8.4, record.distanceKm!!, 0.001)
            assertEquals(null, record.durationMinutes)
            assertEquals(null, record.parseConfidence)
            assertEquals(42.50, store.summary().gross!!, 0.001)
            assertEquals("uber-export.csv · 1 new / 1 rows", store.importHistory().single())
            assertTrue(store.evidencePreview().single().contains("Original").not())
            assertTrue(store.evidencePreview().single().contains("pickup=Old Town"))
            assertEquals(listOf("event-json"), store.providerEventBlobs(10))
            val futureValues = store.readableDatabase.rawQuery(
                """SELECT i.future_import,e.future_evidence,r.future_record,p.future_event
                   FROM imports i
                   JOIN raw_evidence e ON e.import_id=i.id
                   JOIN records r ON r.import_id=i.id
                   JOIN provider_events p ON p.dedupe_key='event-1'
                   WHERE i.id=1""".trimIndent(),
                null
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                listOf(cursor.getString(0),cursor.getString(1),cursor.getString(2),cursor.getString(3))
            }
            assertEquals(listOf("keep-import","keep-evidence","keep-record","keep-event"), futureValues)
            assertEquals(4, store.readableDatabase.version)
        } finally {
            store.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun retainsEveryRawImportRowWhileDeduplicatingCanonicalRecordsAcrossBatches() {
        val store = newStore()
        try {
            val trip = mapOf(
                "platform" to "Uber",
                "record_type" to "trip",
                "external_id" to "ride-123",
                "occurred_at" to "2026-11-12T10:15:00+01:00",
                "pickup" to "Old Town, Krakow",
                "dropoff" to "Kazimierz",
                "distance_km" to "8.4",
                "gross" to "42.50",
                "fees" to "8.50",
                "bonus" to "2.00",
                "currency" to "PLN"
            )

            assertEquals(2 to 1, store.importRows("uber-export.csv", listOf(trip, trip)))
            assertEquals(1 to 0, store.importRows("uber-export-resend.csv", listOf(trip)))

            val summary = store.summary()
            assertEquals(1, summary.records)
            assertEquals(1, summary.trips)
            assertEquals(2, summary.imports)

            val evidence = store.evidencePreview(10)
            assertEquals(3, evidence.size)
            assertTrue(evidence.any { it.startsWith("uber-export.csv · row 1") })
            assertTrue(evidence.any { it.startsWith("uber-export.csv · row 2") })
            assertTrue(evidence.any { it.startsWith("uber-export-resend.csv · row 1") })
            assertTrue(evidence.any { it.contains("pickup=Old Town, Krakow") })

            val history = store.importHistory()
            assertEquals(2, history.size)
            assertTrue(history.any { it.contains("1 new / 2 rows") })
            assertTrue(history.any { it.contains("0 new / 1 rows") })
        } finally {
            store.close()
            RuntimeEnvironment.getApplication().deleteDatabase(databaseName)
        }
    }

    @Test
    fun csvImportWithoutCurrencyRemainsUnknownAndIsExcludedFromPlnEarnings() {
        val store = newStore()
        try {
            val row = mapOf(
                "platform" to "Uber",
                "record_type" to "completed_trip",
                "gross" to "25.00",
                "fees" to "3.00",
                "bonus" to "1.00"
            )
            assertEquals(1 to 1, store.importRows("missing-currency.csv", listOf(row)))

            val record = store.recent(10).single()
            assertEquals("", record.currency)
            assertEquals(1, store.summary().trips)
            assertEquals(null, store.summary().gross)
            assertEquals(null, store.summary().knownNet)
            assertEquals(0, store.summary().nonPlnRecords)
        } finally {
            store.close()
            RuntimeEnvironment.getApplication().deleteDatabase(databaseName)
        }
    }

    @Test
    fun csvImportRejectsMalformedCurrencyAndRollsBackEvidenceAndImport() {
        val store = newStore()
        try {
            val row = mapOf(
                "platform" to "Bolt",
                "record_type" to "completed_trip",
                "gross" to "25.00",
                "currency" to "ZZZ"
            )
            assertThrows(IllegalArgumentException::class.java) {
                store.importRows("bad-currency.csv", listOf(row))
            }
            assertEquals(0, store.summary().records)
            assertEquals(0, store.summary().imports)
            assertTrue(store.evidencePreview(10).isEmpty())
        } finally {
            store.close()
            RuntimeEnvironment.getApplication().deleteDatabase(databaseName)
        }
    }

    @Test
    fun reviewedObservationDoesNotInferPlnWhenCurrencyIsUnknown() {
        val store = newStore()
        try {
            val id = store.saveReviewedNativeObservation(
                platform = "Uber",
                recordType = "observation",
                capturedAt = 1_796_000_000_000L,
                visibleText = "Driver app screen with no verified event type",
                gross = 18.50,
                fees = null,
                bonus = null,
                distanceKm = null,
                durationMinutes = null
            )

            val record = store.recent(10).single { it.id == id }
            assertEquals("observation", record.type)
            assertEquals("", record.currency)
            assertEquals(18.50, record.gross!!, 0.001)
            assertTrue(record.raw.contains("no verified event type"))
            assertTrue(store.evidencePreview(10).any { it.contains("no verified event type") })
            assertEquals(0, store.summary().trips)
            assertEquals(null, store.summary().gross)
            assertEquals(null, store.summary().knownNet)
        } finally {
            store.close()
            RuntimeEnvironment.getApplication().deleteDatabase(databaseName)
        }
    }

    @Test
    fun reviewedRecordRejectsMalformedCurrencyInsteadOfNormalizingIt() {
        val store = newStore()
        try {
            assertThrows(IllegalArgumentException::class.java) {
                store.saveReviewedNativeObservation(
                    platform = "Bolt",
                    recordType = "trip",
                    capturedAt = 1_796_000_000_000L,
                    visibleText = "Driver reviewed trip",
                    gross = 12.0,
                    fees = null,
                    bonus = null,
                    distanceKm = null,
                    durationMinutes = null,
                    currency = "PLN1"
                )
            }
            assertEquals(0, store.summary().records)
            assertTrue(store.evidencePreview(10).isEmpty())
        } finally {
            store.close()
            RuntimeEnvironment.getApplication().deleteDatabase(databaseName)
        }
    }

    @Test
    fun rollsBackImportBatchAndEvidenceWhenARowFailsMidTransaction() {
        val store = newStore()
        try {
            val validTrip = mapOf(
                "platform" to "Bolt",
                "record_type" to "trip",
                "external_id" to "bolt-456",
                "gross" to "30.00"
            )
            val failingRow = object : Map<String, String> {
                override val entries: Set<Map.Entry<String, String>> = emptySet()
                override val keys: Set<String> = emptySet()
                override val values: Collection<String> = emptyList()
                override val size: Int = 0
                override fun containsKey(key: String) = false
                override fun containsValue(value: String) = false
                override fun isEmpty() = true
                override fun get(key: String): String? = throw IllegalStateException("injected row failure")
            }

            assertThrows(IllegalStateException::class.java) {
                store.importRows("broken-batch.csv", listOf(validTrip, failingRow))
            }

            assertEquals(0, store.summary().records)
            assertEquals(0, store.summary().imports)
            assertTrue(store.importHistory().isEmpty())
            assertTrue(store.evidencePreview(10).isEmpty())
        } finally {
            store.close()
            RuntimeEnvironment.getApplication().deleteDatabase(databaseName)
        }
    }
}
