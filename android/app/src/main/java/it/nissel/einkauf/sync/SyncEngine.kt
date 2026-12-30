package it.nissel.einkauf.sync

import it.nissel.einkauf.data.PendingOperation
import it.nissel.einkauf.data.ShoppingStore
import java.io.IOException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Gleicht die lokalen Daten mit dem Server ab. Läuft nie doppelt. */
class SyncEngine(private val store: ShoppingStore, private val api: Api) {
    private val mutex = Mutex()
    private val trigger = Channel<Unit>(Channel.CONFLATED)

    private val _online = MutableStateFlow(true)
    val online: StateFlow<Boolean> = _online

    private val _rejected = MutableSharedFlow<Int>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Anzahl der Änderungen, die der Server nicht übernehmen konnte. */
    val rejected: SharedFlow<Int> = _rejected

    /** Stößt den nächsten Abgleich sofort an, z. B. nach einer Änderung oder wenn das Netz zurück ist. */
    fun request() {
        trigger.trySend(Unit)
    }

    /** Läuft, solange die App sichtbar ist: nach jeder Änderung sofort, sonst alle 5 Sekunden, bei Fehlern seltener. */
    suspend fun runWhileVisible() {
        var failures = 0
        while (true) {
            failures = if (sync()) 0 else failures + 1
            val pause = if (failures == 0) INTERVAL else (INTERVAL shl (failures - 1).coerceAtMost(3)).coerceAtMost(MAX_INTERVAL)
            // Kurz nach Ablauf der Rückgängig-Frist verschwindet der Eintrag und das Löschen wird gesendet.
            val nextDue = store.nextDueIn()?.plus(20) ?: pause
            withTimeoutOrNull(minOf(pause, nextDue)) { trigger.receive() }
        }
    }

    /** @return true, wenn der Server erreicht wurde und alles Fällige übertragen ist */
    suspend fun sync(): Boolean = mutex.withLock {
        try {
            var more = true
            while (more) {
                val due = store.dueOperations()
                val access = store.access()
                if (access == null || store.isRevoked()) return@withLock false
                val batch = due.take(BATCH)
                // Nach eigenen Änderungen immer den vollen Stand holen: Er ersetzt die vorläufige lokale Anwendung.
                val knownState = if (batch.isEmpty()) store.knownState() else null
                val response = api.sync(access, SyncRequest(knownState, batch.map { it.toDto() }, store.knownCatalogs()), store.device())
                // Inzwischen abgemeldet: Die Antwort gehört nicht mehr zu diesen Daten.
                val rejected = store.applyResponse(batch, response, access) ?: return@withLock false
                if (rejected > 0) _rejected.tryEmit(rejected)
                more = due.size > batch.size
            }
            _online.value = true
            true
        } catch (_: InvalidAccess) {
            store.revoke()
            false
        } catch (_: IOException) {
            _online.value = false
            false
        } catch (_: RequestRejected) {
            // Nicht unser Server, sondern etwas davor, z. B. ein Schutzfilter. Später noch einmal versuchen.
            _online.value = false
            false
        }
    }

    /** Prüft einen Zugang und übernimmt ihn. Wirft [InvalidAccess] oder [IOException]. */
    suspend fun signIn(access: String) {
        mutex.withLock { store.signIn(access, api.sync(access, SyncRequest(null, emptyList()))) }
        request()
    }

    /** Wartet nicht auf einen laufenden Abgleich, der ohne Netz lange dauern kann. */
    suspend fun signOut() = store.signOut()

    private fun PendingOperation.toDto() = OperationDto(opId, action, OperationData(listUuid, itemUuid, name, amount, delta, catalog))

    private companion object {
        const val INTERVAL = 5_000L
        const val MAX_INTERVAL = 30_000L
        const val BATCH = 200
    }
}
