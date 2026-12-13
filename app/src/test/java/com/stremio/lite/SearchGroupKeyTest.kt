package com.stremio.lite

import com.stremio.lite.data.addon.CatalogDef
import com.stremio.lite.data.addon.InstalledAddon
import com.stremio.lite.data.addon.Manifest
import com.stremio.lite.ui.SearchGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Search results are rendered in a lazy list, which rejects two entries sharing a key. One addon
 * can answer from several catalogs at once, so the key has to include the catalog.
 */
class SearchGroupKeyTest {

    private val cinemeta = InstalledAddon(
        transportUrl = "https://v3-cinemeta.strem.io/manifest.json",
        manifest = Manifest(id = "com.linvo.cinemeta", name = "Cinemeta")
    )

    private val movies = CatalogDef(type = "movie", id = "top", name = "Popular")
    private val series = CatalogDef(type = "series", id = "top", name = "Popular")

    @Test
    fun `one addon answering from two catalogs produces two distinct keys`() {
        val first = SearchGroup(cinemeta, movies, emptyList())
        val second = SearchGroup(cinemeta, series, emptyList())

        assertNotEquals(first.key, second.key)
        assertEquals(2, listOf(first, second).map { it.key }.distinct().size)
    }

    @Test
    fun `the same addon and catalog always key the same`() {
        assertEquals(
            SearchGroup(cinemeta, movies, emptyList()).key,
            SearchGroup(cinemeta, movies, emptyList()).key
        )
    }

    @Test
    fun `the group title names the addon and the catalog`() {
        assertEquals("Cinemeta · Popular", SearchGroup(cinemeta, movies, emptyList()).title)
        // Falls back to the type when the catalog has no name of its own.
        assertEquals(
            "Cinemeta · movie",
            SearchGroup(cinemeta, CatalogDef(type = "movie", id = "top"), emptyList()).title
        )
    }
}
