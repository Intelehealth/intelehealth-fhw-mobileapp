package org.intelehealth.cms.core

import kotlin.reflect.KClass

/**
 * Creates a feature module. Each module ships one factory, listed in
 * META-INF/services/org.intelehealth.cms.core.CmsModuleFactory so core's registry
 * finds it, and gated against the config's modules.enabled.
 */
public interface CmsModuleFactory<T : CmsModule> {
    public val id: ModuleId

    /** The module's public interface, used by IntelehealthCms.require<T>(). */
    public val type: KClass<T>

    public fun create(deps: CoreDependencies): T

    /** Core interfaces this module's instance implements, e.g. [EvidencePort]. */
    @InternalCmsApi
    public val provides: Set<KClass<*>> get() = emptySet()

    /**
     * Handlers for this module's device-side outbox steps. Created at init, before the
     * module itself, so queued steps still run after an app restart.
     */
    @InternalCmsApi
    public fun outboxHandlers(deps: CoreDependencies): List<OutboxHandler> = emptyList()
}
