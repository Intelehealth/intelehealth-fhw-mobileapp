package org.intelehealth.cms.consent.internal

import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.intelehealth.cms.consent.api.AgeCheck
import org.intelehealth.cms.consent.api.ConsentSession
import org.intelehealth.cms.consent.api.SessionState
import org.intelehealth.cms.core.ActivePolicy
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.EvidenceInfo
import org.intelehealth.cms.core.EvidencePort
import org.intelehealth.cms.core.Purpose
import org.intelehealth.cms.jurisdiction.ConsentDetail
import org.intelehealth.cms.jurisdiction.LanguageCode
import org.intelehealth.cms.jurisdiction.PreScreen
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.intelehealth.cms.testing.TestCoreDependencies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsentSessionTest {
    private val port = FakeEvidencePort()
    private val deps = TestCoreDependencies(DpdpIndia).apply { capabilities[EvidencePort::class] = port }
    private val module = DefaultConsentModule(deps)

    private fun adult(): ConsentSession = module.startAssistedSession(PreScreen(under18 = false), policy(), "uuid-1")

    private fun minor(): ConsentSession = module.startAssistedSession(PreScreen(under18 = true), policy(), "uuid-2")

    private suspend fun ConsentSession.readyToAccept(): ConsentSession {
        selectLanguage(LanguageCode("te"))
        markNoticeRead()
        attachEvidence(port.add("clip-1"))
        setChoice(TREATMENT, granted = true)
        return this
    }

    private fun ConsentSession.fillGuardian() {
        setDetail(ConsentDetail.NAME, "Lakshmi")
        setDetail(ConsentDetail.RELATIONSHIP, "Mother")
        setDetail(ConsentDetail.ID_PROOF_TYPE, "Voter ID")
        setDetail(ConsentDetail.ID_PROOF_LAST_DIGITS, "1234")
        setDetail(ConsentDetail.VERIFIED_BY, "ASHA Rani")
    }

    @Test
    fun routesFromThePreScreenAndStartsWithEveryPurposeOff() {
        val session = adult()

        assertEquals("ADULT", session.route.id)
        assertEquals(mapOf(TREATMENT to false, RESEARCH to false), session.choices)
        assertEquals(SessionState.COLLECTING, session.state)
    }

    @Test
    fun aConsentWithNothingGrantedIsNotRecorded() =
        runTest {
            val optional = Purpose(RESEARCH, "Research", null, required = false, dataPointId = null)
            val policy = ActivePolicy(policyId = "policy-1", version = "3", purposes = listOf(optional))
            val session = module.startAssistedSession(PreScreen(under18 = false), policy, "uuid-1")
            session.selectLanguage(LanguageCode("te"))
            session.markNoticeRead()
            session.attachEvidence(port.add("clip-1"))
            session.setChoice(RESEARCH, granted = false)

            assertTrue((session.accept() as CmsResult.Failure).error is CmsError.PolicyViolation)
            assertTrue(deps.outbox.items.isEmpty())
        }

    @Test
    fun aPolicyWithoutPurposesCannotBeAccepted() =
        runTest {
            val empty = ActivePolicy(policyId = "policy-1", version = "3", purposes = emptyList())
            val session = module.startAssistedSession(PreScreen(under18 = false), empty, "uuid-1")
            session.selectLanguage(LanguageCode("te"))
            session.markNoticeRead()
            session.attachEvidence(port.add("clip-1"))

            val result = session.accept()

            assertTrue((result as CmsResult.Failure).error is CmsError.PolicyViolation)
            assertTrue(deps.outbox.items.isEmpty())
        }

    @Test
    fun refusesWhenARequiredPurposeIsOffAndQueuesNothing() =
        runTest {
            val session = adult().readyToAccept()
            session.setChoice(TREATMENT, granted = false)

            val result = session.accept()

            assertTrue((result as CmsResult.Failure).error is CmsError.PolicyViolation)
            assertTrue(deps.outbox.items.isEmpty())
            assertEquals(SessionState.COLLECTING, session.state)
        }

    @Test
    fun recordingWaitsForTheNoticeAndANewLanguageMeansReadingItAgain() =
        runTest {
            val session = adult()
            session.selectLanguage(LanguageCode("te"))

            assertTrue(session.attachEvidence(port.add("clip-1")) is CmsResult.Failure)
            session.markNoticeRead()
            session.selectLanguage(LanguageCode("hi"))
            assertFalse(session.noticeRead)
        }

    @Test
    fun refusesALanguageTheConfigDoesNotAllow() {
        val result = adult().selectLanguage(LanguageCode("fr"))

        assertTrue((result as CmsResult.Failure).error is CmsError.Validation)
    }

    @Test
    fun adultConsentQueuesTheUploadThenRecordConsentParkedUnderOneBinding() =
        runTest {
            val receipt = (adult().readyToAccept().accept() as CmsResult.Success).value

            val (uploadId, uploadBinding) = port.queued.single()
            val item = deps.outbox.items.single()
            assertEquals("clip-1", uploadId)
            assertEquals(ConsentSteps.RECORD, item.function)
            assertEquals(uploadBinding?.key, item.binding?.key)
            assertEquals(listOf("user_id"), item.binding?.principalFields)
            assertTrue(item.isParked)
            assertEquals("consent-audio-2026-12-11-uuid-1-clip-1", receipt.evidenceKeys["clip-1"])

            val body = item.body
            assertEquals("VOICE_AFFIRMATION", body.text("consent_mechanism"))
            assertEquals("te", body.text("language_selected"))
            assertEquals("IN", body.text("jurisdiction"))
            assertEquals("3", body.text("policy_version"))
            assertEquals("PARTIAL", body.text("consent_status_general"))
            assertEquals(receipt.sessionId, body.text(ConsentSteps.SESSION_ID))
            val entries = body.getValue("data_point_consents").jsonArray.map { it.jsonObject }
            assertEquals(listOf(true, false), entries.map { it.getValue("consent_granted").jsonPrimitive.boolean })
            assertEquals("Use my data for my treatment", entries[0].text("purpose_agreed_to"))
        }

    @Test
    fun minorConsentRecordsTheParentFirstWithProofButNoFullId() =
        runTest {
            val session = minor()
            session.fillGuardian()
            session.readyToAccept().accept()

            val (parent, child) = deps.outbox.items
            assertEquals(ConsentSteps.RECORD_PARENT, parent.function)
            assertEquals(ConsentSteps.RECORD, child.function)
            assertEquals(listOf("child_principal_id"), parent.binding?.principalFields)
            assertEquals("Lakshmi", parent.body.text("guardian_principal_id"))
            assertEquals("ASHA Rani", parent.body.text("provider_name"))
            assertEquals("KYC_PROVIDER", parent.body.text("verification_mechanism"))
            val proof = parent.body.getValue("proof_metadata").jsonObject
            assertEquals("1234", proof.text("id_proof_last_digits"))
            assertEquals("consent-audio-2026-12-11-uuid-2-clip-1", proof.text("audio_object_key"))
            assertNull(proof["name"])
            assertEquals("PARENT_VOICE_AFFIRMATION", child.body.text("consent_mechanism"))
        }

    @Test
    fun storesOnlyTheLastFourCharactersOfAnId() {
        val result = minor().setDetail(ConsentDetail.ID_PROOF_LAST_DIGITS, "123456789012")

        assertTrue((result as CmsResult.Failure).error is CmsError.Validation)
    }

    @Test
    fun guardianRoutesNeedTheirDetailsBeforeAccepting() =
        runTest {
            val result = minor().readyToAccept().accept()

            assertTrue((result as CmsResult.Failure).error is CmsError.Validation)
        }

    @Test
    fun noValidConsentRouteCannotAccept() =
        runTest {
            val session =
                module.startAssistedSession(
                    PreScreen(
                        under18 = false,
                        needsSupport = true,
                        canDecideWithSupport = false,
                        hasLawfulGuardian = false,
                    ),
                    policy(),
                    "uuid-3",
                )

            assertFalse(session.route.canConsent)
            assertTrue(session.readyToAccept().accept() is CmsResult.Failure)
        }

    @Test
    fun onlyALawfulAuthorityCanHaveIssuedTheGuardianshipOrder() {
        val guardian =
            PreScreen(under18 = false, needsSupport = true, canDecideWithSupport = false, hasLawfulGuardian = true)
        val session = module.startAssistedSession(guardian, policy(), "uuid-4")

        assertEquals(
            listOf("COURT", "RPWD_DESIGNATED_AUTHORITY", "LOCAL_LEVEL_COMMITTEE"),
            session.detailOptions(ConsentDetail.ORDER_ISSUING_BODY),
        )
        assertTrue(session.detailOptions(ConsentDetail.NAME).isEmpty())
        assertTrue(session.setDetail(ConsentDetail.ORDER_ISSUING_BODY, "Village panchayat") is CmsResult.Failure)
        assertTrue(session.setDetail(ConsentDetail.ORDER_ISSUING_BODY, "COURT") is CmsResult.Success)
    }

    @Test
    fun bindingFillsTheOpenmrsIdIntoEveryParkedRecord() =
        runTest {
            val session = minor()
            session.fillGuardian()
            session.readyToAccept().accept()

            assertEquals(2, (session.bindPatient("10045-6") as CmsResult.Success).value)
            assertEquals(SessionState.BOUND, session.state)
            assertEquals(
                "10045-6",
                deps.outbox.items[0]
                    .body
                    .text("child_principal_id"),
            )
            assertEquals(
                "10045-6",
                deps.outbox.items[1]
                    .body
                    .text("user_id"),
            )
            // Bound but not yet recorded by the CMS: it can still be discarded.
            assertTrue(session.discard() is CmsResult.Success)
        }

    @Test
    fun anAgeMismatchDiscardsTheAcceptedSession() =
        runTest {
            val session = adult().readyToAccept()
            session.accept()

            val check = session.checkAge(12)

            assertTrue(check is AgeCheck.Mismatch)
            assertTrue(deps.outbox.items.isEmpty())
            assertEquals(listOf("clip-1"), port.discarded)
            assertEquals(SessionState.DISCARDED, session.state)
            assertTrue(deps.vault.files.isEmpty())
        }

    @Test
    fun anAgeMismatchAfterBindingDiscardsTheUnsentConsent() =
        runTest {
            val session = adult().readyToAccept()
            session.accept()
            session.bindPatient("10045-6")

            val check = session.checkAge(12)

            assertTrue((check as AgeCheck.Mismatch).discarded)
            assertTrue(deps.outbox.items.isEmpty())
            assertEquals(SessionState.DISCARDED, session.state)
        }

    @Test
    fun anAgeMismatchOnARecordedConsentSaysItWasNotDiscarded() =
        runTest {
            val session = adult().readyToAccept()
            session.accept()
            session.bindPatient("10045-6")
            SessionStore(deps.vault).update(session.id) { it.consentId = "CN-1" }

            val check = session.checkAge(12)

            assertFalse((check as AgeCheck.Mismatch).discarded)
            assertEquals(SessionState.BOUND, session.state)
            assertTrue(session.discard() is CmsResult.Failure)
        }

    @Test
    fun aMatchingAgeIsKeptForTheConsentSyncedEvent() =
        runTest {
            val session = adult().readyToAccept()
            session.accept()

            assertEquals(AgeCheck.Ok, session.checkAge(30))
            assertEquals(30, SessionStore(deps.vault).get(session.id)?.ageAtConsent)
        }

    @Test
    fun discardingBeforeAcceptDeletesTheAttachedEvidence() =
        runTest {
            val session = adult().readyToAccept()

            session.discard()

            assertEquals(listOf("clip-1"), port.discarded)
            assertTrue(session.choices.values.none { it })
        }

    @Test
    fun aNewClipReplacesAndDeletesTheEarlierOne() =
        runTest {
            val session = adult().readyToAccept()

            session.attachEvidence(port.add("clip-2"))

            assertEquals(listOf("clip-1"), port.discarded)
        }

    @Test
    fun orderPhotoIsOnlyTakenOnTheLawfulGuardianRoute() =
        runTest {
            val session = adult()

            val result = session.attachOrderPhoto(port.add("photo-1", EvidenceInfo.ORDER_PHOTO))

            assertTrue((result as CmsResult.Failure).error is CmsError.PolicyViolation)
        }

    @Test
    fun withoutTheEvidenceModuleAcceptIsUnavailable() =
        runTest {
            deps.capabilities.clear()
            val session = adult()
            session.selectLanguage(LanguageCode("te"))
            session.markNoticeRead()

            val result = session.attachEvidence("clip-1")

            assertTrue((result as CmsResult.Failure).error is CmsError.ModuleUnavailable)
        }

    @Test
    fun twoTapsOnAcceptRecordOneConsent() =
        runTest {
            val session = adult().readyToAccept()

            val first = async { session.accept() }
            val second = async { session.accept() }

            assertTrue(first.await() is CmsResult.Success)
            assertTrue(second.await() is CmsResult.Failure)
            assertEquals(1, deps.outbox.items.size)
        }

    @Test
    fun aClearedOptionalDetailIsNotSent() {
        val session = minor()
        session.setDetail(ConsentDetail.MOBILE, "9876543210")

        session.setDetail(ConsentDetail.MOBILE, "  ")

        assertNull(session.details[ConsentDetail.MOBILE])
    }

    private fun JsonObject.text(key: String): String? = this[key]?.jsonPrimitive?.content
}
