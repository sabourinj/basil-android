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
 * Sends shopping list ticks made offline once there's a network, even if Basil was closed
 * in the meantime. Ticks the server still can't take keep the work retrying, with backoff.
 */
class ShoppingSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repository = (applicationContext as? BasilApplication)?.inventoryRepository ?: return Result.success()
        if (!repository.hasPendingShoppingTicks()) return Result.success()
        return repository.syncPendingShoppingTicks().fold(
            onSuccess = { Result.success() },
            onFailure = { if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure() },
        )
    }

    companion object {
        private const val WORK_NAME = "shopping_tick_sync"
        private const val MAX_ATTEMPTS = 20

        /** Syncs queued ticks when a network is there; one at a time, however often it's asked. */
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<ShoppingSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
