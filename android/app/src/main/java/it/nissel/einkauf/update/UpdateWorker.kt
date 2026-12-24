package it.nissel.einkauf.update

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
import it.nissel.einkauf.app
import java.util.concurrent.TimeUnit

/** Lädt neue Fassungen etwa täglich über WLAN und installiert sie, solange die App nicht benutzt wird. */
class UpdateWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val app = applicationContext.app
        app.updater.check()
        if (!app.isVisible && app.updater.mayInstall()) app.updater.installOnce()
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(24, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("update", ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** Nach dem Verlassen der App. Die Pause verhindert ein Update, wenn man nur kurz wechselt. */
        fun installWhenHidden(context: Context) {
            if (context.app.updater.state.value !is UpdateState.Ready) return
            val request = OneTimeWorkRequestBuilder<UpdateWorker>().setInitialDelay(1, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniqueWork("install", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
