package app.channelsplus.publish

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.channelsplus.ChannelsPlusApp
import java.util.concurrent.TimeUnit

class PublishWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val published = (applicationContext as ChannelsPlusApp).publisher.publishAll()
        return if (published) Result.success() else Result.retry()
    }
}

object PublishScheduler {
    private const val NOW = "publish-now"
    private const val PERIODIC = "publish-periodic"
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Publishes shortly after the last of a burst of changes, such as picking several rows. */
    fun publishSoon(context: Context) {
        val request = OneTimeWorkRequestBuilder<PublishWorker>()
            .setInitialDelay(3, TimeUnit.SECONDS)
            .setConstraints(online)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
    }

    /** Keeps rows fresh. The first run happens right away, which covers a fresh install. */
    fun keepFresh(context: Context) {
        val request = PeriodicWorkRequestBuilder<PublishWorker>(6, TimeUnit.HOURS).setConstraints(online).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
