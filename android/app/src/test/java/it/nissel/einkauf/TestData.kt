package it.nissel.einkauf

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import it.nissel.einkauf.data.AppDatabase
import it.nissel.einkauf.data.Item
import it.nissel.einkauf.data.PendingOperation
import it.nissel.einkauf.data.ShoppingStore
import it.nissel.einkauf.sync.ItemDto
import it.nissel.einkauf.sync.ListDto
import it.nissel.einkauf.sync.Me
import it.nissel.einkauf.sync.OperationResult
import it.nissel.einkauf.sync.Snapshot
import it.nissel.einkauf.sync.SuggestionDto
import it.nissel.einkauf.sync.SyncResponse
import it.nissel.einkauf.sync.UserDto
import kotlinx.coroutines.flow.first

const val LIST = "00000000-0000-4000-8000-000000000001"
const val MILK = "00000000-0000-4000-8000-0000000000a1"

fun testDatabase(): AppDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
        .allowMainThreadQueries().build()

fun snapshot(vararg items: ItemDto, me: Me = Me(1, "Anna", false)) = Snapshot(
    me = me,
    lists = listOf(ListDto(LIST, "Supermarkt")),
    items = items.toList(),
    users = listOf(UserDto(1, "Anna"), UserDto(2, "Ben")),
    suggestions = listOf(SuggestionDto(LIST, "Milch", 5, 100), SuggestionDto(LIST, "Müsli", 2, 90)),
)

fun response(snapshot: Snapshot?, vararg results: OperationResult, state: String = "s") = SyncResponse(results.toList(), state, snapshot)

fun milk(amount: Int = 1, uuid: String = MILK) = ItemDto(uuid, LIST, "Milch", amount, 2)

fun applied(operation: PendingOperation) = OperationResult(operation.opId, "applied", operation.itemUuid)

suspend fun ShoppingStore.itemsNow(list: String = LIST): List<Item> = items.first()[list].orEmpty()
suspend fun ShoppingStore.shown(): List<String> = itemsNow().map { "${it.amount} ${it.name}" }
