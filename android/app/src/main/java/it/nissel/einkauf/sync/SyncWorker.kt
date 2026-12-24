package it.nissel.einkauf.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import it.nissel.einkauf.app
import it.nissel.einkauf.data.ShoppingStore
import it.nissel.einkauf.widget.updateWidgets
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/** Sendet offene Änderungen, wenn die App nicht mehr sichtbar ist, und hält Widgets aktuell. */
class SyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val app = applicationContext.app
        val done = app.sync.sync()
        updateWidgets(app)
        val open = app.store.pendingCount.first() > 0 && !app.store.isRevoked()
        return if (open && !done) Result.retry() else Result.success()
    }

    companion object {
        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(online)
                // Eine gerade begonnene Rückgängig-Frist abwarten.
                .setInitialDelay(ShoppingStore.UNDO_MILLIS + 500, TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("sync", ExistingWorkPolicy.REPLACE, request)
        }

        /** Nach einer Push-Nachricht: sofort. Eigener Name, damit wartende eigene Änderungen ihren Auftrag behalten. */
        fun enqueueNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(online)
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("push", ExistingWorkPolicy.REPLACE, request)
        }

        /** Alle 15 Minuten, häufiger erlaubt Android es nicht. Nur aktiv, solange es ein Widget gibt. */
        fun startPeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).setConstraints(online).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("widget", ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun stopPeriodic(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork("widget")
        }
    }
}
