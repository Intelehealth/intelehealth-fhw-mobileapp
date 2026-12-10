package org.intelehealth.cms.jurisdiction

/** Which regions personal data may be sent to. The SDK refuses other endpoints at init. */
public interface DataResidencyPolicy {
    /** ISO 3166-1 alpha-2 region codes, e.g. "IN". */
    public val allowedRegions: Set<String>

    /** Endpoints must use HTTPS. */
    public val requireHttps: Boolean

    public fun isAllowedRegion(region: String): Boolean = region.uppercase() in allowedRegions
}
