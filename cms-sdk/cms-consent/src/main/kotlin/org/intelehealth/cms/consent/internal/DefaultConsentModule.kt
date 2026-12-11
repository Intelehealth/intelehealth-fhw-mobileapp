package org.intelehealth.cms.consent.internal

import org.intelehealth.cms.consent.api.ConsentModule
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId

/** TODO: implement the consent functions in its roadmap phase (architecture doc, "Build order"). */
internal class DefaultConsentModule(
    @Suppress("unused", "UnusedPrivateProperty") private val deps: CoreDependencies,
) : ConsentModule {
    override val id: ModuleId = ModuleId.CONSENT
}
