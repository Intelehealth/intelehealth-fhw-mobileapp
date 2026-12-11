package org.intelehealth.cms.auth

import org.intelehealth.cms.auth.api.AuthModule
import org.intelehealth.cms.auth.internal.DefaultAuthModule
import org.intelehealth.cms.core.CmsModuleFactory
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import kotlin.reflect.KClass

/** Registers the auth module; listed in META-INF/services so core finds it. */
internal class AuthModuleFactory : CmsModuleFactory<AuthModule> {
    override val id: ModuleId = ModuleId.AUTH
    override val type: KClass<AuthModule> = AuthModule::class

    override fun create(deps: CoreDependencies): AuthModule = DefaultAuthModule(deps)
}
