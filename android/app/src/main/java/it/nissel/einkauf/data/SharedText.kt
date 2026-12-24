package it.nissel.einkauf.data

private val bullet = Regex("^(?:[-*•–·▢☐☑✓✔]|\\[[ xX]?]|\\d{1,2}[.)])\\s+")

/** Macht aus geteiltem Text Artikel: eine Zeile je Artikel, ohne Aufzählungszeichen und Wiederholungen. */
fun itemsFromText(text: String): List<String> = text.lineSequence()
    .map { it.trim().replace(bullet, "").replace(bullet, "") }
    .map { normalizeName(it).take(MAX_ITEM_NAME) }
    .filter { it.isNotEmpty() }
    .distinctBy(::itemKey)
    .take(100)
    .toList()
