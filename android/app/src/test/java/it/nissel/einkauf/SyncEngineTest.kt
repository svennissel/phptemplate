package it.nissel.einkauf

import androidx.test.ext.junit.runners.AndroidJUnit4
import it.nissel.einkauf.data.ShoppingStore
import it.nissel.einkauf.sync.Api
import it.nissel.einkauf.sync.InvalidAccess
import it.nissel.einkauf.sync.OperationResult
import it.nissel.einkauf.sync.RequestRejected
import it.nissel.einkauf.sync.SyncEngine
import it.nissel.einkauf.sync.SyncRequest
import it.nissel.einkauf.sync.SyncResponse
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** FA-501, FA-502, NFA-05: Übertragung mit Verbindungsfehlern */
@RunWith(AndroidJUnit4::class)
class SyncEngineTest {
    private val server = MockWebServer()
    private val db = testDatabase()
    private val store = ShoppingStore(db)
    private lateinit var api: Api
    private lateinit var engine: SyncEngine

    @Before
    fun start() {
        server.start()
        api = Api(server.url("/"))
        engine = SyncEngine(store, api)
        runBlocking { store.signIn("zugang-anna", response(snapshot(milk()))) }
    }

    @After
    fun stop() {
        server.close()
        db.close()
    }

    private fun answer(response: SyncResponse) = answer(200, Api.json.encodeToString(response))
    private fun answer(code: Int, body: String) = server.enqueue(MockResponse(code, body = body))
    private fun sentRequest(): SyncRequest = Api.json.decodeFromString(server.takeRequest().body!!.utf8())

    @Test
    fun `Ohne Änderung wird nur der bekannte Stand gesendet`() = runBlocking {
        answer(response(null))
        assertTrue(engine.sync())
        val request = server.takeRequest()
        assertEquals("/api/v1/sync.php", request.url.encodedPath)
        assertEquals("zugang-anna", request.headers["X-Einkauf-Zugang"])
        assertEquals(SyncRequest("s", emptyList()), Api.json.decodeFromString<SyncRequest>(request.body!!.utf8()))
        assertEquals(listOf("1 Milch"), store.shown())
    }

    @Test
    fun `FA-1007 Die Kennung für Push geht mit dem Abgleich zum Server`() = runBlocking {
        assertTrue(store.setDevice("geraet-1234"))
        assertFalse(store.setDevice("geraet-1234"))
        answer(response(null))
        engine.sync()
        assertEquals("geraet-1234", server.takeRequest().headers["X-Einkauf-Geraet"])
        store.signOut()
        assertNull(store.device())
    }

    @Test
    fun `Verlorene Antwort führt zur Wiederholung mit derselben Kennung`() = runBlocking {
        store.addItem(LIST, "Brot")
        server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.ShutdownConnection).build())
        assertFalse(engine.sync())
        assertFalse(engine.online.value)
        val first = sentRequest()

        answer(response(snapshot(milk(), milk(uuid = "b").copy(name = "Brot")), OperationResult(first.operations[0].opId, "applied", "b")))
        assertTrue(engine.sync())
        assertTrue(engine.online.value)
        assertEquals(first.operations, sentRequest().operations)
        assertEquals(0, store.pendingCount.first())
        assertNull("Nach eigenen Änderungen immer den vollen Stand holen", first.knownState)
    }

    @Test
    fun `Fremde Antworten aus einem WLAN-Portal ändern nichts`() = runBlocking {
        store.addItem(LIST, "Brot")
        for ((code, body) in listOf(200 to "<html>Bitte anmelden</html>", 401 to "<html>", 302 to "", 500 to "{}", 200 to "{}")) {
            answer(code, body)
            assertFalse("$code $body", engine.sync())
        }
        assertEquals(1, store.pendingCount.first())
        assertFalse(store.isRevoked())
    }

    @Test
    fun `Ungültiger Zugang sperrt die App, ohne Änderungen zu verlieren`() = runBlocking {
        store.addItem(LIST, "Brot")
        answer(401, """{"error":"Nicht angemeldet"}""")
        assertFalse(engine.sync())
        assertTrue(store.session.first()!!.revoked)
        assertEquals(1, store.pendingCount.first())
        assertFalse("Danach wird nichts mehr gesendet", engine.sync())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `Viele Änderungen gehen in mehreren Paketen`() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val operations = Api.json.decodeFromString<SyncRequest>(request.body!!.utf8()).operations
                val results = operations.map { OperationResult(it.opId, "applied") }.toTypedArray()
                return MockResponse(body = Api.json.encodeToString(response(snapshot(milk()), *results)))
            }
        }
        repeat(250) { store.changeAmount(MILK, 1) }
        assertTrue(engine.sync())
        assertEquals(2, server.requestCount)
        assertEquals(0, store.pendingCount.first())
    }

    @Test
    fun `FA-303 Solange die App offen ist, wird ein Löschen nach der Frist von allein gesendet`() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val operations = Api.json.decodeFromString<SyncRequest>(request.body!!.utf8()).operations
                val results = operations.map { OperationResult(it.opId, "applied") }.toTypedArray()
                val snapshot = if (operations.isEmpty()) null else snapshot()
                return MockResponse(body = Api.json.encodeToString(response(snapshot, *results)))
            }
        }
        val loop = launch { engine.runWhileVisible() }
        store.delete(MILK)
        engine.request()
        delay(1000)
        assertEquals(1, store.pendingCount.first())
        withTimeout(3500) { store.pendingCount.first { it == 0 } }
        assertEquals(emptyList<String>(), store.shown())
        loop.cancel()
    }

    @Test
    fun `Abgewiesene Anfrage lässt die App laufen und behält die Änderungen`() = runBlocking {
        store.addItem(LIST, "Brot")
        answer(403, """{"error":"Gesperrt"}""")
        assertFalse(engine.sync())
        assertFalse(engine.online.value)
        assertEquals(1, store.pendingCount.first())
    }

    @Test
    fun `Abmelden wartet nicht auf einen hängenden Abgleich und verwirft dessen Antwort`() = runBlocking {
        server.enqueue(MockResponse.Builder().body(Api.json.encodeToString(response(snapshot(milk(9))))).headersDelay(1500, TimeUnit.MILLISECONDS).build())
        val sync = async(Dispatchers.Default) { engine.sync() }
        server.takeRequest()
        withTimeout(1000) { engine.signOut() }
        assertFalse(sync.await())
        assertNull(store.session.first())
        assertTrue(store.itemsNow().isEmpty())
    }

    @Test
    fun `FA-1006 Änderungen anderer erscheinen von allein`() = runBlocking {
        answer(response(null))
        answer(response(snapshot(milk(7)), state = "neu"))
        val loop = launch { engine.runWhileVisible() }
        withTimeout(7000) { store.items.first { it[LIST]!!.single().amount == 7 } }
        loop.cancel()
    }

    @Test
    fun `FA-101 Anmeldung prüft den Zugang`() {
        answer(401, """{"error":"Nicht angemeldet"}""")
        assertThrows(InvalidAccess::class.java) { runBlocking { engine.signIn("falscher-zugang") } }
        answer(503, "")
        assertThrows(IOException::class.java) { runBlocking { engine.signIn("neuer-zugang") } }
        runBlocking {
            assertEquals("zugang-anna", store.access())
            answer(response(snapshot()))
            engine.signIn("neuer-zugang")
            assertEquals("neuer-zugang", store.access())
            engine.signOut()
            assertFalse(engine.sync())
        }
    }

    @Test
    fun `FA-704 Meldungen des Servers kommen beim Benutzer an`() {
        answer(422, """{"error":"Man kann sich nicht selbst löschen."}""")
        val error = assertThrows(RequestRejected::class.java) { runBlocking { api.deleteUser("x", 1) } }
        assertEquals("Man kann sich nicht selbst löschen.", error.message)
    }
}
