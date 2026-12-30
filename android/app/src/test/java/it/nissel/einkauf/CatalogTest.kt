package it.nissel.einkauf

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import it.nissel.einkauf.data.AppDatabase
import it.nissel.einkauf.data.ShoppingStore
import it.nissel.einkauf.data.initialSelection
import it.nissel.einkauf.data.selectionOf
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** FA-1201 bis FA-1204: feste Produktauswahl */
@RunWith(AndroidJUnit4::class)
class CatalogTest {
    private val db = testDatabase()
    private val store = ShoppingStore(db)

    @After
    fun close() = db.close()

    private fun product(name: String) = burgers.products.single { it.name == name }

    private fun select(name: String, vararg labels: String) = labels.fold(product(name).initialSelection()) { selection, label ->
        selection.toggle(selection.product.options.single { it.label == label })
    }

    @Test
    fun `FA-1203 Optionen schließen sich aus, hängen ab oder sind Pflicht`() {
        assertEquals("Big Mac", select("Big Mac").itemName)
        assertEquals("Big Mac", select("Big Mac", "ohne Käse", "ohne Käse").itemName)
        assertEquals("Nuggets (6er)", select("Nuggets", "6er").itemName)
        assertEquals("Reihenfolge wie im Katalog", "Nuggets (9er, mit Mayonnaise)", select("Nuggets", "mit Mayonnaise", "9er").itemName)
        assertEquals("Royal (Menü, Ketchup)", select("Royal", "Menü", "Mayo", "Ketchup").itemName)
        assertEquals("Royal (ohne Käse)", select("Royal", "Menü", "Mayo", "ohne Käse", "Menü").itemName)
    }

    @Test
    fun `FA-1203 Eintrag wird aus seinem Namen zurückgelesen`() {
        val selection = select("Royal", "Menü", "Ketchup")
        assertEquals(selection, burgers.selectionOf(selection.itemName))
        assertEquals("Royal (Menü, Ketchup)", burgers.selectionOf(" royal (menü,  ketchup)")?.itemName)
        assertEquals("Pommes", burgers.selectionOf("pommes")?.itemName)
        listOf("Milch", "Big Mac (kalt)", "Big Mac (ohne Käse", "Big", "").forEach { assertNull(it, burgers.selectionOf(it)) }
    }

    @Test
    fun `FA-1205 Vorschläge enthalten alle getippten Wörter`() {
        fun names(text: String) = burgers.matching(text).map { it.name }
        assertEquals(emptyList<String>(), names(" "))
        assertEquals("Kacheln zuerst", listOf("Pommes", "Eis mit Cola"), names("m").filter { it != "Big Mac" && it != "Kindermenü" })
        assertEquals("Der Anfang zählt mehr", listOf("Cola Zero 0,5l", "Eis mit Cola"), names("cola"))
        assertEquals(listOf("Cola Zero 0,5l"), names("zero cola"))
        assertEquals(listOf("Café"), names("cafe"))
        assertEquals("Cola Zero 0,5l", burgers.selectionOf("cola zero 0,5l")?.product?.name)
        assertEquals(setOf("Sahne"), burgers.selectionOf("Eis mit Cola (Sahne)")?.options)
    }

    @Test
    fun `NFA-06 Unveränderte Kataloge bleiben gespeichert`() = test {
        store.applyResponse(emptyList(), response(catalogSnapshot(), state = "s1"), store.access()!!)
        assertEquals("Ohne Stand des Katalogs alles neu holen", null, store.knownState())
        store.applyResponse(emptyList(), response(catalogSnapshot().copy(catalogState = "k1"), state = "s2"), store.access()!!)
        assertEquals("k1", store.knownCatalogs())
        assertEquals("s2", store.knownState())
        store.applyResponse(emptyList(), response(catalogSnapshot().copy(catalogs = null, catalogState = "k1"), state = "s3"), store.access()!!)
        assertEquals(burgers, store.catalogs.first()[burgers.id])
    }

    private fun test(block: suspend () -> Unit) = runBlocking {
        store.signIn("zugang-anna", response(catalogSnapshot()))
        block()
    }

    @Test
    fun `FA-1202 Dasselbe Produkt wird mehr, mit anderen Optionen ein eigener Eintrag`() = test {
        store.addProduct(LIST, "Big Mac")
        store.addProduct(LIST, "Big Mac")
        store.addProduct(LIST, "Big Mac (ohne Käse)")
        assertEquals(listOf("2 Big Mac", "1 Big Mac (ohne Käse)"), store.shown())
        store.delete(store.itemsNow()[0].uuid)
        store.addProduct(LIST, "Big Mac")
        assertEquals("Nimmt begonnenes Löschen zurück", listOf("2 Big Mac", "1 Big Mac (ohne Käse)"), store.shown())
        assertNull(store.itemsNow()[0].deleteAt)
    }

    @Test
    fun `FA-1204 Optionen ändern behält die Menge und führt Gleiches zusammen`() = test {
        repeat(2) { store.addProduct(LIST, "Big Mac") }
        store.changeProduct(store.itemsNow()[0].uuid, "Big Mac (ohne Käse)")
        assertEquals(listOf("2 Big Mac (ohne Käse)"), store.shown())
        store.addProduct(LIST, "Big Mac")
        store.changeProduct(store.itemsNow()[1].uuid, "Big Mac (ohne Käse)")
        assertEquals(listOf("3 Big Mac (ohne Käse)"), store.shown())
        store.changeProduct(store.itemsNow()[0].uuid, "Big Mac (ohne Käse)")
        assertEquals(listOf("3 Big Mac (ohne Käse)"), store.shown())

        // Das Ziel ist gerade am Verschwinden: Es zählt nur, was geändert wurde.
        store.addProduct(LIST, "Big Mac")
        store.delete(store.itemsNow()[0].uuid)
        store.changeProduct(store.itemsNow()[1].uuid, "Big Mac (ohne Käse)")
        assertEquals(listOf("1 Big Mac (ohne Käse)"), store.shown())
        assertNull(store.itemsNow()[0].deleteAt)

        // Der Server bekommt dieselben Schritte und kommt zum selben Ergebnis.
        val before = store.shown()
        store.applyResponse(emptyList(), response(catalogSnapshot(), state = "s2"), store.access()!!)
        assertEquals(before, store.shown())
    }

    @Test
    fun `FA-1201 Liste mit Produktauswahl wird offline angelegt`() = test {
        val list = store.createList("Freitag", burgers.id)!!
        assertEquals(burgers.id, store.lists.first().single { it.uuid == list }.catalog)
        assertEquals(burgers.id, store.dueOperations().single().catalog)
        assertEquals(burgers, store.catalogs.first()[burgers.id])
    }

    /** Ein Update der App darf offene Änderungen nicht verlieren und muss den Katalog neu anfordern. */
    @Test
    fun `NFA-04, FA-1201 Daten der vorigen Fassung bleiben erhalten`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val schema = JSONObject(File("schemas/it.nissel.einkauf.data.AppDatabase/1.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath("alt.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                old.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (n in 0 until indices.length()) old.execSQL(indices.getJSONObject(n).getString("createSql").replace("\${TABLE_NAME}", table))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.execSQL("INSERT INTO lists VALUES ('$LIST', 'Supermarkt', 0)")
            old.execSQL("INSERT INTO outbox (opId, `action`, listUuid, itemUuid, name, notBefore) VALUES ('o', 'add_item', '$LIST', '$MILK', 'Milch', 0)")
            old.execSQL("INSERT INTO meta VALUES ('access', 'zugang-anna'), ('state', 'alt')")
            old.version = 1
        }
        val updated = Room.databaseBuilder(context, AppDatabase::class.java, "alt.db").allowMainThreadQueries().build()
        try {
            val store = ShoppingStore(updated)
            assertEquals(listOf("Supermarkt" to null), store.lists.first().map { it.name to it.catalog })
            assertEquals("Milch", store.dueOperations().single().name)
            assertEquals("zugang-anna", store.access())
            assertNull(store.knownState())
        } finally {
            updated.close()
            context.deleteDatabase("alt.db")
        }
        Unit
    }
}
