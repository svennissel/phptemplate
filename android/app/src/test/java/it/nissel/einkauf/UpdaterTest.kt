package it.nissel.einkauf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import it.nissel.einkauf.sync.Api
import it.nissel.einkauf.sync.Release
import it.nissel.einkauf.update.UpdateState
import it.nissel.einkauf.update.Updater
import java.io.File
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.ByteString.Companion.encodeUtf8
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** FA-1101: Selbst-Update */
@RunWith(AndroidJUnit4::class)
class UpdaterTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val server = MockWebServer()
    private val apk = "neue Fassung"
    private val release = Release(2, "1.1", "app/einkauf-2.apk", apk.encodeUtf8().sha256().hex())
    private lateinit var updater: Updater

    @Before
    fun start() {
        server.start()
        updater = Updater(context, Api(server.url("/")), installedVersion = 1)
    }

    @After
    fun stop() = server.close()

    private fun answer(release: Release) = server.enqueue(MockResponse(body = Api.json.encodeToString(release)))

    @Test
    fun `Lädt eine neue Fassung einmal und hält sie bereit`() = runBlocking {
        answer(release)
        server.enqueue(MockResponse(body = apk))
        updater.check(force = true)
        val ready = updater.state.value as UpdateState.Ready
        assertEquals(apk, ready.file.readText())
        answer(release)
        updater.check(force = true)
        assertEquals("Kein zweiter Download", 3, server.requestCount)
        // Ohne Netz bleibt die geladene Fassung verfügbar.
        server.enqueue(MockResponse(500))
        updater.check()
        assertTrue(updater.state.value is UpdateState.Ready)
    }

    @Test
    fun `Von allein wird jede Fassung nur einmal installiert`() = runBlocking {
        answer(release)
        server.enqueue(MockResponse(body = apk))
        updater.check(force = true)
        val installer = context.packageManager.packageInstaller
        updater.installOnce()
        val first = installer.mySessions.map { it.sessionId }
        assertEquals(1, first.size)
        updater.installOnce()
        assertEquals("Kein zweiter Versuch", first, installer.mySessions.map { it.sessionId })
        updater.install()
        assertNotEquals("Der Knopf im Profil versucht es erneut", first, installer.mySessions.map { it.sessionId })
    }

    @Test
    fun `Beschädigter Download wird nicht angeboten`() = runBlocking {
        answer(release)
        server.enqueue(MockResponse(body = "abgebrochen"))
        updater.check(force = true)
        assertTrue(updater.state.value is UpdateState.Failed)
    }

    @Test
    fun `Dateien anderer Server werden nicht geladen`() = runBlocking {
        answer(release.copy(file = "https://boese.example/app.apk"))
        updater.check(force = true)
        assertTrue(updater.state.value is UpdateState.Failed)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `Aktuelle Fassung räumt alte Downloads auf`() = runBlocking {
        val old = File(context.filesDir, "update/einkauf-1.apk").apply {
            parentFile!!.mkdirs()
            writeText("alt")
        }
        answer(release.copy(versionCode = 1))
        updater.check()
        assertEquals(UpdateState.Current, updater.state.value)
        assertFalse(old.exists())
    }
}
