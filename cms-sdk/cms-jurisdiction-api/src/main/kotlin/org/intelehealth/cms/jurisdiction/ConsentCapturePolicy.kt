package org.intelehealth.cms.jurisdiction

/** How consent is captured: granularity, defaults and when to ask again. */
public interface ConsentCapturePolicy {
    /** One yes/no per purpose, rather than a single consent for everything. */
    public val granularPerPurpose: Boolean

    /** May a purpose start switched on? */
    public val preTickedAllowed: Boolean

    /** The notice must be shown (or read out) in full before consent is captured. */
    public val noticeBeforeCapture: Boolean

    /** Ask again when a new policy or notice version is published. */
    public val reconsentOnPolicyChange: Boolean

    /** Ask the person again, in their own right, when a minor reaches the age of majority. */
    public val reconsentOnReachingMajority: Boolean

    /** Withdrawal must be as easy as giving consent. */
    public val withdrawalAsEasyAsConsent: Boolean
}
