package org.intelehealth.cms.jurisdiction.india

import org.intelehealth.cms.jurisdiction.IdentityPolicy
import org.intelehealth.cms.jurisdiction.OtpChannel

/** User id format is set per fiduciary in config; codes go by SMS or email. */
internal object DpdpIdentityPolicy : IdentityPolicy {
    override val userIdPattern: Regex? = null
    override val otpChannels: Set<OtpChannel> = setOf(OtpChannel.SMS, OtpChannel.EMAIL)
}
