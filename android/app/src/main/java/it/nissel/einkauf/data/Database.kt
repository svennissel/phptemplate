package it.nissel.einkauf.data

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** [catalog] ist die Kennung eines [Catalog], wenn die Liste eine feste Produktauswahl hat. */
@Entity(tableName = "lists")
data class ShoppingList(@PrimaryKey val uuid: String, val name: String, val position: Int, val catalog: String? = null)

/** [deleteAt] ist gesetzt, solange sich das Löschen noch rückgängig machen lässt. */
@Entity(tableName = "items", indices = [Index("listUuid")])
data class Item(
    @PrimaryKey val uuid: String,
    val listUuid: String,
    val name: String,
    val amount: Int,
    val userId: Int?,
    val position: Int,
    val deleteAt: Long? = null,
)

/** Nur Name und Bild. Login-Hashes anderer Personen kommen nie auf das Gerät. */
@Entity(tableName = "users")
data class User(@PrimaryKey val id: Int, val name: String, val image: String?)

@Entity(tableName = "suggestions", primaryKeys = ["listUuid", "name"])
data class Suggestion(val listUuid: String, val name: String, val count: Int, val lastAdded: Long)

/** Noch nicht vom Server bestätigte Änderung. [notBefore] verzögert das Senden um die Rückgängig-Frist. */
@Entity(tableName = "outbox")
data class PendingOperation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val opId: String,
    val action: String,
    val listUuid: String? = null,
    val itemUuid: String? = null,
    val name: String? = null,
    val amount: Int? = null,
    val delta: Int? = null,
    val notBefore: Long = 0,
    val catalog: String? = null,
)

@Entity(tableName = "meta")
data class Meta(@PrimaryKey val key: String, val value: String)

@Dao
interface ShoppingDao {
    @Query("SELECT * FROM lists ORDER BY position, name")
    fun observeLists(): Flow<List<ShoppingList>>

    @Query("SELECT * FROM lists WHERE uuid = :uuid")
    suspend fun list(uuid: String): ShoppingList?

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM lists")
    suspend fun nextListPosition(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLists(lists: List<ShoppingList>)

    @Query("DELETE FROM lists WHERE uuid = :uuid")
    suspend fun deleteList(uuid: String)

    @Query("DELETE FROM lists")
    suspend fun clearLists()

    @Query("SELECT * FROM items ORDER BY position")
    fun observeItems(): Flow<List<Item>>

    @Query("SELECT * FROM items WHERE listUuid = :listUuid ORDER BY position")
    suspend fun items(listUuid: String): List<Item>

    @Query("SELECT * FROM items WHERE uuid = :uuid")
    suspend fun item(uuid: String): Item?

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM items")
    suspend fun nextItemPosition(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<Item>)

    @Query("UPDATE items SET amount = :amount WHERE uuid = :uuid")
    suspend fun setAmount(uuid: String, amount: Int)

    @Query("UPDATE items SET deleteAt = :deleteAt WHERE uuid = :uuid")
    suspend fun setDeleteAt(uuid: String, deleteAt: Long?)

    @Query("DELETE FROM items WHERE uuid = :uuid")
    suspend fun deleteItem(uuid: String)

    @Query("DELETE FROM items WHERE uuid IN (SELECT itemUuid FROM outbox WHERE `action` = 'delete_item' AND notBefore <= :now)")
    suspend fun removeExpired(now: Long)

    @Query("DELETE FROM items WHERE listUuid = :listUuid")
    suspend fun deleteItems(listUuid: String)

    @Query("DELETE FROM items")
    suspend fun clearItems()

    @Query("SELECT * FROM users")
    fun observeUsers(): Flow<List<User>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsers(users: List<User>)

    @Query("DELETE FROM users")
    suspend fun clearUsers()

    @Query("SELECT * FROM suggestions WHERE listUuid = :listUuid ORDER BY count DESC, lastAdded DESC, name")
    fun observeSuggestions(listUuid: String): Flow<List<Suggestion>>

    @Query("SELECT * FROM suggestions WHERE listUuid = :listUuid AND name = :name")
    suspend fun suggestion(listUuid: String, name: String): Suggestion?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSuggestions(suggestions: List<Suggestion>)

    @Query("DELETE FROM suggestions WHERE listUuid = :listUuid")
    suspend fun deleteSuggestions(listUuid: String)

    @Query("DELETE FROM suggestions")
    suspend fun clearSuggestions()

    @Insert
    suspend fun enqueue(operation: PendingOperation)

    @Query("SELECT * FROM outbox ORDER BY id")
    suspend fun outbox(): List<PendingOperation>

    @Query("SELECT COUNT(*) FROM outbox")
    fun observeOutboxSize(): Flow<Int>

    @Query("DELETE FROM outbox WHERE id IN (:ids)")
    suspend fun removeOperations(ids: List<Long>)

    @Query("DELETE FROM outbox WHERE itemUuid = :itemUuid AND `action` = 'delete_item'")
    suspend fun removeDeletion(itemUuid: String): Int

    @Query("UPDATE outbox SET itemUuid = :to WHERE itemUuid = :from")
    suspend fun redirectOperations(from: String, to: String)

    @Query("DELETE FROM outbox")
    suspend fun clearOutbox()

    @Query("SELECT value FROM meta WHERE `key` = :key")
    suspend fun meta(key: String): String?

    @Query("SELECT value FROM meta WHERE `key` = :key")
    fun observeMeta(key: String): Flow<String?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setMeta(meta: Meta)

    @Query("DELETE FROM meta")
    suspend fun clearMeta()
}

@Database(
    entities = [ShoppingList::class, Item::class, User::class, Suggestion::class, PendingOperation::class, Meta::class],
    version = 2,
    autoMigrations = [AutoMigration(1, 2, spec = ForgetState::class)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): ShoppingDao
}

/**
 * Die vorige Fassung hat Kataloge vom Server erhalten, aber nicht gespeichert. Ohne diesen Schritt gälte ihr Stand als
 * aktuell und der Server schickte sie nicht noch einmal.
 */
class ForgetState : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) = db.execSQL("DELETE FROM meta WHERE `key` = 'state'")
}
