package org.intelehealth.cms.grievance.api

import kotlinx.coroutines.flow.Flow
import org.intelehealth.cms.core.CmsModule
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PrincipalId

/**
 * Grievance redressal with tracking (DPDP Act, Section 13). Refused when the jurisdiction
 * pack has no in-app redressal; a country without it leaves this module out.
 *
 * ```
 * val ref = grievances.submit(principal, NewGrievance("CONSENT", "Audio not deleted", details))
 * grievances.attach(principal, ref.id, Attachment("letter.pdf", "application/pdf", bytes))
 * ```
 */
public interface GrievanceModule : CmsModule {
    public suspend fun submit(
        principal: PrincipalId,
        grievance: NewGrievance,
    ): CmsResult<GrievanceRef>

    public suspend fun grievance(
        principal: PrincipalId,
        grievanceId: String,
    ): CmsResult<Grievance>

    /** The principal's grievances, cache first then refreshed. */
    public fun grievances(principal: PrincipalId): Flow<CmsResult<List<GrievanceSummary>>>

    public suspend fun addMessage(
        principal: PrincipalId,
        grievanceId: String,
        message: String,
    ): CmsResult<Unit>

    /**
     * Adds a file. Checked on the phone first: the type must be one the pack allows and
     * the size at most `grievance.maxAttachmentBytes`, else [org.intelehealth.cms.core.CmsError.AttachmentTooLarge].
     * Returns the attachment's id.
     */
    public suspend fun attach(
        principal: PrincipalId,
        grievanceId: String,
        attachment: Attachment,
    ): CmsResult<String>

    public suspend fun attachment(
        principal: PrincipalId,
        grievanceId: String,
        attachmentId: String,
    ): CmsResult<Attachment>

    /** Rating from 1 to 5 once the grievance is resolved. */
    public suspend fun feedback(
        principal: PrincipalId,
        grievanceId: String,
        rating: Int,
        comment: String?,
    ): CmsResult<Unit>
}

public class NewGrievance(
    public val category: String,
    public val subject: String,
    public val description: String,
)

public class GrievanceRef(
    public val id: String,
    public val status: String,
) {
    override fun toString(): String = "GrievanceRef($id, $status)"
}

public class GrievanceSummary(
    public val id: String,
    public val status: String,
    public val subject: String?,
    public val createdAt: String?,
) {
    override fun toString(): String = "GrievanceSummary($id, $status)"
}

public class Grievance(
    public val id: String,
    public val status: String,
    public val category: String?,
    public val subject: String?,
    public val description: String?,
    public val createdAt: String?,
    public val messages: List<GrievanceMessage>,
    public val attachments: List<AttachmentInfo>,
) {
    override fun toString(): String = "Grievance($id, $status)"
}

public class GrievanceMessage(
    public val sender: String?,
    public val text: String,
    public val sentAt: String?,
)

public class AttachmentInfo(
    public val id: String,
    public val fileName: String?,
    public val contentType: String?,
)

/** A file in memory; PDF, PNG, JPEG or plain text under DPDP. */
public class Attachment(
    public val fileName: String,
    public val contentType: String,
    public val bytes: ByteArray,
) {
    override fun toString(): String = "Attachment($contentType, ${bytes.size} bytes)"
}
