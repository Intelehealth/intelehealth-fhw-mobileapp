package org.intelehealth.cms.jurisdiction

/**
 * How long local cached records and the offline queue may live on the device.
 * Null means each fiduciary sets it in config.
 */
public interface RetentionPolicy {
    public val maxCacheAgeDays: Int?

    public val maxOutboxAgeDays: Int?
}
