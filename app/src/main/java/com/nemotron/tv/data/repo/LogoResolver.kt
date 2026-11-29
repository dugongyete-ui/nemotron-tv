package com.nemotron.tv.data.repo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Logo resolver (Section 4.12):
 * 1. tvg-logo dari playlist
 * 2. assets/logo_index.json (slug: lowercase, non-alnum jadi strip)
 * 3. placeholder monochrome
 * Load bitmap via OkHttp + BitmapFactory dengan LRU memori 50MB + cache disk.
 */
object LogoResolver {

    private const val MEMORY_MB = 50

    @Volatile
    private var loaded = false

    private var indexByName: Map<String, String> = emptyMap()

    private val memCache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 1024).toInt().coerceAtMost(MEMORY_MB * 1024)
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun loadIndex(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            try {
                val json = context.assets.open("logo_index.json").bufferedReader().use { it.readText() }
                val arr = JsonParser.parseString(json).asJsonArray
                val byName = HashMap<String, String>()
                arr.forEach { el ->
                    if (el.isJsonObject) {
                        val o = el.asJsonObject
                        val name = o.get("name")?.asString ?: return@forEach
                        val url = o.get("url")?.asString ?: return@forEach
                        byName[name.lowercase()] = url
                        val stripped = name.lowercase().removeSuffix("-tv")
                        if (stripped.isNotBlank()) byName[stripped] = url
                    }
                }
                indexByName = byName
            } catch (e: Exception) {
                indexByName = emptyMap()
            } finally {
                loaded = true
            }
        }
    }

    fun slug(name: String): String {
        return name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').replace(Regex("-{2,}"), "-")
    }

    /** Cari logo berdasar nama channel (exact lalu contains). */
    fun resolve(channelName: String, playlistLogo: String?): String? {
        if (!playlistLogo.isNullOrBlank()) return playlistLogo
        val direct = indexByName[slug(channelName)]
        if (direct != null) return direct
        val s = slug(channelName)
        val partial = indexByName.entries.firstOrNull { entry ->
            entry.key.length > 3 && (s.contains(entry.key) || entry.key.contains(s))
        }
        return partial?.value
    }

    /** Banner event dari logo events (ucl, motogp, premier-league, laliga, dll). */
    fun resolveEventBanner(eventName: String): String? {
        val s = slug(eventName)
        val direct = indexByName[s]
        if (direct != null && direct.contains("/events/")) return direct
        val keywords = listOf(
            "ucl", "motogp", "premier-league", "laliga", "serie-a", "bundesliga",
            "eredivisie", "fifa", "vleague", "hillstate", "korean"
        )
        for (kw in keywords) {
            if (s.contains(kw)) {
                indexByName.entries.firstOrNull { it.key.contains(kw) }?.let { return it.value }
            }
        }
        return indexByName.entries.firstOrNull { entry ->
            entry.value.contains("/events/") && (s.contains(entry.key) || entry.key.contains(s))
        }?.value
    }

    fun loadInto(context: Context, url: String?, imageView: ImageView, placeholderLetter: String, placeholderView: View?) {
        if (url.isNullOrBlank()) {
            showPlaceholder(imageView, placeholderView, placeholderLetter)
            return
        }
        val cached = memCache.get(url)
        if (cached != null) {
            imageView.visibility = View.VISIBLE
            imageView.setImageBitmap(cached)
            placeholderView?.visibility = View.GONE
            return
        }
        imageView.setImageBitmap(null)
        showPlaceholder(imageView, placeholderView, placeholderLetter)

        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            val bmp = fetchBitmap(appContext, url)
            withContext(Dispatchers.Main) {
                if (bmp != null) {
                    memCache.put(url, bmp)
                    if (imageView.isAttachedToWindow) {
                        imageView.visibility = View.VISIBLE
                        imageView.setImageBitmap(bmp)
                        placeholderView?.visibility = View.GONE
                    }
                } else {
                    showPlaceholder(imageView, placeholderView, placeholderLetter)
                }
            }
        }
    }

    private fun showPlaceholder(imageView: ImageView, placeholderView: View?, letter: String) {
        imageView.visibility = View.GONE
        placeholderView?.let { pv ->
            (pv as? TextView)?.text = letter.take(1).uppercase()
            pv.visibility = View.VISIBLE
        }
    }

    private fun diskFile(context: Context, url: String): File {
        val key = Integer.toHexString(url.hashCode())
        return File(File(context.cacheDir, "logos").apply { mkdirs() }, "$key.img")
    }

    private suspend fun fetchBitmap(context: Context, url: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val file = diskFile(context, url)
            if (file.exists() && file.length() > 0) {
                BitmapFactory.decodeFile(file.absolutePath)?.let { return@withContext it }
            }
            val bytes = PlaylistFetcher.download(Secrets.generalClient(), url, maxBytes = 8L * 1024 * 1024)
                ?: return@withContext null
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (bmp != null) {
                try {
                    file.outputStream().use { it.write(bytes) }
                } catch (e: Exception) {
                    // disk cache gagal: abaikan
                }
            }
            bmp
        } catch (e: Exception) {
            null
        }
    }
}
