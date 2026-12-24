package it.nissel.einkauf.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.components.Scaffold
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import it.nissel.einkauf.EinkaufApp
import it.nissel.einkauf.MainActivity
import it.nissel.einkauf.R
import it.nissel.einkauf.app
import it.nissel.einkauf.data.Item
import it.nissel.einkauf.data.ShoppingList
import it.nissel.einkauf.sync.SyncWorker
import it.nissel.einkauf.ui.glanceColors
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first

val listKey = stringPreferencesKey("list")

data class WidgetData(val signedIn: Boolean, val lists: List<ShoppingList>, val items: Map<String, List<Item>>, val lastSync: Long?)

private fun widgetData(app: EinkaufApp): Flow<WidgetData> =
    combine(app.store.session, app.store.lists, app.store.items, app.store.lastSync) { session, lists, items, lastSync ->
        WidgetData(session != null, lists, items.mapValues { (_, list) -> list.filter { it.deleteAt == null } }, lastSync)
    }

/** Zeigt einen Einkaufzettel. Löschen geht nur in der App, weil hier kein „Rückgängig“ möglich ist. */
class ListWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = widgetData(context.app)
        val initial = data.first()
        provideContent {
            val current by data.collectAsState(initial)
            GlanceTheme(glanceColors) { Content(context, current, currentState(listKey)) }
        }
    }

    @Composable
    private fun Content(context: Context, data: WidgetData, selected: String?) {
        val list = data.lists.firstOrNull { it.uuid == selected } ?: data.lists.firstOrNull()
        val items = data.items[list?.uuid].orEmpty()
        val open = actionStartActivity(MainActivity.openList(context, list?.uuid, addItem = false))
        Scaffold(horizontalPadding = 12.dp, titleBar = { Title(context, list, data.lastSync) }) {
            when {
                !data.signedIn -> Hint("Bitte zuerst in der App anmelden.", open)
                items.isEmpty() -> Hint("Nichts einzukaufen.", open)
                else -> LazyColumn(GlanceModifier.fillMaxSize()) {
                    items(items, itemId = { it.uuid.hashCode().toLong() }) { item ->
                        Row(GlanceModifier.fillMaxWidth().padding(vertical = 5.dp).clickable(open)) {
                            Text(item.name, GlanceModifier.defaultWeight(), TextStyle(GlanceTheme.colors.onSurface, 15.sp), maxLines = 1)
                            if (item.amount > 1) {
                                Text("${item.amount} ×", style = TextStyle(GlanceTheme.colors.primary, 15.sp, FontWeight.Bold))
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Title(context: Context, list: ShoppingList?, lastSync: Long?) {
        val add = actionStartActivity(MainActivity.openList(context, list?.uuid, addItem = true))
        val open = actionStartActivity(MainActivity.openList(context, list?.uuid, addItem = false))
        Row(GlanceModifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight().clickable(open)) {
                Text(list?.name ?: "Einkauf", style = TextStyle(GlanceTheme.colors.primary, 16.sp, FontWeight.Bold), maxLines = 1)
                if (lastSync != null) {
                    Text("Stand ${syncTime(lastSync, System.currentTimeMillis())}", style = TextStyle(GlanceTheme.colors.onSurfaceVariant, 11.sp))
                }
            }
            Image(
                ImageProvider(R.drawable.ic_add),
                contentDescription = "Artikel hinzufügen",
                modifier = GlanceModifier.size(48.dp).padding(12.dp).clickable(add),
                colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
            )
        }
    }

    @Composable
    private fun Hint(text: String, open: Action) {
        Text(text, GlanceModifier.fillMaxSize().clickable(open), TextStyle(GlanceTheme.colors.onSurfaceVariant, 14.sp))
    }
}

class ListWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = ListWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        SyncWorker.startPeriodic(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        SyncWorker.stopPeriodic(context)
    }
}

/** Nur die Uhrzeit, solange der Abgleich von heute ist, sonst auch das Datum. */
fun syncTime(time: Long, now: Long): String {
    val day = DateFormat.getDateInstance(DateFormat.SHORT)
    val format = if (day.format(Date(time)) == day.format(Date(now))) DateFormat.getTimeInstance(DateFormat.SHORT)
    else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
    return format.format(Date(time))
}

suspend fun updateWidgets(context: Context) {
    if (GlanceAppWidgetManager(context).getGlanceIds(ListWidget::class.java).isNotEmpty()) ListWidget().updateAll(context)
}

/** Überträgt jede lokale Änderung auf die Widgets, solange die App läuft. */
@OptIn(FlowPreview::class)
suspend fun keepWidgetsCurrent(app: EinkaufApp) {
    widgetData(app).debounce(300).collect { updateWidgets(app) }
}
