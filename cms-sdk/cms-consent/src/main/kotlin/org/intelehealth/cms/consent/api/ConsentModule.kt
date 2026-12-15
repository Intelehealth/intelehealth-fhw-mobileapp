package org.intelehealth.cms.consent.api

import org.intelehealth.cms.core.ActivePolicy
import org.intelehealth.cms.core.CmsModule
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.jurisdiction.PreScreen

/**
 * Consent at registration, assisted by a health worker (Audio Consent Capture
 * Workflow). Consent comes before any personal details; nothing reaches the CMS until
 * the patient has an OpenMRS ID.
 *
 * ```
 * val session = consent.startAssistedSession(preScreen, policy, patientUuid)
 * session.selectLanguage(LanguageCode("te"))
 * session.markNoticeRead()
 * session.attachEvidence(clipId)            // from EvidenceModule.saveClip
 * session.setChoice(PurposeId("treatment"), granted = true)
 * session.accept()                          // refused if a required purpose is off
 * session.checkAge(enteredAge)              // after the registration form
 * consent.bindPatient(session.id, openmrsId) // when sync returns the OpenMRS ID
 * // on ConsentSynced: store the link in OpenMRS, then
 * consent.confirmLinked(consentId)
 * // at app start: consent.unlinkedConsents() for links not stored yet
 * ```
 */
public interface ConsentModule :
    CmsModule,
    ConsentWithdrawal {
    /**
     * Starts a session on the route the jurisdiction pack picks for [preScreen].
     * [patientUuid] is the patient's local UUID, used in evidence object keys.
     */
    public fun startAssistedSession(
        preScreen: PreScreen,
        policy: ActivePolicy,
        patientUuid: String,
    ): ConsentSession

    /**
     * The patient now has an OpenMRS ID: releases the session's queued uploads and
     * consent records. Works after an app restart; keep [sessionId] with the local
     * patient until then. Returns how many queued items were released. Binding again with the
     * same ID is safe; a different ID is refused (PolicyViolation).
     */
    public suspend fun bindPatient(
        sessionId: String,
        openmrsId: String,
    ): CmsResult<Int>

    /**
     * [ConsentSession.checkAge] for a session that is no longer in memory, e.g. one taken
     * in the cms-ui consent screen. A mismatch discards the session.
     */
    public suspend fun checkAge(
        sessionId: String,
        enteredAge: Int,
    ): CmsResult<AgeCheck>

    /**
     * Drops an accepted consent the CMS has not recorded: e.g. an age mismatch found later, or a
     * consent whose upload failed for good. Its unsent items and evidence are deleted.
     */
    public suspend fun discardSession(sessionId: String): CmsResult<Unit>

    /**
     * The host app stored the link to [consentId] (from [ConsentSynced]) in OpenMRS. The
     * session's evidence is deleted from the phone once it is uploaded.
     */
    public suspend fun confirmLinked(consentId: String): CmsResult<Unit>

    /**
     * Consents the CMS recorded whose link is not confirmed yet. [ConsentSynced] is emitted once
     * and not kept, so call this at app start (and after login) and retry storing each link.
     */
    public suspend fun unlinkedConsents(): List<ConsentSynced>

    /** Why consent must be taken again at this visit, or null when it need not be. */
    public fun reconsentNeeded(
        policyVersionAtConsent: String,
        latestPolicyVersion: String,
        ageAtConsent: Int,
        ageNow: Int,
    ): ReconsentReason?
}
