package org.intelehealth.cms.core.internal.store

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.intelehealth.cms.core.SecureStore
import java.security.SecureRandom

private const val DB_KEY_BYTES = 32

@Database(entities = [OutboxEntity::class, CacheEntity::class], version = 2, exportSchema = true)
internal abstract class CmsDatabase : RoomDatabase() {
    abstract fun outbox(): OutboxDao

    abstract fun cache(): CacheDao

    companion object {
        private const val NAME = "org.intelehealth.cms.db"
        private const val KEY_DB = "store.dbKey"
        private const val TAG = "IntelehealthCms"
        private const val STATE_PREFS = "org.intelehealth.cms.db.state"
        private const val KEY_FAILURES = "keyFailures"
        private const val MAX_KEY_FAILURES = 3

        /**
         * Room on SQLCipher; the database key is random and kept in the [SecureStore].
         *
         * The database is replaced by an empty one only when it can never be opened again: SQLCipher
         * says the key is wrong, or the key is gone (missing, or unreadable on [MAX_KEY_FAILURES]
         * starts in a row, e.g. after a restore to another phone). Its queued writes are then lost;
         * evidence files in the vault are not. Any other error (disk full, I/O, a failed
         * migration) is thrown and the data kept, so the next start can try again.
         */
        fun open(
            context: Context,
            secureStore: SecureStore,
        ): CmsDatabase {
            System.loadLibrary("sqlcipher")
            val db = build(context, databaseKey(context, secureStore))
            return try {
                // SQLCipher checks the key only on first access; do it now, not in a sync later.
                db.openHelper.writableDatabase
                db
            } catch (
                @Suppress("TooGenericExceptionCaught") e: RuntimeException,
            ) {
                db.close()
                if (!e.isWrongKey()) throw e
                Log.w(TAG, "Local CMS database key does not match; starting a new database")
                context.deleteDatabase(NAME)
                build(context, newKey(secureStore))
            }
        }

        private fun build(
            context: Context,
            key: ByteArray,
        ): CmsDatabase =
            Room
                .databaseBuilder(context, CmsDatabase::class.java, NAME)
                .openHelperFactory(SupportOpenHelperFactory(key))
                .addMigrations(MIGRATION_1_2)
                .build()

        /**
         * The stored key, read twice in case the Keystore is briefly unavailable. Never replaced
         * while it may still come back: an unreadable key fails this start and keeps the data,
         * up to [MAX_KEY_FAILURES] starts in a row.
         */
        private fun databaseKey(
            context: Context,
            store: SecureStore,
        ): ByteArray {
            val failures = context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)
            (store.get(KEY_DB) ?: store.get(KEY_DB))?.let {
                failures.edit().remove(KEY_FAILURES).apply()
                return Base64.decode(it, Base64.NO_WRAP)
            }
            val exists = context.getDatabasePath(NAME).exists()
            val count = failures.getInt(KEY_FAILURES, 0) + 1
            if (exists && store.contains(KEY_DB) && count < MAX_KEY_FAILURES) {
                failures.edit().putInt(KEY_FAILURES, count).apply()
                error("Local CMS database key unreadable ($count); kept for the next start")
            }
            if (exists) {
                Log.w(TAG, "Local CMS database key lost; starting a new database")
                context.deleteDatabase(NAME)
            }
            failures.edit().remove(KEY_FAILURES).apply()
            return newKey(store)
        }

        /** SQLCipher's "file is not a database" (SQLITE_NOTADB): the key does not match. */
        private fun Throwable.isWrongKey(): Boolean =
            generateSequence(this) { it.cause }.any {
                it.javaClass.simpleName == "SQLiteNotADatabaseException" ||
                    it.message?.contains("file is not a database", ignoreCase = true) == true
            }

        private fun newKey(store: SecureStore): ByteArray {
            val key = ByteArray(DB_KEY_BYTES).also(SecureRandom()::nextBytes)
            store.put(KEY_DB, Base64.encodeToString(key, Base64.NO_WRAP))
            return key
        }
    }
}

/** Adds the outbox send order; existing rows keep their insertion order. */
internal val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE outbox ADD COLUMN seq INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE outbox SET seq = rowid")
        }
    }
