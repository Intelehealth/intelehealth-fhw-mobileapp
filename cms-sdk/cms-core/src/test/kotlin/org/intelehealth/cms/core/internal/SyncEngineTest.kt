package org.intelehealth.cms.core.internal

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.intelehealth.cms.core.Binding
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsEvent
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsFunctionClient
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.IdGenerator
import org.intelehealth.cms.core.OutboxHandler
import org.intelehealth.cms.core.OutboxStatus
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.internal.config.ConfigLayer
import org.intelehealth.cms.core.internal.config.ConfigResolver
import org.intelehealth.cms.core.internal.config.Layer
import org.intelehealth.cms.core.internal.store.OutboxDao
import org.intelehealth.cms.core.internal.store.OutboxState
import org.intelehealth.cms.core.internal.sync.DrainResult
import org.intelehealth.cms.core.internal.sync.RoomOutbox
import org.intelehealth.cms.core.internal.sync.SyncEngine
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncEngineTest {
    private val clock = FakeClock()
    private val dao = MemoryOutboxDao()
    private val scheduler = RecordingScheduler()
    private val events = RecordingEvents()
    private val outbox = RoomOutbox(dao, clock, SequentialIds(), scheduler)
    private val record = CmsFunction("consent", "consents", "record_consent")
    private var conflictIsSynced = false

    /** Answers each call from [answers] by the body's "n" field. */
    private class ScriptedClient(
        val answers: Map<String, CmsResult<JsonElement>>,
    ) : CmsFunctionClient {
        val sent = mutableListOf<Pair<String, String?>>()

        override suspend fun call(
            function: CmsFunction,
            body: JsonElement,
            idempotencyKey: String?,
        ): CmsResult<JsonElement> {
            val n = body.jsonObject["n"]!!.jsonPrimitive.content
            sent += n to idempotencyKey
            return answers[n] ?: CmsResult.Success(JsonNull)
        }
    }

    private var handlers: Map<CmsFunction, OutboxHandler> = emptyMap()

    private fun engine(
        client: CmsFunctionClient,
        signedIn: (() -> String?)? = null,
    ) = SyncEngine(
        dao = dao,
        client = client,
        events = events,
        clock = clock,
        config = { config() },
        signedInPrincipal = signedIn,
        handlers = { handlers },
    )

    private fun config() =
        ConfigResolver(DpdpIndia)
            .resolve(
                listOf(
                    ConfigLayer(Layer.BUNDLED, mapOf("sync.treatConflictAsSynced" to JsonPrimitive(conflictIsSynced))),
                ),
            ).config

    private suspend fun enqueue(
        n: String,
        principal: String? = "P1",
        binding: Binding? = null,
    ): String {
        clock.now += 1
        val body = JsonObject(mapOf("n" to JsonPrimitive(n)))
        return (outbox.enqueue(record, body, principal?.let(::PrincipalId), binding) as CmsResult.Success).value.id
    }

    @Test
    fun sendsInOrderWithTicketIdAsIdempotencyKey() =
        runTest {
            val a = enqueue("a")
            val b = enqueue("b")
            val client = ScriptedClient(emptyMap())
            assertEquals(DrainResult.DONE, engine(client).drain())
            assertEquals(listOf("a" to a, "b" to b), client.sent)
            assertTrue(dao.rows.values.all { it.state == OutboxState.SYNCED })
            assertEquals(2, events.emitted.count { it is CmsEvent.OutboxItemSynced })
        }

    @Test
    fun retryableFailureHoldsThatPrincipalOnly() =
        runTest {
            enqueue("a1", "P1")
            enqueue("b1", "P2")
            enqueue("a2", "P1")
            val client = ScriptedClient(mapOf("a1" to CmsResult.Failure(CmsError.Network(null))))
            assertEquals(DrainResult.RETRY, engine(client).drain())
            assertEquals(listOf("a1", "b1"), client.sent.map { it.first })
            assertEquals(2, dao.rows.values.count { it.state == OutboxState.PENDING })
        }

    @Test
    fun permanentFailureIsRecordedAndQueueMovesOn() =
        runTest {
            enqueue("a")
            enqueue("b")
            val client = ScriptedClient(mapOf("a" to CmsResult.Failure(CmsError.Forbidden)))
            assertEquals(DrainResult.DONE, engine(client).drain())
            assertEquals(listOf("a", "b"), client.sent.map { it.first })
            assertEquals(1, dao.rows.values.count { it.state == OutboxState.FAILED && it.errorKey == "forbidden" })
            assertTrue(events.emitted.any { it is CmsEvent.OutboxItemFailed })
        }

    @Test
    fun conflictIsNotSyncedUnlessConfigSaysSo() =
        runTest {
            enqueue("a")
            engine(ScriptedClient(mapOf("a" to CmsResult.Failure(CmsError.Conflict(null))))).drain()
            assertEquals(
                OutboxState.FAILED,
                dao.rows.values
                    .single()
                    .state,
            )

            conflictIsSynced = true
            enqueue("b")
            engine(ScriptedClient(mapOf("b" to CmsResult.Failure(CmsError.Conflict(null))))).drain()
            assertEquals(
                OutboxState.SYNCED,
                dao.rows.values
                    .last()
                    .state,
            )
        }

    @Test
    fun parkedItemsWaitForBindingThenGetThePrincipal() =
        runTest {
            val binding = Binding("reg-42", listOf("user_id"))
            enqueue("a", principal = null, binding = binding)
            val client = ScriptedClient(emptyMap())
            engine(client).drain()
            assertTrue(client.sent.isEmpty())

            assertEquals(1, outbox.bind("reg-42", PrincipalId("10045-6")))
            val body =
                CmsJson.json
                    .parseToJsonElement(
                        dao.rows.values
                            .single()
                            .body,
                    ).jsonObject
            assertEquals("10045-6", body["user_id"]!!.jsonPrimitive.content)
            engine(client).drain()
            assertEquals(1, client.sent.size)
        }

    @Test
    fun aDiscardBetweenReadingAndBindingIsNotUndone() =
        runTest {
            enqueue("a", principal = null, binding = Binding("reg-7", listOf("user_id")))
            // The discard lands right after bind() has read the parked rows.
            val racing =
                object : OutboxDao by dao {
                    override suspend fun parked(key: String) =
                        dao.parked(key).also { dao.discardUnsent(key, clock.now) }
                }

            val bound = RoomOutbox(racing, clock, SequentialIds(), scheduler).bind("reg-7", PrincipalId("10045-6"))

            assertEquals(0, bound)
            assertEquals(
                OutboxState.DISCARDED,
                dao.rows.values
                    .single()
                    .state,
            )
        }

    @Test
    fun discardBlanksUnsentItemsAndNeedsPrincipalOrBinding() =
        runTest {
            val id = enqueue("a", principal = null, binding = Binding("reg-1", listOf("user_id")))
            assertEquals(1, outbox.discard("reg-1"))
            val row = dao.rows.getValue(id)
            assertEquals(OutboxState.DISCARDED, row.state)
            assertEquals("{}", row.body)
            assertEquals(OutboxStatus.Discarded, outbox.observe(id).first())
            val refused = outbox.enqueue(record, JsonObject(emptyMap()), null, null)
            assertTrue(refused is CmsResult.Failure)
        }

    @Test
    fun itemsQueuedInTheSameMillisecondKeepTheirOrder() =
        runTest {
            val body = { n: String -> JsonObject(mapOf("n" to JsonPrimitive(n))) }
            // Same clock reading; ids that sort the wrong way round.
            val ids =
                object : IdGenerator {
                    private val next = ArrayDeque(listOf("z", "m", "a"))

                    override fun newId() = next.removeFirst()
                }
            val sameTime = RoomOutbox(dao, clock, ids, scheduler)
            listOf("first", "second", "third").forEach { sameTime.enqueue(record, body(it), PrincipalId("P1")) }
            val client = ScriptedClient(emptyMap())
            engine(client).drain()
            assertEquals(listOf("first", "second", "third"), client.sent.map { it.first })
        }

    @Test
    fun permanentFailureFailsLaterItemsOfTheSameBinding() =
        runTest {
            val binding = Binding("consent-1", emptyList())
            enqueue("upload", principal = null, binding = binding)
            enqueue("record", principal = null, binding = binding)
            enqueue("other", principal = null, binding = Binding("consent-2", emptyList()))
            outbox.bind("consent-1", PrincipalId("P1"))
            outbox.bind("consent-2", PrincipalId("P1"))
            val client = ScriptedClient(mapOf("upload" to CmsResult.Failure(CmsError.Forbidden)))
            engine(client).drain()
            assertEquals(listOf("upload", "other"), client.sent.map { it.first })
            assertEquals(2, dao.rows.values.count { it.state == OutboxState.FAILED })
        }

    @Test
    fun anExceptionFailsThatItemOnly() =
        runTest {
            enqueue("bad")
            enqueue("good")
            val client =
                object : CmsFunctionClient {
                    val sent = mutableListOf<String>()

                    override suspend fun call(
                        function: CmsFunction,
                        body: JsonElement,
                        idempotencyKey: String?,
                    ): CmsResult<JsonElement> {
                        val n = body.jsonObject["n"]!!.jsonPrimitive.content
                        if (n == "bad") error("boom")
                        sent += n
                        return CmsResult.Success(JsonNull)
                    }
                }
            assertEquals(DrainResult.DONE, engine(client).drain())
            assertEquals(listOf("good"), client.sent)
            assertEquals(1, dao.rows.values.count { it.state == OutboxState.FAILED && it.errorKey == "other" })
        }

    @Test
    fun principalModeSendsOnlyTheSignedInPrincipalsItems() =
        runTest {
            enqueue("a1", "P1")
            enqueue("b1", "P2")
            val client = ScriptedClient(emptyMap())
            assertEquals(DrainResult.DONE, engine(client) { "P2" }.drain())
            assertEquals(listOf("b1"), client.sent.map { it.first })

            engine(client) { null }.drain()
            assertEquals(1, client.sent.size)
            engine(client) { "P1" }.drain()
            assertEquals(listOf("b1", "a1"), client.sent.map { it.first })
        }

    @Test
    fun erasureDiscardsUnsentAndBlanksSentItems() =
        runTest {
            val sent = enqueue("a", binding = Binding("reg-42", emptyList()))
            outbox.bind("reg-42", PrincipalId("P1"))
            engine(ScriptedClient(emptyMap())).drain()
            val unsent = enqueue("b")
            outbox.clearPrincipal(PrincipalId("P1"))
            assertEquals(OutboxStatus.Discarded, outbox.observe(unsent).first())
            assertEquals(OutboxStatus.Synced, outbox.observe(sent).first())
            assertTrue(dao.rows.values.all { it.body == "{}" && it.principal == null && it.bindingKey == null })
        }

    @Test
    fun anErasureDuringASyncIsNotUndone() =
        runTest {
            val first = enqueue("a")
            val second = enqueue("b")
            val client =
                object : CmsFunctionClient {
                    val sent = mutableListOf<String>()

                    override suspend fun call(
                        function: CmsFunction,
                        body: JsonElement,
                        idempotencyKey: String?,
                    ): CmsResult<JsonElement> {
                        sent += body.jsonObject["n"]!!.jsonPrimitive.content
                        // The patient is erased while their first item is on the wire.
                        outbox.clearPrincipal(PrincipalId("P1"))
                        return CmsResult.Success(JsonNull)
                    }
                }

            engine(client).drain()

            assertEquals(listOf("a"), client.sent)
            assertEquals(OutboxStatus.Discarded, outbox.observe(first).first())
            assertEquals(OutboxStatus.Discarded, outbox.observe(second).first())
            assertTrue(dao.rows.values.all { it.body == "{}" && it.principal == null })
            assertTrue(events.emitted.none { it is CmsEvent.OutboxItemSynced })
        }

    @Test
    fun aServerThatKeepsFailingEndsTheRetries() =
        runTest {
            val id = enqueue("a")
            val engine = engine(ScriptedClient(mapOf("a" to CmsResult.Failure(CmsError.Server(503)))))

            repeat(19) { engine.drain() }
            assertEquals(OutboxState.PENDING, dao.rows.getValue(id).state)
            engine.drain()

            assertEquals(OutboxState.FAILED, dao.rows.getValue(id).state)
        }

    @Test
    fun beingOfflineNeverGivesUpEvenOnAnOldItem() =
        runTest {
            val id = enqueue("a")
            val engine = engine(ScriptedClient(mapOf("a" to CmsResult.Failure(CmsError.Network(null)))))

            repeat(25) { engine.drain() }
            clock.now += 60L * 24 * 60 * 60 * 1000
            engine.drain()

            assertEquals(OutboxState.PENDING, dao.rows.getValue(id).state)
        }

    @Test
    fun onlyServerErrorsCountTowardsTheCap() =
        runTest {
            val id = enqueue("a")
            val answers = mutableMapOf<String, CmsResult<JsonElement>>("a" to CmsResult.Failure(CmsError.Network(null)))
            val engine = engine(ScriptedClient(answers))
            repeat(25) { engine.drain() }

            answers["a"] = CmsResult.Failure(CmsError.Server(503))
            engine.drain()

            assertEquals(OutboxState.PENDING, dao.rows.getValue(id).state)
            assertEquals(1, dao.rows.getValue(id).attempts)
        }

    @Test
    fun failedItemsCanBeRetriedWithAFreshCount() =
        runTest {
            val id = enqueue("a")
            val answers = mutableMapOf<String, CmsResult<JsonElement>>("a" to CmsResult.Failure(CmsError.Server(503)))
            val engine = engine(ScriptedClient(answers))
            repeat(20) { engine.drain() }
            assertEquals(OutboxState.FAILED, dao.rows.getValue(id).state)

            assertEquals(1, engine.retryFailed())
            assertEquals(0, dao.rows.getValue(id).attempts)
            answers.clear()
            engine.drain()

            assertEquals(OutboxState.SYNCED, dao.rows.getValue(id).state)
        }

    @Test
    fun beforeAnErasureThatPatientsQueueIsSentUpToTheirLastWithdrawal() =
        runTest {
            enqueue("record", principal = "P1")
            val withdraw = enqueue("withdraw", principal = "P1")
            enqueue("later", principal = "P1")
            enqueue("other", principal = "P2")
            val client = ScriptedClient(emptyMap())

            val waiting = engine(client).sendWithdrawals("P1", isWithdraw)

            assertNull(waiting)
            // The consent goes before the withdrawal of it; nothing after it, nor another patient's.
            assertEquals(listOf("record", "withdraw"), client.sent.map { it.first })
            assertEquals(OutboxState.SYNCED, dao.rows.getValue(withdraw).state)
        }

    @Test
    fun aWithdrawalThatMustWaitIsReported() =
        runTest {
            enqueue("record", principal = "P1")
            enqueue("withdraw", principal = "P1")
            val client = ScriptedClient(mapOf("record" to CmsResult.Failure(CmsError.Network(null))))

            val waiting = engine(client).sendWithdrawals("P1", isWithdraw)

            assertTrue(waiting is CmsError.Network)
            assertEquals(listOf("record"), client.sent.map { it.first })
        }

    private val isWithdraw: (CmsFunction, JsonObject) -> Boolean = { _, body ->
        body["n"]?.jsonPrimitive?.content == "withdraw"
    }

    @Test
    fun aCleanDrainClearsTheLastError() =
        runTest {
            enqueue("a")
            val answers = mutableMapOf<String, CmsResult<JsonElement>>("a" to CmsResult.Failure(CmsError.Network(null)))
            val engine = engine(ScriptedClient(answers))

            engine.drain()
            assertTrue(engine.status.value.lastError is CmsError.Network)

            answers.clear()
            engine.drain()
            assertNull(engine.status.value.lastError)
            assertTrue(engine.status.value.lastSuccessMillis != null)
        }

    @Test
    fun syncedItemsArePrunedAfterQueueAge() =
        runTest {
            enqueue("a")
            engine(ScriptedClient(emptyMap())).drain()
            clock.now += 31L * 24 * 60 * 60 * 1000
            engine(ScriptedClient(emptyMap())).drain()
            assertTrue(dao.rows.isEmpty())
        }
}

class LocalStepTest {
    private val clock = FakeClock()
    private val dao = MemoryOutboxDao()
    private val events = RecordingEvents()
    private val outbox = RoomOutbox(dao, clock, SequentialIds(), RecordingScheduler())
    private val upload = CmsFunction.local("evidence", "upload")
    private val record = CmsFunction("consent", "consents", "record_consent")
    private val order = mutableListOf<String>()

    private val client =
        object : CmsFunctionClient {
            override suspend fun call(
                function: CmsFunction,
                body: JsonElement,
                idempotencyKey: String?,
            ): CmsResult<JsonElement> {
                order += function.name
                return CmsResult.Success(JsonNull)
            }
        }

    private fun handler(result: CmsResult<JsonElement>) =
        object : OutboxHandler {
            override val function = upload

            override suspend fun handle(
                body: JsonObject,
                idempotencyKey: String,
            ): CmsResult<JsonElement> {
                order += "upload:${body["evidence_id"]?.jsonPrimitive?.content}:$idempotencyKey"
                return result
            }
        }

    private fun engine(handlers: Map<CmsFunction, OutboxHandler>) =
        SyncEngine(dao, client, events, clock, { ConfigResolver(DpdpIndia).resolve(emptyList()).config }) { handlers }

    private suspend fun queue(function: CmsFunction) {
        clock.now += 1
        outbox.enqueue(function, JsonObject(mapOf("evidence_id" to JsonPrimitive("e1"))), PrincipalId("P1"))
    }

    @Test
    fun localStepRunsOnDeviceBeforeTheConsentCall() =
        runTest {
            queue(upload)
            queue(record)
            engine(mapOf(upload to handler(CmsResult.Success(JsonNull)))).drain()
            assertEquals(listOf("upload:e1:id-1", "record_consent"), order)
        }

    @Test
    fun failedUploadHoldsTheConsentBehindIt() =
        runTest {
            queue(upload)
            queue(record)
            val offline = handler(CmsResult.Failure(CmsError.Network(null)))
            assertEquals(DrainResult.RETRY, engine(mapOf(upload to offline)).drain())
            assertEquals(listOf("upload:e1:id-1"), order)
        }

    @Test
    fun missingHandlerFailsTheStep() =
        runTest {
            queue(upload)
            engine(emptyMap()).drain()
            assertEquals(
                "module_unavailable",
                dao.rows.values
                    .single()
                    .errorKey,
            )
        }
}
