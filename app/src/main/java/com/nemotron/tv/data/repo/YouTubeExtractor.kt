package com.nemotron.tv.data.repo

import com.google.gson.JsonParser
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * YouTubeExtractor (Section 4.7): Innertube WEB -> iOS -> scraping watch page.
 * Ambil hlsManifestUrl untuk live, atau format progressive terbaik.
 */
object YouTubeExtractor {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    fun extract(videoId: String): String? {
        return innertubeWeb(videoId) ?: innertubeIos(videoId) ?: scraping(videoId)
    }

    fun videoIdFrom(url: String): String? {
        val patterns = listOf(
            Regex("v=([\\w-]{6,})", RegexOption.IGNORE_CASE),
            Regex("youtu\\.be/([\\w-]{6,})", RegexOption.IGNORE_CASE),
            Regex("youtube\\.com/live/([\\w-]{6,})", RegexOption.IGNORE_CASE),
            Regex("youtube\\.com/shorts/([\\w-]{6,})", RegexOption.IGNORE_CASE)
        )
        patterns.forEach { p ->
            val m = p.find(url)
            if (m != null) return m.groupValues[1]
        }
        return null
    }

    private fun innertubeWeb(videoId: String): String? {
        val body = """
            {"context":{"client":{"clientName":"WEB","clientVersion":"2.20260708.00.00","hl":"id","gl":"ID"}},"videoId":"$videoId"}
        """.trimIndent()
        return innertubeRequest(body, PlaylistFetcher.DESKTOP_UA, referer = "https://www.youtube.com/")
    }

    private fun innertubeIos(videoId: String): String? {
        val body = """
            {"context":{"client":{"clientName":"iOS","clientVersion":"19.29.1","hl":"id","gl":"ID"},"osVersion":"18.6.2"},"videoId":"$videoId"}
        """.trimIndent()
        val ua = "com.google.ios.youtube/19.29.1 (iPhone14,3; U; CPU iOS 18_6_2 like Mac OS X)"
        return innertubeRequest(body, ua, referer = null)
    }

    private fun innertubeRequest(body: String, userAgent: String, referer: String?): String? {
        var resp: okhttp3.Response? = null
        return try {
            val builder = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/player")
                .header("Content-Type", "application/json")
                .header("User-Agent", userAgent)
                .header("Origin", "https://www.youtube.com")
                .post(body.toRequestBody("application/json".toMediaType()))
            referer?.let { builder.header("Referer", it) }
            resp = client.newCall(builder.build()).execute()
            if (!resp.isSuccessful) {
                null
            } else {
                val text = resp.body?.string()
                text?.let { extractFromJson(it) }
            }
        } catch (e: Exception) {
            null
        } finally {
            try {
                resp?.close()
            } catch (ignored: Exception) {
            }
        }
    }

    private fun extractFromJson(json: String): String? {
        return try {
            val root = JsonParser.parseString(json).asJsonObject
            val streaming = root.getAsJsonObject("streamingData") ?: return null
            val hls = streaming.get("hlsManifestUrl")?.asString
            if (!hls.isNullOrBlank()) return hls
            val formats = streaming.getAsJsonArray("formats") ?: return null
            var best: String? = null
            var bestItag = -1
            formats.forEach { f ->
                if (f.isJsonObject) {
                    val o = f.asJsonObject
                    val itag = o.get("itag")?.asInt ?: -1
                    val url = o.get("url")?.asString
                    if (url != null && itag > bestItag) {
                        bestItag = itag
                        best = url
                    }
                }
            }
            best
        } catch (e: Exception) {
            null
        }
    }

    private fun scraping(videoId: String): String? {
        var resp: okhttp3.Response? = null
        return try {
            val req = Request.Builder()
                .url("https://www.youtube.com/watch?v=$videoId")
                .header("User-Agent", PlaylistFetcher.DESKTOP_UA)
                .header("Accept-Language", "id-ID,id;q=0.9")
                .get()
                .build()
            resp = client.newCall(req).execute()
            if (!resp.isSuccessful) {
                null
            } else {
                val html = resp.body?.string() ?: return null
                val regex = Regex("\"ytInitialPlayerResponse\"\\s*=\\s*(\\{.+?\\});")
                val m = regex.find(html)
                m?.let { extractFromJson(it.groupValues[1]) }
            }
        } catch (e: Exception) {
            null
        } finally {
            try {
                resp?.close()
            } catch (ignored: Exception) {
            }
        }
    }
}
