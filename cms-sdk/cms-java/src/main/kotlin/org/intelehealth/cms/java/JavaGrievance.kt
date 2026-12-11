package org.intelehealth.cms.java

import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.grievance.api.Attachment
import org.intelehealth.cms.grievance.api.Grievance
import org.intelehealth.cms.grievance.api.GrievanceModule
import org.intelehealth.cms.grievance.api.GrievanceRef
import org.intelehealth.cms.grievance.api.GrievanceSummary
import org.intelehealth.cms.grievance.api.NewGrievance
import org.intelehealth.cms.java.internal.JavaRunner

/** [GrievanceModule] for Java callers. */
public class JavaGrievance internal constructor(
    private val module: GrievanceModule,
    private val runner: JavaRunner,
) {
    public fun submit(
        principalId: String,
        grievance: NewGrievance,
        callback: CmsCallback<GrievanceRef>,
    ): CmsTask = runner.call(callback) { module.submit(PrincipalId(principalId), grievance) }

    public fun grievance(
        principalId: String,
        grievanceId: String,
        callback: CmsCallback<Grievance>,
    ): CmsTask = runner.call(callback) { module.grievance(PrincipalId(principalId), grievanceId) }

    public fun grievances(
        principalId: String,
        listener: CmsListener<CmsResult<List<GrievanceSummary>>>,
    ): CmsTask = runner.collect(module.grievances(PrincipalId(principalId)), listener)

    public fun addMessage(
        principalId: String,
        grievanceId: String,
        message: String,
        callback: CmsCallback<Unit>,
    ): CmsTask = runner.call(callback) { module.addMessage(PrincipalId(principalId), grievanceId, message) }

    public fun attach(
        principalId: String,
        grievanceId: String,
        attachment: Attachment,
        callback: CmsCallback<String>,
    ): CmsTask = runner.call(callback) { module.attach(PrincipalId(principalId), grievanceId, attachment) }

    public fun attachment(
        principalId: String,
        grievanceId: String,
        attachmentId: String,
        callback: CmsCallback<Attachment>,
    ): CmsTask = runner.call(callback) { module.attachment(PrincipalId(principalId), grievanceId, attachmentId) }

    public fun feedback(
        principalId: String,
        grievanceId: String,
        rating: Int,
        comment: String?,
        callback: CmsCallback<Unit>,
    ): CmsTask = runner.call(callback) { module.feedback(PrincipalId(principalId), grievanceId, rating, comment) }
}
