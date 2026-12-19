package com.example.bookapp.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase as FrameworkSQLiteDatabase
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import net.zetetic.database.sqlcipher.SQLiteDatabase as CipherSQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Opens Room databases through SQLCipher and upgrades existing plaintext SQLite files
 * without deleting the source until Room has opened the encrypted replacement.
 *
 * The SQLCipher passphrase is random per database. It is wrapped by an Android Keystore
 * AES-GCM key; only the wrapped value is stored in app preferences.
 */
object EncryptedDatabaseSupport {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val WRAPPING_KEY_ALIAS = "tazieh.database.key-wrap.v1"
    private const val PREFERENCES_NAME = "database_encryption_keys"
    private const val KEY_PREFIX = "wrapped_"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val SQLITE_HEADER = "SQLite format 3\u0000"

    private val lock = Any()

    @Volatile
    private var sqlCipherLoaded = false

    /** Must be supplied to every persistent Room database builder. */
    fun openHelperFactory(context: Context, databaseName: String): SupportOpenHelperFactory {
        require(databaseName.isNotBlank() && File(databaseName).name == databaseName) {
            "Invalid database file name."
        }
        val appContext = context.applicationContext
        val passphrase = synchronized(lock) {
            loadSqlCipher()
            val databaseFile = appContext.getDatabasePath(databaseName)
            val value = getOrCreatePassphrase(appContext, databaseName, databaseFile)
            prepareEncryptedFile(databaseFile, value)
            value
        }
        return SupportOpenHelperFactory(passphrase.toByteArray(StandardCharsets.UTF_8))
    }

    /**
     * The plaintext migration backup is removed only after Room has opened the encrypted
     * database successfully, including any Room schema migrations.
     */
    fun roomCallback(context: Context, databaseName: String): RoomDatabase.Callback =
        object : RoomDatabase.Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                val integrityOk = db.query("PRAGMA integrity_check").use { cursor ->
                    cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)
                }
                check(integrityOk) { "Encrypted database integrity check failed: $databaseName" }
                synchronized(lock) {
                    removePlaintextMigrationBackup(context.applicationContext, databaseName)
                }
            }
        }

    private fun loadSqlCipher() {
        if (sqlCipherLoaded) return
        System.loadLibrary("sqlcipher")
        sqlCipherLoaded = true
    }

    private fun getOrCreatePassphrase(
        context: Context,
        databaseName: String,
        databaseFile: File
    ): String {
        val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        val preferenceKey = KEY_PREFIX + databaseName
        val wrapped = preferences.getString(preferenceKey, null)

        if (wrapped != null) {
            return unwrapPassphrase(wrapped)
        }

        // If a database exists but has no wrapped key, only a verified plaintext SQLite
        // database may be migrated. Never replace a key for a file that may already be encrypted.
        if (databaseFile.exists() && databaseFile.length() > 0L && !hasSqliteHeader(databaseFile)) {
            throw IllegalStateException(
                "Database key is missing for a non-plaintext database; preserving the file: $databaseName"
            )
        }

        val randomBytes = ByteArray(32).also(SecureRandom()::nextBytes)
        val passphrase = Base64.encodeToString(randomBytes, Base64.NO_WRAP)
        randomBytes.fill(0)

        val encrypted = wrapPassphrase(passphrase)
        check(preferences.edit().putString(preferenceKey, encrypted).commit()) {
            "Could not persist the wrapped database key: $databaseName"
        }
        return passphrase
    }

    private fun wrappingKey(createIfMissing: Boolean): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        if (!keyStore.containsAlias(WRAPPING_KEY_ALIAS)) {
            check(createIfMissing) { "The Android Keystore wrapping key is missing." }
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            generator.init(
                KeyGenParameterSpec.Builder(
                    WRAPPING_KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
            generator.generateKey()
        }
        return keyStore.getKey(WRAPPING_KEY_ALIAS, null) as? SecretKey
            ?: error("The Android Keystore wrapping key is unavailable.")
    }

    private fun wrapPassphrase(passphrase: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey(createIfMissing = true))
        val encrypted = cipher.doFinal(passphrase.toByteArray(StandardCharsets.UTF_8))
        val payload = cipher.iv + encrypted
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    private fun unwrapPassphrase(encoded: String): String {
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        require(payload.size > 12 + 16) { "Wrapped database key is invalid." }
        val iv = payload.copyOfRange(0, 12)
        val encrypted = payload.copyOfRange(12, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            wrappingKey(createIfMissing = false),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        return String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
    }

    private fun prepareEncryptedFile(databaseFile: File, passphrase: String) {
        val backupFile = plaintextBackupFile(databaseFile)
        val temporaryFile = encryptedTemporaryFile(databaseFile)

        // Recover the source if the process stopped after moving it aside but before
        // promoting the encrypted replacement.
        if (!databaseFile.exists() && backupFile.exists()) {
            check(!hasSqliteSidecars(backupFile)) {
                "The interrupted plaintext recovery copy has SQLite sidecars; preserving the recovery files: ${backupFile.name}"
            }
            check(backupFile.renameTo(databaseFile)) {
                "Could not restore the database after an interrupted encryption: ${databaseFile.name}"
            }
        }

        // An empty main file alongside a plaintext recovery copy is an ambiguous
        // interrupted-promotion state. Do not let Room create a fresh database and
        // later remove the only copy that may contain the user's data.
        if (databaseFile.exists() && databaseFile.length() == 0L && backupFile.exists()) {
            throw IllegalStateException(
                "An empty database and a plaintext recovery copy both exist; preserving both files: ${databaseFile.name}"
            )
        }

        if (!databaseFile.exists() || databaseFile.length() == 0L) {
            check(!hasSqliteSidecars(databaseFile)) {
                "The database file is missing or empty while SQLite sidecars exist; preserving all files: ${databaseFile.name}"
            }
            if (databaseFile.exists()) {
                check(databaseFile.delete()) { "Could not remove an empty database file." }
            }
            return
        }

        if (isHealthyEncryptedDatabase(databaseFile, passphrase)) {
            return
        }

        check(hasSqliteHeader(databaseFile)) {
            "Database is neither a readable encrypted database nor a plaintext SQLite database: ${databaseFile.name}"
        }
        check(!backupFile.exists()) {
            "A plaintext recovery copy already exists; refusing to overwrite it: ${backupFile.name}"
        }

        checkpointPlaintextDatabase(databaseFile)
        if (temporaryFile.exists()) {
            check(temporaryFile.delete()) { "Could not remove an incomplete encryption temporary file." }
        }

        // Some Android/SQLCipher VFS combinations fail to create an ATTACH target
        // that does not yet exist (SQLite error 14). Create the empty file explicitly
        // in the app database directory, then verify it is writable before ATTACH.
        val databaseDirectory = databaseFile.parentFile
            ?: throw IllegalStateException("The database directory is unavailable: ${databaseFile.name}")
        check(databaseDirectory.exists() || databaseDirectory.mkdirs()) {
            "Could not create the database directory: ${databaseDirectory.absolutePath}"
        }
        check(temporaryFile.createNewFile()) {
            "Could not create the encrypted migration file: ${temporaryFile.name}"
        }
        check(temporaryFile.isFile && temporaryFile.canWrite()) {
            "The encrypted migration file is not writable: ${temporaryFile.name}"
        }

        val source = CipherSQLiteDatabase.openDatabase(
            databaseFile.absolutePath,
            byteArrayOf(),
            null,
            CipherSQLiteDatabase.OPEN_READWRITE,
            null
        )
        try {
            source.execSQL(
                "ATTACH DATABASE ? AS encrypted KEY ?",
                arrayOf<Any>(temporaryFile.absolutePath, passphrase)
            )
            source.rawQuery("SELECT sqlcipher_export('encrypted')", null).use { cursor ->
                check(cursor.moveToFirst()) { "SQLCipher export did not return a result." }
            }
            source.execSQL("DETACH DATABASE encrypted")
        } finally {
            source.close()
        }
        removeSqliteSidecars(databaseFile)
        removeSqliteSidecars(temporaryFile)

        check(isHealthyEncryptedDatabase(temporaryFile, passphrase)) {
            "The encrypted database failed validation; the original database was preserved."
        }

        check(databaseFile.renameTo(backupFile)) {
            "Could not preserve the original database before encryption."
        }
        if (!temporaryFile.renameTo(databaseFile)) {
            backupFile.renameTo(databaseFile)
            throw IllegalStateException("Could not install the encrypted database; the original was restored.")
        }

        if (!isHealthyEncryptedDatabase(databaseFile, passphrase)) {
            databaseFile.delete()
            check(backupFile.renameTo(databaseFile)) {
                "Encrypted database validation failed and automatic restoration also failed."
            }
            throw IllegalStateException("Encrypted database validation failed; the original was restored.")
        }
    }

    private fun checkpointPlaintextDatabase(file: File) {
        val database = FrameworkSQLiteDatabase.openDatabase(
            file.absolutePath,
            null,
            FrameworkSQLiteDatabase.OPEN_READWRITE
        )
        try {
            val integrityOk = database.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)
            }
            check(integrityOk) { "The existing plaintext database failed integrity_check; it was not changed." }

            val checkpointOk = database.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { cursor ->
                cursor.moveToFirst() && cursor.getInt(0) == 0
            }
            check(checkpointOk) { "Could not checkpoint the existing database WAL; migration was stopped." }

            val journalMode = database.rawQuery("PRAGMA journal_mode=DELETE", null).use { cursor ->
                check(cursor.moveToFirst()) { "Could not switch the source database to rollback journaling." }
                cursor.getString(0)
            }
            check(journalMode.equals("delete", ignoreCase = true)) {
                "The source database remained in $journalMode journal mode; migration was stopped to preserve SQLite sidecars."
            }
        } finally {
            database.close()
        }
    }

    private fun isHealthyEncryptedDatabase(file: File, passphrase: String): Boolean {
        if (!file.isFile || file.length() == 0L) return false
        val passphraseBytes = passphrase.toByteArray(StandardCharsets.UTF_8)
        return try {
            val database = CipherSQLiteDatabase.openDatabase(
                file.absolutePath,
                passphraseBytes,
                null,
                CipherSQLiteDatabase.OPEN_READONLY,
                null
            )
            try {
                database.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                    cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)
                }
            } finally {
                database.close()
            }
        } catch (_: Exception) {
            false
        } finally {
            passphraseBytes.fill(0)
        }
    }

    private fun hasSqliteHeader(file: File): Boolean {
        if (!file.isFile || file.length() < SQLITE_HEADER.length) return false
        val header = ByteArray(SQLITE_HEADER.length)
        return try {
            FileInputStream(file).use { input ->
                var offset = 0
                while (offset < header.size) {
                    val count = input.read(header, offset, header.size - offset)
                    if (count < 0) return false
                    offset += count
                }
            }
            header.contentEquals(SQLITE_HEADER.toByteArray(StandardCharsets.US_ASCII))
        } catch (_: Exception) {
            false
        }
    }

    private fun hasSqliteSidecars(databaseFile: File): Boolean =
        listOf("-wal", "-shm", "-journal").any { suffix ->
            File(databaseFile.absolutePath + suffix).exists()
        }

    private fun removeSqliteSidecars(databaseFile: File) {
        listOf("-wal", "-shm", "-journal").map { suffix ->
            File(databaseFile.absolutePath + suffix)
        }.filter { it.exists() }.forEach { sidecar ->
            check(sidecar.delete()) {
                "Could not remove a checkpointed SQLite sidecar: ${sidecar.name}"
            }
        }
    }

    private fun plaintextBackupFile(file: File) = File(file.parentFile, file.name + ".plaintext.bak")
    private fun encryptedTemporaryFile(file: File) = File(file.parentFile, file.name + ".encrypted.tmp")

    private fun removePlaintextMigrationBackup(context: Context, databaseName: String) {
        val databaseFile = context.getDatabasePath(databaseName)
        val backup = plaintextBackupFile(databaseFile)
        if (backup.exists()) {
            check(backup.delete()) {
                "The encrypted database is open, but its temporary plaintext recovery copy could not be removed."
            }
        }
        listOf(
            File(backup.absolutePath + "-wal"),
            File(backup.absolutePath + "-shm"),
            File(backup.absolutePath + "-journal"),
            encryptedTemporaryFile(databaseFile)
        ).filter { it.exists() }.forEach { file ->
            check(file.delete()) { "Could not remove a temporary database migration file: ${file.name}" }
        }
    }
}
