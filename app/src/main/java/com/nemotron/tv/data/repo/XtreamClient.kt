package com.nemotron.tv.data.repo

import com.google.gson.JsonParser
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.data.model.StreamKind

/**
 * Xtream Codes API (Section 4.5):
 * GET {base}/player_api.php?username=..&password=..&action=get_live_categories
 * GET ...&action=get_live_streams
 * URL putar: {base}/live/{u}/{p}/{stream_id}.m3u8
 */
object XtreamClient {

    data class Category(val id: String, val name: String)

    fun test(base: String, username: String, password: String): Pair<Int, Int>? {
        val cats = categories(base, username, password) ?: return null
        val streams = streams(base, username, password) ?: return null
        return cats.size to streams.size
    }

    fun categories(base: String, username: String, password: String): List<Category>? {
        val url = "${base.trimEnd('/')}/player_api.php?username=$username&password=$password&action=get_live_categories"
        val res = PlaylistFetcher.fetch(Secrets.generalClient(), url, PlaylistFetcher.DESKTOP_UA)
        if (!res.ok) return null
        return try {
            val arr = JsonParser.parseString(res.body).asJsonArray
            arr.map { el ->
                val o = el.asJsonObject
                Category(
                    o.get("category_id")?.asString ?: "",
                    o.get("category_name")?.asString ?: ""
                )
            }
        } catch (e: Exception) {
            null
        }
    }

    fun streams(base: String, username: String, password: String): List<Triple<Int, String, String>>? {
        val url = "${base.trimEnd('/')}/player_api.php?username=$username&password=$password&action=get_live_streams"
        val res = PlaylistFetcher.fetch(Secrets.generalClient(), url, PlaylistFetcher.DESKTOP_UA)
        if (!res.ok) return null
        return try {
            val arr = JsonParser.parseString(res.body).asJsonArray
            arr.mapNotNull { el ->
                val o = el.asJsonObject
                val id = o.get("stream_id")?.asInt ?: return@mapNotNull null
                Triple(id, o.get("name")?.asString ?: "", o.get("stream_icon")?.asString ?: "")
            }
        } catch (e: Exception) {
            null
        }
    }

    fun fetchAll(base: String, username: String, password: String): List<Channel> {
        val cats = categories(base, username, password) ?: return emptyList()
        val strs = streams(base, username, password) ?: return emptyList()
        val catNames = cats.associate { it.id to it.name }
        val serverName = try {
            java.net.URI(base).host?.substringBefore(".")?.uppercase() ?: "XTREAM"
        } catch (e: Exception) {
            "XTREAM"
        }
        return strs.map { (id, name, icon) ->
            val streamUrl = "${base.trimEnd('/')}/live/$username/$password/$id.m3u8"
            Channel(
                name = name,
                sortName = M3uParser.normalizeName(name),
                logoUrl = icon.ifBlank { null },
                category = "[${serverName}] " + (catNames.values.firstOrNull() ?: "XTREAM"),
                streamUrl = streamUrl,
                streamKind = StreamKind.DIRECT.name,
                userAgent = PlaylistFetcher.DESKTOP_UA,
                sourceId = "xtream_$id"
            )
        }
    }
}
