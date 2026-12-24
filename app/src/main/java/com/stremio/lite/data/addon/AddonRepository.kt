package com.stremio.lite.data.addon

import android.content.Context
import com.stremio.lite.data.api.SessionStore
import com.stremio.lite.data.api.StremioApi
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Single source of truth for the installed addons.
 *
 * When the user is signed in, the account's addon collection wins: it is pulled from
 * `addonCollectionGet` and every install/uninstall is pushed back with `addonCollectionSet`,
 * so the phone and web.stremio.com stay in sync. Offline (or signed out) the same list is
 * served from a local cache file.
 */
class AddonRepository(
    context: Context,
    private val api: StremioApi,
    private val client: AddonClient,
    private val session: SessionStore
) {
    private val cacheFile = File(context.filesDir, "addons.json")
    private val mutex = Mutex()

    private val _addons = MutableStateFlow<List<InstalledAddon>>(emptyList())
    val addons: StateFlow<List<InstalledAddon>> = _addons.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    /** Loads the cache immediately, then refreshes from the account when signed in. */
    suspend fun load() {
        readCache()?.let { if (it.isNotEmpty()) _addons.value = it }
        val authKey = session.authKey
        if (authKey != null) {
            runCatching { pullFromAccount(authKey) }
                .onFailure { _syncError.value = "טעינת התוספים מהחשבון נכשלה: ${it.message}" }
        } else if (_addons.value.isEmpty()) {
            installDefaults()
        }
    }

    /** Adopts the account's collection. Addons added only on this phone stay, after the account's. */
    suspend fun pullFromAccount(authKey: String) {
        val collection = api.addonCollectionGet(authKey)
        val account = collection.addons.map(InstalledAddon::fromApi).distinctBy { it.transportUrl }
        val localOnly = _addons.value.filter { local ->
            local.source == AddonSource.LOCAL &&
                account.none { it.transportUrl == local.transportUrl || it.id == local.id }
        }
        val next = account + localOnly
        if (next.isNotEmpty()) {
            _addons.value = next
            writeCache(next)
        }
        _syncError.value = collection.unreadable
            .takeIf { it.isNotEmpty() }
            ?.let { "לא ניתן לקרוא ${it.size} תוספים מהחשבון: ${it.joinToString(", ")}" }
    }

    suspend fun onSignedOut() {
        // Keep whatever was installed, but mark it local so it is no longer tied to the account.
        val local = _addons.value.map { it.copy(source = AddonSource.LOCAL) }
        _addons.value = local
        writeCache(local)
    }

    suspend fun installFromUrl(transportUrl: String): Result<InstalledAddon> = runCatching {
        val manifestUrl = AddonClient.normalizeTransportUrl(transportUrl)
        val rawManifest = client.fetchRawManifest(manifestUrl)
        val authKey = session.authKey
        val addon = InstalledAddon(
            transportUrl = manifestUrl,
            manifest = AddonJson.json.decodeFromJsonElement(Manifest.serializer(), rawManifest),
            source = if (authKey != null) AddonSource.ACCOUNT else AddonSource.LOCAL
        )
        mutex.withLock {
            if (authKey != null) {
                editAccount(authKey) { current ->
                    current.filterNot { it.transportUrl() == manifestUrl } + buildJsonObject {
                        put("transportUrl", manifestUrl)
                        put("transportName", "")
                        put("manifest", rawManifest)
                        putJsonObject("flags") {
                            put("official", false)
                            put("protected", false)
                        }
                    }
                }
            }
            val next = _addons.value.filterNot { it.transportUrl == manifestUrl } + addon
            _addons.value = next
            writeCache(next)
        }
        addon
    }

    suspend fun uninstall(addon: InstalledAddon): Result<Unit> = runCatching {
        if (addon.protected) error("את ${addon.name} אי אפשר להסיר")
        mutex.withLock {
            val authKey = session.authKey
            if (authKey != null && addon.source == AddonSource.ACCOUNT) {
                editAccount(authKey) { current ->
                    current.filterNot { it.transportUrl() == addon.transportUrl }
                }
            }
            val next = _addons.value.filterNot { it.transportUrl == addon.transportUrl }
            _addons.value = next
            writeCache(next)
        }
    }

    /**
     * Changes the account's collection starting from what the server holds right now, never from
     * this phone's list: a phone that failed to load the collection would otherwise overwrite it.
     */
    private suspend fun editAccount(authKey: String, edit: (List<JsonObject>) -> List<JsonObject>) {
        api.addonCollectionSet(authKey, edit(api.addonCollectionGet(authKey).raw))
    }

    private fun JsonObject.transportUrl(): String? =
        (get("transportUrl") as? JsonPrimitive)?.contentOrNull

    private suspend fun installDefaults() = coroutineScope {
        val fetched = DefaultAddons.urls.map { url ->
            async(Dispatchers.IO) {
                runCatching {
                    InstalledAddon(url, client.fetchManifest(url), official = true, source = AddonSource.LOCAL)
                }.getOrNull()
            }
        }.mapNotNull { it.await() }
        if (fetched.isNotEmpty()) {
            _addons.value = fetched
            writeCache(fetched)
        }
    }

    private suspend fun readCache(): List<InstalledAddon>? = withContext(Dispatchers.IO) {
        if (!cacheFile.exists()) return@withContext null
        runCatching {
            AddonJson.json.decodeFromString(ListSerializer(InstalledAddon.serializer()), cacheFile.readText())
        }.getOrNull()
    }

    private suspend fun writeCache(addons: List<InstalledAddon>) = withContext(Dispatchers.IO) {
        runCatching {
            cacheFile.writeText(
                AddonJson.json.encodeToString(ListSerializer(InstalledAddon.serializer()), addons)
            )
        }
    }
}
