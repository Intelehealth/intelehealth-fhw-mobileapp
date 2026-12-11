package org.intelehealth.cms.core.internal.store

import android.content.Context
import android.util.Base64
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.intelehealth.cms.core.SecureStore
import java.security.SecureRandom

private const val DB_KEY_BYTES = 32

@Database(entities = [OutboxEntity::class, CacheEntity::class], version = 1, exportSchema = true)
internal abstract class CmsDatabase : RoomDatabase() {
    abstract fun outbox(): OutboxDao

    abstract fun cache(): CacheDao

    companion object {
        private const val NAME = "org.intelehealth.cms.db"
        private const val KEY_DB = "store.dbKey"

        /** Room on SQLCipher; the database key is random and kept in the [SecureStore]. */
        fun open(
            context: Context,
            secureStore: SecureStore,
        ): CmsDatabase {
            System.loadLibrary("sqlcipher")
            val key =
                secureStore.get(KEY_DB)
                    ?: Base64
                        .encodeToString(ByteArray(DB_KEY_BYTES).also(SecureRandom()::nextBytes), Base64.NO_WRAP)
                        .also { secureStore.put(KEY_DB, it) }
            return Room
                .databaseBuilder(context, CmsDatabase::class.java, NAME)
                .openHelperFactory(SupportOpenHelperFactory(Base64.decode(key, Base64.NO_WRAP)))
                .build()
        }
    }
}
