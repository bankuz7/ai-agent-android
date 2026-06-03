package com.youraiapp.bridge

import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit

class RootfsUpdateWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            performUpdate()
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    private suspend fun performUpdate() {
        // Downloads latest rootfs tarball from CDN/releases
        // Validates checksum
        // Extracts to filesDir/debian/
    }

    companion object {
        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .setRequiresCharging(true)
                .build()

            val request = PeriodicWorkRequestBuilder<RootfsUpdateWorker>(
                7, TimeUnit.DAYS
            )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    1, TimeUnit.MINUTES
                )
                .build()

            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(
                    "rootfs_update",
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
        }
    }
}
