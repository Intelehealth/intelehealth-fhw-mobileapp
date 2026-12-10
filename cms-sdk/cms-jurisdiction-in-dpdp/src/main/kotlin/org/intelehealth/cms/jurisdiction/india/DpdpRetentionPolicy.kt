package org.intelehealth.cms.jurisdiction.india

import org.intelehealth.cms.jurisdiction.RetentionPolicy

/** Set per fiduciary in config. Open question L1: retention periods from legal counsel. */
internal object DpdpRetentionPolicy : RetentionPolicy {
    override val maxCacheAgeDays: Int? = null
    override val maxOutboxAgeDays: Int? = null
}
