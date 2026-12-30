package it.nissel.einkauf.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.nissel.einkauf.ListRequest
import it.nissel.einkauf.R
import it.nissel.einkauf.app
import it.nissel.einkauf.data.AddedItem
import it.nissel.einkauf.data.Catalog
import it.nissel.einkauf.data.Item
import it.nissel.einkauf.data.MAX_ITEM_NAME
import it.nissel.einkauf.data.MAX_LIST_NAME
import it.nissel.einkauf.data.Product
import it.nissel.einkauf.data.ShoppingList
import it.nissel.einkauf.data.Suggestion
import it.nissel.einkauf.data.initialSelection
import it.nissel.einkauf.data.matchingSuggestions
import it.nissel.einkauf.data.spokenItems
import it.nissel.einkauf.sync.Me
import it.nissel.einkauf.update.UpdateState
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class ShoppingState(
    val lists: List<ShoppingList>,
    val items: Map<String, List<Item>>,
    val pending: Int,
    val online: Boolean,
    val catalogs: Map<String, Catalog> = emptyMap(),
)

/** Alles, was der Einkaufzettel auslösen kann. Getrennt von der Anzeige, damit sie sich ohne Server testen lässt. */
interface ShoppingActions {
    suspend fun addItem(listUuid: String, name: String): AddedItem?
    suspend fun createList(name: String, catalog: String?): String?
    suspend fun addProduct(listUuid: String, name: String): AddedItem?
    fun changeProduct(item: Item, name: String)
    fun deleteList(list: ShoppingList)
    fun changeAmount(item: Item, delta: Int)
    fun delete(item: Item)
    fun undoDelete(item: Item)
    fun suggestions(listUuid: String): Flow<List<Suggestion>>
}

@Composable
fun ShoppingRoute(me: Me, request: ListRequest?, requestDone: () -> Unit, openProfile: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val state by remember {
        combine(app.store.lists, app.store.items, app.store.pendingCount, app.sync.online, app.store.catalogs, ::ShoppingState)
    }.collectAsStateWithLifecycle(null)
    val actions = remember {
        object : ShoppingActions {
            override suspend fun addItem(listUuid: String, name: String) = save { app.store.addItem(listUuid, name) }
            override suspend fun createList(name: String, catalog: String?) = save { app.store.createList(name, catalog) }
            override suspend fun addProduct(listUuid: String, name: String) = save { app.store.addProduct(listUuid, name) }
            override fun changeProduct(item: Item, name: String) = change { app.store.changeProduct(item.uuid, name) }
            override fun deleteList(list: ShoppingList) = change { app.store.deleteList(list.uuid) }
            override fun changeAmount(item: Item, delta: Int) = change { app.store.changeAmount(item.uuid, delta) }
            override fun delete(item: Item) = change { app.store.delete(item.uuid) }
            override fun undoDelete(item: Item) = change { app.store.undoDelete(item.uuid) }
            override fun suggestions(listUuid: String) = app.store.suggestions(listUuid)

            private fun change(block: suspend () -> Unit) {
                app.scope.launch { save(block) }
            }

            // Läuft im scope der App: Auch wenn der Bildschirm wechselt, wird die Änderung gespeichert.
            private suspend fun <T> save(block: suspend () -> T): T =
                app.scope.async { block().also { app.sync.request() } }.await()
        }
    }
    val preferences = remember { context.getSharedPreferences("ui", Context.MODE_PRIVATE) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        app.sync.rejected.collect { count ->
            snackbar.showSnackbar(if (count == 1) "Eine Änderung konnte nicht übernommen werden." else "$count Änderungen konnten nicht übernommen werden.")
        }
    }
    val update by app.updater.state.collectAsStateWithLifecycle()
    state?.let {
        ShoppingScreen(
            state = it,
            me = me,
            actions = actions,
            startList = remember { preferences.getString("list", null) },
            onListShown = { uuid -> preferences.edit { putString("list", uuid) } },
            request = request,
            requestDone = requestDone,
            openProfile = openProfile,
            updateReady = update is UpdateState.Ready,
            snackbar = snackbar,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingScreen(
    state: ShoppingState,
    me: Me,
    actions: ShoppingActions,
    startList: String? = null,
    onListShown: (String) -> Unit = {},
    request: ListRequest? = null,
    requestDone: () -> Unit = {},
    openProfile: () -> Unit = {},
    updateReady: Boolean = false,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val lists by rememberUpdatedState(state.lists)
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(lists.indexOfFirst { it.uuid == startList }.coerceAtLeast(0)) { lists.size }
    val focus = remember { FocusRequester() }
    var createList by rememberSaveable { mutableStateOf(false) }
    // UUID der Liste, deren Löschen gerade bestätigt werden soll
    var deleteList by rememberSaveable { mutableStateOf<String?>(null) }
    // Welche Liste gezeigt werden soll, sobald sie in der Datenbank steht.
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    var highlight by remember { mutableStateOf<String?>(null) }
    var added by remember { mutableStateOf<ScrollTarget?>(null) }

    // Wurde die letzte Seite gelöscht, zeigt der Pager noch kurz dahinter.
    val current = state.lists.getOrNull(pager.currentPage) ?: state.lists.lastOrNull()
    val catalog = state.catalogs[current?.catalog]
    var sheet by rememberSaveable(stateSaver = sheetSaver) { mutableStateOf(null) }

    /** Wer über das Eingabefeld sucht, will den Eintrag sehen. Wer Kacheln antippt, will dort weitermachen. */
    fun addProduct(list: ShoppingList, name: String, searched: Boolean) {
        scope.launch {
            val item = actions.addProduct(list.uuid, name)
            if (searched && item != null) added = ScrollTarget(item.uuid)
        }
    }

    fun choose(list: ShoppingList, product: Product, searched: Boolean) {
        val selection = product.initialSelection()
        if (product.options.isEmpty()) {
            addProduct(list, selection.itemName, searched)
        } else {
            sheet = OpenSheet(product.name, selection.options, searched = searched)
        }
    }

    LaunchedEffect(request) {
        if (request == null) return@LaunchedEffect
        target = request.listUuid
        if (request.addItem && lists.isNotEmpty()) {
            delay(100)
            focus.requestFocus()
        }
        requestDone()
    }
    LaunchedEffect(target, state.lists) {
        val index = state.lists.indexOfFirst { it.uuid == target }
        if (index >= 0) {
            pager.scrollToPage(index)
            target = null
        }
    }
    LaunchedEffect(pager) {
        snapshotFlow { lists.getOrNull(pager.settledPage)?.uuid }.collect {
            added = null
            if (it != null) onListShown(it)
        }
    }
    LaunchedEffect(highlight) {
        if (highlight != null) {
            delay(1500)
            highlight = null
        }
    }

    val askDelete: ((ShoppingList) -> Unit)? = if (me.isAdmin) ({ deleteList = it.uuid }) else null
    Scaffold(
        topBar = {
            TopAppBar(
                // Bei mehreren Listen ersetzen die Tabs den Titel, der Platz gehört den Artikeln.
                title = {
                    if (state.lists.size > 1) {
                        ListTabs(state.lists, pager.currentPage, askDelete) { scope.launch { pager.animateScrollToPage(it) } }
                    } else {
                        ListTitle(current, askDelete)
                    }
                },
                expandedHeight = 48.dp,
                actions = {
                    IconButton({ createList = true }) { Icon(painterResource(R.drawable.ic_new_list), "Neuer Einkaufzettel") }
                    IconButton(openProfile) {
                        Box {
                            Avatar(me.name, me.image, 32.dp, Modifier.semantics { contentDescription = "Profil" })
                            if (updateReady) UpdateDot(Modifier.align(Alignment.TopEnd))
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (current != null && catalog != null) {
                ProductBar(catalog, focus, add = { addProduct(current, it, searched = true) }) { choose(current, it, searched = true) }
            } else if (current != null) {
                AddItemBar(current.uuid, state.items[current.uuid].orEmpty(), actions, focus) {
                    added = ScrollTarget(it.uuid)
                    highlight = if (it.created) null else it.uuid
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            SyncHint(state.online, state.pending)
            if (current == null) {
                EmptyHint("Noch kein Einkaufzettel vorhanden.\nLege oben den ersten an.")
            } else {
                HorizontalPager(pager, Modifier.weight(1f), key = { lists.getOrNull(it)?.uuid ?: it }) { page ->
                    val list = state.lists.getOrNull(page) ?: return@HorizontalPager
                    val items = state.items[list.uuid].orEmpty()
                    val pageCatalog = state.catalogs[list.catalog]
                    if (pageCatalog == null) {
                        ItemList(items, highlight, added, actions)
                    } else {
                        CatalogList(pageCatalog, items, added, actions, choose = { choose(list, it, searched = false) }) { item, selection ->
                            sheet = OpenSheet(selection.product.name, selection.options, item.uuid)
                        }
                    }
                }
            }
        }
    }

    sheet?.let { open ->
        if (current != null && catalog != null) {
            CatalogSheet(open, catalog, state.items[current.uuid].orEmpty(), actions, show = { sheet = it }) {
                addProduct(current, it, open.searched)
            }
        }
    }
    if (createList) {
        CreateListDialog(state.catalogs.values.toList(), close = { createList = false }) { name, catalog ->
            createList = false
            scope.launch { target = actions.createList(name, catalog) }
        }
    }
    // Löscht jemand anderes die Liste inzwischen, verschwindet auch die Rückfrage.
    state.lists.firstOrNull { it.uuid == deleteList }?.let { list ->
        DeleteListDialog(list, state.items[list.uuid].orEmpty().count { it.deleteAt == null }, close = { deleteList = null }) {
            deleteList = null
            actions.deleteList(list)
        }
    }
}

private const val DELETE_LIST = "Einkaufzettel löschen"

/** [delete] ist nur für Admins gesetzt und wird durch langes Drücken ausgelöst. Das kann der Tab von Material nicht. */
@Composable
private fun ListTabs(lists: List<ShoppingList>, selected: Int, delete: ((ShoppingList) -> Unit)?, select: (Int) -> Unit) {
    val selectedIndex = selected.coerceAtMost(lists.lastIndex)
    PrimaryScrollableTabRow(selectedIndex, edgePadding = 0.dp, divider = {}) {
        lists.forEachIndexed { index, list ->
            Box(
                Modifier
                    .height(48.dp)
                    .semantics { this.selected = index == selectedIndex }
                    .combinedClickable(
                        role = Role.Tab,
                        onLongClickLabel = DELETE_LIST.takeIf { delete != null },
                        onLongClick = delete?.let { { it(list) } },
                        onClick = { select(index) },
                    )
                    .padding(horizontal = 16.dp),
                Alignment.Center,
            ) {
                Text(
                    list.name,
                    Modifier.widthIn(max = 160.dp),
                    if (index == selectedIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Titel, solange es höchstens eine Liste gibt. Reagiert nur auf langes Drücken und meldet sich deshalb nicht als Schaltfläche. */
@Composable
private fun ListTitle(list: ShoppingList?, delete: ((ShoppingList) -> Unit)?) {
    val haptics = LocalHapticFeedback.current
    val currentDelete by rememberUpdatedState(delete)
    val longPress = if (list == null || delete == null) {
        Modifier
    } else {
        Modifier
            .pointerInput(list) {
                detectTapGestures(onLongPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentDelete?.invoke(list)
                })
            }
            .semantics {
                onLongClick(DELETE_LIST) {
                    currentDelete?.invoke(list)
                    true
                }
            }
    }
    Box(longPress.heightIn(min = 48.dp), Alignment.CenterStart) {
        Text(list?.name ?: "Einkauf", maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun UpdateDot(modifier: Modifier) {
    Surface(modifier.semantics { contentDescription = "Update bereit" }, MaterialTheme.shapes.extraLarge, MaterialTheme.colorScheme.error) {
        Box(Modifier.padding(5.dp))
    }
}

/** Ruhiger Hinweis auf fehlendes Netz und Änderungen, die noch nicht beim Server sind. */
@Composable
private fun SyncHint(online: Boolean, pending: Int) {
    val changes = if (pending == 1) "1 Änderung ausstehend" else "$pending Änderungen ausstehend"
    // Online sind Änderungen meist in Sekundenbruchteilen übertragen, dann soll nichts aufblitzen.
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(online, pending > 0) {
        slow = false
        if (online && pending > 0) {
            delay(5000)
            slow = true
        }
    }
    AnimatedVisibility(!online || slow) {
        Text(
            if (online) changes else if (pending > 0) "Offline · $changes" else "Offline",
            Modifier.fillMaxWidth().padding(16.dp, 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
            MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** Eintrag, der zu sehen sein soll. Bewusst ohne equals: Wer denselben Artikel erneut hinzufügt, scrollt erneut hin. */
class ScrollTarget(val uuid: String)

@Composable
private fun ItemList(items: List<Item>, highlight: String?, added: ScrollTarget?, actions: ShoppingActions) {
    if (items.isEmpty()) return EmptyHint("Nichts einzukaufen.\nFüge unten den ersten Artikel hinzu.")
    val listState = rememberLazyListState()
    val currentItems by rememberUpdatedState(items)
    LaunchedEffect(added, items.any { it.uuid == added?.uuid }) {
        fun index() = currentItems.indexOfFirst { it.uuid == added?.uuid }
        if (index() < 0) return@LaunchedEffect
        val follow = launch {
            listState.animateScrollToItem(index())
            // Tastatur und Vorschläge ändern die Höhe, nach dem Sprechen oft erst jetzt. Der Eintrag bleibt trotzdem im Blick.
            snapshotFlow { listState.layoutInfo.viewportSize.height }.collect { if (index() >= 0) listState.scrollToItem(index()) }
        }
        // Wer selbst scrollt, bestimmt ab da die Stelle.
        listState.interactionSource.interactions.first { it is DragInteraction.Start }
        follow.cancel()
    }
    LazyColumn(Modifier.fillMaxSize(), listState, PaddingValues(12.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items, key = { it.uuid }) { item ->
            ItemRow(item, item.uuid == highlight, actions, Modifier.animateItem())
        }
    }
}

@Composable
private fun ItemRow(item: Item, highlighted: Boolean, actions: ShoppingActions, modifier: Modifier) {
    val deleting = item.deleteAt != null
    val color by animateColorAsState(
        if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        tween(if (highlighted) 100 else 600),
        label = "Hervorhebung",
    )
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = color)) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.name,
                Modifier.weight(1f).padding(vertical = 14.dp),
                if (deleting) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (deleting) TextDecoration.LineThrough else null,
            )
            if (deleting) {
                TextButton({ actions.undoDelete(item) }) {
                    Icon(painterResource(R.drawable.ic_undo), null, Modifier.padding(end = 8.dp))
                    Text("Rückgängig")
                }
            } else {
                IconButton({ actions.changeAmount(item, -1) }, enabled = item.amount > 1) {
                    Icon(painterResource(R.drawable.ic_remove), "${item.name}: Menge verringern")
                }
                Text(
                    item.amount.toString(),
                    Modifier.widthIn(min = 24.dp).semantics { contentDescription = "Menge ${item.amount}" },
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                IconButton({ actions.changeAmount(item, 1) }) {
                    Icon(painterResource(R.drawable.ic_add), "${item.name}: Menge erhöhen")
                }
                IconButton({ actions.delete(item) }) {
                    Icon(painterResource(R.drawable.ic_delete), "${item.name}: Löschen")
                }
            }
        }
    }
}

@Composable
private fun AddItemBar(listUuid: String, items: List<Item>, actions: ShoppingActions, focus: FocusRequester, onAdded: (AddedItem) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val suggestions by remember(listUuid) { actions.suggestions(listUuid) }.collectAsStateWithLifecycle(emptyList())
    val currentItems by rememberUpdatedState(items)
    val matches by remember { derivedStateOf { matchingSuggestions(text, suggestions, currentItems) } }

    fun add(name: String) {
        if (name.isBlank()) return
        // Feld sofort leeren, damit der nächste Artikel getippt werden kann.
        text = ""
        scope.launch { actions.addItem(listUuid, name)?.let(onAdded) }
    }

    InputBar(text, { text = it }, focus, matches, key = { it }, submit = ::add, spoken = { spoken ->
        // Nacheinander, damit die Reihenfolge stimmt. Schon Getipptes bleibt im Feld.
        scope.launch { spoken.forEach { name -> actions.addItem(listUuid, name)?.let(onAdded) } }
    }) { name ->
        SuggestionChip({ add(name) }, { SuggestionText(name) }, Modifier.heightIn(min = 56.dp))
    }
}

/** Eingabefeld zu einer festen Produktauswahl: schlägt alle Produkte mit Foto vor und nimmt auch jeden anderen Text an. */
@Composable
private fun ProductBar(catalog: Catalog, focus: FocusRequester, add: (String) -> Unit, choose: (Product) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val matches = remember(catalog, text) { catalog.matching(text) }

    fun submit(name: String) {
        if (name.isBlank()) return
        text = ""
        val product = catalog.productNamed(name)
        if (product != null) choose(product) else add(name)
    }

    // Beim Sprechen können es mehrere sein, deshalb ohne Auswahlblatt mit den üblichen Optionen.
    InputBar(text, { text = it }, focus, matches, key = { it.name }, submit = ::submit, spoken = { spoken ->
        spoken.forEach { add(catalog.productNamed(it)?.initialSelection()?.itemName ?: it) }
    }) { product ->
        SuggestionChip(
            { submit(product.name) },
            { SuggestionText(product.name) },
            Modifier.heightIn(min = 56.dp),
            icon = { ProductPhoto(product.name, product.photo, Modifier.size(44.dp)) },
        )
    }
}

@Composable
private fun SuggestionText(name: String) {
    Text(name, Modifier.widthIn(max = 240.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
}

/** Eingabefeld am unteren Rand mit Vorschlägen darüber. */
@Composable
private fun <T : Any> InputBar(
    text: String,
    onText: (String) -> Unit,
    focus: FocusRequester,
    matches: List<T>,
    key: (T) -> String,
    submit: (String) -> Unit,
    spoken: (List<String>) -> Unit,
    chip: @Composable (T) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
        Column(Modifier.navigationBarsPadding().imePadding().padding(vertical = 8.dp)) {
            if (matches.isNotEmpty()) {
                LazyRow(Modifier.padding(bottom = 8.dp), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(matches, key = key) { chip(it) }
                }
            }
            Row(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                OutlinedTextField(
                    text,
                    { onText(it.take(MAX_ITEM_NAME)) },
                    Modifier.weight(1f).focusRequester(focus),
                    placeholder = { Text("Artikel hinzufügen") },
                    trailingIcon = { SpeechButton { spoken(spokenItems(it)) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit(text) }),
                )
                FilledIconButton({ submit(text) }, enabled = text.isNotBlank()) { Icon(painterResource(R.drawable.ic_add), "Hinzufügen") }
            }
        }
    }
}

/** Spracherkennung des Handys. Gesprochenes kommt sofort auf die Liste, anders als Getipptes. Fehlt sie, fehlt auch das Mikrofon. */
@Composable
private fun SpeechButton(onText: (String) -> Unit) {
    val context = LocalContext.current
    val intent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "de-DE")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Was fehlt?")
    }
    val available = remember { intent.resolveActivity(context.packageManager) != null }
    if (!available) return
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !spoken.isNullOrBlank()) onText(spoken)
    }
    IconButton({
        try {
            launcher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            // Spracherkennung wurde inzwischen entfernt.
        }
    }) { Icon(painterResource(R.drawable.ic_mic), "Sprechen") }
}

@Composable
private fun CreateListDialog(catalogs: List<Catalog>, close: () -> Unit, create: (String, String?) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var catalog by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Neuer Einkaufzettel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name,
                    { name = it.take(MAX_LIST_NAME) },
                    Modifier.focusRequester(focus),
                    label = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) create(name, catalog) }),
                )
                catalogs.forEach { option ->
                    val selected = option.id == catalog
                    Row(
                        Modifier.fillMaxWidth().toggleable(selected, role = Role.Checkbox) {
                            catalog = if (it) option.id else null
                            if (it && name.isBlank()) name = option.name
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(selected, null, Modifier.padding(12.dp))
                        Text("Produkte von ${option.name} zur Auswahl")
                    }
                }
            }
        },
        confirmButton = { TextButton({ create(name, catalog) }, enabled = name.isNotBlank()) { Text("Erstellen") } },
        dismissButton = { TextButton(close) { Text("Abbrechen") } },
    )
}

@Composable
private fun DeleteListDialog(list: ShoppingList, itemCount: Int, close: () -> Unit, delete: () -> Unit) {
    val content = when (itemCount) {
        0 -> "Der Einkaufzettel verschwindet"
        1 -> "Der Einkaufzettel verschwindet mit 1 Artikel"
        else -> "Der Einkaufzettel verschwindet mit $itemCount Artikeln"
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("„${list.name}“ löschen?") },
        text = { Text("$content bei allen. Das lässt sich nicht rückgängig machen.") },
        confirmButton = { TextButton(delete) { Text(DELETE_LIST, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(close) { Text("Abbrechen") } },
    )
}
