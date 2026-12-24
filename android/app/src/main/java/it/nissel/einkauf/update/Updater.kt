package it.nissel.einkauf.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import androidx.core.content.edit
import it.nissel.einkauf.BuildConfig
import it.nissel.einkauf.sync.Api
import it.nissel.einkauf.sync.Release
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface UpdateState {
    data object Current : UpdateState
    data object Checking : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release) : UpdateState
    data class Ready(val release: Release, val file: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Aktualisiert die App vom eigenen Server. Android installiert nur Dateien mit derselben Signatur;
 * die Prüfsumme erkennt zusätzlich unvollständige Downloads.
 */
class Updater(private val context: Context, private val api: Api, private val installedVersion: Int = BuildConfig.VERSION_CODE) {
    private val mutex = Mutex()
    private val directory = File(context.filesDir, "update")

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Current)
    val state: StateFlow<UpdateState> = _state

    /** Sucht nach einer neuen Fassung und lädt sie über WLAN gleich herunter, mit [force] auch über Mobilfunk. */
    suspend fun check(force: Boolean = false) = mutex.withLock {
        val before = _state.value
        if (before !is UpdateState.Ready) _state.value = UpdateState.Checking
        _state.value = try {
            val release = api.latestRelease()
            if (release.versionCode <= installedVersion) {
                withContext(Dispatchers.IO) { directory.deleteRecursively() }
                UpdateState.Current
            } else {
                val file = File(directory, "einkauf-${release.versionCode}.apk")
                if (isIntact(file, release)) {
                    UpdateState.Ready(release, file)
                } else if (force || isUnmetered()) {
                    _state.value = UpdateState.Downloading(release)
                    download(release, file)
                } else {
                    UpdateState.Available(release)
                }
            }
        } catch (_: IOException) {
            before as? UpdateState.Ready ?: if (force) UpdateState.Failed("Der Server ist nicht erreichbar.") else UpdateState.Current
        }
    }

    private suspend fun download(release: Release, file: File): UpdateState {
        withContext(Dispatchers.IO) {
            directory.deleteRecursively()
            directory.mkdirs()
        }
        val partial = File(directory, "download.teil")
        api.download(release.file, partial)
        if (!isIntact(partial, release) || !partial.renameTo(file)) throw IOException("Unvollständig")
        return UpdateState.Ready(release, file)
    }

    private suspend fun isIntact(file: File, release: Release): Boolean = withContext(Dispatchers.IO) {
        file.exists() && sha256(file).equals(release.sha256, ignoreCase = true)
    }

    private fun isUnmetered(): Boolean = !context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    /** Android verlangt einmalig die Erlaubnis, dass diese App Apps installieren darf. */
    fun mayInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * Installiert ohne Zutun, je Fassung aber nur einmal: Lehnt jemand ab oder fragt Google Play Protect nach, soll das nicht
     * nach jedem Verlassen der App von vorn beginnen. Danach bleibt der Knopf im Profil.
     */
    suspend fun installOnce() {
        val release = (_state.value as? UpdateState.Ready)?.release ?: return
        val preferences = context.getSharedPreferences("update", Context.MODE_PRIVATE)
        if (preferences.getInt(TRIED, 0) == release.versionCode) return
        preferences.edit(commit = true) { putInt(TRIED, release.versionCode) }
        install()
    }

    /** Übergibt die geladene Fassung an Android. Bei Erfolg wird die App dabei beendet. */
    suspend fun install() = withContext(Dispatchers.IO) {
        val ready = _state.value as? UpdateState.Ready ?: return@withContext
        try {
            val installer = context.packageManager.packageInstaller
            installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
            val parameters = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(ready.file.length())
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                setInstallReason(PackageManager.INSTALL_REASON_USER)
            }
            installer.openSession(installer.createSession(parameters)).use { session ->
                session.openWrite("einkauf.apk", 0, ready.file.length()).use { target ->
                    ready.file.inputStream().use { it.copyTo(target) }
                    session.fsync(target)
                }
                // Veränderlich, weil Android das Ergebnis in den Intent einträgt. Der Empfänger ist fest vorgegeben.
                val result = PendingIntent.getBroadcast(
                    context,
                    0,
                    Intent(context, InstallReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                session.commit(result.intentSender)
            }
        } catch (_: IOException) {
            fail("Die Installation ist fehlgeschlagen.")
        }
    }

    fun fail(message: String) {
        _state.value = UpdateState.Failed(message)
    }

    companion object {
        private const val TRIED = "tried"

        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val length = input.read(buffer)
                    if (length < 0) break
                    digest.update(buffer, 0, length)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
