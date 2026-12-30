package org.intelehealth.app.ayu.visit.ncd;

import android.database.Cursor;
import android.database.SQLException;
import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.Nullable;

import com.google.firebase.crashlytics.FirebaseCrashlytics;

import org.intelehealth.app.app.IntelehealthApplication;
import org.intelehealth.app.utilities.UuidDictionary;

import java.util.ArrayList;
import java.util.List;

/** Reads the patient's saved and downloaded visits to match camp visits to their NCD screening. */
public final class NcdCampRepository {

    // The outcome is picked the same way as ObsDAO.getObsValue
    private static final String PATIENT_VISITS = "SELECT v.uuid, v.enddate, " +
            "(SELECT a.value FROM tbl_visit_attribute a WHERE a.visit_uuid = v.uuid " +
            "AND a.visit_attribute_type_uuid = ? AND a.voided = '0' LIMIT 1) AS stage, " +
            "(SELECT o.value FROM tbl_encounter e JOIN tbl_obs o ON o.encounteruuid = e.uuid " +
            "WHERE e.visituuid = v.uuid AND e.encounter_type_uuid = ? AND e.voided = '0' " +
            "AND o.conceptuuid = ? AND o.voided = '0' " +
            "ORDER BY o.created_date, o.obsservermodifieddate DESC LIMIT 1) AS outcome, " +
            "EXISTS (SELECT 1 FROM tbl_encounter e JOIN tbl_obs o ON o.encounteruuid = e.uuid WHERE e.visituuid = v.uuid " +
            "AND o.conceptuuid = ? AND o.voided != '1' AND IFNULL(o.value, '') != '') AS has_reason " +
            "FROM tbl_visit v WHERE v.patientuuid = ? AND IFNULL(v.voided, '0') != '1' ORDER BY v.startdate";

    private NcdCampRepository() {
    }

    // The screening visit to continue at camp, null when camp must not be offered
    @Nullable
    public static String screeningVisitForCamp(String patientUuid) {
        return NcdCampVisitRules.screeningVisitForCamp(patientVisits(patientUuid));
    }

    // What the visit adds as a camp visit; null for every other visit
    @Nullable
    public static NcdCampPlan loadPlan(String patientUuid, String visitUuid) {
        return NcdCampVisitRules.planOf(patientVisits(patientUuid), visitUuid);
    }

    private static List<NcdCampVisitRules.PatientVisit> patientVisits(String patientUuid) {
        List<NcdCampVisitRules.PatientVisit> visits = new ArrayList<>();
        if (patientUuid == null) return visits;
        SQLiteDatabase db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
        try (Cursor cursor = db.rawQuery(PATIENT_VISITS, new String[]{UuidDictionary.NCD_VISIT_STAGE,
                UuidDictionary.ENCOUNTER_NCD_SCREENING, UuidDictionary.NCD_SCREENING_OUTCOME, UuidDictionary.CURRENT_COMPLAINT, patientUuid})) {
            while (cursor.moveToNext()) {
                String endDate = cursor.getString(1);
                visits.add(new NcdCampVisitRules.PatientVisit(cursor.getString(0),
                        endDate != null && !endDate.isEmpty(), cursor.getString(2), cursor.getString(3), cursor.getInt(4) == 1));
            }
        } catch (SQLException e) {
            FirebaseCrashlytics.getInstance().recordException(e);
        }
        return visits;
    }
}
