package org.intelehealth.consent

import org.intelehealth.cms.core.HttpEngine

/** Release builds never answer calls on the phone; see the debug version. */
internal fun demoHttpEngine(): HttpEngine? = null
