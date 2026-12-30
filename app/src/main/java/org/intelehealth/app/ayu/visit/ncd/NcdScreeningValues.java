package org.intelehealth.app.ayu.visit.ncd;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.intelehealth.app.utilities.ConsentUtils;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Obs values of the NCD Screening encounter (no Android code, so it is unit tested).
 * Consent, eligibility and CBAC answers are Text concepts, the score Numeric, as agreed with the Data team.
 * High risk is not stored: reports work it out from the score.
 */
public final class NcdScreeningValues {

    static final String YES = "Yes";
    static final String NO = "No";

    // NCD Visit Stage is free text on the server, so only these exact values are sent
    static final String VISIT_STAGE_SCREENING = "Screening";
    public static final String VISIT_STAGE_CAMP = "Camp";
    static final String VISIT_STAGE_FOLLOW_UP = "Follow-up";

    // Camp results in the NCD Screening Outcome
    static final String CAMP_ELIGIBLE = "Eligible for camp";
    static final String CAMP_NOT_ELIGIBLE = "Not eligible for camp";

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    // CBAC question ids from the CBAC file → short keys for reports
    private static final Map<String, String> CBAC_KEYS = new HashMap<>();
    static final String WAIST_BAND = "waistBand";

    static {
        CBAC_KEYS.put("0.7752185439835569", "tobacco");
        CBAC_KEYS.put("0.16904166135693055", "alcohol");
        CBAC_KEYS.put("0.5979849577726372", WAIST_BAND); // male
        CBAC_KEYS.put("0.744606179434009", WAIST_BAND); // female
        CBAC_KEYS.put("0.167082731656357", "physicalActivity");
        CBAC_KEYS.put("0.4592980225875687", "familyHistory");
    }

    private NcdScreeningValues() {
    }

    // Same format as Patient/ABDM consent, e.g. "24-11-2026 11:05:09 | <HW uuid> | mr | active | NAS-mobile"
    public static String consent(boolean accepted, String hwUuid, String language) {
        return ConsentUtils.buildConsentValue(hwUuid, language,
                accepted ? ConsentUtils.STATUS_ACTIVE : ConsentUtils.STATUS_DECLINED);
    }

    // Also reads the plain "No" saved by earlier builds
    static boolean consentDeclined(String value) {
        if (value == null) return false;
        if (NO.equals(value)) return true;
        String[] parts = value.split("\\|");
        return parts.length > 3 && ConsentUtils.STATUS_DECLINED.equals(parts[3].trim());
    }

    // Also reads the plain "Yes" saved by earlier builds; false when consent was not asked
    static boolean consentAccepted(@Nullable String value) {
        return value != null && !value.trim().isEmpty() && !consentDeclined(value);
    }

    // NCD Visit Stage once NCD consent is answered: Screening when accepted, none when declined
    @Nullable
    public static String visitStage(boolean consentAccepted) {
        return consentAccepted ? VISIT_STAGE_SCREENING : null;
    }

    // e.g. {"pregnant":"No","multimorbidity":"No","knownCase":"Yes, Diabetes only","urgentSymptoms":[],"result":"Eligible"}
    public static String eligibility(NcdEligibilityState state) {
        Map<String, Object> json = new LinkedHashMap<>();
        if (state.getPregnant() != null) json.put("pregnant", state.getPregnant() ? YES : NO);
        json.put("multimorbidity", state.isMultimorbidity() ? YES : NO);
        json.put("knownCase", state.getKnownCaseText());
        json.put("urgentSymptoms", state.getUrgentSymptomTexts());
        json.put("result", resultText(state.getResult()));
        if (state.getResult() == NcdEligibilityRules.Result.NOT_ELIGIBLE) json.put("reason", reasonText(state.getNotEligibleReason()));
        return GSON.toJson(json);
    }

    // e.g. {"age":36,"tobacco":"Never","alcohol":"No","waistCm":92.5,"waistBand":"90-100 cm",...}
    public static String cbacAnswers(CbacAssessmentState state) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("age", state.getAgeYears());
        for (Map.Entry<String, String> answer : state.getAnswerTexts().entrySet()) {
            String key = CBAC_KEYS.get(answer.getKey());
            if (key == null) key = answer.getKey();
            if (WAIST_BAND.equals(key)) json.put("waistCm", state.getWaistCm());
            json.put(key, CbacAssessmentRules.withoutPoints(answer.getValue()));
        }
        return GSON.toJson(json);
    }

    public static String cbacScore(int totalScore) {
        return String.valueOf(totalScore);
    }

    /**
     * Final result of the NCD screening, as agreed with the PO, e.g.
     * {"result":"Eligible for camp","conditions":["Hypertension"]} or {"result":"Not eligible for camp","conditions":[]};
     * when the screening ended early: {"result":"Not referred","reason":"Consent declined"}. null without NCD screening.
     */
    @Nullable
    public static String outcome(@Nullable NcdScreeningPlan plan, @Nullable Set<NcdCampRules.Condition> campConditions) {
        if (plan == null) return null;
        Map<String, Object> json = new LinkedHashMap<>();
        if (campConditions == null) {
            json.put("result", "Not referred");
            json.put("reason", endReasonText(plan.getDmSkipReason()));
        } else {
            json.put("result", campConditions.isEmpty() ? CAMP_NOT_ELIGIBLE : CAMP_ELIGIBLE);
            List<String> names = new ArrayList<>();
            for (NcdCampRules.Condition condition : campConditions) {
                names.add(condition == NcdCampRules.Condition.DIABETES ? "Diabetes" : "Hypertension");
            }
            json.put("conditions", names);
        }
        return GSON.toJson(json);
    }

    private static String endReasonText(NcdScreeningPlan.SkipReason reason) {
        if (reason == NcdScreeningPlan.SkipReason.CONSENT_DECLINED) return "Consent declined";
        if (reason == NcdScreeningPlan.SkipReason.URGENT) return resultText(NcdEligibilityRules.Result.URGENT);
        return resultText(NcdEligibilityRules.Result.NOT_ELIGIBLE);
    }

    // Tells the medicine photos apart from Physical Exam photos, which share their concept
    public static String medicinePhotoComment(String knownCaseText) {
        return "NCD medicine photo: " + knownCaseText;
    }

    // Saved eligibility JSON → its result, null if unreadable
    public static NcdEligibilityRules.Result savedResult(String eligibilityJson) {
        Object text = savedField(eligibilityJson, "result");
        for (NcdEligibilityRules.Result result : NcdEligibilityRules.Result.values()) {
            if (resultText(result).equals(text)) return result;
        }
        return null;
    }

    // Saved eligibility JSON → the known-case option text, null if unreadable
    public static String savedKnownCaseText(String eligibilityJson) {
        Object text = savedField(eligibilityJson, "knownCase");
        return text instanceof String ? (String) text : null;
    }

    // Saved outcome JSON → true for Eligible for camp, false for Not eligible for camp, null for any other result
    @Nullable
    public static Boolean savedCampEligible(String outcomeJson) {
        Object result = savedField(outcomeJson, "result");
        if (CAMP_ELIGIBLE.equals(result)) return Boolean.TRUE;
        if (CAMP_NOT_ELIGIBLE.equals(result)) return Boolean.FALSE;
        return null;
    }

    // Saved outcome JSON → the conditions the patient was sent to camp for, empty if unreadable
    static Set<NcdCampRules.Condition> savedCampConditions(String outcomeJson) {
        Set<NcdCampRules.Condition> conditions = EnumSet.noneOf(NcdCampRules.Condition.class);
        Object names = savedField(outcomeJson, "conditions");
        if (!(names instanceof List)) return conditions;
        if (((List<?>) names).contains("Diabetes")) conditions.add(NcdCampRules.Condition.DIABETES);
        if (((List<?>) names).contains("Hypertension")) conditions.add(NcdCampRules.Condition.HYPERTENSION);
        return conditions;
    }

    // Saved CBAC Score → its number; the server may send it back as "4.0"
    public static Integer savedScore(String value) {
        if (value == null) return null;
        try {
            return (int) Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Object savedField(String json, String key) {
        if (json == null) return null;
        try {
            Map<?, ?> map = GSON.fromJson(json, Map.class);
            return map == null ? null : map.get(key);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String resultText(NcdEligibilityRules.Result result) {
        if (result == null) return null;
        switch (result) {
            case ELIGIBLE: return "Eligible";
            case NOT_ELIGIBLE: return "Not eligible";
            default: return "Urgent attention";
        }
    }

    private static String reasonText(NcdEligibilityRules.Reason reason) {
        switch (reason) {
            case KNOWN_CASE_BOTH: return "Known case of both diabetes and hypertension";
            case PREGNANT_AND_MULTIMORBIDITY: return "Pregnant and serious illness or multimorbidity";
            case PREGNANT: return "Pregnant";
            default: return "Serious illness or multimorbidity";
        }
    }
}
