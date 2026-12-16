package org.intelehealth.cms.core.internal.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.intelehealth.cms.core.IntelehealthCms
import org.intelehealth.cms.core.Scheduler
import java.util.concurrent.TimeUnit

private const val BACKOFF_SECONDS = 30L
private const val PERIODIC_HOURS = 1L

/** Default [Scheduler]: WorkManager, only when a network is available, with exponential backoff. */
internal class WorkManagerScheduler(
    context: Context,
) : Scheduler {
    private val workManager = WorkManager.getInstance(context.applicationContext)
    private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    override fun scheduleSync(immediate: Boolean) {
        val request =
            OneTimeWorkRequestBuilder<CmsSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                .build()
        if (!immediate) {
            workManager.enqueueUniqueWork(ONE_TIME, ExistingWorkPolicy.KEEP, request)
            return
        }
        // "Now" replaces a drain waiting out its backoff, but never one that is running: cancelling it
        // mid-send would send the item again, and server idempotency is still open (ADR 0006). While
        // one runs, a single follow-up drain is queued after it, so an item queued after its last read
        // still goes at once; at most one waits, so the chain never grows.
        val infos = workManager.getWorkInfosForUniqueWork(ONE_TIME)
        infos.addListener(
            {
                val current = runCatching { infos.get() }.getOrNull().orEmpty()
                val running = current.any { it.state == WorkInfo.State.RUNNING }
                val followUpQueued = current.any { it.state in WAITING }
                val policy =
                    when {
                        !running -> ExistingWorkPolicy.REPLACE
                        followUpQueued -> ExistingWorkPolicy.KEEP
                        else -> ExistingWorkPolicy.APPEND_OR_REPLACE
                    }
                workManager.enqueueUniqueWork(ONE_TIME, policy, request)
            },
            Runnable::run,
        )
    }

    /** Safety net: drain once an hour even if no write triggered a sync. */
    fun ensurePeriodic() {
        val request =
            PeriodicWorkRequestBuilder<CmsSyncWorker>(PERIODIC_HOURS, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
        workManager.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    override fun cancelSync() {
        workManager.cancelUniqueWork(ONE_TIME)
        workManager.cancelUniqueWork(PERIODIC)
    }

    private companion object {
        const val ONE_TIME = "org.intelehealth.cms.sync"
        const val PERIODIC = "org.intelehealth.cms.sync.periodic"
        val WAITING = setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED)
    }
}

/**
 * Drains the outbox. Runs in the host app's process, after Application.onCreate initialised the SDK.
 * If the app no longer starts the SDK (e.g. a build with it switched off), the work stops itself
 * instead of retrying forever; initialising the SDK schedules it again.
 */
internal class CmsSyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val engine = IntelehealthCms.currentOrNull()?.syncEngine
        if (engine == null) {
            WorkManagerScheduler(applicationContext).cancelSync()
            return Result.success()
        }
        return when (engine.drain()) {
            DrainResult.DONE -> Result.success()
            DrainResult.RETRY -> Result.retry()
        }
    }
}
