package org.intelehealth.cms.java

import org.intelehealth.cms.core.OutboxTicket
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.Purpose
import org.intelehealth.cms.core.PurposeId
import org.intelehealth.cms.java.internal.JavaRunner
import org.intelehealth.cms.wallet.api.WalletConsent
import org.intelehealth.cms.wallet.api.WalletModule

/** [WalletModule] for Java callers (gateway mode only). Purpose ids are plain strings. */
public class JavaWallet internal constructor(
    private val module: WalletModule,
    private val runner: JavaRunner,
) {
    public fun consentDetails(
        principalId: String,
        callback: CmsCallback<List<WalletConsent>>,
    ): CmsTask = runner.call(callback) { module.consentDetails(PrincipalId(principalId)) }

    public fun policyPurposes(
        principalId: String,
        callback: CmsCallback<List<Purpose>>,
    ): CmsTask = runner.call(callback) { module.policyPurposes(PrincipalId(principalId)) }

    public fun grant(
        principalId: String,
        purposeIds: List<String>,
        callback: CmsCallback<OutboxTicket>,
    ): CmsTask = runner.call(callback) { module.grant(PrincipalId(principalId), purposeIds.map(::PurposeId)) }

    public fun revoke(
        principalId: String,
        purposeId: String,
        callback: CmsCallback<OutboxTicket>,
    ): CmsTask = runner.call(callback) { module.revoke(PrincipalId(principalId), PurposeId(purposeId)) }

    public fun globalErasure(
        principalId: String,
        callback: CmsCallback<String>,
    ): CmsTask = runner.call(callback) { module.globalErasure(PrincipalId(principalId)) }
}
