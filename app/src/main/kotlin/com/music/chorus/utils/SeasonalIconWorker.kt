package pushkar.chorus.music.utils

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import pushkar.chorus.music.constants.EnableDynamicIconKey
import pushkar.chorus.music.constants.EnableLucentIconKey
import timber.log.Timber
import java.util.concurrent.TimeUnit

class SeasonalIconWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            IconUtils.refreshSeasonalConfig(applicationContext)
            val prefs = try {
                applicationContext.dataStore.data.first()
            } catch (_: Exception) {
                null
            }
            val isDynamic = prefs?.get(EnableDynamicIconKey) ?: true
            val isLucent = prefs?.get(EnableLucentIconKey) ?: false
            IconUtils.syncSeasonalIconIfNeeded(
                context = applicationContext,
                isDynamic = isDynamic,
                isLegacy = false,
                isLucent = isLucent,
            )
            Result.success()
        } catch (e: Exception) {
            Timber.e(e, "SeasonalIconWorker failed (attempt=%d)", runAttemptCount)
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val WORK_NAME = "chorus_seasonal_icon_sync"
        private const val MAX_RETRY_ATTEMPTS = 3

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SeasonalIconWorker>(
                6,
                TimeUnit.HOURS,
                1,
                TimeUnit.HOURS,
            )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .addTag(WORK_NAME)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }
}
