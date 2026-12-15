package org.intelehealth.cms.ui.internal.consent

import org.intelehealth.cms.core.Purpose
import org.intelehealth.cms.core.PurposeId
import org.intelehealth.cms.jurisdiction.ConsentDetail
import org.intelehealth.cms.jurisdiction.ConsentRoute
import org.intelehealth.cms.jurisdiction.LanguageCode
import org.intelehealth.cms.jurisdiction.PreScreen
import org.intelehealth.cms.ui.consent.ConsentFlowResult

/** One screen of the flow. */
internal enum class Step {
    LOADING,
    LOAD_FAILED,
    PRE_SCREEN,
    NO_VALID_CONSENT,
    LANGUAGE,
    NOTICE,
    DETAILS,
    RECORD,
    PURPOSES,
    ACCEPTING,
    FINISHED,
}

/** The pre-screen questions, in the order they are asked. */
internal enum class Question {
    UNDER_18,
    NEEDS_SUPPORT,
    CAN_DECIDE_WITH_SUPPORT,
    HAS_LAWFUL_GUARDIAN,
}

/** Pre-screen answers; null means not asked or not answered yet. */
internal data class PreScreenAnswers(
    val under18: Boolean? = null,
    val needsSupport: Boolean? = null,
    val canDecideWithSupport: Boolean? = null,
    val hasLawfulGuardian: Boolean? = null,
) {
    /** The questions to show now: each appears only once the answer before it leads there. */
    val questions: List<Question>
        get() =
            buildList {
                add(Question.UNDER_18)
                if (under18 == false) add(Question.NEEDS_SUPPORT)
                if (under18 == false && needsSupport == true) add(Question.CAN_DECIDE_WITH_SUPPORT)
                if (under18 == false && needsSupport == true && canDecideWithSupport == false) {
                    add(Question.HAS_LAWFUL_GUARDIAN)
                }
            }

    fun answer(question: Question): Boolean? =
        when (question) {
            Question.UNDER_18 -> under18
            Question.NEEDS_SUPPORT -> needsSupport
            Question.CAN_DECIDE_WITH_SUPPORT -> canDecideWithSupport
            Question.HAS_LAWFUL_GUARDIAN -> hasLawfulGuardian
        }

    /** Sets one answer and clears the ones after it, which may no longer be asked. */
    fun with(
        question: Question,
        yes: Boolean,
    ): PreScreenAnswers =
        when (question) {
            Question.UNDER_18 -> PreScreenAnswers(under18 = yes)
            Question.NEEDS_SUPPORT -> PreScreenAnswers(under18, needsSupport = yes)
            Question.CAN_DECIDE_WITH_SUPPORT -> copy(canDecideWithSupport = yes, hasLawfulGuardian = null)
            Question.HAS_LAWFUL_GUARDIAN -> copy(hasLawfulGuardian = yes)
        }

    val isComplete: Boolean get() = questions.all { answer(it) != null }

    fun toPreScreen(): PreScreen =
        PreScreen(
            under18 = under18 == true,
            needsSupport = needsSupport == true,
            canDecideWithSupport = canDecideWithSupport,
            hasLawfulGuardian = hasLawfulGuardian,
        )
}

/** What the recorder screen shows. */
internal enum class ClipStatus {
    NONE,
    RECORDING,
    TOO_SHORT,
    MOSTLY_SILENT,
    READY,
}

/** Everything the screens draw. Immutable; [ConsentFlow] publishes a new copy per change. */
internal data class FlowState(
    val step: Step = Step.LOADING,
    val answers: PreScreenAnswers = PreScreenAnswers(),
    val route: ConsentRoute? = null,
    val languages: List<LanguageCode> = emptyList(),
    val language: LanguageCode? = null,
    val notice: String? = null,
    val script: String? = null,
    val detailFields: List<ConsentDetail> = emptyList(),
    val requiredDetails: Set<ConsentDetail> = emptySet(),
    val details: Map<ConsentDetail, String> = emptyMap(),
    /** Details that are a choice, with their allowed values (e.g. the guardian order's issuing body). */
    val detailOptions: Map<ConsentDetail, List<String>> = emptyMap(),
    val detailErrors: Set<ConsentDetail> = emptySet(),
    val needsOrderPhoto: Boolean = false,
    val orderPhotoTaken: Boolean = false,
    val photoMissing: Boolean = false,
    val clip: ClipStatus = ClipStatus.NONE,
    val clipMillis: Long = 0,
    val level: Float = 0f,
    val minClipSeconds: Int = 0,
    val purposes: List<Purpose> = emptyList(),
    val choices: Map<PurposeId, Boolean> = emptyMap(),
    val message: String? = null,
    val result: ConsentFlowResult? = null,
) {
    val canAccept: Boolean get() = purposes.filter { it.required }.all { choices[it.id] == true }
}
