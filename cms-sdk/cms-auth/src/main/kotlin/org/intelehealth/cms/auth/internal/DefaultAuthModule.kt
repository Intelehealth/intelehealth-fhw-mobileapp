package org.intelehealth.cms.auth.internal

import org.intelehealth.cms.auth.api.AuthModule
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId

/** TODO: implement the auth functions in its roadmap phase (architecture doc, "Build order"). */
internal class DefaultAuthModule(
    @Suppress("unused", "UnusedPrivateProperty") private val deps: CoreDependencies,
) : AuthModule {
    override val id: ModuleId = ModuleId.AUTH
}
