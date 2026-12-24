package it.nissel.einkauf.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import it.nissel.einkauf.app
import it.nissel.einkauf.ui.EinkaufTheme
import kotlinx.coroutines.launch

/** Auswahl der Liste für ein Widget. */
class WidgetConfigActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        setResult(Activity.RESULT_CANCELED, result)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()

        setContent {
            EinkaufTheme {
                val lists by app.store.lists.collectAsStateWithLifecycle(emptyList())
                Scaffold(topBar = { TopAppBar(title = { Text("Welcher Einkaufzettel?") }) }) { padding ->
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                        items(lists, key = { it.uuid }) { list ->
                            ListItem({ Text(list.name) }, Modifier.clickable { select(widgetId, list.uuid, result) })
                        }
                    }
                }
            }
        }
    }

    private fun select(widgetId: Int, listUuid: String, result: Intent) {
        lifecycleScope.launch {
            val id = GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(widgetId)
            updateAppWidgetState(this@WidgetConfigActivity, id) { it[listKey] = listUuid }
            ListWidget().update(this@WidgetConfigActivity, id)
            setResult(Activity.RESULT_OK, result)
            finish()
        }
    }
}
