package it.nissel.einkauf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import it.nissel.einkauf.R
import it.nissel.einkauf.app
import it.nissel.einkauf.data.Catalog
import it.nissel.einkauf.data.Item
import it.nissel.einkauf.data.Option
import it.nissel.einkauf.data.Product
import it.nissel.einkauf.data.Selection
import it.nissel.einkauf.data.ShoppingList
import it.nissel.einkauf.data.selectionOf

/**
 * Offenes Auswahlblatt. [itemUuid] ist gesetzt, wenn ein vorhandener Eintrag geändert wird, [searched], wenn das Produkt über
 * das Eingabefeld kam.
 */
data class OpenSheet(val product: String, val options: Set<String>, val itemUuid: String? = null, val searched: Boolean = false)

val sheetSaver = listSaver<OpenSheet?, String>(
    save = { sheet -> sheet?.let { listOf(it.product, it.itemUuid.orEmpty(), it.searched.toString()) + it.options }.orEmpty() },
    restore = { OpenSheet(it[0], it.drop(3).toSet(), it[1].ifEmpty { null }, it[2].toBoolean()) },
)

/** Einkaufzettel mit fester Produktauswahl: oben das Gewählte, darunter die wichtigsten Produkte als Kacheln. */
@Composable
fun CatalogList(
    catalog: Catalog,
    items: List<Item>,
    otherLists: List<ShoppingList>,
    added: ScrollTarget?,
    actions: ShoppingActions,
    choose: (Product) -> Unit,
    edit: (Item, Selection) -> Unit,
) {
    val selections = remember(catalog, items) { items.associate { it.uuid to catalog.selectionOf(it.name) } }
    val counts = items.filter { it.deleteAt == null }.groupingBy { selections[it.uuid]?.product?.name }
        .fold(0) { sum, item -> sum + item.amount }
    val gridState = rememberLazyGridState()
    LaunchedEffect(added, items.any { it.uuid == added?.uuid }) {
        val index = items.indexOfFirst { it.uuid == added?.uuid }
        // Davor steht nur die Überschrift.
        if (index >= 0) gridState.animateScrollToItem(index + 1)
    }

    LazyVerticalGrid(
        GridCells.Adaptive(150.dp),
        Modifier.fillMaxSize(),
        gridState,
        contentPadding = PaddingValues(12.dp, 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item("Gewählt", { GridItemSpan(maxLineSpan) }) { Heading("Gewählt") }
        if (items.isEmpty()) {
            item("Leer", { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Noch nichts gewählt.\nTippe unten auf ein Produkt.",
                    Modifier.fillMaxWidth().padding(16.dp),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        items(items, { it.uuid }, { GridItemSpan(maxLineSpan) }) { item ->
            val selection = selections[item.uuid]
            ItemMenu(item, otherLists, actions, Modifier.animateItem()) { openMenu ->
                SelectedRow(item, selection, actions, openMenu) {
                    if (selection != null) edit(item, selection)
                }
            }
        }
        item("Auswahl", { GridItemSpan(maxLineSpan) }) { Heading("Auswahl") }
        items(catalog.products, { "Produkt ${it.name}" }) { product ->
            ProductTile(product, counts[product.name] ?: 0) { choose(product) }
        }
    }
}

/** @param add trägt einen neuen Eintrag mit diesem Namen ein */
@Composable
fun CatalogSheet(
    open: OpenSheet,
    catalog: Catalog,
    items: List<Item>,
    actions: ShoppingActions,
    show: (OpenSheet?) -> Unit,
    add: (String) -> Unit,
) {
    // Hat jemand anderes den Eintrag inzwischen gelöscht oder fehlt das Produkt, schließt sich das Blatt.
    val product = catalog.productNamed(open.product) ?: return
    val edited = open.itemUuid?.let { uuid -> items.firstOrNull { it.uuid == uuid && it.deleteAt == null } ?: return }
    val selection = Selection(product, open.options)
    ProductSheet(
        selection = selection,
        editing = edited != null,
        toggle = { show(open.copy(options = selection.toggle(it).options)) },
        confirm = {
            show(null)
            if (edited == null) add(selection.itemName) else actions.changeProduct(edited, selection.itemName)
        },
        delete = {
            show(null)
            if (edited != null) actions.delete(edited)
        },
        close = { show(null) },
    )
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        Modifier.padding(4.dp, 4.dp).semantics { heading() },
        MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.titleSmall,
    )
}

/** Die Fotos haben weißen Grund, deshalb auch im Dunkelmodus eine weiße Fläche. Ohne Foto der Anfangsbuchstabe. */
@Composable
fun ProductPhoto(name: String, photo: String?, modifier: Modifier) {
    Box(modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.secondaryContainer), Alignment.Center) {
        Text(name.take(1).uppercase(), color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.titleLarge)
        if (photo != null) {
            var loaded by remember(photo) { mutableStateOf(false) }
            AsyncImage(
                LocalContext.current.app.productPhoto(photo),
                null,
                Modifier.fillMaxSize().background(if (loaded) Color.White else Color.Transparent),
                onSuccess = { loaded = true },
                contentScale = ContentScale.Fit,
            )
        }
    }
}

@Composable
private fun ProductTile(product: Product, count: Int, onClick: () -> Unit) {
    OutlinedCard(onClick, Modifier.fillMaxWidth()) {
        Box {
            Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ProductPhoto(product.name, product.photo, Modifier.fillMaxWidth().height(104.dp))
                // Platz für zwei Zeilen, damit die Kacheln einer Reihe gleich hoch sind.
                Box(Modifier.heightIn(min = 48.dp), Alignment.Center) {
                    Text(product.name, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                }
            }
            if (count > 0) {
                Badge(
                    Modifier.align(Alignment.TopEnd).padding(8.dp).semantics { contentDescription = "$count gewählt" },
                    MaterialTheme.colorScheme.primary,
                    MaterialTheme.colorScheme.onPrimary,
                ) { Text("$count", Modifier.padding(4.dp), style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
private fun SelectedRow(item: Item, selection: Selection?, actions: ShoppingActions, openMenu: () -> Unit, edit: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val deleting = item.deleteAt != null
    val gestures = when {
        deleting -> Modifier
        selection != null && selection.product.options.isNotEmpty() -> Modifier.combinedClickable(
            onClickLabel = "Optionen ändern",
            onLongClickLabel = OPEN_ITEM_MENU,
            onLongClick = openMenu,
            onClick = edit,
        )
        else -> Modifier.onLongPress(item.uuid, OPEN_ITEM_MENU, haptics, openMenu)
    }
    val decoration = if (deleting) TextDecoration.LineThrough else null
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).heightIn(min = 64.dp)
                    .then(gestures)
                    .padding(start = 8.dp, top = 6.dp, bottom = 6.dp),
                Arrangement.spacedBy(10.dp),
                Alignment.CenterVertically,
            ) {
                ProductPhoto(item.name, selection?.product?.photo, Modifier.size(52.dp))
                Column {
                    Text(selection?.product?.name ?: item.name, style = MaterialTheme.typography.bodyLarge, textDecoration = decoration)
                    val details = listOfNotNull(selection?.product?.contents, selection?.description?.ifEmpty { null })
                    if (details.isNotEmpty()) {
                        Text(
                            details.joinToString(" · "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            textDecoration = decoration,
                        )
                    }
                }
            }
            if (deleting) {
                TextButton({ actions.undoDelete(item) }) {
                    Icon(painterResource(R.drawable.ic_undo), null, Modifier.padding(end = 8.dp))
                    Text("Rückgängig")
                }
            } else {
                // Bei 1 löscht derselbe Knopf, damit neben Foto und Optionen genug Platz bleibt.
                if (item.amount > 1) {
                    IconButton({ actions.changeAmount(item, -1) }) {
                        Icon(painterResource(R.drawable.ic_remove), "${item.name}: Menge verringern")
                    }
                } else {
                    IconButton({ actions.delete(item) }) { Icon(painterResource(R.drawable.ic_delete), "${item.name}: Löschen") }
                }
                Text(
                    item.amount.toString(),
                    Modifier.widthIn(min = 20.dp).semantics { contentDescription = "Menge ${item.amount}" },
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                IconButton({ actions.changeAmount(item, 1) }) {
                    Icon(painterResource(R.drawable.ic_add), "${item.name}: Menge erhöhen")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProductSheet(
    selection: Selection,
    editing: Boolean,
    toggle: (Option) -> Unit,
    confirm: () -> Unit,
    delete: () -> Unit,
    close: () -> Unit,
) {
    val product = selection.product
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                ProductPhoto(product.name, product.photo, Modifier.size(76.dp))
                Column {
                    Text(product.name, style = MaterialTheme.typography.titleLarge)
                    if (product.contents != null) {
                        Text(product.contents, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            OptionChips(selection, product.options.filter { it.needs == null }, toggle)
            // Optionen, die es nur mit einer anderen gibt, erscheinen erst, wenn diese gewählt ist.
            product.options.filter { it.needs != null && it.needs in selection.options }.groupBy { it.needs }.forEach { (needed, dependent) ->
                Text(
                    "Zu „$needed“",
                    Modifier.padding(top = 12.dp, bottom = 4.dp),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleSmall,
                )
                OptionChips(selection, dependent, toggle)
            }
            Button(confirm, Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 52.dp)) {
                Text(if (editing) "Übernehmen" else "Hinzufügen")
            }
            if (editing) {
                TextButton(delete, Modifier.fillMaxWidth()) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun OptionChips(selection: Selection, options: List<Option>, toggle: (Option) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val selected = option.label in selection.options
            FilterChip(
                selected,
                { toggle(option) },
                { Text(option.label.replaceFirstChar(Char::titlecase), Modifier.padding(vertical = 10.dp)) },
                // Nicht allein durch Farbe erkennbar
                leadingIcon = if (selected) ({ Icon(painterResource(R.drawable.ic_check), null) }) else null,
            )
        }
    }
}
