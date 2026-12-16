package org.intelehealth.cms.ui.internal.consent

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.intelehealth.cms.consent.api.ConsentSession
import org.intelehealth.cms.core.ActivePolicy
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.PurposeId
import org.intelehealth.cms.evidence.api.ClipPlayer
import org.intelehealth.cms.jurisdiction.ConsentDetail
import org.intelehealth.cms.jurisdiction.LanguageCode
import org.intelehealth.cms.ui.consent.ConsentFlowResult

/**
 * The consent screens' logic, without Android: each action updates [state]. A
 * [ConsentSession] does the checking; this class only sequences the steps and keeps
 * the answers on screen. Leaving the flow any way but Accept discards the session.
 */
@Suppress("TooManyFunctions") // one function per user action on the screens
internal class ConsentFlow(
    private val services: ConsentServices,
    private val scope: CoroutineScope,
    private val patientUuid: String,
    /** Runs the discards when the screen goes away, after [scope] may be cancelled. */
    private val cleanupScope: CoroutineScope = scope,
) {
    private val mutableState = MutableStateFlow(FlowState(minClipSeconds = services.minClipSeconds))
    val state: StateFlow<FlowState> = mutableState.asStateFlow()

    private var policy: ActivePolicy? = null
    private var session: ConsentSession? = null
    private var evidenceId: String? = null
    private var recorder: ClipRecorder? = null
    private var ticker: Job? = null
    private var player: ClipPlayer? = null

    fun start() =
        launch {
            set { it.copy(step = Step.LOADING, message = null) }
            when (val result = services.activePolicy()) {
                is CmsResult.Success -> {
                    policy = result.value
                    set { it.copy(step = Step.PRE_SCREEN, purposes = result.value.purposes) }
                }
                is CmsResult.Failure -> set { it.copy(step = Step.LOAD_FAILED, message = text(result.error)) }
            }
        }

    fun answer(
        question: Question,
        yes: Boolean,
    ) = set { it.copy(answers = it.answers.with(question, yes)) }

    /** Picks the route from the answers. No valid consent ends the flow with nothing kept. */
    fun confirmPreScreen() {
        if (!state.value.answers.isComplete) return
        val policy = policy ?: return
        val session = services.startSession(state.value.answers.toPreScreen(), policy, patientUuid)
        if (!session.route.canConsent) {
            launch { session.discard() }
            set { it.copy(step = Step.NO_VALID_CONSENT, route = session.route) }
            return
        }
        this.session = session
        val fields = (session.route.requiredDetails + session.route.optionalDetails - ConsentDetail.ORDER_PHOTO)
        set {
            it.copy(
                step = Step.LANGUAGE,
                route = session.route,
                languages = services.languages,
                detailFields = fields.sortedBy(::detailRank),
                detailOptions = fields.associateWith(session::detailOptions).filterValues { it.isNotEmpty() },
                requiredDetails = session.route.requiredDetails,
                needsOrderPhoto = ConsentDetail.ORDER_PHOTO in session.route.requiredDetails,
                choices = session.choices,
            )
        }
    }

    fun chooseLanguage(language: LanguageCode) {
        val session = session ?: return
        val result = session.selectLanguage(language)
        if (result is CmsResult.Failure) return fail(result.error)
        val routeId = session.route.id
        set {
            it.copy(
                step = Step.NOTICE,
                language = language,
                notice = services.text(NOTICE_KEY, language),
                script = services.text("$SCRIPT_KEY.$routeId", language),
                message = null,
            )
        }
    }

    /** The notice was read aloud in full. Without notice text for the language, it cannot be. */
    fun noticeRead() {
        val session = session ?: return
        if (state.value.notice == null) return
        val result = session.markNoticeRead()
        if (result is CmsResult.Failure) return fail(result.error)
        val next = if (hasDetailsStep()) Step.DETAILS else Step.RECORD
        set { it.copy(step = next, message = null) }
    }

    fun editDetail(
        detail: ConsentDetail,
        value: String,
    ) = set { it.copy(details = it.details + (detail to value), detailErrors = it.detailErrors - detail) }

    /** Checks every field with the session; moves on only when all pass. */
    fun confirmDetails() {
        val session = session ?: return
        val current = state.value
        val errors =
            current.detailFields
                .filter { detail ->
                    val value = current.details[detail].orEmpty()
                    // Always sent: a blank value clears what an earlier pass stored.
                    val refused = session.setDetail(detail, value) is CmsResult.Failure
                    if (value.isBlank()) detail in current.requiredDetails else refused
                }.toSet()
        val photoMissing = current.needsOrderPhoto && !current.orderPhotoTaken
        set {
            if (errors.isEmpty() && !photoMissing) {
                it.copy(step = Step.RECORD, detailErrors = emptySet(), photoMissing = false, message = null)
            } else {
                it.copy(detailErrors = errors, photoMissing = photoMissing)
            }
        }
    }

    fun orderPhotoTaken(jpeg: ByteArray) =
        launch {
            val session = session ?: return@launch
            val result =
                when (val saved = services.savePhoto(jpeg)) {
                    is CmsResult.Failure -> saved
                    is CmsResult.Success -> session.attachOrderPhoto(saved.value)
                }
            when (result) {
                is CmsResult.Failure -> fail(result.error)
                is CmsResult.Success -> set { it.copy(orderPhotoTaken = true, photoMissing = false, message = null) }
            }
        }

    fun startRecording() {
        val recorder = services.newRecorder() ?: return fail(CmsError.ModuleUnavailable(ModuleId.EVIDENCE))
        dropClip()
        val started = recorder.start()
        if (started is CmsResult.Failure) return fail(started.error)
        this.recorder = recorder
        set { it.copy(clip = ClipStatus.RECORDING, clipMillis = 0, message = null) }
        ticker =
            scope.launch {
                this.launch { recorder.level.collect { level -> set { it.copy(level = level) } } }
                recorder.elapsedMillis.collect { ms -> set { it.copy(clipMillis = ms) } }
            }
    }

    fun stopRecording() =
        launch {
            val recorder = recorder ?: return@launch
            ticker?.cancel()
            this@ConsentFlow.recorder = null
            when (val stopped = recorder.stop()) {
                is CmsResult.Failure -> {
                    set { it.copy(clip = ClipStatus.NONE) }
                    fail(stopped.error)
                }
                is CmsResult.Success -> {
                    evidenceId = stopped.value.evidenceId
                    set { it.copy(clip = stopped.value.status, clipMillis = stopped.value.durationMillis) }
                }
            }
        }

    /** Plays the saved clip back from memory. */
    fun play() =
        launch {
            val id = evidenceId ?: return@launch
            player?.release()
            when (val opened = services.player(id)) {
                is CmsResult.Failure -> fail(opened.error)
                is CmsResult.Success -> {
                    player = opened.value
                    opened.value.play()
                }
            }
        }

    /** A message from outside the SDK, e.g. a permission the health worker refused. */
    fun show(message: String) = set { it.copy(message = message) }

    /** Uses the saved clip, or [witnessName]'s witnessed gesture when the patient cannot speak. */
    fun useEvidence(witnessName: String? = null) =
        launch {
            val session = session ?: return@launch
            val id =
                if (witnessName == null) {
                    evidenceId ?: return@launch
                } else {
                    when (val gesture = services.witnessedGesture(witnessName.trim())) {
                        is CmsResult.Failure -> return@launch fail(gesture.error)
                        is CmsResult.Success -> gesture.value
                    }
                }
            when (val attached = session.attachEvidence(id)) {
                is CmsResult.Failure -> fail(attached.error)
                is CmsResult.Success -> {
                    evidenceId = null
                    set { it.copy(step = Step.PURPOSES, message = null) }
                }
            }
        }

    fun setChoice(
        purpose: PurposeId,
        granted: Boolean,
    ) {
        val session = session ?: return
        if (session.setChoice(purpose, granted) is CmsResult.Success) set { it.copy(choices = session.choices) }
    }

    fun accept() =
        launch {
            val session = session ?: return@launch
            set { it.copy(step = Step.ACCEPTING, message = null) }
            when (val result = session.accept()) {
                is CmsResult.Failure -> set { it.copy(step = Step.PURPOSES, message = text(result.error)) }
                is CmsResult.Success -> {
                    this@ConsentFlow.session = null
                    finish(ConsentFlowResult.Accepted(session.id, session.route.id, session.policy.version))
                }
            }
        }

    /** A required purpose was declined: consent is refused and nothing is kept. */
    fun decline() = leave(ConsentFlowResult.Refused)

    fun closeNoValidConsent() = finish(ConsentFlowResult.NoValidConsent)

    fun cancel() = leave(ConsentFlowResult.Cancelled)

    /** One step back; from the pre-screen, leaves the flow. A new route needs a new session. */
    fun back() {
        // The outcome is already decided; Back only closes the screen.
        if (state.value.step == Step.NO_VALID_CONSENT) return closeNoValidConsent()
        val step =
            when (state.value.step) {
                Step.LANGUAGE -> Step.PRE_SCREEN.also { discardSession() }
                Step.NOTICE -> Step.LANGUAGE
                Step.DETAILS -> Step.NOTICE
                Step.RECORD -> if (hasDetailsStep()) Step.DETAILS else Step.NOTICE
                Step.PURPOSES -> Step.RECORD
                Step.ACCEPTING, Step.FINISHED -> return
                else -> return cancel()
            }
        if (state.value.step == Step.RECORD) dropClip()
        set { it.copy(step = step, message = null) }
    }

    /** The screen is going away for good: nothing half-done may stay behind. */
    fun release() {
        if (state.value.result != null) return
        if (state.value.step == Step.NO_VALID_CONSENT) closeNoValidConsent() else leave(ConsentFlowResult.Cancelled)
    }

    private fun leave(result: ConsentFlowResult) {
        dropClip()
        discardSession()
        finish(result)
    }

    private fun finish(result: ConsentFlowResult) = set { it.copy(step = Step.FINISHED, result = result) }

    private fun discardSession() {
        val session = session ?: return
        this.session = null
        cleanupScope.launch(crashGuard) { session.discard() }
    }

    /** Stops a running recording and deletes a saved clip that was not used. */
    private fun dropClip() {
        ticker?.cancel()
        recorder?.cancel()
        recorder = null
        player?.release()
        player = null
        evidenceId?.let { id -> cleanupScope.launch(crashGuard) { services.discardEvidence(id) } }
        evidenceId = null
        set { it.copy(clip = ClipStatus.NONE, clipMillis = 0) }
    }

    private fun hasDetailsStep(): Boolean = state.value.detailFields.isNotEmpty() || state.value.needsOrderPhoto

    private fun fail(error: CmsError) = set { it.copy(message = text(error)) }

    private fun text(error: CmsError): String = services.message(error, state.value.language)

    private inline fun set(change: (FlowState) -> FlowState) = mutableState.update(change)

    /**
     * A thrown error (e.g. the local database cannot be opened) shows as a message on the current
     * step, or as a failed load while loading, instead of crashing the host app.
     */
    private val crashGuard =
        CoroutineExceptionHandler { _, e ->
            val error = CmsError.Other(0, UNEXPECTED, e)
            set { it.copy(step = if (it.step == Step.LOADING) Step.LOAD_FAILED else it.step, message = text(error)) }
        }

    private fun launch(block: suspend CoroutineScope.() -> Unit): Job = scope.launch(crashGuard, block = block)

    private companion object {
        fun detailRank(detail: ConsentDetail): Int = DETAIL_ORDER.indexOf(detail).takeIf { it >= 0 } ?: Int.MAX_VALUE

        const val UNEXPECTED = "unexpected"
        const val NOTICE_KEY = "consent.notice"
        const val SCRIPT_KEY = "consent.script"

        /** Fields appear in the order the workflow lists them. */
        val DETAIL_ORDER =
            listOf(
                ConsentDetail.NAME,
                ConsentDetail.RELATIONSHIP,
                ConsentDetail.MOBILE,
                ConsentDetail.ID_PROOF_TYPE,
                ConsentDetail.ID_PROOF_LAST_DIGITS,
                ConsentDetail.ORDER_ISSUING_BODY,
                ConsentDetail.ORDER_NUMBER,
                ConsentDetail.ORDER_DATE,
                ConsentDetail.ORDER_SCOPE,
                ConsentDetail.ORDER_EXPIRY,
                ConsentDetail.VERIFIED_BY,
            )
    }
}
