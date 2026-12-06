package io.github.samaral79.perseid.phone

import org.junit.Assert.assertEquals
import org.junit.Test

class ListsTest {
    private val apps = listOf("Calculadora", "Definições", "Google Maps", "Mapa de casa", "Roadmap")

    @Test fun `search puts names that start with the query first`() {
        assertEquals(listOf("Mapa de casa", "Google Maps", "Roadmap"), search(apps, "map") { it })
    }

    @Test fun `search ignores accents, case and spaces around the query`() {
        assertEquals(listOf("Definições"), search(apps, " DEFINICOES ") { it })
        assertEquals(apps, search(apps, "  ") { it })
        assertEquals(emptyList<String>(), search(apps, "xyz") { it })
    }

    @Test fun `moving swaps neighbours and stops at the ends`() {
        val dock = listOf("a", "b", "c")
        assertEquals(listOf("a", "c", "b"), moved(dock, "b", 1))
        assertEquals(dock, moved(dock, "a", -1))
        assertEquals(dock, moved(dock, "missing", 1))
    }
}
