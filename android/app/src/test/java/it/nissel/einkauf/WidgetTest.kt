package it.nissel.einkauf

import androidx.glance.GlanceTheme
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.testing.unit.hasRunCallbackClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import it.nissel.einkauf.data.Item
import it.nissel.einkauf.ui.glanceColors
import it.nissel.einkauf.widget.DeleteAction
import it.nissel.einkauf.widget.ItemRow
import it.nissel.einkauf.widget.itemParameter
import it.nissel.einkauf.widget.undoParameter
import org.junit.Test
import org.junit.runner.RunWith

/** FA-1001, FA-1008 */
@RunWith(AndroidJUnit4::class)
class WidgetTest {
    private fun row(item: Item, description: String, undo: Boolean) = runGlanceAppWidgetUnitTest {
        setContext(ApplicationProvider.getApplicationContext())
        provideComposable { GlanceTheme(glanceColors) { ItemRow(item, 1, actionStartActivity<MainActivity>()) } }
        onNode(hasText("3")).assertExists()
        onNode(hasText("Milch")).assertExists()
        onNode(hasContentDescription(description))
            .assert(hasRunCallbackClickAction<DeleteAction>(actionParametersOf(itemParameter to MILK, undoParameter to undo)))
    }

    private val milk = Item(MILK, LIST, "Milch", 3, 1, 0)

    @Test
    fun `Ein Eintrag zeigt Menge und Löschen`() = row(milk, "Milch: Löschen", undo = false)

    @Test
    fun `Ein gelöschter Eintrag lässt sich zurückholen`() = row(milk.copy(deleteAt = 1), "Milch: Rückgängig", undo = true)
}
