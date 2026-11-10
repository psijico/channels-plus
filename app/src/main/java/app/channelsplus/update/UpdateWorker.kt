package app.channelsplus.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.channelsplus.ChannelsPlusApp
import java.util.concurrent.TimeUnit

/**
 * Checks for an update in the background, downloads and verifies it, and installs it when Android
 * allows that without asking. Otherwise the update waits under About until the viewer installs it.
 */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val updater = (applicationContext as ChannelsPlusApp).updater
        val check = updater.check()
        if (check !is UpdateCheck.Available) return Result.success()
        if (!updater.download(check.manifest)) return Result.retry()
        updater.install(check.manifest, interactive = false)
        return Result.success()
    }
}

object UpdateScheduler {
    private const val PERIODIC = "update-check"

    /** The first check runs right away, which covers a fresh install. */
    fun keepUpdated(context: Context) {
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(12, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
