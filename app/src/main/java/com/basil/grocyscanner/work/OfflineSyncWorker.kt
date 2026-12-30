package com.basil.grocyscanner.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.basil.grocyscanner.BasilApplication
import java.util.concurrent.TimeUnit

/**
 * Sends what was done offline (scans, stock changes, the shopping list, the plan) once there's
 * a network, even if Basil was closed in the meantime. While the server still can't take them
 * the work keeps retrying, with backoff; what it refuses is noted for Basil to say next time.
 */
class OfflineSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repository = (applicationContext as? BasilApplication)?.inventoryRepository ?: return Result.success()
        if (!repository.hasPendingChanges()) return Result.success()
        return repository.syncPendingChanges().fold(
            onSuccess = { Result.success() },
            onFailure = { if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure() },
        )
    }

    companion object {
        private const val WORK_NAME = "offline_sync"
        // What an older Basil queued under its old name: nothing runs it now
        private const val OLD_WORK_NAME = "shopping_tick_sync"
        private const val MAX_ATTEMPTS = 20

        /** Syncs what's queued when a network is there; one at a time, however often it's asked. */
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<OfflineSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            val work = WorkManager.getInstance(context)
            work.cancelUniqueWork(OLD_WORK_NAME)
            work.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
