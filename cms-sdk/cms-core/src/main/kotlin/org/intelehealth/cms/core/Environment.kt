package org.intelehealth.cms.core

/**
 * Where the CMS runs. [region] is the ISO 3166-1 code of the country hosting it; the
 * jurisdiction pack's data-residency policy refuses any region it does not allow.
 */
public sealed class Environment(
    public val baseUrl: String,
    public val region: String,
) {
    public class Production(
        baseUrl: String,
        region: String,
    ) : Environment(baseUrl, region)

    public class Staging(
        baseUrl: String,
        region: String,
    ) : Environment(baseUrl, region)
}
