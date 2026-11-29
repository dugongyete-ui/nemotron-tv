package com.nemotron.tv.data.repo

import com.google.gson.Gson
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.data.model.StreamKind

/**
 * Parser M3U extended penuh (Section 4.3):
 * #EXTINF atribut tvg-name, tvg-id, tvg-logo, group-title
 * #EXTVLCOPT http-user-agent / http-referrer / http-origin
 * #EXTHTTP JSON header
 * #KODIPROP ClearKey kid:key dan Widevine URL
 * #EXTGRP fallback kategori
 */
object M3uParser {

    private val attrRegex = Regex("(\\w[\\w-]*)\\s*=\\s*\"([^\"]*)\"")
    private val qualitySuffix = Regex("\\s*[(\\[]?(1080p|720p|480p|240p|360p|4K|UHD|FHD|HD|SD|H265|HEVC|60FPS|LIVE)[)\\]]?\\s*$")
    private val clearKeyPattern = Regex("^[0-9a-fA-F]{32}:[0-9a-fA-F]{32}$")
    private val gson = Gson()

    data class ParsedChannel(
        val channel: Channel,
        val name: String
    )

    fun parse(content: String, sourceId: String): List<Channel> {
        val channels = mutableListOf<Channel>()
        var pending: Channel? = null
        var pendingGroup: String? = null

        content.lines().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach

            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    pending?.let { existing -> channels.add(existing) }
                    val attrs = attrRegex.findAll(line).associate {
                        it.groupValues[1].lowercase() to it.groupValues[2]
                    }
                    val title = line.substringAfterLast(",").trim()
                    if (title.isNotEmpty()) {
                        pending = Channel(
                            name = title,
                            sortName = normalizeName(title),
                            tvgId = attrs["tvg-id"]?.takeIf { it.isNotBlank() },
                            category = attrs["group-title"]?.trim().orEmpty(),
                            logoUrl = attrs["tvg-logo"]?.takeIf { it.isNotBlank() },
                            sourceId = sourceId
                        )
                    } else {
                        pending = null
                    }
                }
                line.startsWith("#EXTVLCOPT", ignoreCase = true) -> {
                    val body = line.substringAfter(":")
                    when {
                        body.startsWith("http-user-agent=", ignoreCase = true) ->
                            pending = pending?.copy(userAgent = body.substringAfter("=").trim())
                        body.startsWith("http-referrer=", ignoreCase = true) ->
                            pending = pending?.copy(referer = body.substringAfter("=").trim())
                        body.startsWith("http-origin=", ignoreCase = true) ->
                            pending = pending?.copy(origin = body.substringAfter("=").trim())
                    }
                }
                line.startsWith("#EXTHTTP", ignoreCase = true) -> {
                    val json = line.substringAfter(":").trim()
                    if (json.startsWith("{")) {
                        pending = pending?.copy(extraHeadersJson = json)
                        try {
                            val map = gson.fromJson(json, Map::class.java) as? Map<*, *>
                            map?.forEach { (k, v) ->
                                if (k is String && v is String) {
                                    when (k.lowercase()) {
                                        "user-agent" -> pending = pending?.copy(userAgent = v)
                                        "referer" -> pending = pending?.copy(referer = v)
                                        "origin" -> pending = pending?.copy(origin = v)
                                    }
                                }
                            }
                        } catch (e: Exception) {
                        }
                    }
                }
                line.startsWith("#KODIPROP", ignoreCase = true) -> {
                    val body = line.substringAfter(":").trim()
                    when {
                        body.contains("license_type=com.w3.clearkey") ->
                            pending = pending?.copy(drmType = "clearkey")
                        body.contains("license_type=com.widevine.alpha") ->
                            pending = pending?.copy(drmType = "widevine")
                        body.startsWith("inputstream.adaptive.license_key=", ignoreCase = true) -> {
                            val key = body.substringAfter("=").trim()
                            pending = pending?.copy(licenseKey = key)
                            if (clearKeyPattern.matches(key)) {
                                pending = pending?.copy(drmType = "clearkey")
                            } else if (key.startsWith("http")) {
                                pending = pending?.copy(drmType = "widevine")
                            }
                        }
                    }
                }
                line.startsWith("#EXTGRP", ignoreCase = true) -> {
                    pendingGroup = line.substringAfter(":").trim()
                }
                line.startsWith("#") -> {
                    // directive lain diabaikan
                }
                else -> {
                    // baris URL: selesaikan item
                    val ch = pending
                    if (ch != null && isUrl(line)) {
                        val group = ch.category.ifBlank { pendingGroup ?: "" }
                        val kind = when {
                            isYouTube(line) -> StreamKind.YOUTUBE
                            isFacebook(line) -> StreamKind.UNPLAYABLE
                            else -> StreamKind.DIRECT
                        }
                        channels.add(
                            ch.copy(
                                streamUrl = line,
                                category = normalizeCategory(group),
                                streamKind = kind.name
                            )
                        )
                        pending = null
                        pendingGroup = null
                    }
                }
            }
        }
        pending?.let { channels.add(it) }
        return channels.filter { it.streamUrl.isNotBlank() }
    }

    fun isUrl(line: String): Boolean =
        line.startsWith("http://", true) || line.startsWith("https://", true) || line.startsWith("rtmp://", true)

    fun isYouTube(url: String): Boolean =
        url.contains("youtube.com/watch", true) || url.contains("youtu.be/", true) ||
            url.contains("youtube.com/live/", true) || url.contains("youtube.com/shorts/", true)

    fun isFacebook(url: String): Boolean = url.contains("facebook.com", true) || url.contains("fb.watch", true)

    /** Normalisasi nama: buang akhiran kualitas untuk kolom sortName. */
    fun normalizeName(name: String): String {
        var n = name.trim()
        repeat(3) {
            n = qualitySuffix.replace(n, "")
        }
        return n.trim()
    }

    fun normalizeCategory(group: String): String = group.trim()

    /** Badge kualitas dari nama asli (Section 4.8): 4K > FHD > HD > DRM > HD LIVE. */
    fun qualityBadge(name: String, drm: String?): String {
        val upper = name.uppercase()
        return when {
            upper.contains("4K") || upper.contains("UHD") -> "4K UHD"
            upper.contains("FHD") || upper.contains("1080") -> "1080p FHD"
            upper.contains("HD") || upper.contains("720") -> "720p HD"
            drm != null -> "DRM LIVE"
            else -> "HD LIVE"
        }
    }
}
