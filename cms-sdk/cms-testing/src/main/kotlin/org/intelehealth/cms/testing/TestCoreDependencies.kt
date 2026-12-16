package org.intelehealth.cms.testing

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonElement
import org.intelehealth.cms.core.Clock
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.IdGenerator
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.ResolvedConfig
import org.intelehealth.cms.core.resolveConfig
import org.intelehealth.cms.jurisdiction.JurisdictionPack
import kotlin.reflect.KClass
import kotlin.reflect.safeCast

/**
 * [CoreDependencies] made of in-memory fakes, for testing a feature module without a
 * device, a database or a network. Each fake records what the module did.
 */
public class TestCoreDependencies(
    override val pack: JurisdictionPack,
    bundledConfig: Map<String, JsonElement> = emptyMap(),
) : CoreDependencies {
    override val fiduciaryId: String = "test-fiduciary"

    override val config: MutableStateFlow<ResolvedConfig> = MutableStateFlow(resolveConfig(pack, bundledConfig))

    public val testClock: TestClock = TestClock()
    override val clock: Clock get() = testClock

    override val ids: IdGenerator = SequentialIds()

    override val client: ScriptedFunctionClient = ScriptedFunctionClient()
    override val outbox: RecordingOutbox = RecordingOutbox()
    override val cache: MemoryLocalCache = MemoryLocalCache()
    override val auth: TestAuthManager = TestAuthManager()
    override val events: RecordingEventBus = RecordingEventBus()
    override val vault: MemoryFileVault = MemoryFileVault()
    override val http: ScriptedHttpEngine = ScriptedHttpEngine()

    /** Capabilities other modules provide; add fakes here, e.g. an EvidencePort. */
    public val capabilities: MutableMap<KClass<*>, Any> = mutableMapOf()

    override fun <T : Any> capability(type: KClass<T>): T? = capabilities[type]?.let(type::safeCast)

    /** Principals whose withdrawals were sent ([sendWithdrawals]), e.g. before an erasure, in order. */
    public val withdrawalSends: MutableList<PrincipalId> = mutableListOf()

    /** What [sendWithdrawals] answers: null (none waiting) or why a withdrawal must wait. */
    public var withdrawalsWaiting: CmsError? = null

    override suspend fun sendWithdrawals(principal: PrincipalId): CmsError? {
        withdrawalSends += principal
        return withdrawalsWaiting
    }
}

public class TestClock(
    /** 2026-12-11T00:00:00Z. */
    public var now: Long = 1_796_947_200_000L,
) : Clock {
    override fun nowMillis(): Long = now
}

/** Ids "id-1", "id-2", ... */
public class SequentialIds : IdGenerator {
    private var next = 0

    override fun newId(): String = "id-${++next}"
}
