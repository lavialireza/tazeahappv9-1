package com.example.bookapp.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import java.io.File
import java.io.FileInputStream
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Device-level coverage for the plaintext-to-SQLCipher transition.
 *
 * These tests intentionally use real Android SQLite, Android Keystore and SQLCipher
 * rather than mocking the migration path.
 */
@RunWith(AndroidJUnit4::class)
class EncryptedDatabaseSupportInstrumentedTest {
    private lateinit var context: Context
    private val databaseNames = mutableListOf<String>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        databaseNames.forEach { name ->
            context.deleteDatabase(name)
            context.getSharedPreferences("database_encryption_keys", Context.MODE_PRIVATE)
                .edit()
                .remove("wrapped_$name")
                .commit()
            val file = context.getDatabasePath(name)
            listOf(
                File(file.absolutePath + ".plaintext.bak"),
                File(file.absolutePath + ".encrypted.tmp"),
                File(file.absolutePath + ".plaintext.bak-wal"),
                File(file.absolutePath + ".plaintext.bak-shm"),
                File(file.absolutePath + ".plaintext.bak-journal")
            ).forEach { it.delete() }
        }
    }

    @Test
    fun migratesExistingPlaintextDatabasePreservesRowsAndReopensEncryptedFile() {
        val name = newDatabaseName()
        val originalRows = listOf("متن نخست", "داده دوم", "row-003")
        createPlaintextDatabase(name, originalRows)

        val firstHelper = openEncryptedHelper(name)
        try {
            assertRows(firstHelper.writableDatabase, originalRows)
            assertFalse("The migrated file must not retain the SQLite plaintext header.", hasPlaintextHeader(databaseFile(name)))
            EncryptedDatabaseSupport.roomCallback(context, name).onOpen(firstHelper.writableDatabase)
        } finally {
            firstHelper.close()
        }

        assertFalse("The plaintext recovery copy is removed only after successful open.", plaintextBackup(name).exists())

        val reopened = openEncryptedHelper(name)
        try {
            assertRows(reopened.writableDatabase, originalRows)
            assertFalse(hasPlaintextHeader(databaseFile(name)))
        } finally {
            reopened.close()
        }
    }

    @Test
    fun restoresPlaintextBackupAfterSimulatedInterruptionBeforeEncryptedPromotion() {
        val name = newDatabaseName()

        // First call provisions and persists the wrapped key without creating a database.
        EncryptedDatabaseSupport.openHelperFactory(context, name)
        val rows = listOf("recovery-one", "recovery-two")
        createPlaintextDatabase(name, rows)

        // Simulate process death after the source was renamed to the recovery file.
        assertTrue(databaseFile(name).renameTo(plaintextBackup(name)))
        assertFalse(databaseFile(name).exists())

        val helper = openEncryptedHelper(name)
        try {
            assertRows(helper.writableDatabase, rows)
            assertFalse(hasPlaintextHeader(databaseFile(name)))
            EncryptedDatabaseSupport.roomCallback(context, name).onOpen(helper.writableDatabase)
        } finally {
            helper.close()
        }

        assertFalse(plaintextBackup(name).exists())
        val reopened = openEncryptedHelper(name)
        try {
            assertRows(reopened.writableDatabase, rows)
        } finally {
            reopened.close()
        }
    }

    @Test
    fun refusesInterruptedBackupWhenWalSidecarExistsAndPreservesRecoveryFiles() {
        val name = newDatabaseName()
        EncryptedDatabaseSupport.openHelperFactory(context, name)
        createPlaintextDatabase(name, listOf("recovery-data"))
        val backup = plaintextBackup(name)
        assertTrue(databaseFile(name).renameTo(backup))
        val backupWal = File(backup.absolutePath + "-wal")
        val originalWal = byteArrayOf(0x42, 0x41, 0x43, 0x4B, 0x55, 0x50, 0x2D, 0x57, 0x41, 0x4C)
        backupWal.writeBytes(originalWal)

        val failure = runCatching { EncryptedDatabaseSupport.openHelperFactory(context, name) }.exceptionOrNull()

        assertTrue("A recovery backup with a WAL sidecar must stop safely.", failure is IllegalStateException)
        assertFalse(databaseFile(name).exists())
        assertTrue(backup.exists())
        assertArrayEquals(originalWal, backupWal.readBytes())
    }

    @Test
    fun refusesMissingDatabaseWhenWalSidecarExistsAndPreservesSidecar() {
        val name = newDatabaseName()
        EncryptedDatabaseSupport.openHelperFactory(context, name)
        val wal = sidecarFile(name, "-wal")
        val originalWal = byteArrayOf(0x57, 0x41, 0x4C, 0x2D, 0x44, 0x41, 0x54, 0x41)
        wal.writeBytes(originalWal)

        val failure = runCatching { EncryptedDatabaseSupport.openHelperFactory(context, name) }.exceptionOrNull()

        assertTrue("A missing database with a WAL sidecar must stop safely.", failure is IllegalStateException)
        assertFalse(databaseFile(name).exists())
        assertArrayEquals(originalWal, wal.readBytes())
    }

    @Test
    fun refusesEmptyDatabaseWhenJournalSidecarExistsAndPreservesBothFiles() {
        val name = newDatabaseName()
        EncryptedDatabaseSupport.openHelperFactory(context, name)
        databaseFile(name).writeBytes(byteArrayOf())
        val journal = sidecarFile(name, "-journal")
        val originalJournal = byteArrayOf(0x4A, 0x4F, 0x55, 0x52, 0x4E, 0x41, 0x4C)
        journal.writeBytes(originalJournal)

        val failure = runCatching { EncryptedDatabaseSupport.openHelperFactory(context, name) }.exceptionOrNull()

        assertTrue("An empty database with a journal sidecar must stop safely.", failure is IllegalStateException)
        assertTrue(databaseFile(name).exists())
        assertEquals(0L, databaseFile(name).length())
        assertArrayEquals(originalJournal, journal.readBytes())
    }

    @Test
    fun refusesEmptyDatabaseWhenPlaintextRecoveryBackupExistsAndPreservesBothFiles() {
        val name = newDatabaseName()
        EncryptedDatabaseSupport.openHelperFactory(context, name)
        val rows = listOf("preserve-this-row", "and-this-row")
        createPlaintextDatabase(name, rows)

        val backup = plaintextBackup(name)
        assertTrue(databaseFile(name).renameTo(backup))
        val originalBackup = backup.readBytes()
        databaseFile(name).writeBytes(byteArrayOf())

        val failure = runCatching { EncryptedDatabaseSupport.openHelperFactory(context, name) }.exceptionOrNull()

        assertTrue(
            "An empty main file beside a plaintext recovery backup must stop safely.",
            failure is IllegalStateException
        )
        assertTrue("The empty main file must be preserved for diagnosis.", databaseFile(name).exists())
        assertEquals(0L, databaseFile(name).length())
        assertTrue("The plaintext recovery copy must remain available.", backup.exists())
        assertArrayEquals("The recovery copy must remain byte-for-byte unchanged.", originalBackup, backup.readBytes())
    }

    @Test
    fun refusesMigrationWhenWalCheckpointIsBlockedAndPreservesSourceFiles() {
        val name = newDatabaseName()
        val file = databaseFile(name)
        val writer = SQLiteDatabase.openDatabase(
            file.absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY
        )
        var reader: SQLiteDatabase? = null
        var readerCursor: android.database.Cursor? = null
        try {
            val journalMode = writer.rawQuery("PRAGMA journal_mode=WAL", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getString(0)
            }
            assertEquals("wal", journalMode)
            writer.execSQL("CREATE TABLE sample_rows (id INTEGER PRIMARY KEY AUTOINCREMENT, value TEXT NOT NULL)")
            writer.execSQL("INSERT INTO sample_rows(value) VALUES (?)", arrayOf("before-reader"))

            reader = SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            // A live Cursor alone does not reliably pin a WAL read snapshot: Android's
            // CursorWindow may finish the query and release its implicit read transaction.
            // Keep an explicit deferred read transaction open across the writer commit so
            // wal_checkpoint(TRUNCATE) is genuinely blocked by an older reader snapshot.
            reader.execSQL("BEGIN DEFERRED TRANSACTION")
            readerCursor = reader.rawQuery("SELECT value FROM sample_rows ORDER BY id", null)
            assertTrue(readerCursor.moveToFirst())
            assertEquals("before-reader", readerCursor.getString(0))

            // Add a WAL frame after the pinned reader snapshot so TRUNCATE cannot complete.
            writer.execSQL("INSERT INTO sample_rows(value) VALUES (?)", arrayOf("after-reader"))
            val wal = sidecarFile(name, "-wal")
            assertTrue("The test must create a non-empty WAL sidecar.", wal.isFile && wal.length() > 0L)
            val originalWal = wal.readBytes()

            val failure = runCatching {
                EncryptedDatabaseSupport.openHelperFactory(context, name)
            }.exceptionOrNull()

            assertTrue("Migration must stop when the WAL cannot be checkpointed.", failure != null)
            assertTrue("The plaintext source database must remain available.", file.exists())
            assertTrue("The WAL sidecar must not be deleted after a failed checkpoint.", wal.exists())
            assertArrayEquals("The WAL sidecar must remain unchanged.", originalWal, wal.readBytes())
            assertFalse("No recovery rename may happen before a successful checkpoint.", plaintextBackup(name).exists())
        } finally {
            readerCursor?.close()
            // Release the explicit read snapshot only after the migration attempt and
            // byte-for-byte preservation assertions have completed.
            runCatching { reader?.execSQL("ROLLBACK") }
            reader?.close()
            writer.close()
        }

        val reopened = SQLiteDatabase.openDatabase(
            file.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )
        try {
            val values = mutableListOf<String>()
            reopened.rawQuery("SELECT value FROM sample_rows ORDER BY id", null).use { cursor ->
                while (cursor.moveToNext()) values += cursor.getString(0)
            }
            assertEquals(listOf("before-reader", "after-reader"), values)
        } finally {
            reopened.close()
        }
    }

    @Test
    fun refusesUnknownNonSqliteFileWithoutOverwritingIt() {
        val name = newDatabaseName()
        EncryptedDatabaseSupport.openHelperFactory(context, name)

        val original = byteArrayOf(0x54, 0x41, 0x5A, 0x49, 0x45, 0x48, 0x2D, 0x44, 0x41, 0x54, 0x41)
        databaseFile(name).writeBytes(original)

        val failure = runCatching { EncryptedDatabaseSupport.openHelperFactory(context, name) }.exceptionOrNull()

        assertTrue("An unknown file must stop migration instead of being replaced.", failure is IllegalStateException)
        assertArrayEquals(original, databaseFile(name).readBytes())
    }

    private fun newDatabaseName(): String =
        ("encrypted_test_" + UUID.randomUUID().toString().replace("-", "") + ".db").also(databaseNames::add)

    private fun databaseFile(name: String): File =
        context.getDatabasePath(name).also { it.parentFile?.mkdirs() }

    private fun plaintextBackup(name: String): File =
        File(databaseFile(name).parentFile, databaseFile(name).name + ".plaintext.bak")

    private fun sidecarFile(name: String, suffix: String): File =
        File(databaseFile(name).absolutePath + suffix)

    private fun createPlaintextDatabase(name: String, rows: List<String>) {
        val database = SQLiteDatabase.openDatabase(
            databaseFile(name).absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY
        )
        try {
            database.execSQL("CREATE TABLE sample_rows (id INTEGER PRIMARY KEY AUTOINCREMENT, value TEXT NOT NULL)")
            rows.forEach { value ->
                database.execSQL("INSERT INTO sample_rows(value) VALUES (?)", arrayOf(value))
            }
            database.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
        } finally {
            database.close()
        }
    }

    private fun openEncryptedHelper(name: String): SupportSQLiteOpenHelper {
        val factory = EncryptedDatabaseSupport.openHelperFactory(context, name)
        return factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
    }

    private fun assertRows(database: SupportSQLiteDatabase, expected: List<String>) {
        val actual = mutableListOf<String>()
        database.query("SELECT value FROM sample_rows ORDER BY id").use { cursor ->
            while (cursor.moveToNext()) actual += cursor.getString(0)
        }
        assertEquals(expected, actual)
    }

    private fun hasPlaintextHeader(file: File): Boolean {
        if (!file.isFile || file.length() < 16L) return false
        val header = ByteArray(16)
        FileInputStream(file).use { input ->
            var offset = 0
            while (offset < header.size) {
                val count = input.read(header, offset, header.size - offset)
                if (count < 0) return false
                offset += count
            }
        }
        return header.contentEquals("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII))
    }
}
