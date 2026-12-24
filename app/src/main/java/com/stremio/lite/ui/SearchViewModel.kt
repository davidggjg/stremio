package com.stremio.lite.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.stremio.lite.AppContainer
import com.stremio.lite.data.addon.CatalogDef
import com.stremio.lite.data.addon.InstalledAddon
import com.stremio.lite.data.addon.MetaItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One addon's results for one of its catalogs.
 *
 * An addon can answer a search from several catalogs at once — Cinemeta searches both its movie
 * and its series catalog — so a group is identified by the catalog as well as the addon. Keying
 * on the addon alone put two groups under one key and crashed the results list.
 */
data class SearchGroup(
    val addon: InstalledAddon,
    val catalog: CatalogDef,
    val items: List<MetaItem>
) {
    val key: String get() = "${addon.transportUrl}|${catalog.type}|${catalog.id}"

    val title: String get() = "${addon.name} · ${catalog.name ?: catalog.type}"
}

data class SearchUiState(
    val query: String = "",
    val running: Boolean = false,
    val groups: List<SearchGroup> = emptyList(),
    val searched: Boolean = false
)

/**
 * Search fans out to every addon that declares a `search` extra and publishes each addon's
 * results the moment they land, instead of waiting for the slowest one.
 */
class SearchViewModel(app: Application) : AndroidViewModel(app) {
    private val container = AppContainer.get(app)

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var job: Job? = null

    /** The text the current results belong to. */
    private var searchedQuery: String? = null

    fun onQueryChange(query: String) {
        _state.value = _state.value.copy(query = query)
        startSearch(query.trim(), DEBOUNCE_MS)
    }

    fun searchNow() = startSearch(_state.value.query.trim(), delayMs = 0)

    /**
     * Every search runs inside [job], so starting one ends the previous one completely. Searches
     * used to outlive the job that started them: typing and then pressing the keyboard's search key
     * ran the same query twice, and both added their results.
     */
    private fun startSearch(query: String, delayMs: Long) {
        // A trailing space or a second press of the search key asks for what is already here.
        if (query == searchedQuery && _state.value.let { it.running || it.groups.isNotEmpty() }) return
        job?.cancel()
        searchedQuery = null
        if (query.length < MIN_QUERY) {
            _state.value = _state.value.copy(groups = emptyList(), running = false, searched = false)
            return
        }
        job = viewModelScope.launch {
            delay(delayMs)
            searchedQuery = query
            search(query)
        }
    }

    private suspend fun search(query: String) {
        _state.value = _state.value.copy(running = true, groups = emptyList(), searched = true)

        val targets = container.addons.addons.value
            .flatMap { addon -> addon.manifest.catalogs.filter { it.supportsSearch }.map { addon to it } }
            // The results list accepts each catalog once, however often an account lists it.
            .distinctBy { (addon, catalog) -> SearchGroup(addon, catalog, emptyList()).key }

        coroutineScope {
            targets.forEach { (addon, catalog) ->
                launch {
                    val items = withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
                        runCatching {
                            container.addonClient.catalogPage(addon, catalog.type, catalog.id, search = query)
                        }.getOrNull()
                    }.orEmpty()
                    ensureActive()
                    if (items.isNotEmpty()) {
                        _state.value = _state.value.let { it.copy(groups = it.groups + SearchGroup(addon, catalog, items)) }
                    }
                }
            }
        }
        _state.value = _state.value.copy(running = false)
    }

    private companion object {
        const val DEBOUNCE_MS = 350L
        const val MIN_QUERY = 2
        const val SEARCH_TIMEOUT_MS = 12_000L
    }
}
