package it.nissel.einkauf.data

import java.text.Normalizer
import java.util.Locale

const val MAX_AMOUNT = 9999
const val MAX_ITEM_NAME = 255
const val MAX_LIST_NAME = 120

private val whitespace = Regex("\\s+")
private val accents = Regex("\\p{Mn}+")

fun normalizeName(name: String): String = name.replace(whitespace, " ").trim()

private val spokenSeparator = Regex(",\\s+(und\\s+)?|\\s+und\\s+", RegexOption.IGNORE_CASE)

/** Trennt Gesprochenes an „und“ und Aufzählungskommas in einzelne Artikel, groß geschrieben wie von der Tastatur. „1,5“ bleibt zusammen. */
fun spokenItems(text: String): List<String> =
    text.split(spokenSeparator).map(::normalizeName).filter { it.isNotEmpty() }.map { it.replaceFirstChar(Char::titlecase) }

/** Vergleichsschlüssel für Artikel. Muss zu itemKey() in PHP und JavaScript passen: „Öl“ und „Ol“ sind verschieden. */
fun itemKey(name: String): String = normalizeName(name).lowercase(Locale.ROOT)

/** Nur für die Suche in Vorschlägen: Akzente zählen nicht, wie auf dem Server. */
internal fun searchKey(name: String): String = Normalizer.normalize(itemKey(name), Normalizer.Form.NFD).replace(accents, "")

/** Bis zu 10 Namen, die den Text enthalten und nicht auf der Liste stehen. [suggestions] ist nach Häufigkeit sortiert. */
fun matchingSuggestions(text: String, suggestions: List<Suggestion>, items: List<Item>): List<String> {
    val query = searchKey(text)
    if (query.isEmpty()) return emptyList()
    val present = items.filter { it.deleteAt == null }.mapTo(HashSet()) { itemKey(it.name) }
    return suggestions.asSequence()
        .filter { query in searchKey(it.name) && itemKey(it.name) !in present }
        .distinctBy { itemKey(it.name) }
        .map { it.name }
        .take(10)
        .toList()
}
