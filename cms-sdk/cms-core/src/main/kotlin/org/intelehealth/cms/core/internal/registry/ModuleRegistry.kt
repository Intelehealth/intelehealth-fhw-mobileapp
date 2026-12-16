package org.intelehealth.cms.core.internal.registry

import kotlinx.serialization.json.JsonObject
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsModule
import org.intelehealth.cms.core.CmsModuleFactory
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.OutboxHandler
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.ResolvedConfig
import java.util.ServiceLoader
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass
import kotlin.reflect.safeCast

/**
 * Holds the installed feature modules, creates each lazily, and hides those the
 * config's modules.enabled switches off.
 */
internal class ModuleRegistry(
    factories: List<CmsModuleFactory<*>>,
    private val deps: CoreDependencies,
    private val config: () -> ResolvedConfig,
) {
    private val byType: Map<KClass<*>, CmsModuleFactory<*>>
    private val instances = ConcurrentHashMap<ModuleId, CmsModule>()

    init {
        val duplicates = factories.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "Module installed twice: ${duplicates.joinToString { it.value }}" }
        byType = factories.associateBy { it.type }
    }

    val installed: Set<ModuleId> get() = byType.values.map { it.id }.toSet()

    fun isEnabled(id: ModuleId): Boolean = config().enabledModules?.contains(id) ?: true

    fun <T : CmsModule> get(type: KClass<T>): T? {
        val factory = byType[type] ?: return null
        if (!isEnabled(factory.id)) return null
        @Suppress("UNCHECKED_CAST")
        return instance(factory) as T
    }

    /** True when an installed module (enabled or not) marks this queued item as a withdrawal. */
    fun isWithdrawal(
        function: CmsFunction,
        body: JsonObject,
    ): Boolean = byType.values.any { it.isWithdrawal(function, body) }

    /** Every installed factory's outbox handlers, by function. Built once. */
    val outboxHandlers: Map<CmsFunction, OutboxHandler> by lazy {
        val handlers = byType.values.flatMap { it.outboxHandlers(deps) }
        val clashes = handlers.groupBy { it.function }.filterValues { it.size > 1 }.keys
        require(clashes.isEmpty()) { "Outbox step handled twice: ${clashes.joinToString()}" }
        handlers.associateBy { it.function }
    }

    /**
     * The enabled module that provides [type], created if needed. [includeDisabled] is for erasure
     * only ([CoreDependencies.installedCapability]): it reaches a module config switches off.
     */
    fun <T : Any> capability(
        type: KClass<T>,
        includeDisabled: Boolean = false,
    ): T? {
        val factory =
            byType.values.firstOrNull { type in it.provides && (includeDisabled || isEnabled(it.id)) } ?: return null
        return type.safeCast(instance(factory))
    }

    /** Every installed, enabled module removes leftovers from interrupted sessions. */
    suspend fun cleanUp() {
        enabledModules().forEach { it.cleanUp() }
    }

    /**
     * Every installed module erases its data for [principal], enabled or not: a module config
     * switched off may still hold files from before.
     */
    suspend fun erasePrincipal(principal: PrincipalId) {
        byType.values.map(::instance).forEach { it.onPrincipalErased(principal) }
    }

    private fun enabledModules(): List<CmsModule> =
        byType.values
            .filter { isEnabled(it.id) }
            .map(::instance)

    /**
     * One instance per module even when two threads ask at once. A plain lock (not
     * computeIfAbsent), so a module may look up another module while it is being created.
     */
    private fun instance(factory: CmsModuleFactory<*>): CmsModule =
        instances[factory.id] ?: synchronized(instances) {
            instances.getOrPut(factory.id) { factory.create(deps) }
        }

    fun onConfigChanged(config: ResolvedConfig) {
        instances.values.forEach { it.onConfigChanged(config) }
    }

    companion object {
        /** Factories listed in META-INF/services by each feature module on the classpath. */
        fun discover(): List<CmsModuleFactory<*>> =
            ServiceLoader
                .load(CmsModuleFactory::class.java, CmsModuleFactory::class.java.classLoader)
                .toList()
    }
}
