package org.intelehealth.cms.rights.api

import kotlinx.coroutines.flow.Flow
import org.intelehealth.cms.core.CmsEvent
import org.intelehealth.cms.core.CmsModule
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PrincipalId

/**
 * The data principal's rights besides consent (DPDP Act, Sections 11 to 14): erasure,
 * correction and nomination, plus the purge requests the CMS raised for them. Withdrawal
 * is in ConsentModule. Each call is refused when the jurisdiction pack does not list the right.
 *
 * Lists are cache first, then refreshed; one-shot requests go straight to the CMS.
 */
public interface RightsModule : CmsModule {
    /**
     * Asks the fiduciary to erase the principal's data. On success the SDK also deletes
     * everything it holds for them on the phone (cache and queued writes) and emits
     * [PrincipalDataErased].
     */
    public suspend fun requestErasure(
        principal: PrincipalId,
        reason: String?,
    ): CmsResult<RightsRequest>

    public suspend fun requestCorrection(
        principal: PrincipalId,
        correction: Correction,
    ): CmsResult<RightsRequest>

    public fun corrections(principal: PrincipalId): Flow<CmsResult<List<CorrectionRecord>>>

    /** Names who may exercise the principal's rights after death or incapacity. */
    public suspend fun nominate(
        principal: PrincipalId,
        nominee: Nominee,
    ): CmsResult<RightsRequest>

    public fun nominations(principal: PrincipalId): Flow<CmsResult<List<Nomination>>>

    public suspend fun revokeNomination(
        principal: PrincipalId,
        nominationId: String,
    ): CmsResult<RightsRequest>

    public fun purgeRequests(principal: PrincipalId): Flow<CmsResult<List<PurgeRequest>>>
}

/** The CMS's reference and status for a request it accepted. */
public class RightsRequest(
    public val requestId: String,
    public val status: String,
) {
    override fun toString(): String = "RightsRequest($requestId, $status)"
}

/** A field the principal says is wrong, and its correct value. */
public class Correction(
    public val field: String,
    public val correctedValue: String,
    public val reason: String? = null,
)

public class CorrectionRecord(
    public val id: String,
    public val field: String?,
    public val status: String,
    public val createdAt: String?,
) {
    override fun toString(): String = "CorrectionRecord($id, $status)"
}

/** Name, relationship and contact; never more of their identity than needed. */
public class Nominee(
    public val name: String,
    public val relationship: String,
    public val contact: String?,
)

public class Nomination(
    public val id: String,
    public val nomineeName: String?,
    public val relationship: String?,
    public val status: String,
) {
    override fun toString(): String = "Nomination($id, $status)"
}

public class PurgeRequest(
    public val id: String,
    public val status: String,
    public val requestedAt: String?,
) {
    override fun toString(): String = "PurgeRequest($id, $status)"
}

/** The CMS accepted an erasure request and the SDK deleted the principal's data on the phone. */
public class PrincipalDataErased internal constructor(
    public val principal: PrincipalId,
    public val requestId: String,
) : CmsEvent() {
    override fun toString(): String = "PrincipalDataErased($requestId)"
}
