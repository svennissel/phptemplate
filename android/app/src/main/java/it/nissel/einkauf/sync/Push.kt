package it.nissel.einkauf.sync

import android.annotation.SuppressLint
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import it.nissel.einkauf.BuildConfig
import it.nissel.einkauf.EinkaufApp
import it.nissel.einkauf.app
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Richtet Push ein, falls die App mit Zugang zu Firebase gebaut wurde. Muss vor dem Eintreffen der ersten Nachricht laufen. */
fun startPush(app: EinkaufApp) {
    if (BuildConfig.FIREBASE_PROJECT.isEmpty()) return
    val options = FirebaseOptions.Builder()
        .setProjectId(BuildConfig.FIREBASE_PROJECT)
        .setGcmSenderId(BuildConfig.FIREBASE_SENDER)
        .setApplicationId(BuildConfig.FIREBASE_APP)
        .setApiKey(BuildConfig.FIREBASE_KEY)
        .build()
    FirebaseApp.initializeApp(app, options)
    app.scope.launch {
        var registered = false
        app.store.session.map { session -> session?.takeIf { !it.revoked }?.access }.distinctUntilChanged().collect { access ->
            // Abgemeldet kennt Firebase das Gerät nicht mehr, der Server vergisst es beim nächsten Versuch.
            if (access != null) FirebaseMessaging.getInstance().register() else if (registered) FirebaseMessaging.getInstance().unregister()
            registered = access != null
        }
    }
}

/** Nachrichten enthalten nur den Hinweis, dass sich etwas geändert hat. */
@SuppressLint("MissingFirebaseInstanceTokenRefresh") // onRegistered ersetzt das veraltete onNewToken
class PushService : FirebaseMessagingService() {
    override fun onRegistered(installationId: String) {
        app.scope.launch {
            // Der Server erfährt die neue Kennung mit dem nächsten Abgleich.
            if (app.store.setDevice(installationId)) syncNow()
        }
    }

    override fun onMessageReceived(message: RemoteMessage) = syncNow()

    /** Es gab zu viele Nachrichten, während das Gerät nicht erreichbar war. */
    override fun onDeletedMessages() = syncNow()

    private fun syncNow() {
        if (app.isVisible) app.sync.request() else SyncWorker.enqueueNow(this)
    }
}
