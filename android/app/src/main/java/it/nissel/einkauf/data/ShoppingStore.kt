package it.nissel.einkauf.data

import androidx.room.withTransaction
import it.nissel.einkauf.sync.Api
import it.nissel.einkauf.sync.Me
import it.nissel.einkauf.sync.OperationResult
import it.nissel.einkauf.sync.SyncResponse
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Angemeldete Person. [revoked]: Der Server hat den Zugang abgelehnt, die Daten bleiben bis zur Neuanmeldung erhalten. */
data class Session(val access: String, val me: Me, val revoked: Boolean)

/** [created] ist false, wenn der Artikel schon auf der Liste stand. */
data class AddedItem(val uuid: String, val created: Boolean)

/**
 * Einzige Quelle der Oberfläche. Jede Änderung wirkt sofort lokal und landet in derselben Transaktion in der
 * Warteschlange. Nach einem Sync gilt der Stand des Servers, auf den offene Änderungen erneut angewandt werden.
 */
class ShoppingStore(private val db: AppDatabase, private val now: () -> Long = System::currentTimeMillis) {
    private val dao = db.dao()

    val lists: Flow<List<ShoppingList>> = dao.observeLists().distinctUntilChanged()
    val items: Flow<Map<String, List<Item>>> = dao.observeItems().distinctUntilChanged().map { it.groupBy(Item::listUuid) }
    val users: Flow<Map<Int, User>> = dao.observeUsers().distinctUntilChanged().map { it.associateBy(User::id) }
    val pendingCount: Flow<Int> = dao.observeOutboxSize().distinctUntilChanged()
    val lastSync: Flow<Long?> = dao.observeMeta(LAST_SYNC).distinctUntilChanged().map { it?.toLong() }
    /** Feste Produktauswahlen nach Kennung. */
    val catalogs: Flow<Map<String, Catalog>> = dao.observeMeta(CATALOGS).distinctUntilChanged().map { json ->
        json?.let { Api.json.decodeFromString<List<Catalog>>(it) }.orEmpty().associateBy(Catalog::id)
    }
    val session: Flow<Session?> =
        combine(dao.observeMeta(ACCESS), dao.observeMeta(ME), dao.observeMeta(REVOKED)) { access, me, revoked ->
            if (access == null || me == null) null else Session(access, Api.json.decodeFromString(me), revoked == "true")
        }.distinctUntilChanged()

    fun suggestions(listUuid: String): Flow<List<Suggestion>> = dao.observeSuggestions(listUuid).distinctUntilChanged()

    // --- Aktionen ---

    /** @return null, wenn der Name leer oder zu lang ist */
    suspend fun addItem(listUuid: String, name: String, amount: Int = 1): AddedItem? {
        val normalized = normalizeName(name)
        if (normalized.isEmpty() || normalized.length > MAX_ITEM_NAME) return null
        return db.withTransaction {
            val existing = findItem(listUuid, normalized)
            if (existing != null) {
                if (existing.deleteAt != null) undoDelete(existing.uuid)
                AddedItem(existing.uuid, created = false)
            } else {
                val uuid = newUuid()
                perform(PendingOperation(opId = newUuid(), action = ADD_ITEM, listUuid = listUuid, itemUuid = uuid, name = normalized, amount = amount))
                AddedItem(uuid, created = true)
            }
        }
    }

    /** Wie [addItem], aber was schon auf der Liste steht, wird eins mehr. */
    suspend fun addProduct(listUuid: String, name: String): AddedItem? = db.withTransaction {
        val present = findItem(listUuid, name)?.takeIf { it.deleteAt == null }
        if (present != null) changeAmount(present.uuid, 1)
        addItem(listUuid, name)
    }

    /** Gibt einem Eintrag andere Optionen. Steht das Ergebnis schon auf der Liste, zählt die Menge dort dazu. */
    suspend fun changeProduct(itemUuid: String, name: String) = db.withTransaction {
        val item = dao.item(itemUuid) ?: return@withTransaction
        if (itemKey(item.name) != itemKey(name)) replace(item, item.listUuid, name)
    }

    /** Verschiebt einen Eintrag auf eine andere Liste. Steht er dort schon, zählt die Menge dort dazu. */
    suspend fun moveItem(itemUuid: String, listUuid: String) = db.withTransaction {
        val item = dao.item(itemUuid) ?: return@withTransaction
        // Gibt es die andere Liste nicht mehr, bleibt der Eintrag, wo er ist.
        if (item.listUuid != listUuid && dao.list(listUuid) != null) replace(item, listUuid, item.name)
    }

    private suspend fun replace(item: Item, listUuid: String, name: String) {
        if (item.deleteAt != null) return
        val target = findItem(listUuid, name)
        if (target != null && target.deleteAt == null) {
            changeAmount(target.uuid, item.amount)
        } else {
            val added = addItem(listUuid, name, item.amount) ?: return
            // Der Eintrag war gerade am Verschwinden, seine alte Menge zählt nicht mehr.
            if (target != null) changeAmount(added.uuid, item.amount - target.amount)
        }
        perform(PendingOperation(opId = newUuid(), action = DELETE_ITEM, itemUuid = item.uuid))
    }

    suspend fun changeAmount(itemUuid: String, delta: Int) = db.withTransaction {
        val item = dao.item(itemUuid) ?: return@withTransaction
        val effective = (item.amount + delta).coerceIn(1, MAX_AMOUNT) - item.amount
        if (effective != 0) {
            perform(PendingOperation(opId = newUuid(), action = UPDATE_AMOUNT, itemUuid = itemUuid, delta = effective))
        }
    }

    /** Merkt das Löschen sofort vor, gesendet wird es erst nach der Rückgängig-Frist. */
    suspend fun delete(itemUuid: String) = db.withTransaction {
        val item = dao.item(itemUuid)
        if (item != null && item.deleteAt == null) {
            perform(PendingOperation(opId = newUuid(), action = DELETE_ITEM, itemUuid = itemUuid, notBefore = now() + UNDO_MILLIS))
        }
    }

    /** Wirkt nur, solange der Eintrag noch da ist: Das Widget kann „Rückgängig“ etwas zu lange anzeigen. */
    suspend fun undoDelete(itemUuid: String) = db.withTransaction {
        if (dao.item(itemUuid)?.deleteAt != null && dao.removeDeletion(itemUuid) > 0) dao.setDeleteAt(itemUuid, null)
    }

    /**
     * @param catalog Kennung der festen Produktauswahl oder null
     * @return UUID der neuen Liste oder null, wenn der Name leer oder zu lang ist
     */
    suspend fun createList(name: String, catalog: String? = null): String? {
        val normalized = name.trim()
        if (normalized.isEmpty() || normalized.length > MAX_LIST_NAME) return null
        val uuid = newUuid()
        db.withTransaction { perform(PendingOperation(opId = newUuid(), action = CREATE_LIST, listUuid = uuid, name = normalized, catalog = catalog)) }
        return uuid
    }

    /** Endgültig und für alle. Der Server übernimmt es nur von Admins, sonst kommt die Liste mit dem nächsten Stand zurück. */
    suspend fun deleteList(listUuid: String) = db.withTransaction {
        if (dao.list(listUuid) != null) perform(PendingOperation(opId = newUuid(), action = DELETE_LIST, listUuid = listUuid))
    }

    private suspend fun perform(operation: PendingOperation) {
        dao.enqueue(operation)
        apply(operation)
        if (operation.action == ADD_ITEM) countSuggestion(operation)
    }

    /** Wendet eine Änderung auf die lokalen Tabellen an, nach denselben Regeln wie includes/operations.php. */
    private suspend fun apply(operation: PendingOperation) {
        when (operation.action) {
            CREATE_LIST -> if (dao.list(operation.listUuid!!) == null) {
                dao.insertLists(listOf(ShoppingList(operation.listUuid, operation.name!!, dao.nextListPosition(), operation.catalog)))
            }
            DELETE_LIST -> {
                dao.deleteList(operation.listUuid!!)
                dao.deleteItems(operation.listUuid)
                dao.deleteSuggestions(operation.listUuid)
            }
            ADD_ITEM -> {
                val existing = findItem(operation.listUuid!!, operation.name!!)
                val amount = operation.amount ?: 1
                if (existing != null) {
                    if (amount > existing.amount) dao.setAmount(existing.uuid, amount)
                } else if (dao.list(operation.listUuid) != null) {
                    val item = Item(operation.itemUuid!!, operation.listUuid, operation.name, amount, currentUserId(), dao.nextItemPosition())
                    dao.insertItems(listOf(item))
                }
            }
            UPDATE_AMOUNT -> dao.item(operation.itemUuid!!)?.let {
                dao.setAmount(it.uuid, (it.amount + operation.delta!!).coerceIn(1, MAX_AMOUNT))
            }
            DELETE_ITEM -> if (isDue(operation)) {
                dao.deleteItem(operation.itemUuid!!)
            } else {
                dao.setDeleteAt(operation.itemUuid!!, operation.notBefore)
            }
        }
    }

    private suspend fun findItem(listUuid: String, name: String): Item? {
        val key = itemKey(name)
        return dao.items(listUuid).firstOrNull { itemKey(it.name) == key }
    }

    private suspend fun countSuggestion(operation: PendingOperation) {
        val known = dao.suggestion(operation.listUuid!!, operation.name!!)
        dao.insertSuggestions(listOf(Suggestion(operation.listUuid, operation.name, (known?.count ?: 0) + 1, now() / 1000)))
    }

    private suspend fun currentUserId(): Int? = dao.meta(ME)?.let { Api.json.decodeFromString<Me>(it).id }

    // --- Sync ---

    /** Blendet Einträge aus, deren Rückgängig-Frist abgelaufen ist, und liefert die Änderungen, die gesendet werden dürfen. */
    suspend fun dueOperations(): List<PendingOperation> = db.withTransaction {
        dao.outbox().filter(::isDue).also { due ->
            due.filter { it.action == DELETE_ITEM }.forEach { dao.deleteItem(it.itemUuid!!) }
        }
    }

    /** Millisekunden bis zur nächsten verzögerten Änderung oder null. */
    suspend fun nextDueIn(): Long? =
        dao.outbox().filterNot(::isDue).minOfOrNull { it.notBefore - now() }?.coerceAtLeast(0)

    // Liegt der Zeitpunkt weiter weg als die Frist, wurde die Uhr verstellt.
    private fun isDue(operation: PendingOperation): Boolean =
        operation.notBefore <= now() || operation.notBefore > now() + UNDO_MILLIS

    suspend fun access(): String? = dao.meta(ACCESS)

    suspend fun isRevoked(): Boolean = dao.meta(REVOKED) == "true"

    /** Kataloge ohne Stand hat eine ältere App gespeichert, die vielleicht nicht alles daraus kannte: dann alles neu holen. */
    suspend fun knownState(): String? =
        if (dao.meta(CATALOGS) != null && knownCatalogs() == null) null else dao.meta(STATE)

    suspend fun knownCatalogs(): String? = dao.meta(CATALOG_STATE)

    /** Kennung dieser Installation bei Firebase, null ohne Push. */
    suspend fun device(): String? = dao.meta(DEVICE)

    /** @return true, wenn die Kennung neu ist */
    suspend fun setDevice(id: String): Boolean = db.withTransaction {
        (dao.meta(DEVICE) != id).also { if (it) dao.setMeta(Meta(DEVICE, id)) }
    }

    /**
     * @param access Zugang, mit dem die Antwort geholt wurde
     * @return Anzahl der Änderungen, die der Server nicht übernehmen konnte, oder null, wenn inzwischen ein anderer Zugang gilt
     */
    suspend fun applyResponse(sent: List<PendingOperation>, response: SyncResponse, access: String): Int? = db.withTransaction {
        if (dao.meta(ACCESS) != access) return@withTransaction null
        val results = response.results.associateBy { it.opId }
        val answered = sent.filter { it.opId in results }
        dao.removeOperations(answered.map { it.id })
        for (operation in answered) {
            val result = results.getValue(operation.opId)
            if (operation.action == ADD_ITEM && result.status == OperationResult.MERGED && result.itemUuid != null) {
                redirect(operation.itemUuid!!, result.itemUuid)
            }
        }
        response.snapshot?.let { snapshot ->
            dao.clearLists()
            dao.insertLists(snapshot.lists.mapIndexed { index, it -> ShoppingList(it.uuid, it.name, index, it.catalog) })
            dao.clearItems()
            dao.insertItems(snapshot.items.mapIndexed { index, it -> Item(it.uuid, it.listUuid, it.name, it.amount, it.userId, index) })
            dao.clearUsers()
            dao.insertUsers(snapshot.users.map { User(it.id, it.name, it.image) })
            dao.clearSuggestions()
            dao.insertSuggestions(snapshot.suggestions.map { Suggestion(it.listUuid, it.name, it.count, it.lastAdded) })
            dao.setMeta(Meta(ME, Api.json.encodeToString(snapshot.me)))
            if (snapshot.catalogs != null) {
                dao.setMeta(Meta(CATALOGS, Api.json.encodeToString(snapshot.catalogs)))
                snapshot.catalogState?.let { dao.setMeta(Meta(CATALOG_STATE, it)) }
            }
            dao.setMeta(Meta(STATE, response.state))
            dao.outbox().forEach { apply(it) }
        }
        val last = dao.meta(LAST_SYNC)?.toLong() ?: 0
        if (response.snapshot != null || now() - last !in 0..60_000) dao.setMeta(Meta(LAST_SYNC, now().toString()))
        answered.count { results.getValue(it.opId).status == OperationResult.REJECTED }
    }

    /**
     * Der Server hat den Artikel mit dem Eintrag einer anderen Person zusammengeführt. Offene Mengenänderungen gelten
     * für diesen Eintrag. Ein offenes Löschen entfällt, damit der Eintrag der anderen Person bleibt.
     */
    private suspend fun redirect(from: String, to: String) {
        if (from == to) return
        dao.removeDeletion(from)
        dao.redirectOperations(from, to)
    }

    // --- Anmeldung ---

    /** Übernimmt einen geprüften Zugang. Daten und offene Änderungen einer anderen Person werden entfernt. */
    suspend fun signIn(access: String, response: SyncResponse) = db.withTransaction {
        val me = requireNotNull(response.snapshot).me
        val previous = dao.meta(ME)?.let { Api.json.decodeFromString<Me>(it) }
        if (previous != null && previous.id != me.id) clear()
        dao.setMeta(Meta(ACCESS, access))
        dao.setMeta(Meta(REVOKED, "false"))
        applyResponse(emptyList(), response, access)
    }

    suspend fun revoke() = dao.setMeta(Meta(REVOKED, "true"))

    suspend fun signOut() = db.withTransaction { clear() }

    private suspend fun clear() {
        dao.clearLists()
        dao.clearItems()
        dao.clearUsers()
        dao.clearSuggestions()
        dao.clearOutbox()
        dao.clearMeta()
    }

    private fun newUuid() = UUID.randomUUID().toString()

    companion object {
        const val UNDO_MILLIS = 3000L

        const val ADD_ITEM = "add_item"
        const val DELETE_ITEM = "delete_item"
        const val UPDATE_AMOUNT = "update_item_amount"
        const val CREATE_LIST = "create_list"
        const val DELETE_LIST = "delete_list"

        private const val ACCESS = "access"
        private const val ME = "me"
        private const val REVOKED = "revoked"
        private const val STATE = "state"
        private const val CATALOGS = "catalogs"
        private const val CATALOG_STATE = "catalog_state"
        private const val LAST_SYNC = "last_sync"
        private const val DEVICE = "device"
    }
}
