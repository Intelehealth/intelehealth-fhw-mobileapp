package org.intelehealth.cms.java

import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.java.internal.JavaRunner
import org.intelehealth.cms.rights.api.Correction
import org.intelehealth.cms.rights.api.CorrectionRecord
import org.intelehealth.cms.rights.api.Nomination
import org.intelehealth.cms.rights.api.Nominee
import org.intelehealth.cms.rights.api.PurgeRequest
import org.intelehealth.cms.rights.api.RightsModule
import org.intelehealth.cms.rights.api.RightsRequest

/** [RightsModule] for Java callers. Lists call the listener with the cached copy, then the fresh one. */
public class JavaRights internal constructor(
    private val module: RightsModule,
    private val runner: JavaRunner,
) {
    public fun requestErasure(
        principalId: String,
        reason: String?,
        callback: CmsCallback<RightsRequest>,
    ): CmsTask = runner.call(callback) { module.requestErasure(PrincipalId(principalId), reason) }

    public fun requestCorrection(
        principalId: String,
        correction: Correction,
        callback: CmsCallback<RightsRequest>,
    ): CmsTask = runner.call(callback) { module.requestCorrection(PrincipalId(principalId), correction) }

    public fun corrections(
        principalId: String,
        listener: CmsListener<CmsResult<List<CorrectionRecord>>>,
    ): CmsTask = runner.collect(module.corrections(PrincipalId(principalId)), listener)

    public fun nominate(
        principalId: String,
        nominee: Nominee,
        callback: CmsCallback<RightsRequest>,
    ): CmsTask = runner.call(callback) { module.nominate(PrincipalId(principalId), nominee) }

    public fun nominations(
        principalId: String,
        listener: CmsListener<CmsResult<List<Nomination>>>,
    ): CmsTask = runner.collect(module.nominations(PrincipalId(principalId)), listener)

    public fun revokeNomination(
        principalId: String,
        nominationId: String,
        callback: CmsCallback<RightsRequest>,
    ): CmsTask = runner.call(callback) { module.revokeNomination(PrincipalId(principalId), nominationId) }

    public fun purgeRequests(
        principalId: String,
        listener: CmsListener<CmsResult<List<PurgeRequest>>>,
    ): CmsTask = runner.collect(module.purgeRequests(PrincipalId(principalId)), listener)
}
