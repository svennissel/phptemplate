package it.nissel.einkauf.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import it.nissel.einkauf.data.Item
import it.nissel.einkauf.data.ShoppingList

const val OPEN_ITEM_MENU = "Kopieren oder verschieben"

/** Menü eines Eintrags: kopieren oder auf eine der [otherLists] verschieben. [content] öffnet es durch langes Drücken. */
@Composable
fun ItemMenu(item: Item, otherLists: List<ShoppingList>, actions: ShoppingActions, modifier: Modifier, content: @Composable (open: () -> Unit) -> Unit) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        content { open = true }
        DropdownMenu(open && item.deleteAt == null, { open = false }) {
            DropdownMenuItem({ Text("Kopieren") }, {
                open = false
                copyText(context, item.name)
            })
            otherLists.forEach { list ->
                DropdownMenuItem({ Text("Verschieben in „${list.name}“") }, {
                    open = false
                    actions.moveItem(item, list)
                })
            }
        }
    }
}

private fun copyText(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Artikel", text))
    // Ab Android 13 bestätigt das System das Kopieren selbst.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, "Kopiert", Toast.LENGTH_SHORT).show()
}

/** Reagiert nur auf langes Drücken und meldet sich deshalb nicht als Schaltfläche. */
fun Modifier.onLongPress(key: Any, label: String, haptics: HapticFeedback, action: () -> Unit): Modifier =
    pointerInput(key) {
        detectTapGestures(onLongPress = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            action()
        })
    }.semantics(mergeDescendants = true) {
        onLongClick(label) {
            action()
            true
        }
    }
