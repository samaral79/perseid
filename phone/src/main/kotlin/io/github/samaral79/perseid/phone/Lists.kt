package io.github.samaral79.perseid.phone

import java.text.Normalizer

private val accents = Regex("\\p{Mn}+")

/** Lower case and without accents, so "definicoes" finds "Definições". */
fun searchable(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(accents, "").lowercase()

/** Items whose label matches [query]: first by the start of the name, then of a word, then anywhere. */
fun <T> search(items: List<T>, query: String, label: (T) -> String): List<T> {
    val wanted = searchable(query.trim())
    if (wanted.isEmpty()) return items
    return items.mapNotNull { item ->
        val name = searchable(label(item))
        when {
            name.startsWith(wanted) -> 0
            name.contains(" $wanted") -> 1
            name.contains(wanted) -> 2
            else -> null
        }?.let { it to item }
    }.sortedBy { it.first }.map { it.second }
}

/** Swaps [id] with its neighbour; returns the list unchanged at either end. */
fun moved(ids: List<String>, id: String, step: Int): List<String> {
    val from = ids.indexOf(id)
    val to = from + step
    if (from < 0 || to !in ids.indices) return ids
    return ids.toMutableList().apply { this[from] = this[to]; this[to] = id }
}
