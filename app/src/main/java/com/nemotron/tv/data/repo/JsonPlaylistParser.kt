package com.nemotron.tv.data.repo

import com.google.gson.JsonParser
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.data.model.StreamKind

/**
 * Parser JSON playlist generik (Section 4.4).
 * Mapping toleran: name/title, url/stream, logo/icon, group/category.
 */
object JsonPlaylistParser {

    fun parse(content: String, sourceId: String): List<Channel> {
        val channels = mutableListOf<Channel>()
        try {
            val root = JsonParser.parseString(content)
            val array = when {
                root.isJsonArray -> root.asJsonArray
                root.isJsonObject -> root.asJsonObject.getAsJsonArray("items")
                    ?: root.asJsonObject.getAsJsonArray("data")
                    ?: root.asJsonObject.getAsJsonArray("channels")
                    ?: return channels
                else -> return channels
            }
            array.forEach { el ->
                if (!el.isJsonObject) return@forEach
                val obj = el.asJsonObject
                val name = str(obj, "name", "title", "channel", "display-name")
                val url = str(obj, "url", "stream", "link", "src")
                if (name.isNotBlank() && url.isNotBlank()) {
                    val kind = when {
                        M3uParser.isYouTube(url) -> StreamKind.YOUTUBE
                        M3uParser.isFacebook(url) -> StreamKind.UNPLAYABLE
                        else -> StreamKind.DIRECT
                    }
                    channels.add(
                        Channel(
                            name = name,
                            sortName = M3uParser.normalizeName(name),
                            logoUrl = str(obj, "logo", "icon", "tvg-logo", "image").ifBlank { null },
                            category = M3uParser.normalizeCategory(
                                str(obj, "group", "category", "group-title", "type")
                            ),
                            streamUrl = url,
                            streamKind = kind.name,
                            sourceId = sourceId
                        )
                    )
                }
            }
        } catch (e: Exception) {
            // bukan JSON valid: abaikan
        }
        return channels
    }

    private fun str(obj: com.google.gson.JsonObject, vararg keys: String): String {
        for (key in keys) {
            val v = obj.get(key) ?: continue
            if (v.isJsonPrimitive) return v.asString.trim()
        }
        return ""
    }
}
