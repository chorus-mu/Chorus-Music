package pushkar.chorus.music.utils

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import pushkar.chorus.music.constants.EnableDynamicIconKey
import java.util.concurrent.TimeUnit

class SeasonalIconWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        IconUtils.refreshSeasonalConfig(applicationContext)
        val isDynamic = try {
            applicationContext.dataStore.data.first()[EnableDynamicIconKey] ?: true
        } catch (_: Exception) {
            true
        }
        IconUtils.syncSeasonalIconIfNeeded(
            context = applicationContext,
            isDynamic = isDynamic,
            isLegacy = false,
        )
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "chorus_seasonal_icon_sync"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SeasonalIconWorker>(6, TimeUnit.HOURS)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
