package org.intelehealth.cms.java.internal

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.java.CmsCallback
import org.intelehealth.cms.java.CmsDoneCallback
import org.intelehealth.cms.java.CmsListener
import org.intelehealth.cms.java.CmsTask

/**
 * Runs suspend calls and flows for Java callers; results come back on [deliver]. After [close],
 * calls fail at once with [CLOSED] and subscriptions report it to onError, so no caller waits
 * forever; calls still running at [close] are cancelled and get no callback.
 */
internal class JavaRunner(
    private val work: CoroutineDispatcher = Dispatchers.IO,
    private val deliver: CoroutineDispatcher = Dispatchers.Main,
) {
    private val scope = CoroutineScope(SupervisorJob() + work)

    // Separate from [scope], so a closed runner can still tell callers it is closed.
    private val notices = CoroutineScope(SupervisorJob() + deliver)

    @Volatile
    private var closed = false

    fun <T> call(
        callback: CmsCallback<T>,
        block: suspend () -> CmsResult<T>,
    ): CmsTask {
        if (closed) {
            notices.launch { callback.onResult(CmsResult.Failure(CLOSED)) }
            return CmsTask {}
        }
        val job =
            scope.launch {
                val result =
                    try {
                        block()
                    } catch (e: CancellationException) {
                        // Only CmsTask.cancel() or close() ends the call silently. A cancellation from
                        // inside the call (e.g. a timeout) still answers, or the Java caller waits forever.
                        if (isActive) CmsResult.Failure(CmsError.Other(0, null, e)) else throw e
                    } catch (
                        @Suppress("TooGenericExceptionCaught") e: Exception,
                    ) {
                        CmsResult.Failure(CmsError.Other(0, null, e))
                    }
                withContext(deliver) { callback.onResult(result) }
            }
        return CmsTask { job.cancel() }
    }

    /** For calls that return nothing, so Java callers never see kotlin.Unit. */
    fun done(
        callback: CmsDoneCallback,
        block: suspend () -> CmsResult<Unit>,
    ): CmsTask = call<Unit>({ callback.onDone((it as? CmsResult.Failure)?.error) }, block)

    /** A failing flow (e.g. a database error) goes to onError instead of crashing the app. */
    fun <T> collect(
        flow: Flow<T>,
        listener: CmsListener<T>,
    ): CmsTask {
        if (closed) {
            notices.launch { listener.onError(CLOSED) }
            return CmsTask {}
        }
        val job =
            scope.launch {
                flow
                    .catch { e ->
                        if (e is Exception) {
                            withContext(deliver) { listener.onError(CmsError.Other(0, null, e)) }
                        } else {
                            throw e
                        }
                    }.collect { withContext(deliver) { listener.onUpdate(it) } }
            }
        return CmsTask { job.cancel() }
    }

    fun close() {
        closed = true
        scope.cancel()
    }

    private companion object {
        val CLOSED = CmsError.PolicyViolation("CmsJava is closed")
    }
}
