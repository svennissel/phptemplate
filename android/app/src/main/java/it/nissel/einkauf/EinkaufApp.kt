package it.nissel.einkauf

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.coroutineScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.room.Room
import it.nissel.einkauf.data.AppDatabase
import it.nissel.einkauf.data.ShoppingStore
import it.nissel.einkauf.sync.Api
import it.nissel.einkauf.sync.SyncEngine
import it.nissel.einkauf.sync.SyncWorker
import it.nissel.einkauf.sync.startPush
import it.nissel.einkauf.update.UpdateWorker
import it.nissel.einkauf.update.Updater
import it.nissel.einkauf.widget.keepWidgetsCurrent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrl

open class EinkaufApp : Application() {
    /** Für Arbeiten, die einen Wechsel des Bildschirms überdauern sollen, z. B. Änderungen speichern. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val api by lazy { Api(BuildConfig.SERVER.toHttpUrl()) }
    val store by lazy { ShoppingStore(Room.databaseBuilder(this, AppDatabase::class.java, "einkauf.db").build()) }
    val sync by lazy { SyncEngine(store, api) }
    val updater by lazy { Updater(this, api) }

    private val bundledPhotos by lazy { assets.list("").orEmpty().toSet() }

    /** Mitgelieferte Produktfotos brauchen kein Netz, neuere kommen vom Server. */
    fun productPhoto(photo: String): String =
        if (photo in bundledPhotos) "file:///android_asset/$photo" else api.productPhotoUrl(photo)

    val isVisible: Boolean
        get() = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    override fun onCreate() {
        super.onCreate()
        startPush(this)
        val lifecycle = ProcessLifecycleOwner.get().lifecycle
        lifecycle.coroutineScope.launch(Dispatchers.Default) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { sync.runWhileVisible() }
                launch { updater.check() }
            }
        }
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                scope.launch {
                    if (store.pendingCount.first() > 0) SyncWorker.enqueue(this@EinkaufApp)
                    UpdateWorker.installWhenHidden(this@EinkaufApp)
                }
            }
        })
        scope.launch {
            // Der erste Aufruf meldet auch das bereits vorhandene Netz.
            getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) = sync.request()
                },
            )
            UpdateWorker.schedule(this@EinkaufApp)
            keepWidgetsCurrent(this@EinkaufApp)
        }
    }
}

val Context.app: EinkaufApp get() = applicationContext as EinkaufApp
