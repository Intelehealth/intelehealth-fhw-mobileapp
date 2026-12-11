package org.intelehealth.cms.java.internal

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.java.CmsCallback
import org.intelehealth.cms.java.CmsListener
import org.intelehealth.cms.java.CmsTask

/** Runs suspend calls and flows for Java callers; results come back on [deliver]. */
internal class JavaRunner(
    private val work: CoroutineDispatcher = Dispatchers.IO,
    private val deliver: CoroutineDispatcher = Dispatchers.Main,
) {
    private val scope = CoroutineScope(SupervisorJob() + work)

    fun <T> call(
        callback: CmsCallback<T>,
        block: suspend () -> CmsResult<T>,
    ): CmsTask {
        val job =
            scope.launch {
                val result =
                    try {
                        block()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (
                        @Suppress("TooGenericExceptionCaught") e: Exception,
                    ) {
                        CmsResult.Failure(CmsError.Other(0, null, e))
                    }
                withContext(deliver) { callback.onResult(result) }
            }
        return CmsTask { job.cancel() }
    }

    fun <T> collect(
        flow: Flow<T>,
        listener: CmsListener<T>,
    ): CmsTask {
        val job = scope.launch { flow.collect { withContext(deliver) { listener.onUpdate(it) } } }
        return CmsTask { job.cancel() }
    }

    fun close() {
        scope.cancel()
    }
}
