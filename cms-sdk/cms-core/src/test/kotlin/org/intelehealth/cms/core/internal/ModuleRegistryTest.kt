package org.intelehealth.cms.core.internal

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.intelehealth.cms.core.AuthManager
import org.intelehealth.cms.core.CmsFunctionClient
import org.intelehealth.cms.core.CmsModule
import org.intelehealth.cms.core.CmsModuleFactory
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.EventBus
import org.intelehealth.cms.core.FileVault
import org.intelehealth.cms.core.HttpEngine
import org.intelehealth.cms.core.LocalCache
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.Outbox
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.ResolvedConfig
import org.intelehealth.cms.core.internal.config.ConfigLayer
import org.intelehealth.cms.core.internal.config.ConfigResolver
import org.intelehealth.cms.core.internal.config.Layer
import org.intelehealth.cms.core.internal.registry.ModuleRegistry
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.reflect.KClass

class ModuleRegistryTest {
    interface Alpha : CmsModule

    interface Beta : CmsModule

    private class Factory<T : CmsModule>(
        override val id: ModuleId,
        override val type: KClass<T>,
        val make: () -> T,
    ) : CmsModuleFactory<T> {
        var created = 0

        override val provides: Set<KClass<*>> = setOf(type)

        override fun create(deps: CoreDependencies): T = make().also { created++ }
    }

    private val alpha =
        Factory(ModuleId("alpha"), Alpha::class) {
            object : Alpha {
                override val id = ModuleId("alpha")
            }
        }
    private val beta =
        Factory(ModuleId("beta"), Beta::class) {
            object : Beta {
                override val id = ModuleId("beta")
            }
        }

    private fun config(enabled: List<String>?): ResolvedConfig {
        val layers =
            enabled?.let {
                listOf(
                    ConfigLayer(
                        Layer.BUNDLED,
                        mapOf(
                            "modules.enabled" to JsonArray(it.map(::JsonPrimitive)),
                        ),
                    ),
                )
            }
        return ConfigResolver(DpdpIndia).resolve(layers.orEmpty()).config
    }

    private val noDeps =
        object : CoreDependencies {
            override val fiduciaryId = "f"
            override val pack = DpdpIndia
            override val config: StateFlow<ResolvedConfig> = MutableStateFlow(config(null))
            override val clock = FakeClock()
            override val ids = SequentialIds()
            override val client: CmsFunctionClient get() = error("unused")
            override val outbox: Outbox get() = error("unused")
            override val cache: LocalCache get() = error("unused")
            override val auth: AuthManager get() = error("unused")
            override val events: EventBus = RecordingEvents()
            override val vault: FileVault get() = error("unused")
            override val http: HttpEngine = FakeHttpEngine()

            override fun <T : Any> capability(type: KClass<T>): T? = null
        }

    @Test
    fun createsLazilyOnceAndFindsByType() {
        val registry = ModuleRegistry(listOf(alpha, beta), noDeps) { config(null) }
        assertEquals(0, alpha.created)
        val first = registry.get(Alpha::class)
        assertSame(first, registry.get(Alpha::class))
        assertEquals(1, alpha.created)
        assertEquals(setOf(ModuleId("alpha"), ModuleId("beta")), registry.installed)
    }

    @Test
    fun configCanSwitchModulesOff() {
        val registry = ModuleRegistry(listOf(alpha, beta), noDeps) { config(listOf("alpha")) }
        assertEquals(ModuleId("alpha"), registry.get(Alpha::class)?.id)
        assertNull(registry.get(Beta::class))
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesDuplicateIds() {
        ModuleRegistry(listOf(alpha, alpha), noDeps) { config(null) }
    }

    @Test
    fun erasureReachesModulesConfigSwitchedOff() =
        runTest {
            val erased = mutableListOf<PrincipalId>()
            val holder =
                Factory(ModuleId("beta"), Beta::class) {
                    object : Beta {
                        override val id = ModuleId("beta")

                        override suspend fun onPrincipalErased(principal: PrincipalId) {
                            erased += principal
                        }
                    }
                }
            val registry = ModuleRegistry(listOf(alpha, holder), noDeps) { config(listOf("alpha")) }

            registry.erasePrincipal(PrincipalId("10045-6"))

            assertEquals(listOf(PrincipalId("10045-6")), erased)
            assertNull(registry.get(Beta::class))
            // Outside erasure, a module config switched off stays unavailable.
            assertNull(registry.capability(Beta::class))
            assertTrue(registry.capability(Beta::class, includeDisabled = true) != null)
        }

    @Test
    fun threadsAskingAtOnceGetOneInstance() {
        val creates = AtomicInteger()
        val slow =
            Factory(ModuleId("alpha"), Alpha::class) {
                creates.incrementAndGet()
                Thread.sleep(SLOW_CREATE_MILLIS)
                object : Alpha {
                    override val id = ModuleId("alpha")
                }
            }
        val registry = ModuleRegistry(listOf(slow), noDeps) { config(null) }
        val start = CountDownLatch(1)
        val found = ConcurrentHashMap.newKeySet<Alpha>()
        val threads =
            List(THREADS) {
                thread {
                    start.await()
                    registry.get(Alpha::class)?.let(found::add)
                }
            }

        start.countDown()
        threads.forEach { it.join() }

        assertEquals(1, creates.get())
        assertEquals(1, found.size)
    }

    @Test
    fun unknownModuleIsNull() {
        assertNull(ModuleRegistry(listOf(alpha), noDeps) { config(null) }.get(Beta::class))
    }

    private companion object {
        const val THREADS = 8
        const val SLOW_CREATE_MILLIS = 50L
    }
}
