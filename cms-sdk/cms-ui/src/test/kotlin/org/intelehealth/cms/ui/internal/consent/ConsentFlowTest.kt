package org.intelehealth.cms.ui.internal.consent

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.intelehealth.cms.consent.api.SessionState
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.jurisdiction.ConsentDetail
import org.intelehealth.cms.jurisdiction.LanguageCode
import org.intelehealth.cms.ui.consent.ConsentFlowResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConsentFlowTest {
    private val services = FakeServices()

    private fun test(block: suspend TestScope.(ConsentFlow) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val flow = ConsentFlow(services, backgroundScope, "uuid-1")
            flow.start()
            block(flow)
        }

    private val ConsentFlow.step: Step get() = state.value.step
    private val session: FakeSession get() = services.sessions.last()

    private fun ConsentFlow.adultToRecord() {
        answer(Question.UNDER_18, false)
        answer(Question.NEEDS_SUPPORT, false)
        confirmPreScreen()
        chooseLanguage(LanguageCode("en"))
        noticeRead()
    }

    @Test
    fun loadsThePolicyThenAsksThePreScreen() =
        test { flow ->
            assertEquals(Step.PRE_SCREEN, flow.step)
            assertEquals(
                listOf(TREATMENT, RESEARCH),
                flow.state.value.purposes
                    .map { it.id },
            )
        }

    @Test
    fun aFailedPolicyLoadCanBeRetried() {
        services.policyResult = CmsResult.Failure(CmsError.Network(null))
        test { flow ->
            assertEquals(Step.LOAD_FAILED, flow.step)
            assertEquals("error:network", flow.state.value.message)

            services.policyResult = CmsResult.Success(policy())
            flow.start()
            assertEquals(Step.PRE_SCREEN, flow.step)
        }
    }

    @Test
    fun eachQuestionAppearsOnlyWhenTheAnswerBeforeItLeadsThere() {
        var answers = PreScreenAnswers()
        assertEquals(listOf(Question.UNDER_18), answers.questions)

        answers = answers.with(Question.UNDER_18, false).with(Question.NEEDS_SUPPORT, true)
        answers = answers.with(Question.CAN_DECIDE_WITH_SUPPORT, false)
        assertEquals(Question.entries.toList(), answers.questions)
        assertFalse(answers.isComplete)

        answers = answers.with(Question.UNDER_18, true)
        assertEquals(listOf(Question.UNDER_18), answers.questions)
        assertNull(answers.needsSupport)
        assertTrue(answers.isComplete)
    }

    @Test
    fun anAdultGoesFromNoticeStraightToRecording() =
        test { flow ->
            flow.adultToRecord()

            assertEquals(Step.RECORD, flow.step)
            assertEquals(
                "ADULT",
                flow.state.value.route
                    ?.id,
            )
            assertEquals("Notice", flow.state.value.notice)
            assertEquals("Script A", flow.state.value.script)
            assertTrue(session.noticeRead)
        }

    @Test
    fun withoutNoticeTextTheNoticeCannotBeMarkedRead() =
        test { flow ->
            flow.answer(Question.UNDER_18, false)
            flow.answer(Question.NEEDS_SUPPORT, false)
            flow.confirmPreScreen()
            flow.chooseLanguage(LanguageCode("hi"))

            flow.noticeRead()

            assertEquals(Step.NOTICE, flow.step)
            assertFalse(session.noticeRead)
        }

    @Test
    fun aMinorRouteAsksForTheGuardianDetailsAndChecksEachOne() =
        test { flow ->
            flow.answer(Question.UNDER_18, true)
            flow.confirmPreScreen()
            flow.chooseLanguage(LanguageCode("en"))
            flow.noticeRead()
            assertEquals(Step.DETAILS, flow.step)

            flow.confirmDetails()
            assertEquals(flow.state.value.requiredDetails - ConsentDetail.ORDER_PHOTO, flow.state.value.detailErrors)

            flow.state.value.detailFields
                .forEach { flow.editDetail(it, "x") }
            session.invalidDetail = ConsentDetail.MOBILE
            flow.confirmDetails()
            assertEquals(setOf(ConsentDetail.MOBILE), flow.state.value.detailErrors)

            session.invalidDetail = null
            flow.confirmDetails()
            assertEquals(Step.RECORD, flow.step)
            assertEquals("x", session.details[ConsentDetail.NAME])
        }

    @Test
    fun noValidConsentEndsTheFlowWithNothingKept() =
        test { flow ->
            flow.answer(Question.UNDER_18, false)
            flow.answer(Question.NEEDS_SUPPORT, true)
            flow.answer(Question.CAN_DECIDE_WITH_SUPPORT, false)
            flow.answer(Question.HAS_LAWFUL_GUARDIAN, false)
            flow.confirmPreScreen()

            assertEquals(Step.NO_VALID_CONSENT, flow.step)
            assertEquals(SessionState.DISCARDED, session.state)
            flow.closeNoValidConsent()
            assertSame(ConsentFlowResult.NoValidConsent, flow.state.value.result)
        }

    @Test
    fun theGuardianOrderIssuerIsOfferedAsAChoice() =
        test { flow ->
            services.detailOptions = mapOf(ConsentDetail.ORDER_ISSUING_BODY to listOf("COURT"))
            flow.answer(Question.UNDER_18, false)
            flow.answer(Question.NEEDS_SUPPORT, true)
            flow.answer(Question.CAN_DECIDE_WITH_SUPPORT, false)
            flow.answer(Question.HAS_LAWFUL_GUARDIAN, true)
            flow.confirmPreScreen()

            assertEquals(mapOf(ConsentDetail.ORDER_ISSUING_BODY to listOf("COURT")), flow.state.value.detailOptions)
        }

    @Test
    fun backOnNoValidConsentReportsNoValidConsent() =
        test { flow ->
            flow.answer(Question.UNDER_18, false)
            flow.answer(Question.NEEDS_SUPPORT, true)
            flow.answer(Question.CAN_DECIDE_WITH_SUPPORT, false)
            flow.answer(Question.HAS_LAWFUL_GUARDIAN, false)
            flow.confirmPreScreen()

            flow.back()

            assertSame(ConsentFlowResult.NoValidConsent, flow.state.value.result)
        }

    @Test
    fun aShortClipIsNotKeptAndAskedAgain() =
        test { flow ->
            flow.adultToRecord()
            services.nextClip = StoppedClip(ClipStatus.TOO_SHORT, 4_000, evidenceId = null)

            flow.startRecording()
            assertEquals(ClipStatus.RECORDING, flow.state.value.clip)
            flow.stopRecording()

            assertEquals(ClipStatus.TOO_SHORT, flow.state.value.clip)
            flow.useEvidence()
            assertNull(session.evidence)
            assertEquals(Step.RECORD, flow.step)
        }

    @Test
    fun aGoodClipIsAttachedAndLeadsToThePurposes() =
        test { flow ->
            flow.adultToRecord()
            flow.startRecording()
            services.recorder!!.elapsedMillis.value = 9_000
            assertEquals(9_000, flow.state.value.clipMillis)
            flow.stopRecording()

            flow.useEvidence()

            assertEquals("clip-1", session.evidence)
            assertEquals(Step.PURPOSES, flow.step)
        }

    @Test
    fun aWitnessedGestureReplacesTheClip() =
        test { flow ->
            flow.adultToRecord()

            flow.useEvidence(" Anita ")

            assertEquals("gesture-Anita", session.evidence)
            assertEquals(Step.PURPOSES, flow.step)
        }

    @Test
    fun acceptNeedsEveryRequiredPurposeAndReturnsTheSession() =
        test { flow ->
            flow.adultToRecord()
            flow.useEvidence("Anita")
            assertFalse(flow.state.value.canAccept)

            flow.setChoice(TREATMENT, true)
            assertTrue(flow.state.value.canAccept)
            flow.accept()

            val result = flow.state.value.result as ConsentFlowResult.Accepted
            assertEquals(session.id, result.sessionId)
            assertEquals("ADULT", result.routeId)
            assertEquals("3", result.policyVersion)
            flow.release()
            assertEquals(SessionState.ACCEPTED, session.state)
        }

    @Test
    fun decliningDiscardsTheSession() =
        test { flow ->
            flow.adultToRecord()
            flow.useEvidence("Anita")

            flow.decline()

            assertSame(ConsentFlowResult.Refused, flow.state.value.result)
            assertEquals(SessionState.DISCARDED, session.state)
        }

    @Test
    fun leavingMidwayDiscardsTheSessionAndAnUnusedClip() =
        test { flow ->
            flow.adultToRecord()
            flow.startRecording()
            flow.stopRecording()

            flow.release()

            assertSame(ConsentFlowResult.Cancelled, flow.state.value.result)
            assertEquals(SessionState.DISCARDED, session.state)
            assertEquals(listOf("clip-1"), services.discardedEvidence)
        }

    @Test
    fun goingBackFromTheLanguageStepStartsANewRoute() =
        test { flow ->
            flow.answer(Question.UNDER_18, false)
            flow.answer(Question.NEEDS_SUPPORT, false)
            flow.confirmPreScreen()

            flow.back()

            assertEquals(Step.PRE_SCREEN, flow.step)
            assertEquals(SessionState.DISCARDED, session.state)
            flow.back()
            assertSame(ConsentFlowResult.Cancelled, flow.state.value.result)
        }
}
