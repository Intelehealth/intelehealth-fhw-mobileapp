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

        /**
         * Room on SQLCipher; the database key is random and kept in the [SecureStore].
         *
         * A database that cannot be opened with the stored key (the key was lost, e.g. after a
         * restore to another phone) is replaced by an empty one instead of failing on every
         * launch. Its queued writes are lost; evidence files in the vault are not.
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
            } catch (e: IllegalStateException) {
                // Room's own errors (e.g. a missing migration): a bug, never a reason to wipe data.
                throw e
            } catch (
                @Suppress("TooGenericExceptionCaught") e: RuntimeException,
            ) {
                db.close()
                Log.w(TAG, "Local CMS database could not be opened (${e::class.java.simpleName}); starting a new one")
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
         * while it is still readable: a new key would make the existing database unreadable.
         */
        private fun databaseKey(
            context: Context,
            store: SecureStore,
        ): ByteArray {
            (store.get(KEY_DB) ?: store.get(KEY_DB))?.let { return Base64.decode(it, Base64.NO_WRAP) }
            if (store.contains(KEY_DB) || context.getDatabasePath(NAME).exists()) {
                // The key is gone, so the database can never be opened again.
                Log.w(TAG, "Local CMS database key unavailable; starting a new database")
                context.deleteDatabase(NAME)
            }
            return newKey(store)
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
