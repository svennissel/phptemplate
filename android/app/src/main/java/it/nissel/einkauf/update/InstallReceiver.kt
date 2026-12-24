package it.nissel.einkauf.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.IntentCompat
import it.nissel.einkauf.R
import it.nissel.einkauf.app

/** Ergebnis einer Installation. Verlangt Android doch eine Bestätigung, wird sie gezeigt oder als Benachrichtigung angeboten. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmation = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) ?: return
                confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (context.app.isVisible) context.startActivity(confirmation) else notify(context, confirmation)
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> context.app.updater.fail("Die Installation ist fehlgeschlagen.")
        }
    }

    private fun notify(context: Context, confirmation: Intent) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.update_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(context, 1, confirmation, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            1,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Neue Fassung von Einkauf")
                .setContentText("Zum Installieren antippen")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }

    private companion object {
        const val CHANNEL = "update"
    }
}
