package org.intelehealth.cms.core

import kotlinx.serialization.json.JsonObject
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

    /**
     * True for this module's queued items that withdraw or revoke something. Before an erasure
     * request the patient's queue is sent up to the last of these ([CoreDependencies.sendWithdrawals]);
     * anything queued after it is discarded with their data, never sent after the erasure.
     */
    @InternalCmsApi
    public fun isWithdrawal(
        function: CmsFunction,
        body: JsonObject,
    ): Boolean = false
}
