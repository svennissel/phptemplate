package it.nissel.einkauf

import android.app.Activity
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import it.nissel.einkauf.data.Item
import it.nissel.einkauf.data.ShoppingList
import it.nissel.einkauf.data.ShoppingStore
import it.nissel.einkauf.sync.ItemDto
import it.nissel.einkauf.sync.ManagedUser
import it.nissel.einkauf.sync.Me
import it.nissel.einkauf.ui.EinkaufTheme
import it.nissel.einkauf.ui.ShareScreen
import it.nissel.einkauf.ui.ShoppingActions
import it.nissel.einkauf.ui.ShoppingScreen
import it.nissel.einkauf.ui.ShoppingState
import it.nissel.einkauf.ui.UserActions
import it.nissel.einkauf.ui.UserAdministration
import java.io.IOException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** Bedienung der Bildschirme mit echter lokaler Datenbank, ohne Server */
@RunWith(AndroidJUnit4::class)
class ScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val db = testDatabase()
    private val store = ShoppingStore(db)

    private fun showList(online: Boolean = true, more: Int = 0, admin: Boolean = false, catalog: Boolean = false) {
        val others = Array(more) { ItemDto("artikel-$it", LIST, "Artikel $it", 1, 2) }
        runBlocking { store.signIn("zugang-anna", response(if (catalog) catalogSnapshot() else snapshot(milk(), *others))) }
        val actions = object : ShoppingActions {
            override suspend fun addItem(listUuid: String, name: String) = store.addItem(listUuid, name)
            override suspend fun createList(name: String, catalog: String?) = store.createList(name, catalog)
            override suspend fun addProduct(listUuid: String, name: String) = store.addProduct(listUuid, name)
            override fun changeProduct(item: Item, name: String) = runBlocking { store.changeProduct(item.uuid, name) }
            override fun moveItem(item: Item, list: ShoppingList) = runBlocking { store.moveItem(item.uuid, list.uuid) }
            override fun deleteList(list: ShoppingList) = runBlocking { store.deleteList(list.uuid) }
            override fun changeAmount(item: Item, delta: Int) = runBlocking { store.changeAmount(item.uuid, delta) }
            override fun delete(item: Item) = runBlocking { store.delete(item.uuid) }
            override fun undoDelete(item: Item) = runBlocking { store.undoDelete(item.uuid) }
            override fun suggestions(listUuid: String) = store.suggestions(listUuid)
        }
        val states = combine(store.lists, store.items, store.pendingCount, flowOf(online), store.catalogs, ::ShoppingState)
        compose.setContent {
            val state by states.collectAsState(null)
            EinkaufTheme { state?.let { ShoppingScreen(it, Me(1, "Anna", admin), actions) } }
        }
        waitFor(if (catalog) "Big Mac" else "Milch")
    }

    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    private fun waitFor(text: String) = compose.waitUntilAtLeastOneExists(hasText(text), 5000)

    private fun installSpeechRecognizer() {
        val recognizer = ComponentName("test", "Spracherkennung")
        shadowOf(compose.activity.packageManager).apply {
            addActivityIfNotPresent(recognizer)
            addIntentFilterForActivity(
                recognizer,
                IntentFilter(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply { addCategory(Intent.CATEGORY_DEFAULT) },
            )
        }
    }

    private fun speak(vararg results: String) {
        compose.onNodeWithContentDescription("Sprechen").performClick()
        val result = Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf(*results))
        compose.runOnUiThread {
            val activity = shadowOf(compose.activity)
            activity.receiveResult(activity.nextStartedActivityForResult.intent, Activity.RESULT_OK, result)
        }
    }

    private val itemList get() = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))

    private val input get() = compose.onNode(hasSetTextAction())

    @Test
    fun `FA-301, FA-302 Artikel hinzufügen und Menge ändern`() {
        showList()
        input.performTextInput("Brot")
        input.performImeAction()
        waitFor("Brot")
        input.assertTextContains("")
        compose.onNodeWithContentDescription("Brot: Menge verringern").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Brot: Menge erhöhen").performClick()
        waitFor("2")
    }

    @Test
    fun `FA-308 Neuer Eintrag ist zu sehen und bleibt es, wenn der Platz kleiner wird`() {
        showList(more = 20)
        input.performTextInput("Brot")
        input.performImeAction()
        waitFor("Brot")
        compose.onNodeWithContentDescription("Brot: Menge erhöhen").assertIsDisplayed()
        // Die Vorschläge nehmen der Liste Höhe weg, wie die Tastatur auf dem Handy.
        input.performTextInput("Mü")
        waitFor("Müsli")
        compose.onNodeWithContentDescription("Brot: Menge erhöhen").assertIsDisplayed().performClick()
        waitFor("2")
    }

    @Test
    fun `FA-308 Nach dem Sprechen ist der letzte Artikel zu sehen`() {
        installSpeechRecognizer()
        showList(more = 20)
        speak("Eier und Butter")
        waitFor("Butter")
        input.performTextInput("Mü")
        waitFor("Müsli")
        compose.onNodeWithContentDescription("Butter: Menge erhöhen").assertIsDisplayed()
    }

    @Test
    fun `FA-308 Einträge anderer bewegen die Liste nicht, eigenes Scrollen gilt`() {
        showList(online = false, more = 20)
        input.performTextInput("Brot")
        input.performImeAction()
        waitFor("Brot")
        repeat(8) { itemList.performTouchInput { swipeDown() } }
        compose.onNodeWithText("Milch").assertIsDisplayed()
        input.performTextInput("Mü")
        waitFor("Müsli")
        runBlocking { store.addItem(LIST, "Von Ben") }
        waitFor("Offline · 2 Änderungen ausstehend")
        compose.waitForIdle()
        compose.onNodeWithText("Milch").assertIsDisplayed()
    }

    @Test
    fun `FA-303 Löschen und rückgängig machen`() {
        showList()
        compose.onNodeWithContentDescription("Milch: Löschen").performClick()
        waitFor("Rückgängig")
        compose.onNodeWithText("Rückgängig").performClick()
        compose.waitUntil(5000) { compose.onAllNodes(hasContentDescription("Milch: Löschen")).fetchSemanticsNodes().size == 1 }
        assertEquals(listOf("1 Milch"), runBlocking { store.shown() })
    }

    @Test
    fun `FA-402, FA-403 Vorschlag antippen fügt sofort hinzu, Tippen allein nicht`() {
        showList()
        input.performTextInput("Müsli")
        compose.waitForIdle()
        assertEquals(1, runBlocking { store.itemsNow().size })
        // Der Vorschlag, nicht das Eingabefeld mit demselben Text
        compose.onNode(hasText("Müsli") and !hasSetTextAction()).assertHeightIsAtLeast(56.dp).performClick()
        compose.waitUntil(5000) { runBlocking { store.itemsNow().size } == 2 }
    }

    @Test
    fun `FA-1003 Gesprochenes kommt sofort auf die Liste, Getipptes bleibt stehen`() {
        installSpeechRecognizer()
        showList()
        input.performTextInput("Bro")
        speak("Eier und milch und Butter", "Eier")
        waitFor("Butter")
        assertEquals(listOf("1 Milch", "1 Eier", "1 Butter"), runBlocking { store.shown() })
        input.assertTextContains("Bro")
    }

    @Test
    fun `FA-201, FA-202 Neue Liste wird angelegt und angezeigt`() {
        showList()
        compose.onNodeWithContentDescription("Neuer Einkaufzettel").performClick()
        compose.onNode(hasSetTextAction() and hasText("Name")).performTextInput("Baumarkt")
        compose.onNodeWithText("Erstellen").performClick()
        waitFor("Nichts einzukaufen.\nFüge unten den ersten Artikel hinzu.")
        // Der Name steht nur im Tab, nicht zusätzlich als Titel.
        compose.onNodeWithText("Baumarkt").assertIsDisplayed()
        compose.onNodeWithText("Supermarkt").performClick()
        waitFor("Milch")
    }

    @Test
    fun `FA-204 Admin löscht Einkaufzettel nach Rückfrage`() {
        showList(admin = true)
        runBlocking { store.createList("Baumarkt") }
        waitFor("Baumarkt")
        compose.onNodeWithText("Baumarkt").performClick()
        waitFor("Nichts einzukaufen.\nFüge unten den ersten Artikel hinzu.")

        compose.onNodeWithText("Baumarkt").performTouchInput { longClick() }
        compose.onNodeWithText("„Baumarkt“ löschen?").assertIsDisplayed()
        compose.onNodeWithText("Abbrechen").performClick()
        assertEquals(2, runBlocking { store.lists.first().size })

        // Der gezeigte letzte Tab fällt weg, danach steht die übrige Liste da.
        compose.onNodeWithText("Baumarkt").performTouchInput { longClick() }
        compose.onNodeWithText("Einkaufzettel löschen").performClick()
        compose.waitUntil(5000) { compose.onAllNodes(hasText("Baumarkt")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Milch").assertIsDisplayed()

        // Bei nur einer Liste steht der Name als Titel da.
        compose.onNodeWithText("Supermarkt").performTouchInput { longClick() }
        compose.onNodeWithText("Der Einkaufzettel verschwindet mit 1 Artikel bei allen. Das lässt sich nicht rückgängig machen.").assertIsDisplayed()
        compose.onNodeWithText("Einkaufzettel löschen").performClick()
        waitFor("Noch kein Einkaufzettel vorhanden.\nLege oben den ersten an.")
    }

    @Test
    fun `FA-204 Ohne Admin-Recht bewirkt langes Drücken nichts`() {
        showList()
        compose.onNodeWithText("Supermarkt").performTouchInput { longClick() }
        compose.onNodeWithText("„Supermarkt“ löschen?").assertDoesNotExist()
        runBlocking { store.createList("Baumarkt") }
        waitFor("Baumarkt")
        compose.onNodeWithText("Baumarkt").performTouchInput { longClick() }
        compose.onNodeWithText("„Baumarkt“ löschen?").assertDoesNotExist()
    }

    private fun clipboard() =
        compose.activity.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString()

    @Test
    fun `FA-309 Langes Drücken kopiert den Namen oder verschiebt den Eintrag`() {
        showList()
        compose.onNodeWithText("Milch").performTouchInput { longClick() }
        compose.onNodeWithText("Verschieben in", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Kopieren").performClick()
        compose.waitForIdle()
        assertEquals("Milch", clipboard())
        compose.onNodeWithText("Kopieren").assertDoesNotExist()

        val lists = runBlocking { listOf("Baumarkt", "Drogerie").map { store.createList(it)!! } }
        waitFor("Drogerie")
        compose.onNodeWithText("Milch").performTouchInput { longClick() }
        compose.onNodeWithText("Verschieben in „Supermarkt“").assertDoesNotExist()
        compose.onNodeWithText("Verschieben in „Baumarkt“").assertIsDisplayed()
        compose.onNodeWithText("Verschieben in „Drogerie“").performClick()
        waitFor("Nichts einzukaufen.\nFüge unten den ersten Artikel hinzu.")
        assertEquals(listOf("Milch"), runBlocking { store.itemsNow(lists[1]).map { it.name } })
    }

    @Test
    fun `FA-309 Ein Eintrag, der gerade gelöscht wird, hat kein Menü`() {
        showList()
        compose.onNodeWithContentDescription("Milch: Löschen").performClick()
        waitFor("Rückgängig")
        compose.onNodeWithText("Milch").performTouchInput { longClick() }
        compose.onNodeWithText("Kopieren").assertDoesNotExist()
    }

    @Test
    fun `FA-309 Menü bei fester Produktauswahl, mit und ohne Optionen`() {
        showList(catalog = true)
        runBlocking {
            store.addProduct(LIST, "Nuggets (6er)")
            store.addItem(LIST, "Servietten")
        }
        waitFor("Servietten")
        compose.onNodeWithText("Servietten").performTouchInput { longClick() }
        compose.onNodeWithText("Kopieren").performClick()
        compose.waitForIdle()
        assertEquals("Servietten", clipboard())
        compose.onNodeWithText("6er").performTouchInput { longClick() }
        compose.onNodeWithText("Übernehmen").assertDoesNotExist()
        compose.onNodeWithText("Kopieren").performClick()
        compose.waitForIdle()
        assertEquals("Nuggets (6er)", clipboard())
    }

    @Test
    fun `FA-1201 Neue Liste mit fester Produktauswahl`() {
        showList(catalog = true)
        compose.onNodeWithContentDescription("Neuer Einkaufzettel").performClick()
        compose.onNodeWithText("Produkte von Burgerladen zur Auswahl").performClick()
        compose.onNode(hasSetTextAction() and hasText("Name")).assertTextContains("Burgerladen").performTextReplacement("Freitag")
        compose.onNodeWithText("Erstellen").performClick()
        waitFor("Freitag")
        assertEquals(listOf(burgers.id, burgers.id), runBlocking { store.lists.first().map { it.catalog } })
    }

    @Test
    fun `FA-1202, FA-1203 Kachel antippen, Optionen wählen und hinzufügen`() {
        showList(catalog = true)
        itemList.performScrollToNode(hasText("Royal"))
        compose.onNodeWithText("Royal").performClick()
        waitFor("Hinzufügen")
        compose.onNodeWithText("Ketchup").assertDoesNotExist()
        compose.onNodeWithText("Menü").performClick()
        compose.onNodeWithText("Ketchup").performClick()
        compose.onNode(hasText("Hinzufügen") and !hasSetTextAction()).performClick()
        compose.waitUntil(5000) { compose.onAllNodes(hasContentDescription("1 gewählt")).fetchSemanticsNodes().size == 1 }
        itemList.performTouchInput { swipeDown() }
        waitFor("Menü, Ketchup")
        assertEquals(listOf("1 Royal (Menü, Ketchup)"), runBlocking { store.shown() })
    }

    @Test
    fun `FA-1202 Produkt ohne Optionen kommt mit einem Antippen auf die Liste`() {
        showList(catalog = true)
        repeat(2) {
            // Die Kachel steht unten, nach dem ersten Mal trägt oben auch eine Zeile diesen Namen.
            itemList.performTouchInput { swipeUp() }
            compose.onAllNodesWithText("Pommes").onLast().performClick()
            compose.waitForIdle()
        }
        compose.waitUntil(5000) { runBlocking { store.shown() } == listOf("2 Pommes") }
    }

    @Test
    fun `FA-1204 Optionen eines Eintrags ändern und löschen`() {
        showList(catalog = true)
        runBlocking { store.addProduct(LIST, "Nuggets (6er)") }
        waitFor("6er")
        compose.onNodeWithText("6er").performClick()
        waitFor("Übernehmen")
        compose.onNodeWithText("9er").performClick()
        compose.onNodeWithText("Übernehmen").performClick()
        waitFor("9er")
        assertEquals(listOf("1 Nuggets (9er)"), runBlocking { store.shown() })

        compose.onNodeWithText("9er").performClick()
        waitFor("Löschen")
        compose.onNodeWithText("Löschen").performClick()
        waitFor("Rückgängig")
        compose.onNodeWithText("Rückgängig").performClick()
        compose.waitUntil(5000) { runBlocking { store.itemsNow().single().deleteAt } == null }
    }

    @Test
    fun `FA-1203 Fester Inhalt steht im Blatt und beim gewählten Produkt`() {
        showList(catalog = true)
        runBlocking { store.addProduct(LIST, "Kindermenü (Ketchup)") }
        waitFor("Burger, Saft · Ketchup")
        compose.onNodeWithText("Burger, Saft · Ketchup").performClick()
        waitFor("Burger, Saft")
        compose.onNodeWithText("Mayo").performClick()
        compose.onNodeWithText("Übernehmen").performClick()
        waitFor("Burger, Saft · Mayo")
        assertEquals(listOf("1 Kindermenü (Mayo)"), runBlocking { store.shown() })
    }

    @Test
    fun `FA-1205 Eingabefeld schlägt alle Produkte vor und nimmt freien Text`() {
        showList(catalog = true)
        input.performTextInput("cola")
        waitFor("Cola Zero 0,5l")
        compose.onNodeWithText("Cola Zero 0,5l").performClick()
        compose.waitUntil(5000) { runBlocking { store.shown() } == listOf("1 Cola Zero 0,5l") }
        input.assertTextContains("")

        // Genau getippt gilt es als Produkt, sonst als freier Text.
        input.performTextInput("cola zero 0,5l")
        input.performImeAction()
        compose.waitUntil(5000) { runBlocking { store.shown() } == listOf("2 Cola Zero 0,5l") }
        input.performTextInput("Servietten")
        input.performImeAction()
        waitFor("Servietten")
        assertEquals(listOf("2 Cola Zero 0,5l", "1 Servietten"), runBlocking { store.shown() })
    }

    @Test
    fun `FA-1205 Vorschlag mit Optionen öffnet das Auswahlblatt`() {
        showList(catalog = true)
        input.performTextInput("nugg")
        compose.onAllNodesWithText("Nuggets").onLast().performClick()
        waitFor("9er")
        compose.onNodeWithText("9er").performClick()
        compose.onNode(hasText("Hinzufügen") and !hasSetTextAction()).performClick()
        compose.waitUntil(5000) { runBlocking { store.shown() } == listOf("1 Nuggets (9er)") }
    }

    @Test
    fun `FA-1205 Produkte ohne Kachel haben auch Optionen`() {
        showList(catalog = true)
        input.performTextInput("eis")
        compose.onNodeWithText("Eis mit Cola").performClick()
        waitFor("Sahne")
        compose.onNodeWithText("Sahne").performClick()
        compose.onNode(hasText("Hinzufügen") and !hasSetTextAction()).performClick()
        compose.waitUntil(5000) { runBlocking { store.shown() } == listOf("1 Eis mit Cola (Sahne)") }
        waitFor("Sahne")
        compose.onNodeWithText("Sahne").performClick()
        waitFor("Übernehmen")
    }

    @Test
    fun `FA-1205 Gesprochenes kommt mit den üblichen Optionen auf die Liste`() {
        installSpeechRecognizer()
        showList(catalog = true)
        speak("nuggets und Servietten")
        compose.waitUntil(5000) { runBlocking { store.shown() }.toSet() == setOf("1 Nuggets (6er)", "1 Servietten") }
    }

    @Test
    fun `FA-1204 Fremder Eintrag auf der Liste bleibt sichtbar und löschbar`() {
        showList(catalog = true)
        runBlocking { store.addItem(LIST, "Servietten") }
        waitFor("Servietten")
        compose.onNodeWithContentDescription("Servietten: Löschen").performClick()
        waitFor("Rückgängig")
    }

    @Test
    fun `FA-502 Fehlendes Netz und offene Änderungen sind sichtbar`() {
        showList(online = false)
        compose.onNodeWithText("Offline").assertIsDisplayed()
        compose.onNodeWithContentDescription("Milch: Menge erhöhen").performClick()
        waitFor("Offline · 1 Änderung ausstehend")
    }

    @Test
    fun `FA-1002 Geteilter Text lässt sich vor dem Hinzufügen ändern`() {
        var result: Pair<String, List<String>>? = null
        val lists = listOf(ShoppingList(LIST, "Supermarkt", 0), ShoppingList("b", "Baumarkt", 1))
        val restoration = StateRestorationTester(compose)
        restoration.setContent { ShareScreen(listOf("Milch", "Brot", "Salz"), lists, LIST) { list, names -> result = list to names } }
        compose.onNodeWithContentDescription("Brot").performClick()
        compose.onNode(hasSetTextAction() and hasText("Salz")).performTextReplacement("Pfeffer")
        compose.onNodeWithText("Baumarkt").performClick()
        // Drehen des Handys
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("2 hinzufügen zu „Baumarkt“").performClick()
        assertEquals("b" to listOf("Milch", "Pfeffer"), result)
    }

    @Test
    fun `FA-702, FA-703, FA-704 Benutzer verwalten`() {
        val users = mutableListOf(ManagedUser(1, "Anna", true, null, "https://x/1"), ManagedUser(2, "Ben", false, null, "https://x/2"))
        var offline = true
        val actions = object : UserActions {
            override suspend fun load() = if (offline) throw IOException() else users.toList()
            override suspend fun save(id: Int?, name: String, isAdmin: Boolean): List<ManagedUser> {
                users.removeAll { it.id == id }
                users += ManagedUser(id ?: 3, name, isAdmin, null, "https://x/3")
                return users.toList()
            }
            override suspend fun delete(id: Int): List<ManagedUser> {
                users.removeAll { it.id == id }
                return users.toList()
            }
            override fun share(user: ManagedUser) = Unit
        }
        compose.setContent { UserAdministration(ownId = 1, actions) {} }
        waitFor("Erneut versuchen")
        offline = false
        compose.onNodeWithText("Erneut versuchen").performClick()
        waitFor("Ben")

        compose.onNodeWithContentDescription("Benutzer anlegen").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Clara")
        compose.onNodeWithText("Darf Benutzer verwalten und Einkaufzettel löschen").performClick()
        compose.onNodeWithText("Speichern").performClick()
        waitFor("Clara")
        assertEquals(true, users.last().isAdmin)

        compose.onNodeWithText("Anna").performClick()
        compose.onNodeWithText("Löschen").assertDoesNotExist()
        compose.onNodeWithText("Abbrechen").performClick()

        compose.onNodeWithText("Ben").performClick()
        compose.onNodeWithText("Löschen").performClick()
        compose.onNodeWithText("Ben löschen?").assertIsDisplayed()
        compose.onNodeWithText("Benutzer löschen").performClick()
        compose.waitUntil(5000) { users.none { it.name == "Ben" } }
    }
}
