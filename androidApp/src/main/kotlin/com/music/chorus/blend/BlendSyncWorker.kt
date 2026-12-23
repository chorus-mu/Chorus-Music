package pushkar.chorus.music.blend

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import pushkar.chorus.music.db.MusicDatabase
import java.util.concurrent.TimeUnit

/**
 * Periodic background worker that silently pushes a fresh Taste Snapshot
 * and refreshes every active Blend playlist once every 12 hours.
 */
class BlendSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface BlendSyncEntryPoint {
        fun musicDatabase(): MusicDatabase
    }

    override suspend fun doWork(): Result = runCatching {
        val database = EntryPointAccessors
            .fromApplication(applicationContext, BlendSyncEntryPoint::class.java)
            .musicDatabase()
        BlendApi.syncAllStaleBlends(applicationContext, database, maxAgeMs = 12L * 60L * 60L * 1000L)
        Result.success()
    }.getOrElse {
        Result.retry()
    }

    companion object {
        private const val WORK_NAME = "chorus_blend_periodic_sync"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val req = PeriodicWorkRequestBuilder<BlendSyncWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req,
            )
        }
    }
}
