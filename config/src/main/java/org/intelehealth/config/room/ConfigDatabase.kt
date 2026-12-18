package org.intelehealth.config.room

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.intelehealth.config.room.dao.ActiveSectionDao
import org.intelehealth.config.room.dao.ConfigDao
import org.intelehealth.config.room.dao.FeatureActiveStatusDao
import org.intelehealth.config.room.dao.LanguageDao
import org.intelehealth.config.room.dao.PatientDiagnosticsDao
import org.intelehealth.config.room.dao.PatientRegFieldDao
import org.intelehealth.config.room.dao.PatientVitalDao
import org.intelehealth.config.room.dao.SpecializationDao
import org.intelehealth.config.room.entity.ActiveLanguage
import org.intelehealth.config.room.entity.ActiveSection
import org.intelehealth.config.room.entity.ConfigDictionary
import org.intelehealth.config.room.entity.Diagnostics
import org.intelehealth.config.room.entity.FeatureActiveStatus
import org.intelehealth.config.room.entity.PatientRegistrationFields
import org.intelehealth.config.room.entity.PatientVital
import org.intelehealth.config.room.entity.Specialization
import java.util.Locale

/**
 * Created by Vaghela Mithun R. on 15-03-2024 - 15:43.
 * Email : mithun@intelehealth.org
 * Mob   : +919727206702
 **/
@Database(
    entities = [
        ConfigDictionary::class,
        Specialization::class,
        ActiveLanguage::class,
        PatientRegistrationFields::class,
        FeatureActiveStatus::class,
        PatientVital::class,
        Diagnostics::class,
        ActiveSection::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class ConfigDatabase : RoomDatabase() {

    abstract fun configDao(): ConfigDao

    abstract fun specializationDao(): SpecializationDao

    abstract fun languageDao(): LanguageDao

    abstract fun patientRegFieldDao(): PatientRegFieldDao

    abstract fun patientVitalDao(): PatientVitalDao

    abstract fun featureActiveStatusDao(): FeatureActiveStatusDao

    abstract fun patientDiagnosticsDao(): PatientDiagnosticsDao
    abstract fun activeSectionDao(): ActiveSectionDao

    companion

    object {

        @Volatile
        private var INSTANCE: ConfigDatabase? = null

        @VisibleForTesting
        private val DATABASE_NAME = "config-db"

        // Adds the NCD switch and keeps the other saved flags; on an updated app NCD stays off, as the config
        // is only downloaded at first-time setup
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tbl_feature_active_status ADD COLUMN activeStatusNcd INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Two branches each went to version 3 with a different new column: the NCD switch
         * (activeStatusNcd) and the Jatayu flag (recordTranscribeMobile). A phone on either v3 has
         * only one of them (and the Jatayu one was created without a default), so the table is
         * rebuilt in the v4 shape: saved flags are copied over, a missing column starts at 0 (off).
         */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val old = "tbl_feature_active_status_v3"
                db.execSQL("ALTER TABLE `tbl_feature_active_status` RENAME TO `$old`")
                // Same as Room's generated CREATE for FeatureActiveStatus (version 4).
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tbl_feature_active_status` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`visitSummeryNote` INTEGER NOT NULL, `visitSummeryAttachment` INTEGER NOT NULL, " +
                        "`visitSummeryDoctorSpeciality` INTEGER NOT NULL, `visitSummeryPriorityVisit` INTEGER NOT NULL, " +
                        "`visitSummeryAppointment` INTEGER NOT NULL, `visitSummerySeverityOfCase` INTEGER NOT NULL, " +
                        "`visitSummeryFacilityToVisit` INTEGER NOT NULL, `visitSummeryHwFollowUp` INTEGER NOT NULL, " +
                        "`diagnosisAtSecondaryLevel` INTEGER NOT NULL, `typeOfConsultation` INTEGER NOT NULL, " +
                        "`generateBillButton` INTEGER NOT NULL, `restrictEndVisit` INTEGER NOT NULL, " +
                        "`printUsingThermalPrinter` INTEGER NOT NULL, `activeStatusPrescriptionWithOtp` INTEGER NOT NULL, " +
                        "`videoSection` INTEGER NOT NULL, `chatSection` INTEGER NOT NULL, `vitalSection` INTEGER NOT NULL, " +
                        "`activeStatusPatientAddress` INTEGER NOT NULL, `activeStatusPatientOther` INTEGER NOT NULL, " +
                        "`activeStatusPatientFamilyMemberRegistration` INTEGER NOT NULL, `activeStatusAbha` INTEGER NOT NULL, " +
                        "`activeStatusPatientHouseholdSurvey` INTEGER NOT NULL, `activeStatusRosterQuestionnaireSection` INTEGER NOT NULL, " +
                        "`activeStatusDiagnosticsSection` INTEGER NOT NULL, `activeStatusPatientDraftSurvey` INTEGER NOT NULL, " +
                        "`activeStatusNcd` INTEGER NOT NULL DEFAULT 0, `recordTranscribeMobile` INTEGER NOT NULL DEFAULT 0)"
                )
                val newColumns = columnsOf(db, "tbl_feature_active_status")
                val shared = columnsOf(db, old).filter { it in newColumns }.joinToString(", ") { "`$it`" }
                db.execSQL("INSERT INTO `tbl_feature_active_status` ($shared) SELECT $shared FROM `$old`")
                db.execSQL("DROP TABLE `$old`")
            }
        }

        private fun columnsOf(db: SupportSQLiteDatabase, table: String): List<String> =
            db.query("PRAGMA table_info(`$table`)").use { cursor ->
                val nameIndex = cursor.getColumnIndexOrThrow("name")
                buildList { while (cursor.moveToNext()) add(cursor.getString(nameIndex)) }
            }

        @JvmStatic
        fun getInstance(context: Context): ConfigDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also {
                    INSTANCE = it
                }
            }

        /**
         * Set up the database configuration.
         * The SQLite database is only created when it's accessed for the first time.
         */
        private fun buildDatabase(appContext: Context): ConfigDatabase {
            val databaseName = "${appContext.packageName}.$DATABASE_NAME"
            return Room.databaseBuilder(appContext, ConfigDatabase::class.java, databaseName)
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                .fallbackToDestructiveMigration()
                .build()
        }

        private fun getAppName(context: Context) = getApplicationName(context).let {
            return@let it.replace(" ", "-").lowercase(Locale.getDefault())
        }

        private fun getApplicationName(context: Context): String {
            val applicationInfo = context.applicationInfo
            val stringId = applicationInfo.labelRes
            return if (stringId == 0) applicationInfo.nonLocalizedLabel.toString()
            else context.getString(stringId)
        }
    }
}