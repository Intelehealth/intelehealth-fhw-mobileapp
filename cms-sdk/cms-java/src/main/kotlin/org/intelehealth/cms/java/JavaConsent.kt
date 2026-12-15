package org.intelehealth.cms.java

import org.intelehealth.cms.consent.api.AgeCheck
import org.intelehealth.cms.consent.api.ConsentModule
import org.intelehealth.cms.consent.api.ConsentSynced
import org.intelehealth.cms.consent.api.WithdrawalImplications
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.OutboxTicket
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.Purpose
import org.intelehealth.cms.java.internal.JavaRunner

/**
 * [ConsentModule] for Java callers. Principals are passed as plain strings (the CMS user_id,
 * e.g. the OpenMRS ID). The assisted consent session is taken in cms-ui's ConsentFlowContract.
 */
public class JavaConsent internal constructor(
    private val module: ConsentModule,
    private val runner: JavaRunner,
) {
    public fun bindPatient(
        sessionId: String,
        openmrsId: String,
        callback: CmsCallback<Int>,
    ): CmsTask = runner.call(callback) { module.bindPatient(sessionId, openmrsId) }

    public fun checkAge(
        sessionId: String,
        enteredAge: Int,
        callback: CmsCallback<AgeCheck>,
    ): CmsTask = runner.call(callback) { module.checkAge(sessionId, enteredAge) }

    public fun discardSession(
        sessionId: String,
        callback: CmsDoneCallback,
    ): CmsTask = runner.done(callback) { module.discardSession(sessionId) }

    public fun confirmLinked(
        consentId: String,
        callback: CmsDoneCallback,
    ): CmsTask = runner.done(callback) { module.confirmLinked(consentId) }

    /** Recorded consents whose link is not confirmed yet; retry storing each at app start. */
    public fun unlinkedConsents(callback: CmsCallback<List<ConsentSynced>>): CmsTask =
        runner.call(callback) { CmsResult.Success(module.unlinkedConsents()) }

    /** "policy_changed", "reached_majority", or null when no re-consent is needed. */
    public fun reconsentNeeded(
        policyVersionAtConsent: String,
        latestPolicyVersion: String,
        ageAtConsent: Int,
        ageNow: Int,
    ): String? = module.reconsentNeeded(policyVersionAtConsent, latestPolicyVersion, ageAtConsent, ageNow)?.value

    public fun withdrawalImplications(
        principalId: String,
        purposes: List<Purpose>,
        callback: CmsCallback<WithdrawalImplications>,
    ): CmsTask = runner.call(callback) { module.withdrawalImplications(PrincipalId(principalId), purposes) }

    public fun withdraw(
        principalId: String,
        purposes: List<Purpose>,
        reason: String?,
        callback: CmsCallback<OutboxTicket>,
    ): CmsTask = runner.call(callback) { module.withdraw(PrincipalId(principalId), purposes, reason) }

    public fun withdrawAll(
        principalId: String,
        reason: String?,
        callback: CmsCallback<OutboxTicket>,
    ): CmsTask = runner.call(callback) { module.withdrawAll(PrincipalId(principalId), reason) }
}
