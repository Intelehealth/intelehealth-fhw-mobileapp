package org.intelehealth.cms.jurisdiction

/** What a valid user id looks like, and how one-time codes are sent. */
public interface IdentityPolicy {
    /** Pattern a user_id must match, or null when each fiduciary sets it in config. */
    public val userIdPattern: Regex?

    /** Channels a one-time code may be sent on. */
    public val otpChannels: Set<OtpChannel>
}

/** Channel for one-time codes. Open set. */
@JvmInline
public value class OtpChannel(
    public val value: String,
) {
    public companion object {
        public val SMS: OtpChannel = OtpChannel("SMS")
        public val EMAIL: OtpChannel = OtpChannel("EMAIL")
    }
}
