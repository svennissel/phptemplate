package it.nissel.einkauf

import androidx.compose.ui.geometry.Offset
import it.nissel.einkauf.data.Item
import it.nissel.einkauf.data.Suggestion
import it.nissel.einkauf.data.itemKey
import it.nissel.einkauf.data.itemsFromText
import it.nissel.einkauf.data.matchingSuggestions
import it.nissel.einkauf.data.spokenItems
import it.nissel.einkauf.sync.accessFromLink
import it.nissel.einkauf.ui.CropArea
import it.nissel.einkauf.widget.syncTime
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextTest {
    @Test
    fun `FA-307 Vergleich ignoriert Leerraum und Schreibung, aber keine Umlaute`() {
        assertEquals(itemKey("Bio Milch"), itemKey("  bio \t MILCH"))
        assertNotEquals(itemKey("Öl"), itemKey("Ol"))
    }

    @Test
    fun `FA-401 Vorschläge enthalten den Text, nicht aber Vorhandenes`() {
        val all = listOf("Milch", "Buttermilch", "Öl", "Käse").mapIndexed { i, name -> Suggestion(LIST, name, 9 - i, 0) }
        val present = Item("a", LIST, "milch", 1, null, 0)
        assertEquals(listOf("Milch", "Buttermilch"), matchingSuggestions("MIL", all, emptyList()))
        assertEquals(listOf("Buttermilch"), matchingSuggestions("mil", all, listOf(present)))
        assertEquals(listOf("Milch", "Buttermilch"), matchingSuggestions("mil", all, listOf(present.copy(deleteAt = 1))))
        assertEquals(listOf("Öl"), matchingSuggestions("ol", all, emptyList()))
        assertEquals(emptyList<String>(), matchingSuggestions(" ", all, emptyList()))
        val many = List(20) { Suggestion(LIST, "Sorte $it", 1, 0) }
        assertEquals(10, matchingSuggestions("sorte", many, emptyList()).size)
    }

    @Test
    fun `FA-1002 Geteilter Text wird zeilenweise zu Artikeln`() {
        val text = "- Milch\n* 2 Eier\n\n1. Brot\n[ ] Käse\n- [x] Mehl\n☐ Salz\nmilch\n7up\n"
        assertEquals(listOf("Milch", "2 Eier", "Brot", "Käse", "Mehl", "Salz", "7up"), itemsFromText(text))
    }

    @Test
    fun `FA-101 Nur Login-Links des eigenen Servers gelten`() {
        val server = "https://einkauf.example/".toHttpUrl()
        val hash = "abcdefghijklmnopqrst_-"
        assertEquals(hash, accessFromLink("Hallo! https://einkauf.example/login.php?hash=$hash", server))
        assertNull(accessFromLink("https://boese.example/login.php?hash=$hash", server))
        assertNull(accessFromLink("http://einkauf.example/login.php?hash=$hash", server))
        assertNull(accessFromLink("https://einkauf.example/start.php?hash=$hash", server))
        assertNull(accessFromLink("https://einkauf.example/login.php?hash=a%0D%0Ab12345678", server))
        assertNull(accessFromLink("https://einkauf.example/login.php", server))
        assertNull(accessFromLink("Text", server))
    }

    @Test
    fun `Widget nennt bei altem Stand auch das Datum`() {
        val now = 1_766_600_000_000
        assertNotEquals(syncTime(now, now), syncTime(now - 86_400_000, now))
        assertTrue(syncTime(now - 86_400_000, now).endsWith(syncTime(now, now)))
    }

    @Test
    fun `FA-602 Ausschnitt bleibt im Bild`() {
        val start = CropArea.full(400, 200)
        assertEquals(200f, start.size(400, 200))
        assertEquals(Offset(300f, 100f), start.move(Offset(-1000f, 50f), 1f, 400, 200).center)
        val zoomed = start.move(Offset.Zero, 2f, 400, 200)
        assertEquals(100f, zoomed.size(400, 200))
        assertEquals(Offset(50f, 50f), zoomed.move(Offset(900f, 900f), 1f, 400, 200).center)
        assertEquals(CropArea.MAX_ZOOM, start.move(Offset.Zero, 100f, 400, 200).zoom)
        assertEquals(start, start.move(Offset.Zero, 0.1f, 400, 200))
    }

    @Test
    fun `FA-1003 Gesprochenes wird an und getrennt`() {
        assertEquals(listOf("Milch"), spokenItems("milch"))
        assertEquals(listOf("Frische Milch", "Eier", "Butter"), spokenItems("frische Milch und Eier Und Butter"))
        assertEquals(listOf("Milch", "Eier", "Butter"), spokenItems("Milch, Eier, und Butter"))
        assertEquals(listOf("Hundefutter", "1,5 Liter Wasser"), spokenItems("Hundefutter und 1,5 Liter Wasser"))
        assertEquals(emptyList<String>(), spokenItems("  "))
    }
}
