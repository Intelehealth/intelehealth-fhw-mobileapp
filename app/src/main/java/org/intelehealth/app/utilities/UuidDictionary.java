package org.intelehealth.app.utilities;

/**
 * Created by Dexter Barretto on 7/26/17.
 * Github : @dbarretto
 */

public class UuidDictionary {

    //Concepts
    public static final String BLOOD_GROUP = "9d2df0c6-538f-11e6-9cfe-86f436325720";
    public static final String CURRENT_COMPLAINT = "3edb0e09-9135-481e-b8f0-07a26fa9a5ce";
    public static final String PHYSICAL_EXAMINATION = "e1761e85-9b50-48ae-8c4d-e6b7eeeba084";
    public static final String HEIGHT = "5090AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
    public static final String WEIGHT = "5089AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
    public static final String PULSE = "5087AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
    public static final String SYSTOLIC_BP = "5085AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
    public static final String DIASTOLIC_BP = "5086AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
    public static final String TEMPERATURE = "5088AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
    public static final String RESPIRATORY = "5242AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
    public static final String SPO2 = "5092AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
    public static final String RHK_MEDICAL_HISTORY_BLURB = "62bff84b-795a-45ad-aae1-80e7f5163a82";
    public static final String RHK_FAMILY_HISTORY_BLURB = "d63ae965-47fb-40e8-8f08-1f46a8a60b2b";
    public static final String FOLLOW_UP_VISIT = "e8caffd6-5d22-41c4-8d6a-bc31a44d0c86";
    public static final String REFERRED_SPECIALIST = "605b6f15-8f7a-4c45-b06d-14165f6974be";
    // Patient's referral consent answer, e.g. "NAMCO:No".
    public static final String REFERRAL_CONSENT = "11c16a5b-d4df-4274-abf1-d02e91d308f1";
    //m added
    public static final String EMERGENCY = "ca5f5dc3-4f0b-4097-9cae-5cf2eb44a09c";

    public static final String TELEMEDICINE_DIAGNOSIS = "537bb20d-d09d-4f88-930b-cc45c7d662df";
    public static final String JSV_MEDICATIONS = "c38c0c50-2fd2-4ae3-b7ba-7dd25adca4ca";
    //    public static final String MEDICAL_ADVICE = "0308000d-77a2-46e0-a6fa-a8c1dcbc3141"; //old uuid medical advice
    public static final String MEDICAL_ADVICE = "67a050c1-35e5-451c-a4ab-fff9d57b0db1";
    public static final String REQUESTED_TESTS = "23601d71-50e6-483f-968d-aeef3031346d";
    public static final String ADDITIONAL_COMMENTS = "162169AAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";

    public static final String COMPLEX_IMAGE_AD = "07a816ce-ffc0-49b9-ad92-a1bf9bf5e2ba"; //additional documents

    public static final String COMPLEX_IMAGE_PE = "200b7a45-77bc-4986-b879-cc727f5f7d5b"; //physical exam

    public static final String SON_WIFE_DAUGHTER = "35c3afdd-bb96-4b61-afb9-22a5fc2d088e";
    public static final String OCCUPATION = "5fe2ef6f-bbf7-45df-a6ea-a284aee82ddc";
    //Encounter Types
    public static final String ENCOUNTER_ADULTINITIAL = "8d5b27bc-c2cc-11de-8d13-0010c6dffd0f";
    public static final String ENCOUNTER_VITALS = "67a71486-1a54-468f-ac3e-7091a9a79584";
    public static final String ENCOUNTER_VISIT_NOTE = "d7151f82-c1f3-4152-a605-2f9ea7414a79";
    public static final String ENCOUNTER_VISIT_COMPLETE = "bd1fbfaa-f5fb-4ebd-b75c-564506fc309e";
    public static final String ENCOUNTER_PATIENT_EXIT_SURVEY = "629a9d0b-48eb-405e-953d-a5964c88dc30";
    public static final String EMERGENCY_OBS = "ca5f5dc3-4f0b-4097-9cae-5cf2eb44a09c";
    public static final String ENCOUNTER_TYPE_REFERRAL = "95f4ae7f-6caa-4c66-950f-7f3d6072ce56";
    public static final String ENCOUNTER_TYPE_SPECIALIST_VISIT_NOTE = "086f323a-b90b-49aa-a3ca-fb9ed8ab7426";
    // NCD consent, eligibility and CBAC are kept apart from the main visit encounters
    public static final String ENCOUNTER_NCD_SCREENING = "c59385db-3786-4028-a6a7-5a4cf49867d7";

    //Visit Types
    public static final String VISIT_TELEMEDICINE = "a86ac96e-2e07-47a7-8e72-8216a1a75bfd";

    //Survey Types
    public static final String RATING = "78284507-fb71-4354-9b34-046ab205e18f";
    public static final String COMMENTS = "36d207d6-bee7-4b3e-9196-7d053c6eddce";

    // Visit Attribute Types
    public static final String SPECIALITY = "3f296939-c6d3-4d2e-b8ca-d7f4bfd42c2d";
    public static final String ADDITIONAL_NOTES = "64aa50c8-e913-48c6-b8ad-dfa0bccb202b";
    public static final String PRESCRIPTION_LINK = "1e02db7e-e117-4b16-9a1e-6e583c3994da";
    public static final String VISIT_ABHA_ADDRESS = "ca0ec991-0ac4-4572-8c7a-d1b8556429ee";

    public static final String SEVERITY = "6593f000-f1f8-4f35-a3b9-8d1909f5c945";
    public static final String FACILITY = "ea56e00a-fe4f-492e-b947-cb68c5e5ea7b";
    public static final String FOLLOWUP_ENCOUNTER_ID = "b4fcf4dd-7f9c-4c0e-b874-2113963291f0";
    public static final String HW_FOLLOWUP_CONCEPT_ID = "596c7f50-ec12-4ad8-b92a-7491ad80341b";
  //  public static final String VISIT_UPLOAD_TIME = "e76eee5e-9d73-4d07-8f30-16b77e626ccf";
    public static final String VISIT_UPLOAD_TIME = "e76eee5e-9d73-4d07-8f30-16b77e626ccf";
    public static final String DIAGNOSIS = "672b025f-2d21-4dfb-8230-ffbc50c255d8";
    public static final String CONSULTATION_TYPE = "262632db-8cfe-47dd-b3b6-a8ed65d489cd";

    //Bill - NAS
    public static final String BILL_DATE = "caa20b34-48a2-4f79-b08e-7be82f379e49";
    public static final String BILL_VISIT_TYPE = "82be928b-5b17-4f44-86f0-3b75ffc56839";
    public static final String BILL_PAYMENT_STATUS = "ba8b1ed9-ec2f-4bab-9e0e-c60fcb44c918";
    public static final String BILL_PRICE_BLOOD_GLUCOSE_ID = "ff82d253-877a-4970-a03f-3da16bee2a4a";
    public static final String BILL_PRICE_BLOOD_GLUCOSE_FASTING_ID = "f6763c8d-c5e5-4e51-945c-c3d991b12fe2";
    public static final String BILL_PRICE_BLOOD_GLUCOSE_RANDOM_ID = "d7670f6a-377f-4807-92c8-26dc339fb0fe";
    public static final String BILL_PRICE_BLOOD_GLUCOSE_POST_PRANDIAL_ID = "790cbe32-4a85-4953-a3a6-4f6b0e26336e";
    public static final String BILL_PRICE_HEMOGLOBIN_ID = "71f0aadf-2a15-420f-897a-145dfc87fcd1";
    public static final String BILL_PRICE_URIC_ACID_ID = "c6bb85b7-ada8-4382-b3ce-a1aa5027cecb";
    public static final String BILL_PRICE_DIABETES_HBA1C_ID = "b81276a4-0b33-43ca-9f68-9d33d8cc8844";
    public static final String BILL_PRICE_TOTAL_CHOLESTEROL_ID = "9d2f0fcc-538f-11e6-9cfe-86f436325730";
    public static final String BILL_PRICE_BP_ID = "dd51ab03-12ef-43cb-9aef-2ec93a989816";
    public static final String BILL_NUM = "9fa03f61-8083-4cce-bbc0-d5f752a8ee7b";
    public static final String ATTRIBUTE_TIME_OF_UPLOAD_BUTTON_CLICK = "ce364c8a-4cb7-4a3b-929e-6311ddcadc01";
    public static final String VISIT_SPECIALITY = "3f296939-c6d3-4d2e-b8ca-d7f4bfd42c2d";
    public static final String BLOOD_GLUCOSE = "8df25ddf-ff39-4fa3-bd13-5dfbec8cb5ee";
    public static final String BLOOD_GLUCOSE_FASTING = "2dc7b9dd-825c-4061-a289-c939f758b10e";
    public static final String BLOOD_GLUCOSE_RANDOM = "dab6dfb4-0560-42d6-a5f6-af04085c3358";
    public static final String BLOOD_GLUCOSE_POST_PRANDIAL = "b0a7d2b6-64ba-4597-bde3-63623c8237ef";
    public static final String HEMOGLOBIN = "8f1993c4-c460-4715-86f8-c4c582ef4b3d";
    public static final String URIC_ACID = "366e11ae-f6a2-4c27-8285-5bc496f9dfb4";
    public static final String TOTAL_CHOLESTEROL = "24914ddd-b97a-400e-a7e1-171ec8fb77d0";
    public static final String DIABETES_HBA1C = "f0631271-e0b3-48ca-a4e5-70959a7b76d9";
    public static final String OBS_TYPE_DIAGNOSTICS_SET = "57ab8f1b-0a7f-41ba-88b4-3bbf8234cf90";
    public static final String OBS_TYPE_VITAL_SET = "521ef8a8-ea42-4930-bd24-216e17f8c936";
    public static final String VISIT_BILLING_DETAILS = "7030c68e-eecc-4656-bb0a-e465aea6195f";
    public static final String AI_VISIT_SUMMARY_CONCEPT_UUID = "4fac8cc4-b2ed-4f1f-90fc-ea17eae1ba3d"; // this is unused
    //Concept id for using HW & Patient Talk audio summary concept. This is used to store the audio summary of the visit in the form of an obs.
    public static final String PATIENT_HW_TALK_AUDIO_SUMMARY_CONCEPT_UUID = "4fac8cc4-b2ed-4f1f-90fc-ea17eae1ba3d";
    // concept uuid for the AI generated JSON format of the visit summary
    public static final String AI_JSON_FORMAT_VISIT_SUMMARY_CONCEPT_UUID = "1f770363-262e-4d01-b1df-3eb164d575ef";

    // Consent attributes - NAS-1752. Person attribute types unless noted otherwise. These UUIDs
    // must be provisioned as attribute types on the OpenMRS server; this app only ever writes
    // values tagged with them, it never defines them.
    /** Person attribute type - "Patient_Consent". */
    public static final String PATIENT_CONSENT = "11b990b9-2798-477a-9aad-073e5459f5d3";
    /** Visit attribute type - "Teleconsultation_Consent". */
    public static final String TELECONSULTATION_CONSENT = "ddabcccc-1554-4fb5-bfa2-de596b72a64c";
    /** Person attribute type - "ABDM_Consent". */
    public static final String ABDM_CONSENT = "9c8f0974-615e-4dd2-82ea-40cbec9e821b";

    // NCD screening concepts, saved as obs of ENCOUNTER_NCD_SCREENING
    public static final String NCD_CONSENT = "cff4c05f-6ec3-48b2-a6b7-e1b6137679f5";
    public static final String NCD_ELIGIBILITY = "d4d9427f-2699-4c16-92c7-544822b6e014";
    public static final String CBAC_QUESTIONNAIRE = "a710ee70-870f-49e0-8da1-27d4b7de5552";
    public static final String CBAC_SCORE = "56e0692b-6c07-40d4-8c3e-44b426a5463b";
    // Camp referral result of the screening
    public static final String NCD_SCREENING_OUTCOME = "b986dd07-699c-4672-a77e-92320f797d35";
    // Visit attribute type "NCD Visit Stage" (Screening / Camp / Follow-up)
    public static final String NCD_VISIT_STAGE = "e8ea448c-2c38-4b5d-9f5f-80db95805a69";
    // Visit attribute type on a camp visit: the uuid of the screening visit it belongs to
    public static final String NCD_SCREENING_VISIT = "25868866-6a75-42e9-bc2d-bc229e7ae67a";

}
