package org.intelehealth.cms.consent.api

import org.intelehealth.cms.core.ActivePolicy
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PurposeId
import org.intelehealth.cms.jurisdiction.ConsentDetail
import org.intelehealth.cms.jurisdiction.ConsentRoute
import org.intelehealth.cms.jurisdiction.LanguageCode

/**
 * One assisted consent. Collect answers, then [accept]; until then everything stays in
 * memory and [discard] leaves no record. Check [ConsentRoute.canConsent] first: on the
 * no-valid-consent route the health worker guides the patient to a facility.
 */
@Suppress("TooManyFunctions") // one step of the consent flow per function; splitting would break the API
public interface ConsentSession {
    public val id: String
    public val route: ConsentRoute
    public val policy: ActivePolicy
    public val state: SessionState
    public val language: LanguageCode?
    public val noticeRead: Boolean

    /** Every purpose starts off; nothing is pre-ticked. */
    public val choices: Map<PurposeId, Boolean>
    public val details: Map<ConsentDetail, String>

    /** Must be one of the config's allowed languages. Changing it means reading the notice again. */
    public fun selectLanguage(language: LanguageCode): CmsResult<Unit>

    /** The notice was read in full in the selected language. Recording starts after this. */
    public fun markNoticeRead(): CmsResult<Unit>

    /**
     * The values [detail] may take, e.g. the authorities that can appoint a lawful guardian;
     * empty when it is free text. Show these as a choice; [setDetail] refuses anything else.
     */
    public fun detailOptions(detail: ConsentDetail): List<String>

    /**
     * A detail the route asks for, e.g. the parent's name or the ID's last four characters. A blank
     * value clears the detail, so a field the health worker emptied is not sent.
     */
    public fun setDetail(
        detail: ConsentDetail,
        value: String,
    ): CmsResult<Unit>

    /** The saved clip, or a witnessed gesture, from cms-evidence. Replaces (and deletes) an earlier one. */
    public suspend fun attachEvidence(evidenceId: String): CmsResult<Unit>

    /** The lawful guardian's order photo, from cms-evidence. Replaces (and deletes) an earlier one. */
    public suspend fun attachOrderPhoto(evidenceId: String): CmsResult<Unit>

    public fun setChoice(
        purpose: PurposeId,
        granted: Boolean,
    ): CmsResult<Unit>

    /**
     * Accepts the consent: checks every rule of the route and the pack, then queues the
     * evidence uploads and consent records, parked until [bindPatient].
     */
    public suspend fun accept(): CmsResult<ConsentReceipt>

    /** Checks the age entered on the registration form against the pre-screen. */
    public suspend fun checkAge(enteredAge: Int): AgeCheck

    public suspend fun bindPatient(openmrsId: String): CmsResult<Int>

    /**
     * Wipes the answers, evidence and queued items. Refused (and nothing changes) once the CMS has
     * recorded the consent: withdraw it instead.
     */
    public suspend fun discard(): CmsResult<Unit>
}

@JvmInline
public value class SessionState(
    public val value: String,
) {
    public companion object {
        public val COLLECTING: SessionState = SessionState("collecting")
        public val ACCEPTED: SessionState = SessionState("accepted")
        public val BOUND: SessionState = SessionState("bound")
        public val DISCARDED: SessionState = SessionState("discarded")
    }
}

/** Result of [ConsentSession.accept]. */
public class ConsentReceipt internal constructor(
    public val sessionId: String,
    public val acceptedAtMillis: Long,
    /** S3 object keys of the queued evidence, by evidence id. */
    public val evidenceKeys: Map<String, String>,
)

public sealed class AgeCheck {
    public object Ok : AgeCheck()

    /**
     * The entered age contradicts the pre-screen: block the save and restart consent. [discarded]
     * is false when the CMS has already recorded this consent: it can then only be withdrawn.
     */
    public class Mismatch internal constructor(
        public val enteredAge: Int,
        public val route: ConsentRoute,
        public val discarded: Boolean = true,
    ) : AgeCheck()
}

@JvmInline
public value class ReconsentReason(
    public val value: String,
) {
    public companion object {
        public val POLICY_CHANGED: ReconsentReason = ReconsentReason("policy_changed")
        public val REACHED_MAJORITY: ReconsentReason = ReconsentReason("reached_majority")
    }
}
