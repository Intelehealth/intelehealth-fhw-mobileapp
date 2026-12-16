package org.intelehealth.cms.consent.api

import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.OutboxTicket
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.Purpose
import org.intelehealth.cms.core.PurposeId

/**
 * Withdrawing consent (DPDP Act, Section 6(4)): as easy as giving it, with the
 * implications shown first. Part of [ConsentModule].
 *
 * ```
 * val implications = consent.withdrawalImplications(principal, listOf(research))
 * // show implications.items, then on confirm:
 * consent.withdraw(principal, listOf(research), reason = "No longer wish to share")
 * ```
 */
public interface ConsentWithdrawal {
    /** What stops if [purposes] are withdrawn; all purposes when the list is empty. */
    public suspend fun withdrawalImplications(
        principal: PrincipalId,
        purposes: List<Purpose>,
    ): CmsResult<WithdrawalImplications>

    /**
     * Withdraws consent for [purposes] (at least one). Queued offline with the time of the
     * decision, like a consent; returns once stored on the phone.
     */
    public suspend fun withdraw(
        principal: PrincipalId,
        purposes: List<Purpose>,
        reason: String?,
    ): CmsResult<OutboxTicket>

    /** Withdraws every consent the principal has given. A separate call so it is never a default. */
    public suspend fun withdrawAll(
        principal: PrincipalId,
        reason: String?,
    ): CmsResult<OutboxTicket>
}

/** What withdrawing would change, as the CMS describes it. */
public class WithdrawalImplications(
    public val items: List<Implication>,
) {
    override fun toString(): String = "WithdrawalImplications(${items.size})"
}

/** One consequence; [purposeId] is null when it applies to the whole withdrawal. */
public class Implication(
    public val purposeId: PurposeId?,
    public val text: String,
) {
    override fun toString(): String = "Implication(${purposeId?.value ?: "-"})"
}
