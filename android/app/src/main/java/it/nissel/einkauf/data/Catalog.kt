package it.nissel.einkauf.data

import kotlinx.serialization.Serializable

/**
 * Feste Produktauswahl für einen Einkaufzettel. Kommt vom Server, neue Produkte brauchen kein Update der App.
 * [products] sind die Kacheln, [suggestions] weitere Produkte, die nur das Eingabefeld vorschlägt.
 */
@Serializable
data class Catalog(val id: String, val name: String, val products: List<Product>, val suggestions: List<Product> = emptyList()) {
    /** Produkt, das genau so heißt, auch wenn es anders geschrieben ist. */
    fun productNamed(name: String): Product? = (products + suggestions).firstOrNull { itemKey(it.name) == itemKey(name) }

    /** Produkte, die alle getippten Wörter enthalten: zuerst die Kacheln, dann was mit dem Text beginnt. */
    fun matching(text: String): List<Product> {
        val query = searchKey(text)
        if (query.isEmpty()) return emptyList()
        val words = query.split(" ")
        val (first, others) = suggestions.partition { searchKey(it.name).startsWith(query) }
        return (products + first + others).filter { product -> searchKey(product.name).let { name -> words.all { it in name } } }
    }
}

/** [photo] fehlt, wenn auf dem Server keines liegt. [contents] nennt, was immer dabei ist, z. B. in einem Menü. */
@Serializable
data class Product(val name: String, val photo: String? = null, val contents: String? = null, val options: List<Option> = emptyList())

/**
 * Aus einer [group] gilt höchstens eine Option, bei [required] immer genau eine. [needs] nennt die Option, ohne die es
 * diese nicht gibt.
 */
@Serializable
data class Option(val label: String, val group: String? = null, val required: Boolean = false, val needs: String? = null)

/** Ein Produkt mit gewählten Optionen. */
data class Selection(val product: Product, val options: Set<String>) {
    /**
     * Name des Eintrags auf der Liste, z. B. „Big Mac (ohne Käse)“. So bleibt er überall ein gewöhnlicher Artikel, auch in der
     * Web-App, im Widget und beim Zusammenführen. Die Reihenfolge gibt der Katalog vor, damit gleiche Auswahl gleich heißt.
     */
    val itemName: String
        get() = if (options.isEmpty()) product.name else "${product.name} ($description)"

    val description: String
        get() = product.options.map { it.label }.filter { it in options }.joinToString(", ")

    fun toggle(option: Option): Selection {
        if (option.label in options) {
            if (option.required) return this
            val dependent = product.options.filter { it.needs == option.label }.map { it.label }
            return copy(options = options - option.label - dependent.toSet())
        }
        val sameGroup = product.options.filter { option.group != null && it.group == option.group }.map { it.label }
        return copy(options = options - sameGroup.toSet() + option.label)
    }
}

/** Auswahl, mit der ein Produkt beginnt: aus jeder Pflichtgruppe die erste Option. */
fun Product.initialSelection() =
    Selection(this, options.filter { it.required }.distinctBy { it.group }.mapTo(LinkedHashSet()) { it.label })

/** Liest einen Eintrag zurück. null, wenn er nicht aus diesem Katalog stammt, z. B. weil ihn jemand im Web getippt hat. */
fun Catalog.selectionOf(itemName: String): Selection? {
    productNamed(itemName)?.let { return Selection(it, emptySet()) }
    val name = normalizeName(itemName)
    val product = productNamed(name.substringBefore(" (")) ?: return null
    if (!name.endsWith(")")) return null
    val labels = name.substringAfter(" (").dropLast(1).split(", ").map { part ->
        product.options.firstOrNull { itemKey(it.label) == itemKey(part) }?.label ?: return null
    }
    return Selection(product, labels.toSet())
}
