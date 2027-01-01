package it.nissel.einkauf

import androidx.test.ext.junit.runners.AndroidJUnit4
import it.nissel.einkauf.data.PendingOperation
import it.nissel.einkauf.data.ShoppingStore
import it.nissel.einkauf.sync.Me
import it.nissel.einkauf.sync.OperationResult
import it.nissel.einkauf.sync.SyncResponse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** FA-1005, FA-501, FA-303, FA-307, NFA-05: Offline-Regeln der App */
@RunWith(AndroidJUnit4::class)
class ShoppingStoreTest {
    private var time = 1_000_000L
    private val db = testDatabase()
    private val store = ShoppingStore(db) { time }

    @After
    fun close() = db.close()

    private fun test(block: suspend () -> Unit) = runBlocking {
        store.signIn("zugang-anna", response(snapshot(milk())))
        block()
    }

    private suspend fun receive(sent: List<PendingOperation>, response: SyncResponse) =
        store.applyResponse(sent, response, store.access()!!)

    @Test
    fun `FA-301 Eintrag erscheint sofort und wartet auf den Server`() = test {
        val added = store.addItem(LIST, "  Bio   Brot ")!!
        assertTrue(added.created)
        assertEquals(listOf("1 Milch", "1 Bio Brot"), store.shown())
        assertEquals(1, store.pendingCount.first())
        assertEquals("Der eigene Name steht am Eintrag", 1, store.itemsNow().last().userId)
        assertEquals("Neuer Name wird vorgeschlagen", 1, store.suggestions(LIST).first().single { it.name == "Bio Brot" }.count)
    }

    @Test
    fun `Ungültige Namen werden abgelehnt`() = test {
        assertNull(store.addItem(LIST, "  "))
        assertNull(store.addItem(LIST, "x".repeat(256)))
        assertNull(store.createList(" "))
        assertNull(store.createList("x".repeat(121)))
        assertEquals(0, store.pendingCount.first())
    }

    @Test
    fun `FA-307 Vorhandener Artikel wird nicht doppelt angelegt`() = test {
        val added = store.addItem(LIST, "milch")!!
        assertFalse(added.created)
        assertEquals(MILK, added.uuid)
        assertEquals(0, store.pendingCount.first())
        assertTrue(store.addItem(LIST, "Öl")!!.created)
        assertTrue("Umlaute sind verschieden", store.addItem(LIST, "Ol")!!.created)
    }

    @Test
    fun `FA-302 Menge bleibt zwischen 1 und 9999`() = test {
        store.changeAmount(MILK, -1)
        assertEquals("Ohne Wirkung wird nichts gesendet", 0, store.pendingCount.first())
        store.changeAmount(MILK, 20_000)
        assertEquals(listOf("9999 Milch"), store.shown())
        assertEquals(9998, store.dueOperations().single().delta)
    }

    @Test
    fun `FA-303 Löschen wartet drei Sekunden und lässt sich zurücknehmen`() = test {
        store.delete(MILK)
        store.delete(MILK)
        assertEquals(1, store.pendingCount.first())
        assertNotNull(store.itemsNow().single().deleteAt)
        assertEquals(emptyList<Any>(), store.dueOperations())
        assertEquals(3000L, store.nextDueIn())

        store.undoDelete(MILK)
        assertNull(store.itemsNow().single().deleteAt)
        assertEquals(0, store.pendingCount.first())

        store.delete(MILK)
        time += 3000
        assertEquals("delete_item", store.dueOperations().single().action)
        assertEquals(emptyList<String>(), store.shown())

        // Zu spät: Das Löschen bleibt vorgemerkt.
        store.undoDelete(MILK)
        assertEquals(1, store.pendingCount.first())
    }

    @Test
    fun `FA-307 Erneutes Hinzufügen nimmt begonnenes Löschen zurück`() = test {
        store.delete(MILK)
        assertFalse(store.addItem(LIST, "Milch")!!.created)
        assertNull(store.itemsNow().single().deleteAt)
        assertEquals(0, store.pendingCount.first())
    }

    @Test
    fun `Eine verstellte Uhr hält das Löschen nicht auf`() = test {
        store.delete(MILK)
        time -= 86_400_000
        assertEquals(1, store.dueOperations().size)
        assertNull(store.nextDueIn())
    }

    @Test
    fun `Offene Änderungen überstehen einen neuen Serverstand`() = test {
        store.addItem(LIST, "Brot")
        store.changeAmount(MILK, 2)
        val sent = store.dueOperations()
        // Während der Übertragung geht es weiter.
        store.addItem(LIST, "Käse")
        store.changeAmount(MILK, 1)
        store.delete(store.itemsNow().single { it.name == "Brot" }.uuid)

        val bread = sent[0].itemUuid!!
        receive(sent, response(snapshot(milk(3), milk(uuid = bread).copy(name = "Brot", userId = 1)), applied(sent[0]), applied(sent[1])))
        assertEquals(listOf("4 Milch", "1 Brot", "1 Käse"), store.shown())
        assertNotNull(store.itemsNow().single { it.name == "Brot" }.deleteAt)
        assertEquals(3, store.pendingCount.first())
    }

    @Test
    fun `Nicht beantwortete Änderungen bleiben vorgemerkt`() = test {
        store.addItem(LIST, "Brot")
        val sent = store.dueOperations()
        assertEquals(0, receive(sent, response(snapshot(milk()))))
        assertEquals(sent, store.dueOperations())
        assertEquals(listOf("1 Milch", "1 Brot"), store.shown())
    }

    @Test
    fun `Abgelehnte Änderung verschwindet und wird gemeldet`() = test {
        store.addItem(LIST, "Brot")
        val sent = store.dueOperations()
        assertEquals(1, receive(sent, response(snapshot(milk()), OperationResult(sent[0].opId, "rejected"))))
        assertEquals(listOf("1 Milch"), store.shown())
        assertEquals(0, store.pendingCount.first())
    }

    @Test
    fun `FA-307 Nach dem Zusammenführen gelten Mengen für den vorhandenen Eintrag, Löschen nicht`() = test {
        val own = store.addItem(LIST, "Käse")!!.uuid
        val sent = store.dueOperations()
        store.changeAmount(own, 2)
        store.delete(own)
        val other = "00000000-0000-4000-8000-0000000000b1"
        val merged = OperationResult(sent[0].opId, "merged", other)
        receive(sent, response(snapshot(milk(), milk(1, other).copy(name = "Käse")), merged))
        assertEquals(listOf("1 Milch", "3 Käse"), store.shown())
        assertNull(store.itemsNow().last().deleteAt)
        assertEquals(other, store.dueOperations().single().itemUuid)
    }

    @Test
    fun `Offline angelegte Liste ist sofort benutzbar`() = test {
        val list = store.createList(" Baumarkt ")!!
        store.addItem(list, "Schrauben")
        assertEquals(listOf("Supermarkt", "Baumarkt"), store.lists.first().map { it.name })
        assertEquals(listOf("create_list", "add_item"), store.dueOperations().map { it.action })
        // Der Server kennt sie noch nicht: beides bleibt sichtbar.
        receive(emptyList(), response(snapshot(milk())))
        assertEquals("Schrauben", store.itemsNow(list).single().name)
    }

    @Test
    fun `FA-204 Gelöschte Liste verschwindet sofort mit Artikeln und Vorschlägen`() = test {
        val other = store.createList("Baumarkt")!!
        store.addItem(other, "Schrauben")
        store.changeAmount(MILK, 1)
        store.deleteList(LIST)
        store.deleteList(LIST)
        assertEquals(listOf("Baumarkt"), store.lists.first().map { it.name })
        assertEquals(emptyList<String>(), store.shown())
        assertEquals(1, store.itemsNow(other).size)
        assertEquals(emptyList<Any>(), store.suggestions(LIST).first())
        val sent = store.dueOperations()
        assertEquals(LIST, sent.single { it.action == "delete_list" }.listUuid)

        // Ein älterer Serverstand bringt sie nicht zurück, solange das Löschen offen ist.
        receive(emptyList(), response(snapshot(milk())))
        assertEquals(listOf("Baumarkt"), store.lists.first().map { it.name })
        assertEquals(emptyList<String>(), store.shown())
    }

    @Test
    fun `FA-204 Lehnt der Server das Löschen der Liste ab, ist sie wieder da`() = test {
        store.deleteList(LIST)
        val sent = store.dueOperations()
        assertEquals(1, receive(sent, response(snapshot(milk()), OperationResult(sent.single().opId, "rejected"))))
        assertEquals(listOf("Supermarkt"), store.lists.first().map { it.name })
        assertEquals(listOf("1 Milch"), store.shown())
    }

    @Test
    fun `Auf anderem Gerät gelöschter Eintrag kommt durch Mengenänderung nicht zurück`() = test {
        store.changeAmount(MILK, 1)
        receive(emptyList(), response(snapshot()))
        assertEquals(emptyList<String>(), store.shown())
        store.changeAmount(MILK, 1)
        store.delete(MILK)
        assertEquals(1, store.pendingCount.first())
    }

    @Test
    fun `FA-309 Verschieben nimmt die Menge mit und addiert sie zu Vorhandenem`() = test {
        val other = store.createList("Baumarkt")!!
        store.changeAmount(MILK, 1)
        store.moveItem(MILK, other)
        assertEquals(emptyList<String>(), store.shown())
        assertEquals(listOf("2 Milch"), store.itemsNow(other).map { "${it.amount} ${it.name}" })

        store.addItem(LIST, "milch", 3)
        store.moveItem(store.itemsNow().single().uuid, other)
        assertEquals(emptyList<String>(), store.shown())
        assertEquals(listOf("5 Milch"), store.itemsNow(other).map { "${it.amount} ${it.name}" })

        // Der Server bekommt dieselben Schritte und kommt zum selben Ergebnis.
        receive(emptyList(), response(snapshot(milk())))
        assertEquals(emptyList<String>(), store.shown())
        assertEquals(listOf("5 Milch"), store.itemsNow(other).map { "${it.amount} ${it.name}" })
    }

    @Test
    fun `FA-309 Verschieben auf einen gerade verschwindenden Artikel nimmt nur die neue Menge`() = test {
        val other = store.createList("Baumarkt")!!
        store.addItem(other, "Milch", 7)
        store.delete(store.itemsNow(other).single().uuid)
        store.moveItem(MILK, other)
        val moved = store.itemsNow(other).single()
        assertEquals(1, moved.amount)
        assertNull(moved.deleteAt)
    }

    @Test
    fun `FA-309 Ohne gültiges Ziel bleibt der Eintrag unverändert`() = test {
        store.moveItem(MILK, LIST)
        store.moveItem(MILK, "00000000-0000-4000-8000-0000000000ff")
        assertEquals(listOf("1 Milch"), store.shown())
        assertEquals(0, store.pendingCount.first())
    }

    @Test
    fun `Anmeldung einer anderen Person entfernt alte Daten, dieselbe behält sie`() = test {
        store.addItem(LIST, "Brot")
        store.revoke()
        assertTrue(store.session.first()!!.revoked)
        store.signIn("neuer-zugang", response(snapshot(milk())))
        assertFalse(store.session.first()!!.revoked)
        assertEquals(listOf("1 Milch", "1 Brot"), store.shown())

        store.signIn("zugang-ben", response(snapshot(milk(), me = Me(2, "Ben", true))))
        assertEquals(listOf("1 Milch"), store.shown())
        assertEquals("Ben", store.session.first()!!.me.name)

        store.signOut()
        assertNull(store.session.first())
        assertEquals(emptyList<Any>(), store.lists.first())
    }
}
