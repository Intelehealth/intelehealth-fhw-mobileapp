package org.intelehealth.cms.java.internal

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.java.CmsListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JavaRunnerTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val runner = JavaRunner(work = dispatcher, deliver = dispatcher)

    @Test
    fun aCallDeliversItsResult() =
        runTest(dispatcher) {
            var result: CmsResult<Int>? = null

            runner.call({ result = it }) { CmsResult.Success(42) }

            assertEquals(42, (result as CmsResult.Success).value)
        }

    @Test
    fun anExceptionBecomesAFailureInsteadOfACrash() =
        runTest(dispatcher) {
            var result: CmsResult<Int>? = null

            runner.call<Int>({ result = it }) { error("boom") }

            assertTrue((result as CmsResult.Failure).error is CmsError.Other)
        }

    @Test
    fun aCancellationFromInsideTheCallStillAnswers() =
        runTest(dispatcher) {
            var result: CmsResult<Int>? = null

            runner.call({ result = it }) { throw CancellationException("timed out inside the SDK") }

            assertTrue((result as CmsResult.Failure).error is CmsError.Other)
        }

    @Test
    fun aCancelledTaskGetsNoCallback() =
        runTest(dispatcher) {
            var result: CmsResult<Int>? = null

            val task = runner.call({ result = it }) { awaitCancellation() }
            task.cancel()

            assertNull(result)
        }

    @Test
    fun aCallThatReturnsNothingReportsOnlyItsError() =
        runTest(dispatcher) {
            val errors = mutableListOf<CmsError?>()

            runner.done({ errors += it }) { CmsResult.Success(Unit) }
            runner.done({ errors += it }) { CmsResult.Failure(CmsError.Network(null)) }

            assertEquals(null, errors[0])
            assertTrue(errors[1] is CmsError.Network)
        }

    @Test
    fun aListenerGetsEachUpdateUntilCancelled() =
        runTest(dispatcher) {
            val flow = MutableSharedFlow<String>()
            val seen = mutableListOf<String>()

            val task = runner.collect(flow) { seen += it }
            flow.emit("a")
            task.cancel()
            flow.emit("b")

            assertEquals(listOf("a"), seen)
        }

    @Test
    fun closeStopsEverything() =
        runTest(dispatcher) {
            val flow = MutableSharedFlow<String>()
            val seen = mutableListOf<String>()

            runner.collect(flow) { seen += it }
            runner.close()
            flow.emit("a")

            assertTrue(seen.isEmpty())
        }

    @Test
    fun aCallAfterCloseFailsInsteadOfWaitingForever() =
        runTest(dispatcher) {
            var result: CmsResult<Int>? = null
            runner.close()

            runner.call({ result = it }) { CmsResult.Success(42) }

            assertTrue((result as CmsResult.Failure).error is CmsError.PolicyViolation)
        }

    @Test
    fun aFailingStreamGoesToOnErrorInsteadOfCrashing() =
        runTest(dispatcher) {
            var failure: CmsError? = null
            val listener =
                object : CmsListener<String> {
                    override fun onUpdate(value: String) = Unit

                    override fun onError(error: CmsError) {
                        failure = error
                    }
                }

            runner.collect(flow<String> { throw IllegalStateException("boom") }, listener)

            assertTrue(failure is CmsError.Other)
        }
}
