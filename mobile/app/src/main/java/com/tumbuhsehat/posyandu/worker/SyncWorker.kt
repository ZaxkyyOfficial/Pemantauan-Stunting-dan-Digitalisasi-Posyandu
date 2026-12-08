package com.tumbuhsehat.posyandu.worker

import android.content.Context
import androidx.work.*
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.data.repository.SyncRepository
import java.util.concurrent.TimeUnit

class SyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    private val repository = SyncRepository()

    companion object {
        const val TAG = "SyncWorker"
        const val WORK_NAME_ONE_TIME = "sync_work_one_time"
        const val WORK_NAME_PERIODIC = "sync_work_periodic"

        const val KEY_PUSHED_COUNT = "key_pushed_count"
        const val KEY_PULLED_COUNT = "key_pulled_count"
        const val KEY_MESSAGE = "key_message"

        fun buildConstraints(): Constraints {
            return Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
        }

        fun enqueueOneTimeSync(context: Context): WorkRequest {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(buildConstraints())
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    15,
                    TimeUnit.SECONDS
                )
                .addTag(TAG)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME_ONE_TIME,
                ExistingWorkPolicy.REPLACE,
                request
            )
            return request
        }

        fun enqueuePeriodicSync(context: Context) {
            val periodicRequest = PeriodicWorkRequestBuilder<SyncWorker>(
                15, TimeUnit.MINUTES,
                5, TimeUnit.MINUTES
            )
                .setConstraints(buildConstraints())
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    30,
                    TimeUnit.SECONDS
                )
                .addTag(TAG)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME_PERIODIC,
                ExistingPeriodicWorkPolicy.KEEP,
                periodicRequest
            )
        }
    }

    override suspend fun doWork(): Result {
        if (runAttemptCount >= 3) {
            return Result.failure(
                workDataOf(KEY_MESSAGE to "Gagal setelah 3 kali percobaan. Cek koneksi server.")
            )
        }

        return try {
            val sessionManager = SessionManager(applicationContext)
            val posyanduId = sessionManager.posyanduId.coerceAtLeast(1)
            val kodePerangkat = "TAB-DRINGU-${posyanduId.toString().padStart(2, '0')}"
            val syncResult = repository.performTwoWaySync(
                kodePerangkat = kodePerangkat,
                authToken = sessionManager.token
            )

            if (syncResult.isSuccess) {
                val summary = syncResult.getOrThrow()
                val outputData = workDataOf(
                    KEY_PUSHED_COUNT to summary.pushedCount,
                    KEY_PULLED_COUNT to summary.pulledCount,
                    KEY_MESSAGE to summary.message
                )
                Result.success(outputData)
            } else {
                Result.retry()
            }
        } catch (e: Exception) {
            if (runAttemptCount < 3) {
                Result.retry()
            } else {
                Result.failure(workDataOf(KEY_MESSAGE to (e.message ?: "Kesalahan tak terduga")))
            }
        }
    }
}
