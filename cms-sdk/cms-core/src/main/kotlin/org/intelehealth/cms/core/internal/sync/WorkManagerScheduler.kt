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
        // One unique job, never a growing chain. REPLACE drops a retry wait (a drain it interrupts
        // only resends with the same Idempotency-Key); KEEP leaves a queued or running drain alone,
        // and a running drain picks up items queued meanwhile (SyncEngine.drain).
        val policy = if (immediate) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        workManager.enqueueUniqueWork(ONE_TIME, policy, request)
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
    }
}

/** Drains the outbox. Runs in the host app's process, after Application.onCreate initialised the SDK. */
internal class CmsSyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val engine = IntelehealthCms.currentOrNull()?.syncEngine ?: return Result.retry()
        return when (engine.drain()) {
            DrainResult.DONE -> Result.success()
            DrainResult.RETRY -> Result.retry()
        }
    }
}
