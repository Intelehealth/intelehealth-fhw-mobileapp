package org.intelehealth.app.database.dao;

import static org.intelehealth.app.utilities.UuidDictionary.ENCOUNTER_VISIT_COMPLETE;
import static org.intelehealth.app.utilities.UuidDictionary.ENCOUNTER_VITALS;
import static org.intelehealth.app.utilities.UuidDictionary.FOLLOW_UP_VISIT;
import static org.intelehealth.app.utilities.UuidDictionary.HW_FOLLOWUP_CONCEPT_ID;
import static org.intelehealth.app.utilities.UuidDictionary.OBS_TYPE_DIAGNOSTICS_SET;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.SQLException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.util.Log;

import com.google.firebase.crashlytics.FirebaseCrashlytics;
import com.google.gson.Gson;

import org.intelehealth.app.activities.prescription.PrescDataModel;
import org.intelehealth.app.app.AppConstants;
import org.intelehealth.app.app.IntelehealthApplication;
import org.intelehealth.app.ayu.visit.ncd.BpReading;
import org.intelehealth.app.ayu.visit.ncd.BpScreeningRules;
import org.intelehealth.app.models.VitalsObject;
import org.intelehealth.app.models.dto.ObsDTO;
import org.intelehealth.app.utilities.CustomLog;
import org.intelehealth.app.utilities.Logger;
import org.intelehealth.app.utilities.SessionManager;
import org.intelehealth.app.utilities.UuidDictionary;
import org.intelehealth.app.utilities.exception.DAOException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class ObsDAO extends BaseDao{


    private SQLiteDatabase db = null;
    SessionManager sessionManager = null;
    String TAG = ObsDAO.class.getSimpleName();

    public boolean insertObsTemp(List<ObsDTO> obsDTOS) throws DAOException {
        boolean isInserted = true;
        List<HashMap<String, Object>> obsList = new ArrayList<>();
        for (ObsDTO obsDTO : obsDTOS) {
            if (new SessionManager(IntelehealthApplication.getAppContext()).isFirstTimeSyncExcuted() && obsDTO.getVoided() == 1) continue;
            obsList.add(createObsMap(obsDTO));
        }
        executeInBackground(bulkInsert(obsList));
       /* sessionManager = new SessionManager(IntelehealthApplication.getAppContext());
        boolean isInserted = true;
        db = IntelehealthApplication.inteleHealthDatabaseHelper.getWriteDb();
        try {
            db.beginTransaction();
            Logger.logD("insert", " insert obs");
            for (ObsDTO obs : obsDTOS) {
                if (sessionManager.isFirstTimeSyncExcuted() && obs.getVoided() == 1) continue;
                createObs(obs);
            }
            db.setTransactionSuccessful();
            Logger.logD("insert obs finished", " insert obs finished");
        } catch (SQLException e) {
            isInserted = false;
            throw new DAOException(e.getMessage(), e);
        } finally {
            db.endTransaction();

        }
*/
        return isInserted;

    }

    private boolean createObs(ObsDTO obsDTOS) throws DAOException {
        boolean isCreated = true;
        long createdRecordsCount = 0;
        ContentValues values = new ContentValues();
        try {
            values.put("uuid", obsDTOS.getUuid());
            values.put("encounteruuid", obsDTOS.getEncounteruuid());
            values.put("creator", obsDTOS.getCreator());
            values.put("conceptuuid", obsDTOS.getConceptuuid());
            values.put("value", obsDTOS.getValue());
            values.put("obsservermodifieddate", obsDTOS.getObsServerModifiedDate());
            values.put("modified_date", AppConstants.dateAndTimeUtils.currentDateTime());
            values.put("voided", obsDTOS.getVoided());
            values.put("sync", "TRUE");
            values.put("conceptsetuuid", obsDTOS.getConceptsetuuid());
            createdRecordsCount = db.insertWithOnConflict("tbl_obs", null, values, SQLiteDatabase.CONFLICT_REPLACE);
        } catch (SQLException e) {
            isCreated = false;
            throw new DAOException(e.getMessage(), e);
        } finally {
        }

        return isCreated;

    }

    public boolean insertObs(ObsDTO obsDTO) throws DAOException {
        Log.d(TAG, "insertObskkk: obsdto : " + new Gson().toJson(obsDTO));
        boolean isUpdated = true;
        long insertedCount = 0;
        SQLiteDatabase db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
        db.beginTransaction();
        ContentValues values = new ContentValues();

        try {
            values.put("uuid", UUID.randomUUID().toString());
            values.put("encounteruuid", obsDTO.getEncounteruuid());
            values.put("creator", obsDTO.getCreator());
            values.put("conceptuuid", obsDTO.getConceptuuid());
            values.put("value", obsDTO.getValue());
            values.put("modified_date", AppConstants.dateAndTimeUtils.currentDateTime());
            values.put("voided", "0");
            values.put("sync", "false");
            values.put("conceptsetuuid", obsDTO.getConceptsetuuid());
            // e.g. the BP reading number
            if (obsDTO.getComments() != null) values.put("comments", obsDTO.getComments());
            insertedCount = db.insertWithOnConflict("tbl_obs", null, values, SQLiteDatabase.CONFLICT_REPLACE);

            db.setTransactionSuccessful();
            Logger.logD("updated", "updatedrecords count" + insertedCount);
        } catch (SQLException e) {
            isUpdated = false;
            throw new DAOException(e);
        } finally {
            db.endTransaction();

        }

        return isUpdated;

    }


    public boolean updateObs(ObsDTO obsDTO) {
        SQLiteDatabase db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
        db.beginTransaction();
        int updatedCount = 0;
        ContentValues values = new ContentValues();
        String selection = "uuid = ?";
        try {

            values.put("encounteruuid", obsDTO.getEncounteruuid());
            values.put("creator", obsDTO.getCreator());
            values.put("conceptuuid", obsDTO.getConceptuuid());
            values.put("value", obsDTO.getValue());
            values.put("modified_date", AppConstants.dateAndTimeUtils.currentDateTime());
            values.put("voided", "0");
            values.put("sync", "false");
            values.put("conceptsetuuid", obsDTO.getConceptsetuuid());
            updatedCount = db.update("tbl_obs", values, selection, new String[]{obsDTO.getUuid()});

            db.setTransactionSuccessful();
        } catch (SQLiteException e) {
            Logger.logE(TAG, "exception ", e);

        } finally {
            db.endTransaction();

        }
//        If no value is not found, then update fails so insert instead.
        if (updatedCount == 0) {
            try {
                insertObs(obsDTO);
            } catch (DAOException e) {
                FirebaseCrashlytics.getInstance().recordException(e);
            }
        }


        return true;
    }

    /**
     * Sets the comments of an existing obs and marks it unsynced so the change is pushed.
     * insertObs/updateObs don't touch the comments column, so this is the only writer for it.
     */
    public boolean updateObsComments(String obsUuid, String comments) throws DAOException {
        SQLiteDatabase db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put("comments", comments);
            values.put("modified_date", AppConstants.dateAndTimeUtils.currentDateTime());
            values.put("sync", "false");
            int updatedCount = db.update("tbl_obs", values, "uuid = ?", new String[]{obsUuid});
            db.setTransactionSuccessful();
            return updatedCount > 0;
        } catch (SQLException e) {
            throw new DAOException(e);
        } finally {
            db.endTransaction();
        }
    }

    public boolean insertObsToDb(List<ObsDTO> obsDTO) throws DAOException {
        boolean isUpdated = true;
        long insertedCount = 0;
        SQLiteDatabase db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
        db.beginTransaction();
        ContentValues values = new ContentValues();

        try {
            for (ObsDTO ob : obsDTO) {
                values.put("uuid", UUID.randomUUID().toString());
                values.put("encounteruuid", ob.getEncounteruuid());
                values.put("creator", ob.getCreator());
                values.put("conceptuuid", ob.getConceptuuid());
                values.put("value", ob.getValue());
                values.put("modified_date", AppConstants.dateAndTimeUtils.currentDateTime());
                values.put("voided", "0");
                values.put("sync", "false");    //Earlier was set to FALSE which caused the issue.
                insertedCount = db.insert("tbl_obs", null, values);
            }
            db.setTransactionSuccessful();
            Logger.logD("updated", "updatedrecords count" + insertedCount);
        } catch (SQLException e) {
            isUpdated = false;
            FirebaseCrashlytics.getInstance().recordException(e);
            throw new DAOException(e);
        } finally {
            db.endTransaction();

        }

        return isUpdated;

    }

    public List<ObsDTO> obsDTOList(String encounteruuid) {
        List<ObsDTO> obsDTOList = new ArrayList<>();
        db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
        //take All obs except image obs
        Cursor idCursor = db.rawQuery("SELECT * FROM tbl_obs where encounteruuid = ? AND (conceptuuid != ? AND conceptuuid != ?) AND voided='0' AND sync='false'", new String[]{encounteruuid, UuidDictionary.COMPLEX_IMAGE_AD, UuidDictionary.COMPLEX_IMAGE_PE});
        ObsDTO obsDTO = new ObsDTO();
        if (idCursor.getCount() != 0) {
            while (idCursor.moveToNext()) {
                obsDTO = new ObsDTO();
                obsDTO.setUuid(idCursor.getString(idCursor.getColumnIndexOrThrow("uuid")));
                obsDTO.setEncounteruuid(idCursor.getString(idCursor.getColumnIndexOrThrow("encounteruuid")));
                obsDTO.setConceptuuid(idCursor.getString(idCursor.getColumnIndexOrThrow("conceptuuid")));
                obsDTO.setValue(idCursor.getString(idCursor.getColumnIndexOrThrow("value")));
                // e.g. the BP reading number; blank when there is none, as before
                int commentsIndex = idCursor.getColumnIndex("comments");
                String comments = commentsIndex < 0 ? null : idCursor.getString(commentsIndex);
                obsDTO.setComments(comments == null ? "" : comments);
                obsDTOList.add(obsDTO);
            }
        }
        idCursor.close();

        return obsDTOList;
    }

    public List<String> getImageStrings(String conceptuuid, String encounterUuidAdultIntials) {
        List<String> rawStrings = new ArrayList<>();
        db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
        Cursor idCursor = db.rawQuery("SELECT uuid FROM tbl_obs where conceptuuid = ? AND encounteruuid = ? AND voided='0'", new String[]{conceptuuid, encounterUuidAdultIntials});
        if (idCursor.getCount() != 0) {
            while (idCursor.moveToNext()) {
                rawStrings.add(idCursor.getString(idCursor.getColumnIndexOrThrow("uuid")));
            }
        }
        idCursor.close();


        return rawStrings;
    }

    public String getObsuuid(String encounterUuid, String conceptUuid) throws DAOException {
        String obsuuid = null;
        db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
        Cursor obsCursoursor = db.rawQuery("Select uuid from tbl_obs where conceptuuid=? and encounteruuid=? and voided='0' order by created_date,obsservermodifieddate desc limit 1 ", new String[]{conceptUuid, encounterUuid});
        try {
            if (obsCursoursor.getCount() != 0) {
                while (obsCursoursor.moveToNext()) {
                    obsuuid = obsCursoursor.getString(obsCursoursor.getColumnIndexOrThrow("uuid"));
                }

            }
        } catch (SQLException sql) {
            FirebaseCrashlytics.getInstance().recordException(sql);
            throw new DAOException(sql);
        } finally {
            obsCursoursor.close();
        }


        return obsuuid;
    }

    public List<PrescDataModel> fetchAllObsPrescData(String encounterVisitNote, String CONCEPTUUID, String sync) {
        List<PrescDataModel> prescDataModelList = new ArrayList<>();

        db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
        Cursor obsCursoursor = db.rawQuery("Select * from tbl_obs where conceptuuid=? and encounteruuid=? and sync=? and voided =?", new String[]{CONCEPTUUID, encounterVisitNote, sync, "0"});
        try {
            if (obsCursoursor.getCount() != 0) {
                while (obsCursoursor.moveToNext()) {
                    prescDataModelList.add(new PrescDataModel(obsCursoursor.getString(obsCursoursor.getColumnIndexOrThrow("uuid")), obsCursoursor.getString(obsCursoursor.getColumnIndexOrThrow("value")), obsCursoursor.getString(obsCursoursor.getColumnIndexOrThrow("encounteruuid")), obsCursoursor.getString(obsCursoursor.getColumnIndexOrThrow("conceptuuid"))));
                }
            }
        } catch (SQLException sql) {
            FirebaseCrashlytics.getInstance().recordException(sql);
        } finally {
            obsCursoursor.close();
        }

        return prescDataModelList;
    }

    /**
     * @param obsDTO This obsDTO contains the Prescription obs values that we dont want to push to the server but need to save in localdb
     *               so as when user goes back to the Presc activity then we an see all the data that he had provided as presc. Due to this
     *               I have set sync flag = true. Then when user comes back to Presc screen in the oncreate() we will call the fetch query of db
     *               and fetch all the obs against their conceptuuid and show in the RecyclerView...
     * @return boolean Is insertion was successful or not.
     * @throws DAOException
     */
    public boolean insertPrescObs(ObsDTO obsDTO) throws DAOException {
        boolean isUpdated = true;
        long insertedCount = 0;
        SQLiteDatabase db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
        db.beginTransaction();
        ContentValues values = new ContentValues();

        try {
            values.put("uuid", UUID.randomUUID().toString());
            values.put("encounteruuid", obsDTO.getEncounteruuid());
            values.put("creator", obsDTO.getCreator());
            values.put("conceptuuid", obsDTO.getConceptuuid());
            values.put("value", obsDTO.getValue());
            values.put("modified_date", AppConstants.dateAndTimeUtils.currentDateTime());
            values.put("voided", "0");
            values.put("sync", "true");
            insertedCount = db.insertWithOnConflict("tbl_obs", null, values, SQLiteDatabase.CONFLICT_REPLACE);

            db.setTransactionSuccessful();
            Logger.logD("updated", "updatedrecords count" + insertedCount);
        } catch (SQLException e) {
            isUpdated = false;
            throw new DAOException(e);
        } finally {
            db.endTransaction();
        }

        return isUpdated;

    }

    /**
     * This fetches the value of Follow up shared for this Visit UUID.
     *
     * @param visitUUID
     * @return Followup date Eg. 30-11-2022
     */
    /**
     * Same specialist-encounter-priority/latest-row resolution as
     * getFollowupDataForVisitUUID(), but returns the FULL raw obs value (date, plus
     * any "Time:"/"Remark:"/"Type:" segments) instead of just the first 10 chars -
     * for screens that also need to show the follow-up time, not just the date.
     */
    public static String getFullFollowupValueForVisitUUID(String visitUUID) {
        String result = null;
        if (visitUUID == null) return null;

        SQLiteDatabase db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();

        final Cursor specialistCursor = db.rawQuery("select o.value from " +
                        "tbl_visit v, tbl_encounter e, tbl_obs o where v.uuid = e.visituuid and e.uuid = o.encounteruuid and " +
                        "(o.sync=1 or o.sync='TRUE' or o.sync='true') and o.voided = 0 and " +
                        "v.uuid = ? and o.conceptuuid = ? and e.encounter_type_uuid = ? " +
                        "order by o.obsservermodifieddate desc",
                new String[]{visitUUID, FOLLOW_UP_VISIT, UuidDictionary.ENCOUNTER_TYPE_SPECIALIST_VISIT_NOTE});
        if (specialistCursor.moveToFirst()) {
            try {
                result = specialistCursor.getString(specialistCursor.getColumnIndexOrThrow("value"));
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        specialistCursor.close();

        if (result == null) {
            final Cursor cursor = db.rawQuery("select o.value from " +
                            "tbl_visit v, tbl_encounter e, tbl_obs o where v.uuid = e.visituuid and e.uuid = o.encounteruuid and " +
                            "(o.sync=1 or o.sync='TRUE' or o.sync='true') and o.voided = 0 and " +
                            "v.uuid = ? and o.conceptuuid = ? " +
                            "order by o.obsservermodifieddate desc",
                    new String[]{visitUUID, FOLLOW_UP_VISIT});
            if (cursor.moveToFirst()) {
                try {
                    result = cursor.getString(cursor.getColumnIndexOrThrow("value"));
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            cursor.close();
        }

        return result;
    }

    public static String getFollowupDataForVisitUUID(String visitUUID) {
        String result = null;

        SQLiteDatabase db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
        //db.beginTransaction();

        if (visitUUID != null) {
            // A referred visit can carry the Follow up visit obs on more than one
            // encounter for the same visit — the GP's own ENCOUNTER_VISIT_NOTE (e.g.
            // "No", since the GP referred instead of scheduling a follow-up) and, once
            // the NAMCO/specialist doctor completes the visit, their own
            // ENCOUNTER_TYPE_SPECIALIST_VISIT_NOTE encounter, which carries the real
            // follow-up date along with their diagnosis/prescription (confirmed against
            // an actual pulled visit's local rows — ENCOUNTER_VISIT_COMPLETE itself only
            // ever carries the completing doctor's signature block, never clinical obs).
            // The specialist's encounter is the authoritative one when present; without
            // this, the loop below could pick up the GP's earlier "No" instead. Falling
            // back to any encounter for the visit keeps existing (non-referred, or
            // referred-but-not-yet-completed) behavior unchanged.
            final Cursor specialistCursor = db.rawQuery("select o.value, SUBSTR(o.value,1,10) AS value_text from " +
                            "tbl_visit v, tbl_encounter e, tbl_obs o where v.uuid = e.visituuid and e.uuid = o.encounteruuid and " +
                            "(o.sync=1 or o.sync='TRUE' or o.sync='true') and o.voided = 0 and " +
                            "v.uuid = ? and o.conceptuuid = ? and e.encounter_type_uuid = ? " +
                            "order by o.obsservermodifieddate desc",
                    new String[]{visitUUID, FOLLOW_UP_VISIT, UuidDictionary.ENCOUNTER_TYPE_SPECIALIST_VISIT_NOTE});
            if (specialistCursor.moveToFirst()) {
                try {
                    result = specialistCursor.getString(specialistCursor.getColumnIndexOrThrow("value_text"));
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            specialistCursor.close();

            if (result == null) {
                final Cursor cursor = db.rawQuery("select o.value, SUBSTR(o.value,1,10) AS value_text from " + "tbl_visit v, tbl_encounter e, tbl_obs o where v.uuid = e.visituuid and e.uuid = o.encounteruuid and " + "(o.sync=1 or o.sync='TRUE' or o.sync='true') and o.voided = 0 and " + "v.uuid = ? and o.conceptuuid = ?", new String[]{visitUUID, FOLLOW_UP_VISIT});  // e8caffd6-5d22-41c4-8d6a-bc31a44d0c86

                if (cursor.moveToFirst()) {
                    do {
                        try {
                            result = cursor.getString(cursor.getColumnIndexOrThrow("value_text"));
                            CustomLog.v("value_text", "value_text: " + result);
                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                    } while (cursor.moveToNext());
                }
                cursor.close();
            }
//            db.setTransactionSuccessful();
//            db.endTransaction();
        }

        return result;
    }

    public static String fetchDrDetailsFromLocalDb(String visitUuid) {
        // fetch dr details from local db - start
        String dbValue = null;

        String visitnote = "";
        EncounterDAO encounterDAO = new EncounterDAO();

        SQLiteDatabase db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
//        db.beginTransaction();

        String encounterIDSelection = "visituuid = ? ";
        String[] encounterIDArgs = {visitUuid};
        String encounter_type_uuid_comp = ENCOUNTER_VISIT_COMPLETE; // bd1fbfaa-f5fb-4ebd-b75c-564506fc309e // make the encounter_type_uuid as constant later on.
        Cursor encounterCursor = db.query("tbl_encounter", null, encounterIDSelection, encounterIDArgs, null, null, null);

        if (encounterCursor != null && encounterCursor.moveToFirst()) {
            do {
                if (encounter_type_uuid_comp.equalsIgnoreCase(encounterCursor.getString(encounterCursor.getColumnIndexOrThrow("encounter_type_uuid")))) {
                    visitnote = encounterCursor.getString(encounterCursor.getColumnIndexOrThrow("uuid"));
                }
            } while (encounterCursor.moveToNext());

        }
        encounterCursor.close();

        String[] columns = {"value", " conceptuuid"};
        String visitSelection = "encounteruuid = ? and voided!='1' and conceptuuid!='" + HW_FOLLOWUP_CONCEPT_ID + "'";
        String[] visitArgs = {visitnote};
        Cursor visitCursor = db.query("tbl_obs", columns, visitSelection, visitArgs, null, null, null);
        if (visitCursor.moveToFirst()) {
            do {
                String dbConceptID = visitCursor.getString(visitCursor.getColumnIndex("conceptuuid"));
                dbValue = visitCursor.getString(visitCursor.getColumnIndex("value"));
            } while (visitCursor.moveToNext());
        }
        visitCursor.close();

//        db.setTransactionSuccessful();
//        db.endTransaction();

        return dbValue;
        // fetch dr details from local db - end
    }

    /*public static String fetchDrDetailsFromLocalDb(String visitUuid) {
        // fetch dr details from local db - start
        String dbValue = null;

        String visitnote = "";
        EncounterDAO encounterDAO = new EncounterDAO();

        SQLiteDatabase db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
//        db.beginTransaction();

        String encounterIDSelection = "visituuid = ? ";
        String[] encounterIDArgs = {visitUuid};
        String encounter_type_uuid_comp = ENCOUNTER_VISIT_COMPLETE; // bd1fbfaa-f5fb-4ebd-b75c-564506fc309e // make the encounter_type_uuid as constant later on.
        Cursor encounterCursor = db.query("tbl_encounter", null, encounterIDSelection, encounterIDArgs, null, null, null);

        if (encounterCursor != null && encounterCursor.moveToFirst()) {
            do {
                if (encounter_type_uuid_comp.equalsIgnoreCase(encounterCursor.getString(encounterCursor.getColumnIndexOrThrow("encounter_type_uuid")))) {
                    visitnote = encounterCursor.getString(encounterCursor.getColumnIndexOrThrow("uuid"));
                }
            } while (encounterCursor.moveToNext());

        }
        encounterCursor.close();

        String[] columns = {"value", " conceptuuid"};
        String visitSelection = "encounteruuid = ? and voided!='1' and conceptuuid!='" + HW_FOLLOWUP_CONCEPT_ID + "'";
        String[] visitArgs = {visitnote};
        Cursor visitCursor = db.query("tbl_obs", columns, visitSelection, visitArgs, null, null, null);
        if (visitCursor.moveToFirst()) {
            do {
                String dbConceptID = visitCursor.getString(visitCursor.getColumnIndex("conceptuuid"));
                dbValue = visitCursor.getString(visitCursor.getColumnIndex("value"));
            } while (visitCursor.moveToNext());
        }
        visitCursor.close();

//        db.setTransactionSuccessful();
//        db.endTransaction();

        return dbValue;
        // fetch dr details from local db - end
    }*/

    public static String fetchValueFromLocalDb(String visitUuid) {
        // fetch dr details from local db - start
        String dbValue = null;

        String visitnote = "";
        EncounterDAO encounterDAO = new EncounterDAO();

        SQLiteDatabase db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
//        db.beginTransaction();

        String encounterIDSelection = "visituuid = ? ";
        String[] encounterIDArgs = {visitUuid};
        String encounter_type_uuid_comp = ENCOUNTER_VISIT_COMPLETE; // bd1fbfaa-f5fb-4ebd-b75c-564506fc309e // make the encounter_type_uuid as constant later on.
        Cursor encounterCursor = db.query("tbl_encounter", null, encounterIDSelection, encounterIDArgs, null, null, null);

        if (encounterCursor != null && encounterCursor.moveToFirst()) {
            do {
                if (encounter_type_uuid_comp.equalsIgnoreCase(encounterCursor.getString(encounterCursor.getColumnIndexOrThrow("encounter_type_uuid")))) {
                    visitnote = encounterCursor.getString(encounterCursor.getColumnIndexOrThrow("uuid"));
                }
            } while (encounterCursor.moveToNext());

        }
        encounterCursor.close();

        String[] columns = {"value", " conceptuuid"};
        String visitSelection = "encounteruuid = ? and voided!='1'";
        String[] visitArgs = {visitnote};
        Cursor visitCursor = db.query("tbl_obs", columns, visitSelection, visitArgs, null, null, null);
        if (visitCursor.moveToFirst()) {
            do {
                dbValue = visitCursor.getString(visitCursor.getColumnIndex("value"));
            } while (visitCursor.moveToNext());
        }
        visitCursor.close();

//        db.setTransactionSuccessful();
//        db.endTransaction();

        return dbValue;
        // fetch dr details from local db - end
    }

    public static void deleteExistingVitalsDataIfExists(String visitUuid) {
        boolean doesVitalsEncounterExist = false;
        String encounterUuid = "";
        SQLiteDatabase db = IntelehealthApplication.inteleHealthDatabaseHelper.getWriteDb();

        // Check if the vitals encounter exists
        // If it does,fetch the vitals encounter
        Cursor cursor = db.rawQuery("SELECT * FROM tbl_encounter WHERE visituuid = ? AND encounter_type_uuid = ?", new String[]{visitUuid, ENCOUNTER_VITALS});
        if (cursor.moveToFirst()) {
            doesVitalsEncounterExist = true;
            encounterUuid = cursor.getString(cursor.getColumnIndexOrThrow("uuid"));
        }
        cursor.close();

        // In case the vitals encounter exists
        // delete all the entries which have encounteruuid
        if (doesVitalsEncounterExist) {
            String deleteClause = "encounteruuid = ? AND conceptsetuuid = ?";
            db.delete("tbl_obs", deleteClause, new String[]{encounterUuid, UuidDictionary.OBS_TYPE_VITAL_SET});
        }
    }

    public static void deleteExistingDiagnosticsDataIfExists(String visitUuid) {
        boolean doesVitalsEncounterExist = false;
        String encounterUuid = "";
        SQLiteDatabase db = IntelehealthApplication.inteleHealthDatabaseHelper.getWriteDb();

        // Check if the vitals encounter exists
        // If it does,fetch the vitals encounter
        Cursor cursor = db.rawQuery("SELECT * FROM tbl_encounter WHERE visituuid = ? AND encounter_type_uuid = ?", new String[]{visitUuid, ENCOUNTER_VITALS});
        if (cursor.moveToFirst()) {
            doesVitalsEncounterExist = true;
            encounterUuid = cursor.getString(cursor.getColumnIndexOrThrow("uuid"));
        }
        cursor.close();

        // In case the vitals encounter exists
        // delete all the entries which have encounteruuid
        if (doesVitalsEncounterExist) {
            String deleteClause = "encounteruuid = ? AND conceptsetuuid = ?";
            db.delete("tbl_obs", deleteClause, new String[]{encounterUuid, OBS_TYPE_DIAGNOSTICS_SET});
        }
    }
    public HashMap<String, Object> createObsMap(ObsDTO obsDTOS) {
        HashMap<String, Object> values = new HashMap<>();
        values.put("uuid", obsDTOS.getUuid());
        values.put("encounteruuid", obsDTOS.getEncounteruuid());
        values.put("creator", obsDTOS.getCreator());
        values.put("conceptuuid", obsDTOS.getConceptuuid());
        values.put("value", obsDTOS.getValue());
        values.put("obsservermodifieddate", obsDTOS.getObsServerModifiedDate());
        values.put("modified_date", AppConstants.dateAndTimeUtils.currentDateTime());
        values.put("voided", obsDTOS.getVoided());
        values.put("sync", "TRUE");
        values.put("conceptsetuuid", obsDTOS.getConceptsetuuid());
        // The row is replaced, so keep the server's comment
        values.put("comments", obsDTOS.getComments());
        return values;
    }

    @Override
    String tableName() {
       return "tbl_obs";
    }


    // BP readings of a vitals encounter in order. An NCD screening visit saves up to 3 obs per BP concept with
    // the reading number in the comment; an obs without one (any other visit) is reading 1. If the comments are
    // lost, every obs counts as reading 1 and the last row of each concept wins.
    public static List<BpReading> getBpReadings(String encounterUuid) {
        String[][] values = new String[BpScreeningRules.MAX_READINGS + 1][2];
        SQLiteDatabase db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
        try (Cursor cursor = db.rawQuery(
                "SELECT conceptuuid, value, comments FROM tbl_obs WHERE encounteruuid = ? AND conceptuuid IN (?, ?) AND IFNULL(voided, '0') != '1'",
                new String[]{encounterUuid, UuidDictionary.SYSTOLIC_BP, UuidDictionary.DIASTOLIC_BP})) {
            while (cursor.moveToNext()) {
                int number = BpReading.numberFromComment(cursor.getString(2));
                values[number][UuidDictionary.SYSTOLIC_BP.equals(cursor.getString(0)) ? 0 : 1] = cursor.getString(1);
            }
        } catch (SQLException e) {
            FirebaseCrashlytics.getInstance().recordException(e);
        }
        List<BpReading> readings = new ArrayList<>();
        for (int number = 1; number <= BpScreeningRules.MAX_READINGS; number++) {
            BpReading reading = BpReading.of(number, values[number][0], values[number][1]);
            if (reading != null) readings.add(reading);
        }
        return readings;
    }

    // Final BP of a vitals encounter: its last reading; null without BP
    public static BpReading getFinalBpReading(String encounterUuid) {
        return BpScreeningRules.lastReading(getBpReadings(encounterUuid));
    }

    /**
     * Fetches the value column for a given conceptUuid + encounterUuid.
     * Returns null if no matching obs found.
     */
    public String getObsValue(String encounterUuid, String conceptUuid) throws DAOException {
        String value = null;
        SQLiteDatabase db = IntelehealthApplication.inteleHealthDatabaseHelper.getWritableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT value FROM tbl_obs WHERE conceptuuid = ? AND encounteruuid = ? AND voided = '0' ORDER BY created_date, obsservermodifieddate DESC LIMIT 1",
                new String[]{conceptUuid, encounterUuid}
        );
        try {
            if (cursor.moveToFirst()) {
                value = cursor.getString(cursor.getColumnIndexOrThrow("value"));
            }
        } catch (SQLException e) {
            FirebaseCrashlytics.getInstance().recordException(e);
            throw new DAOException(e);
        } finally {
            cursor.close();
        }
        return value;
    }

    /**
     * Fetches the vitals for a given encounterUuid and returns a VitalsObject containing the values.
     *
     * @param encounterUuid
     * @return VitalsObject containing the vitals values for the encounter
     * @throws DAOException
     */
    public VitalsObject getVitalsForEncounter(String encounterUuid) throws DAOException {
        VitalsObject vitalsObject = new VitalsObject();
        vitalsObject.setHeight(getObsValue(encounterUuid, UuidDictionary.HEIGHT));
        vitalsObject.setWeight(getObsValue(encounterUuid, UuidDictionary.WEIGHT));
        vitalsObject.setPulse(getObsValue(encounterUuid, UuidDictionary.PULSE));
        for (BpReading reading : getBpReadings(encounterUuid)) {
            String sys = String.valueOf(reading.getSystolic()), dia = String.valueOf(reading.getDiastolic());
            if (reading.getNumber() == 1) {
                vitalsObject.setBpsys(sys);
                vitalsObject.setBpdia(dia);
            } else if (reading.getNumber() == 2) {
                vitalsObject.setBpsys2(sys);
                vitalsObject.setBpdia2(dia);
            } else {
                vitalsObject.setBpsys3(sys);
                vitalsObject.setBpdia3(dia);
            }
        }
        // A BP that isn't a whole number isn't a reading; keep the raw value as before
        if (vitalsObject.getBpsys() == null) vitalsObject.setBpsys(getObsValue(encounterUuid, UuidDictionary.SYSTOLIC_BP));
        if (vitalsObject.getBpdia() == null) vitalsObject.setBpdia(getObsValue(encounterUuid, UuidDictionary.DIASTOLIC_BP));
        vitalsObject.setTemperature(getObsValue(encounterUuid, UuidDictionary.TEMPERATURE));
        vitalsObject.setResp(getObsValue(encounterUuid, UuidDictionary.RESPIRATORY));
        vitalsObject.setSpo2(getObsValue(encounterUuid, UuidDictionary.SPO2));
        // bmi calculation
        if (vitalsObject.getHeight() != null && vitalsObject.getWeight() != null) {
            try {
                // already in height in cm, weight kg, BMI = weight (kg) / (height (m))^2
                double numerator = Double.parseDouble(vitalsObject.getWeight()) * 10000;
                double denominator = Double.parseDouble(vitalsObject.getHeight()) * Double.parseDouble(vitalsObject.getHeight());
                double bmi_value = numerator / denominator;
                vitalsObject.setBmi(String.format(Locale.ENGLISH, "%.2f", bmi_value));

            } catch (NumberFormatException e) {
                FirebaseCrashlytics.getInstance().recordException(e);
                vitalsObject.setBmi(null); // Set BMI to null if parsing fails
            }
        }

        return vitalsObject;
    }
}