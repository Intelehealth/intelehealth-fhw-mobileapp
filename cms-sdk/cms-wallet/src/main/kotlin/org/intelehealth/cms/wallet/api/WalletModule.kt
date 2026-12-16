package org.intelehealth.cms.wallet.api

import org.intelehealth.cms.core.CmsModule
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.OutboxTicket
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.Purpose
import org.intelehealth.cms.core.PurposeId

/**
 * The consent wallet: one CMS function, wallet sync, with an action per call. It needs the
 * API key scope, so it works only in gateway mode; in principal mode every call is refused
 * with ModuleUnavailable.
 */
public interface WalletModule : CmsModule {
    /** The principal's consent per purpose (GET_CONSENT_DETAILS). */
    public suspend fun consentDetails(principal: PrincipalId): CmsResult<List<WalletConsent>>

    /** The purposes of the active policy (GET_POLICY_PURPOSES). */
    public suspend fun policyPurposes(principal: PrincipalId): CmsResult<List<Purpose>>

    /** Grants consent for [purposes] (GRANT_CONSENT); queued offline with the time of the decision. */
    public suspend fun grant(
        principal: PrincipalId,
        purposes: List<PurposeId>,
    ): CmsResult<OutboxTicket>

    /** Revokes one purpose (REVOKE_PURPOSE); queued offline with the time of the decision. */
    public suspend fun revoke(
        principal: PrincipalId,
        purpose: PurposeId,
    ): CmsResult<OutboxTicket>

    /**
     * Erases the principal everywhere (GLOBAL_ERASURE). On success the SDK also deletes what it
     * holds for them on the phone and emits CmsEvent.PrincipalDataErased.
     */
    public suspend fun globalErasure(principal: PrincipalId): CmsResult<String>
}

public class WalletConsent(
    public val purposeId: PurposeId,
    public val status: String,
    public val updatedAt: String?,
) {
    override fun toString(): String = "WalletConsent(${purposeId.value}, $status)"
}
