package org.intelehealth.cms.consent.api

import org.intelehealth.cms.core.CmsEvent

/**
 * record_consent reached the CMS. Store the link in OpenMRS ([consentId], plus
 * [ageAtConsent] and [policyVersion] for the re-consent check), then call
 * [ConsentModule.confirmLinked].
 */
public class ConsentSynced internal constructor(
    public val sessionId: String,
    public val consentId: String,
    public val openmrsId: String,
    public val policyVersion: String,
    public val ageAtConsent: Int?,
    public val routeId: String,
) : CmsEvent() {
    override fun toString(): String = "ConsentSynced($sessionId, $consentId)"
}
