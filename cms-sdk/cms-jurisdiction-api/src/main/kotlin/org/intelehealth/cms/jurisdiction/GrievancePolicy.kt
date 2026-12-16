package org.intelehealth.cms.jurisdiction

/** Grievance redressal: is it offered in the app, which attachments, which response time? */
public interface GrievancePolicy {
    public val inAppRedressal: Boolean

    /** MIME types accepted as grievance attachments. */
    public val allowedAttachmentTypes: Set<String>

    /** Response time to show users, in days, or null when the pack does not set one. */
    public val responseSlaDays: Int?
}
