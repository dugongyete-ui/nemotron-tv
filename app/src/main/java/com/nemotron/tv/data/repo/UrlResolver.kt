package com.nemotron.tv.data.repo

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Resolver URL pendek dan Google Drive (Section 4.6).
 */
object UrlResolver {

    private val shorteners = listOf("bit.ly", "t.co", "sw.run", "beetv.my.id", "tinyurl.com")

    data class Resolved(val url: String, val playable: Boolean, val contentType: String = "")

    fun needsResolve(url: String): Boolean {
        val lower = url.lowercase()
        if (shorteners.any { lower.contains(it) }) return true
        if (lower.contains("drive.google.com/file/d/")) return true
        return false
    }

    fun convertDrive(url: String): String {
        val regex = Regex("drive\\.google\\.com/file/d/([\\w-]+)")
        val match = regex.find(url)
        return if (match != null) {
            "https://drive.usercontent.google.com/download?id=${match.groupValues[1]}&export=download&confirm=t"
        } else url
    }

    fun resolve(url: String): Resolved {
        var target = if (url.contains("drive.google.com", true)) convertDrive(url) else url
        if (!needsResolve(url) && !target.startsWith("http", true)) {
            return Resolved(url, true)
        }
        val finalUrl = PlaylistFetcher.resolveRedirects(Secrets.generalClient(), target)
        target = if (finalUrl.contains("drive.google.com", true)) convertDrive(finalUrl) else finalUrl

        // Cek apakah hasil akhir masih HTML
        try {
            val req = Request.Builder()
                .url(target)
                .header("User-Agent", PlaylistFetcher.DESKTOP_UA)
                .header("Accept", "*/*")
                .build()
            val resp = Secrets.generalClient().newCall(req).execute()
            val ct = resp.header("Content-Type") ?: ""
            resp.close()
            val isHtml = ct.contains("text/html", true)
            return Resolved(target, !isHtml, ct)
        } catch (e: Exception) {
            return Resolved(target, true)
        }
    }
}
