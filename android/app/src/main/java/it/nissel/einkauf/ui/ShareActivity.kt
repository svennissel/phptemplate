package it.nissel.einkauf.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import it.nissel.einkauf.app
import it.nissel.einkauf.data.ShoppingList
import it.nissel.einkauf.data.itemsFromText
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Nimmt Text aus anderen Apps an, zeigt ihn als Artikel zur Auswahl und fügt sie einer Liste hinzu. */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val names = itemsFromText(intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty())
        lifecycleScope.launch {
            val session = app.store.session.first()
            if (session == null || session.revoked || names.isEmpty()) {
                val message = if (names.isEmpty()) "Kein Text zum Hinzufügen gefunden." else "Bitte zuerst in der App anmelden."
                Toast.makeText(this@ShareActivity, message, Toast.LENGTH_LONG).show()
                return@launch finish()
            }
            val shown = getSharedPreferences("ui", MODE_PRIVATE).getString("list", null)
            setContent {
                EinkaufTheme {
                    val lists by app.store.lists.collectAsStateWithLifecycle(emptyList())
                    ShareScreen(names, lists, shown, ::add)
                }
            }
        }
    }

    private fun add(listUuid: String, names: List<String>) {
        lifecycleScope.launch {
            // Läuft auch weiter, wenn die Ansicht geschlossen wird.
            val added = app.scope.async { names.mapNotNull { app.store.addItem(listUuid, it) }.also { app.sync.request() } }.await()
            val new = added.count { it.created }
            val known = added.size - new
            val message = (if (new == 1) "1 Artikel hinzugefügt" else "$new Artikel hinzugefügt") + if (known > 0) ", $known schon vorhanden" else ""
            Toast.makeText(this@ShareActivity, message, Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareScreen(names: List<String>, lists: List<ShoppingList>, startList: String?, add: (String, List<String>) -> Unit) {
    // Übersteht auch das Drehen des Handys.
    val texts = rememberSaveable(saver = listSaver({ it.toList() }, { it.toMutableStateList() })) { names.toMutableStateList() }
    val checked = rememberSaveable(saver = listSaver({ it.toList() }, { it.toMutableStateList() })) { names.map { true }.toMutableStateList() }
    var chosen by rememberSaveable { mutableStateOf(startList) }
    var done by remember { mutableStateOf(false) }
    val list = lists.firstOrNull { it.uuid == chosen } ?: lists.firstOrNull()
    val selection = texts.filterIndexed { index, text -> checked[index] && text.isNotBlank() }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Auf den Einkaufzettel") }) },
        bottomBar = {
            Button(
                {
                    done = true
                    add(list!!.uuid, selection)
                },
                Modifier.navigationBarsPadding().imePadding().fillMaxWidth().padding(16.dp),
                enabled = list != null && selection.isNotEmpty() && !done,
            ) { Text(if (list == null) "Noch kein Einkaufzettel vorhanden" else "${selection.size} hinzufügen zu „${list.name}“") }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(lists, key = { it.uuid }) { FilterChip(it.uuid == list?.uuid, { chosen = it.uuid }, { Text(it.name) }) }
            }
            LazyColumn(contentPadding = PaddingValues(8.dp)) {
                itemsIndexed(texts) { index, text ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked[index], { checked[index] = it }, Modifier.semantics { contentDescription = text })
                        TextField(text, { texts[index] = it }, Modifier.weight(1f).padding(4.dp), singleLine = true)
                    }
                }
            }
        }
    }
}
