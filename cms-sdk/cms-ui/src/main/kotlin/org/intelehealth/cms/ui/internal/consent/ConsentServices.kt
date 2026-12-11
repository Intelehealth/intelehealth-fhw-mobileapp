package org.intelehealth.cms.ui.internal.consent

import kotlinx.coroutines.flow.StateFlow
import org.intelehealth.cms.consent.api.ConsentModule
import org.intelehealth.cms.consent.api.ConsentSession
import org.intelehealth.cms.core.ActivePolicy
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.IntelehealthCms
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.map
import org.intelehealth.cms.evidence.api.AudioRecorder
import org.intelehealth.cms.evidence.api.ClipPlayer
import org.intelehealth.cms.evidence.api.ClipQuality
import org.intelehealth.cms.evidence.api.EvidenceModule
import org.intelehealth.cms.evidence.api.RecordedClip
import org.intelehealth.cms.jurisdiction.LanguageCode
import org.intelehealth.cms.jurisdiction.PreScreen
import org.intelehealth.cms.policy.api.PolicyModule

/** What the flow needs from the SDK; a fake replaces it in tests. */
internal interface ConsentServices {
    val languages: List<LanguageCode>
    val minClipSeconds: Int

    fun text(
        key: String,
        language: LanguageCode,
    ): String?

    fun message(
        error: CmsError,
        language: LanguageCode?,
    ): String

    suspend fun activePolicy(): CmsResult<ActivePolicy>

    fun startSession(
        preScreen: PreScreen,
        policy: ActivePolicy,
        patientUuid: String,
    ): ConsentSession

    /** Null when cms-evidence is not installed. */
    fun newRecorder(): ClipRecorder?

    suspend fun savePhoto(jpeg: ByteArray): CmsResult<String>

    suspend fun witnessedGesture(witnessName: String): CmsResult<String>

    suspend fun player(evidenceId: String): CmsResult<ClipPlayer>

    suspend fun discardEvidence(evidenceId: String)
}

/** A recording, saved encrypted when it passes the quality check. */
internal interface ClipRecorder {
    val elapsedMillis: StateFlow<Long>
    val level: StateFlow<Float>

    fun start(): CmsResult<Unit>

    suspend fun stop(): CmsResult<StoppedClip>

    fun cancel()
}

/** [evidenceId] is set only for a clip that passed the check and was saved. */
internal class StoppedClip(
    val status: ClipStatus,
    val durationMillis: Long,
    val evidenceId: String?,
)

/** [ConsentServices] on the initialised SDK. */
internal class SdkConsentServices(
    private val cms: IntelehealthCms,
) : ConsentServices {
    private val consent: ConsentModule get() = cms.require()
    private val evidence: EvidenceModule? get() = cms.moduleOrNull()

    override val languages: List<LanguageCode>
        get() {
            val config = cms.config.value
            val others = (config.allowedLanguages - config.defaultLanguage).sortedBy { it.value }
            return listOf(config.defaultLanguage) + others
        }

    override val minClipSeconds: Int get() = cms.config.value.minClipSeconds

    override fun text(
        key: String,
        language: LanguageCode,
    ): String? = cms.config.value.text(key, language)

    override fun message(
        error: CmsError,
        language: LanguageCode?,
    ): String = cms.messages.forError(error, language)

    override suspend fun activePolicy(): CmsResult<ActivePolicy> =
        cms.moduleOrNull<PolicyModule>()?.activePolicy()
            ?: CmsResult.Failure(CmsError.ModuleUnavailable(ModuleId.POLICY))

    override fun startSession(
        preScreen: PreScreen,
        policy: ActivePolicy,
        patientUuid: String,
    ): ConsentSession = consent.startAssistedSession(preScreen, policy, patientUuid)

    override fun newRecorder(): ClipRecorder? = evidence?.let { SdkClipRecorder(it, it.newRecorder()) }

    override suspend fun savePhoto(jpeg: ByteArray): CmsResult<String> =
        evidence?.savePhoto(jpeg, "image/jpeg")?.map { it.id } ?: unavailable()

    override suspend fun witnessedGesture(witnessName: String): CmsResult<String> =
        evidence?.recordWitnessedGesture(witnessName)?.map { it.id } ?: unavailable()

    override suspend fun player(evidenceId: String): CmsResult<ClipPlayer> =
        evidence?.player(evidenceId) ?: unavailable()

    override suspend fun discardEvidence(evidenceId: String) {
        evidence?.discard(evidenceId)
    }

    private fun unavailable(): CmsResult.Failure = CmsResult.Failure(CmsError.ModuleUnavailable(ModuleId.EVIDENCE))
}

private class SdkClipRecorder(
    private val evidence: EvidenceModule,
    private val recorder: AudioRecorder,
) : ClipRecorder {
    override val elapsedMillis: StateFlow<Long> get() = recorder.elapsedMillis
    override val level: StateFlow<Float> get() = recorder.level

    override fun start(): CmsResult<Unit> = recorder.start()

    override suspend fun stop(): CmsResult<StoppedClip> =
        when (val stopped = recorder.stop()) {
            is CmsResult.Failure -> stopped
            is CmsResult.Success -> keep(stopped.value)
        }

    /** Saves a clip that passed the check; drops one that did not. */
    private suspend fun keep(clip: RecordedClip): CmsResult<StoppedClip> {
        val status =
            when (clip.quality) {
                is ClipQuality.TooShort -> ClipStatus.TOO_SHORT
                is ClipQuality.MostlySilent -> ClipStatus.MOSTLY_SILENT
                else -> ClipStatus.READY
            }
        if (status != ClipStatus.READY) {
            clip.discard()
            return CmsResult.Success(StoppedClip(status, clip.durationMillis, evidenceId = null))
        }
        return evidence.saveClip(clip).map { StoppedClip(status, clip.durationMillis, it.id) }
    }

    override fun cancel() = recorder.cancel()
}
