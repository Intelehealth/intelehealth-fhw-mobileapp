package org.intelehealth.config.network.response

import com.google.gson.annotations.SerializedName

/** "ai_llm_voice_transcript" block of the published config: where consultations are recorded and transcribed. */
data class VoiceTranscriptActiveStatus(
    @SerializedName("record_transcribe_webapp")
    val recordTranscribeWebapp: Boolean = false,
    @SerializedName("record_transcribe_mobile")
    val recordTranscribeMobile: Boolean = false,
    @SerializedName("feed_ai_ddx")
    val feedAiDdx: Boolean = false,
    @SerializedName("autofill_doctor_notes")
    val autofillDoctorNotes: Boolean = false,
)
