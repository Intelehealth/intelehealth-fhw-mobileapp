package org.intelehealth.cms.consent.internal

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import org.intelehealth.cms.consent.api.AgeCheck
import org.intelehealth.cms.consent.api.ConsentSynced
import org.intelehealth.cms.consent.api.ReconsentReason
import org.intelehealth.cms.core.Binding
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.EvidenceInfo
import org.intelehealth.cms.core.EvidencePort
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.jurisdiction.LanguageCode
import org.intelehealth.cms.jurisdiction.PreScreen
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.intelehealth.cms.testing.TestCoreDependencies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsentSyncTest {
    private val port = FakeEvidencePort()
    private val deps = TestCoreDependencies(DpdpIndia).apply { capabilities[EvidencePort::class] = port }
    private val store = SessionStore(deps.vault)
    private val module = DefaultConsentModule(deps, store)
    private val handler = RecordConsentHandler(deps, store, parent = false)

    /** Accepts and binds an adult consent; returns the queued record_consent body. */
    private suspend fun boundConsent(): JsonObject {
        val session = module.startAssistedSession(PreScreen(under18 = false), policy(), "uuid-1")
        session.selectLanguage(LanguageCode("en"))
        session.markNoticeRead()
        session.attachEvidence(port.add("clip-1"))
        session.setChoice(TREATMENT, granted = true)
        session.accept()
        session.checkAge(40)
        session.bindPatient("10045-6")
        return deps.outbox.items
            .single()
            .body
    }

    private fun response(
        field: String,
        id: String,
    ): CmsResult<JsonElement> = CmsResult.Success(JsonObject(mapOf(field to JsonPrimitive(id))))

    @Test
    fun sendsRecordConsentWithoutTheSdkFieldAndAnnouncesTheConsentId() =
        runTest {
            val body = boundConsent()
            deps.client.answer(ConsentSteps.RECORD_CONSENT, response("consent_id", "CN-1"))

            val result = handler.handle(body, idempotencyKey = "ticket-1")

            assertTrue(result is CmsResult.Success)
            val call = deps.client.calls.single()
            assertEquals(ConsentSteps.RECORD_CONSENT, call.function)
            assertEquals("ticket-1", call.idempotencyKey)
            assertFalse(ConsentSteps.SESSION_ID in (call.body as JsonObject))
            val event = deps.events.emitted.single() as ConsentSynced
            assertEquals("CN-1", event.consentId)
            assertEquals("10045-6", event.openmrsId)
            assertEquals("3", event.policyVersion)
            assertEquals(40, event.ageAtConsent)
            assertEquals("ADULT", event.routeId)
        }

    @Test
    fun aFailedCallAnnouncesNothingSoTheOutboxCanRetry() =
        runTest {
            val body = boundConsent()
            deps.client.answer(ConsentSteps.RECORD_CONSENT, CmsResult.Failure(CmsError.Network(null)))

            val result = handler.handle(body, idempotencyKey = "ticket-1")

            assertTrue((result as CmsResult.Failure).error.isRetryable)
            assertTrue(deps.events.emitted.isEmpty())
        }

    @Test
    fun withoutAnIdInTheResponseTheOutboxItemIdIsTheReference() =
        runTest {
            val body = boundConsent()

            handler.handle(body, idempotencyKey = "ticket-9")

            assertEquals("ticket-9", (deps.events.emitted.single() as ConsentSynced).consentId)
        }

    @Test
    fun confirmLinkedReleasesTheEvidenceAndForgetsTheSession() =
        runTest {
            val body = boundConsent()
            deps.client.answer(ConsentSteps.RECORD_CONSENT, response("id", "CN-2"))
            handler.handle(body, idempotencyKey = "ticket-1")

            val result = module.confirmLinked("CN-2")

            assertTrue(result is CmsResult.Success)
            assertEquals(listOf("clip-1"), port.linked)
            assertTrue(deps.vault.files.isEmpty())
            assertTrue(module.confirmLinked("CN-2") is CmsResult.Failure)
        }

    @Test
    fun aBoundButUnrecordedConsentCanBeDiscardedForExampleAfterAFailedUpload() =
        runTest {
            val body = boundConsent()

            val result = module.discardSession(body.sessionId())

            assertTrue(result is CmsResult.Success)
            assertTrue(deps.outbox.items.isEmpty())
            assertEquals(listOf("clip-1"), port.discarded)
        }

    @Test
    fun aSendThatWaitedForADiscardSendsNothing() =
        runTest {
            val body = boundConsent()
            module.discardSession(body.sessionId())

            val result = handler.handle(body, idempotencyKey = "ticket-1")

            assertTrue((result as CmsResult.Failure).error is CmsError.PolicyViolation)
            assertTrue(deps.client.calls.isEmpty())
            assertTrue(deps.events.emitted.isEmpty())
        }

    @Test
    fun anUnreadableSessionRecordStillSendsTheConsent() =
        runTest {
            val body = boundConsent()
            val record =
                deps.vault.files.keys
                    .single { it.startsWith("consent/sessions/") }
            deps.vault.files[record] = "not json".encodeToByteArray()

            val result = handler.handle(body, idempotencyKey = "ticket-1")

            assertTrue(result is CmsResult.Success)
            assertEquals(
                ConsentSteps.RECORD_CONSENT,
                deps.client.calls
                    .single()
                    .function,
            )
        }

    @Test
    fun aRecordedConsentCannotBeDiscarded() =
        runTest {
            val body = boundConsent()
            handler.handle(body, idempotencyKey = "ticket-1")

            val result = module.discardSession(body.sessionId())

            assertTrue((result as CmsResult.Failure).error is CmsError.PolicyViolation)
        }

    @Test
    fun aWitnessedGestureIsRecordedWithoutAnUpload() =
        runTest {
            val session = module.startAssistedSession(PreScreen(under18 = false), policy(), "uuid-1")
            session.selectLanguage(LanguageCode("en"))
            session.markNoticeRead()
            session.attachEvidence(port.add("gesture-1", EvidenceInfo.WITNESSED_GESTURE))
            session.setChoice(TREATMENT, granted = true)

            val receipt = session.accept()

            assertTrue(receipt is CmsResult.Success)
            assertTrue(port.queued.isEmpty())
            val item = deps.outbox.items.single()
            assertEquals(ConsentSteps.RECORD, item.function)
            // Recorded as what happened, with who saw it, not as a spoken affirmation.
            assertEquals("WITNESSED_GESTURE", item.body["consent_mechanism"]!!.jsonPrimitive.content)
            assertEquals(WITNESS, item.body["witness_name"]!!.jsonPrimitive.content)
        }

    @Test
    fun aRecordedClipKeepsTheRoutesMechanismAndHasNoWitness() =
        runTest {
            val body = boundConsent()

            assertEquals("VOICE_AFFIRMATION", body["consent_mechanism"]!!.jsonPrimitive.content)
            assertFalse("witness_name" in body)
        }

    @Test
    fun recordedButUnlinkedConsentsCanBeListedAgainAfterTheEventWasMissed() =
        runTest {
            val body = boundConsent()
            deps.client.answer(ConsentSteps.RECORD_CONSENT, response("consent_id", "CN-3"))
            handler.handle(body, idempotencyKey = "ticket-1")

            val unlinked = module.unlinkedConsents().single()

            assertEquals("CN-3", unlinked.consentId)
            assertEquals("10045-6", unlinked.openmrsId)
            module.confirmLinked("CN-3")
            assertTrue(module.unlinkedConsents().isEmpty())
        }

    @Test
    fun erasureDeletesThePatientsSessionsAndEvidence() =
        runTest {
            boundConsent()

            module.onPrincipalErased(PrincipalId("10045-6"))

            assertTrue(deps.vault.files.isEmpty())
            assertEquals(listOf("clip-1"), port.discarded)
        }

    @Test
    fun startUpCleanUpRemovesOnlyWhatAnInterruptedConsentLeft() =
        runTest {
            val session = module.startAssistedSession(PreScreen(under18 = false), policy(), "uuid-1")
            session.selectLanguage(LanguageCode("en"))
            session.markNoticeRead()
            session.attachEvidence(port.add("clip-1"))
            session.setChoice(TREATMENT, granted = true)
            session.accept()
            port.add("clip-left-over")
            val lost = SessionRecord.bindingKey("lost")
            val orphan = Binding(lost, emptyList())
            deps.outbox.enqueue(ConsentSteps.RECORD_CONSENT, JsonObject(emptyMap()), principal = null, binding = orphan)

            module.cleanUp()

            assertEquals(listOf("clip-left-over"), port.discarded)
            assertTrue(deps.outbox.items.none { it.binding?.key == lost })
            assertTrue(deps.outbox.items.any { it.binding?.key == SessionRecord.bindingKey(session.id) })
        }

    @Test
    fun theModuleChecksAgeBySessionIdAfterTheScreenHasClosed() =
        runTest {
            val session = module.startAssistedSession(PreScreen(under18 = false), policy(), "uuid-1")
            session.selectLanguage(LanguageCode("en"))
            session.markNoticeRead()
            session.attachEvidence(port.add("clip-1"))
            session.setChoice(TREATMENT, granted = true)
            session.accept()

            assertEquals(AgeCheck.Ok, (module.checkAge(session.id, 35) as CmsResult.Success).value)
            assertEquals(35, store.get(session.id)?.ageAtConsent)
            assertTrue((module.checkAge(session.id, 15) as CmsResult.Success).value is AgeCheck.Mismatch)
            assertTrue(deps.outbox.items.isEmpty())
            assertNull(store.get(session.id))
        }

    @Test
    fun bindingRefusesAnInvalidOpenmrsId() =
        runTest {
            assertTrue(module.bindPatient("any-session", "10045/6") is CmsResult.Failure)
        }

    @Test
    fun aBoundSessionCanBeBoundAgainOnlyToTheSamePatient() =
        runTest {
            boundConsent()
            val sessionId = store.all().single().sessionId

            val other = module.bindPatient(sessionId, "20077-1")

            assertTrue((other as CmsResult.Failure).error is CmsError.PolicyViolation)
            assertEquals("10045-6", store.get(sessionId)?.openmrsId)
            assertTrue(module.bindPatient(sessionId, "10045-6") is CmsResult.Success)
        }

    @Test
    fun reconsentWhenThePolicyChangesOrAMinorTurns18() {
        assertEquals(ReconsentReason.POLICY_CHANGED, module.reconsentNeeded("3", "4", ageAtConsent = 30, ageNow = 31))
        assertEquals(ReconsentReason.REACHED_MAJORITY, module.reconsentNeeded("3", "3", ageAtConsent = 16, ageNow = 18))
        assertNull(module.reconsentNeeded("3", "3", ageAtConsent = 16, ageNow = 17))
        assertNull(module.reconsentNeeded("3", "3", ageAtConsent = 30, ageNow = 31))
    }
}

private fun JsonObject.sessionId(): String = (getValue(ConsentSteps.SESSION_ID) as JsonPrimitive).content
