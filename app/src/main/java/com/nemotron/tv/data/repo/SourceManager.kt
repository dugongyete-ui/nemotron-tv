package com.nemotron.tv.data.repo

import android.content.Context
import com.google.gson.Gson
import com.nemotron.tv.BuildConfig
import com.nemotron.tv.data.SettingsStore
import com.nemotron.tv.data.db.AppDatabase
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.data.model.SourceState
import com.nemotron.tv.data.model.StreamKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull

data class SourceDef(
    val id: String,
    val url: String,
    val kind: String,
    val protected: Boolean,
    val requiresAdult: Boolean = false
)

/**
 * Rantai sumber dan fallback (Section 4.1):
 * 1. MASTER + MASTER_EVENTS + MASTER_VOD (+ ADULT bila mode adult aktif)
 * 2. AUTOLIVE1
 * 3. DRAMA
 * 4. AUTOLIVE2
 * 5. Sumber user: Xtream, URL M3U custom, file M3U lokal.
 */
class SourceManager(private val context: Context) {

    private val gson = Gson()

    val builtInSources: List<SourceDef> = listOf(
        SourceDef("master", BuildConfig.SOURCE_MASTER, "m3u", true),
        SourceDef("master_events", BuildConfig.SOURCE_MASTER_EVENTS, "m3u", true),
        SourceDef("master_vod", BuildConfig.SOURCE_MASTER_VOD, "m3u", true),
        SourceDef("master_adult", BuildConfig.SOURCE_MASTER_ADULT, "m3u", true, requiresAdult = true),
        SourceDef("autolive1", BuildConfig.SOURCE_AUTOLIVE1, "m3u", false),
        SourceDef("drama", BuildConfig.SOURCE_DRAMA, "m3u", false),
        SourceDef("autolive2", BuildConfig.SOURCE_AUTOLIVE2, "m3u", false)
    )

    private val protectedClient = Secrets.protectedClient()
    private val generalClient = Secrets.generalClient()

    private val _channels = MutableStateFlow<List<Channel>>(emptyList())
    val channels: StateFlow<List<Channel>> = _channels

    private val _sourceStates = MutableStateFlow<List<SourceState>>(emptyList())
    val sourceStates: StateFlow<List<SourceState>> = _sourceStates

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    suspend fun loadCache() {
        val cached = withTimeoutOrNull(5000) { AppDatabase.get(context).channelDao().getAll() }
        if (cached != null && cached.isNotEmpty()) {
            _channels.value = cached
        }
    }

    suspend fun refreshAll(): List<Channel> {
        _refreshing.value = true
        try {
            val result = mutableListOf<Channel>()
            val states = mutableListOf<SourceState>()

            // 1. Rantai built-in (master + events + vod + adult) = satu request per URL
            val adultEnabled = SettingsStore.adultModeEnabled
            val chain = builtInSources
                .filter { !(it.requiresAdult && !adultEnabled) }
                .map { it }
                // Master mati tidak boleh menahan sumber berikutnya lebih dari 20 detik
                .sortedBy { it.id }

            for (source in chain) {
                val fetched = fetchSource(source)
                states.add(fetched.state)
                result.addAll(fetched.channels)
            }

            // 2. Sumber user: Xtream
            SettingsStore.getXtreamCredentials().forEach { cred ->
                val xt = XtreamClient.fetchAll(cred.base, cred.username, cred.password)
                states.add(
                    SourceState(
                        "xtream_${cred.username}@${cred.base.take(30)}",
                        cred.base, "xtream",
                        if (xt.isNotEmpty()) "OK" else "MATI", System.currentTimeMillis()
                    )
                )
                result.addAll(xt)
            }

            // 3. URL M3U custom
            SettingsStore.customM3uUrls.forEachIndexed { index, url ->
                val res = PlaylistFetcher.fetch(generalClient, url, PlaylistFetcher.DESKTOP_UA)
                val parsed = if (res.ok) parseAuto(res.body, "custom_$index") else emptyList()
                states.add(
                    SourceState("custom_$index", url, "m3u",
                        if (parsed.isNotEmpty()) "OK" else "MATI", System.currentTimeMillis())
                )
                result.addAll(parsed)
            }

            // 4. M3U lokal
            val local = SettingsStore.localM3uContent
            if (local.isNotBlank()) {
                result.addAll(parseAuto(local, "local"))
                states.add(SourceState("local", "local", "m3u", "OK", System.currentTimeMillis()))
            }

            _sourceStates.value = states

            // Dedup: (nama channel + URL stream) case-insensitive
            val seen = HashSet<String>()
            val unique = result.filter { c ->
                if (c.streamUrl.isBlank() || c.name.isBlank()) return@filter false
                val key = (c.name + "|" + c.streamUrl).lowercase()
                seen.add(key)
            }

            // Filter promo (playlist BDxTV memuat entri intro/promo)
            val filtered = unique.filter { c ->
                !c.streamUrl.contains("/promo/") &&
                    !c.category.contains("Welcome to PlayZ TV", true) &&
                    !c.name.contains("Welcome to PlayZ TV", true)
            }

            // Kategori default untuk kosong
            val cleaned = filtered.map { it.copy(category = it.category.ifBlank { "LAINNYA" }) }

            // Simpan ke Room
            val dao = AppDatabase.get(context).channelDao()
            dao.clear()
            cleaned.chunked(400).forEach { chunk -> dao.insertAll(chunk) }
            AppDatabase.get(context).sourceDao().let {
                it.clear()
                it.insertAll(states)
            }

            _channels.value = cleaned
            return cleaned
        } finally {
            _refreshing.value = false
        }
    }

    private data class FetchedSource(val state: SourceState, val channels: List<Channel>)

    private suspend fun fetchSource(source: SourceDef): FetchedSource {
        val client = if (source.protected) protectedClient else generalClient
        val ua = if (source.protected) Secrets.secretUserAgent() else PlaylistFetcher.DESKTOP_UA
        val res = withTimeoutOrNull(20_000) {
            PlaylistFetcher.fetch(client, source.url, ua)
        } ?: FetchResult(false, error = "Timeout 20 detik")

        val status = when {
            res.ok -> "OK"
            res.error.startsWith("UA ditolak") -> "UA_DITOLAK"
            else -> "MATI"
        }
        val channels = if (res.ok) parseAuto(res.body, source.id) else emptyList()
        return FetchedSource(
            SourceState(source.id, source.url, source.kind, status, System.currentTimeMillis()),
            channels
        )
    }

    private fun parseAuto(body: String, sourceId: String): List<Channel> {
        val trimmed = body.trimStart()
        return if (trimmed.startsWith("#EXTM3U") || trimmed.startsWith("#EXTINF") ||
            trimmed.startsWith("#EXT-X")
        ) {
            M3uParser.parse(body, sourceId)
        } else if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            JsonPlaylistParser.parse(body, sourceId)
        } else {
            // mungkin M3U tanpa header EXTM3U
            M3uParser.parse(body, sourceId).ifEmpty { emptyList() }
        }
    }

    fun categoriesOf(channels: List<Channel>): List<String> {
        return CategoryOrder.sortedCategories(channels.map { it.category }.toSet())
    }

    /** Alternatif channel dengan nama sama dari sumber berbeda (untuk tombol ganti server). */
    suspend fun alternatives(channel: Channel): List<Channel> {
        return try {
            AppDatabase.get(context).channelDao().findAlternatives(channel.sortName)
                .filter { it.streamUrl != channel.streamUrl || it.sourceId != channel.sourceId }
        } catch (e: Exception) {
            emptyList()
        }
    }

    companion object {
        @Volatile
        private var instance: SourceManager? = null

        fun get(context: Context): SourceManager = instance ?: synchronized(this) {
            instance ?: SourceManager(context.applicationContext).also { instance = it }
        }
    }
}
