package org.intelehealth.cms.java.internal

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult
import org.junit.Assert.assertEquals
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
}
