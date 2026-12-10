package org.intelehealth.config.network.response

import com.google.gson.annotations.SerializedName
import org.intelehealth.config.room.entity.ActiveLanguage
import org.intelehealth.config.room.entity.ActiveSection
import org.intelehealth.config.room.entity.Diagnostics
import org.intelehealth.config.room.entity.FeatureActiveStatus
import org.intelehealth.config.room.entity.PatientVital
import org.intelehealth.config.room.entity.Specialization

/**
 * Created by Vaghela Mithun R. on 10-04-2024 - 17:31.
 * Email : mithun@intelehealth.org
 * Mob   : +919727206702
 **/
data class ConfigResponse(
    val specialization: List<Specialization>,
    val language: List<ActiveLanguage>,
    @SerializedName("patient_registration")
    val patientRegFields: PatientRegFieldConfig,
    @SerializedName("patient_vitals")
    val patientVitals: List<PatientVital>,
    @SerializedName("patient_visit_summary")
    val patientVisitSummery: FeatureActiveStatus,
    @SerializedName("patient_vitals_section")
    val patientVitalSection: Boolean,
    @SerializedName("webrtc")
    val webrtcStatus: WebRtcActiveStatus,
    @SerializedName("webrtc_section")
    val webrtcSection: Boolean = true,
    @SerializedName("patient_reg_address")
    var activeStatusPatientAddress: Boolean = true,
    @SerializedName("patient_reg_other")
    var activeStatusPatientOther: Boolean = true,
    @SerializedName("abha_section")
    var activeStatusAbha: Boolean = true,
    val version: Int = 0,
    @SerializedName("patient_diagnostics")
    val diagnostics: List<Diagnostics>,
    @SerializedName("patient_family_member_registration")
    var activeStatusFamilyRegistration: Boolean = true,
    @SerializedName("patient_household_survey")
    var activeStatusHouseholdSurvey: Boolean = true,
    @SerializedName("roster_questionnaire")
    val rosterQuestionnaire: RosterQuestionnaireActiveStatus,
    @SerializedName("roster_questionnaire_section")
    val rosterQuestionnaireSection: Boolean = true,
    @SerializedName("patient_diagnostics_section")
    val patientDiagnosticsSection: Boolean = true,
    @SerializedName("patient_draft_survey")
    val patientDraftSurvey: Boolean = true,
    // Missing on servers without the NCD admin setting, which reads as off
    @SerializedName("ncd_section")
    val ncdSection: Boolean = false,

    @SerializedName("patient_visit_sections")
    val patientVisitSection: List<ActiveSection>,
    @SerializedName("home_screen")
    val homeScreen: List<ActiveSection>,
    // Nullable: older servers (e.g. dev) don't send these, and Gson leaves missing fields null.
    @SerializedName("ai_llm_voice_transcript_section")
    val voiceTranscriptSection: Boolean? = null,
    @SerializedName("ai_llm_voice_transcript")
    val voiceTranscript: VoiceTranscriptActiveStatus? = null,
)