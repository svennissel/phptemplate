package it.nissel.einkauf

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import it.nissel.einkauf.data.ShoppingStore
import it.nissel.einkauf.data.initialSelection
import it.nissel.einkauf.sync.Api
import it.nissel.einkauf.sync.SyncEngine
import java.io.ByteArrayOutputStream
import java.net.URI
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Test
import org.junit.runner.RunWith

/** Zwei „Geräte“ gegen den echten PHP-Server der Testumgebung. ./dev android-test startet ihn und übergibt die Adresse. */
@RunWith(AndroidJUnit4::class)
class ServerContractTest {
    private val address: String? = System.getenv("EINKAUF_TESTSERVER")
    private val databases = List(2) { testDatabase() }

    @After
    fun close() = databases.forEach { it.close() }

    @Test
    fun `NFA-05, FA-307 Zwei Geräte gleichen sich nach Offline-Phasen ab`() = runBlocking {
        assumeNotNull(address)
        val api = Api(address!!.toHttpUrl())
        val (first, second) = databases.map(::ShoppingStore)
        val firstSync = SyncEngine(first, api)
        val secondSync = SyncEngine(second, api)
        firstSync.signIn("test-user-hash-123456")
        secondSync.signIn("admin-user-hash-123456")

        val list = first.createList("Vertrag ${System.nanoTime()}")!!
        first.addItem(list, "Milch")
        assertTrue(firstSync.sync())
        assertTrue(secondSync.sync())
        assertEquals(listOf("Milch"), second.itemsNow(list).map { it.name })

        // Beide offline: dasselbe hinzugefügt, Mengen geändert
        first.addItem(list, "Käse")
        second.changeAmount(second.addItem(list, "käse")!!.uuid, 4)
        first.changeAmount(first.itemsNow(list)[0].uuid, 1)
        second.changeAmount(second.itemsNow(list)[0].uuid, 1)
        assertTrue(firstSync.sync())
        assertTrue(secondSync.sync())
        assertTrue(firstSync.sync())
        val expected = listOf("Milch" to 3, "Käse" to 5)
        assertEquals(expected, first.itemsNow(list).map { it.name to it.amount })
        assertEquals(expected, second.itemsNow(list).map { it.name to it.amount })
        assertEquals(0, first.pendingCount.first() + second.pendingCount.first())
        assertEquals(setOf("Milch", "Käse"), first.suggestions(list).first().map { it.name }.toSet())

        // FA-1201: Der Katalog kommt vom Server.
        val menu = first.createList("Menü ${System.nanoTime()}", "mcdonalds")!!
        assertTrue(firstSync.sync())
        assertTrue(secondSync.sync())
        assertEquals("mcdonalds", second.lists.first().single { it.uuid == menu }.catalog)
        val catalog = second.catalogs.first().getValue("mcdonalds")
        assertEquals("Chicken McNuggets (6er)", catalog.products.single { it.name == "Chicken McNuggets" }.initialSelection().itemName)
        assertTrue(catalog.matching("mcchicken").isNotEmpty())
        second.deleteList(menu)

        // FA-204: Nur der Admin kann die Liste löschen.
        first.deleteList(list)
        assertTrue(firstSync.sync())
        assertTrue(first.lists.first().any { it.uuid == list })
        second.deleteList(list)
        assertTrue(secondSync.sync())
        assertTrue(firstSync.sync())
        assertTrue(first.lists.first().none { it.uuid == list })
    }

    @Test
    fun `FA-601, FA-602, FA-702 Profil und Benutzerverwaltung`() = runBlocking {
        assumeNotNull(address)
        val api = Api(address!!.toHttpUrl())
        val admin = "admin-user-hash-123456"
        val name = "Vertrag ${System.nanoTime()}"
        val created = api.saveUser(admin, null, name, false).single { it.name == name }
        val access = created.loginUrl.substringAfter("hash=")
        assertEquals(name, api.profile(access).name)

        val image = ByteArrayOutputStream().also {
            Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it)
        }
        val uploaded = api.uploadImage(access, image.toByteArray())
        assertNotNull(uploaded.image)
        assertTrue(URI(api.imageUrl(uploaded.image!!)).toURL().readBytes().isNotEmpty())
        assertTrue(api.deleteUser(admin, created.id).none { it.id == created.id })
    }
}
