package com.nemotron.tv.data.repo

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.zip.GZIPInputStream

data class FetchResult(
    val ok: Boolean,
    val code: Int = 0,
    val body: String = "",
    val finalUrl: String = "",
    val error: String = "",
    val contentType: String = ""
)

/**
 * Aturan jaringan playlist (Section 4.2):
 * - UA rahasia untuk endpoint terproteksi, redirect manual maks 5 lompatan,
 * - gzip didekode manual, status 403 berarti UA ditolak, timeout 20 detik.
 */
object PlaylistFetcher {

    private const val MAX_REDIRECTS = 5
    const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    fun fetch(
        client: OkHttpClient,
        url: String,
        userAgent: String?,
        referer: String? = null,
        extraHeaders: Map<String, String> = emptyMap()
    ): FetchResult {
        var current = url
        var hops = 0
        while (true) {
            val builder = Request.Builder()
                .url(current)
                .header("User-Agent", userAgent?.takeIf { it.isNotBlank() } ?: DESKTOP_UA)
                .header("Accept", "*/*")
                .header("Accept-Encoding", "gzip, deflate")
            referer?.let { builder.header("Referer", it) }
            extraHeaders.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank() &&
                    k.equals("user-agent", true).not() &&
                    k.equals("accept-encoding", true).not()
                ) builder.header(k, v)
            }
            var response: Response? = null
            return try {
                response = client.newCall(builder.build()).execute()
                val code = response.code
                if (code in 300..399) {
                    val location = response.header("Location")
                    response.close()
                    if (hops >= MAX_REDIRECTS || location.isNullOrBlank()) {
                        FetchResult(false, code, error = "Terlalu banyak redirect")
                    } else {
                        current = java.net.URI(current).resolve(location).toString()
                        hops++
                        continue
                    }
                } else if (code == 403) {
                    val text = try { response.body?.string()?.take(200) ?: "" } catch (e: Exception) { "" }
                    response.close()
                    FetchResult(false, code, error = "UA ditolak: $text")
                } else if (!code.toString().startsWith("2")) {
                    response.close()
                    FetchResult(false, code, error = "HTTP $code")
                } else {
                    val body = decodeBody(response)
                    val ct = response.header("Content-Type") ?: ""
                    response.close()
                    FetchResult(true, code, body, current, contentType = ct)
                }
            } catch (e: Exception) {
                try { response?.close() } catch (ignored: Exception) {}
                FetchResult(false, error = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private fun decodeBody(response: Response): String {
        val encoding = response.header("Content-Encoding") ?: ""
        val body = response.body ?: return ""
        return if (encoding.contains("gzip", ignoreCase = true)) {
            try {
                GZIPInputStream(body.byteStream()).use { gzip ->
                    gzip.readBytes().toString(Charsets.UTF_8)
                }
            } catch (e: Exception) {
                body.string()
            }
        } else {
            body.string()
        }
    }

    /** Unduh binary (video standby) dengan redirect manual. */
    fun download(
        client: OkHttpClient,
        url: String,
        userAgent: String? = null,
        maxBytes: Long = 64L * 1024 * 1024
    ): ByteArray? {
        var current = url
        var hops = 0
        repeat(MAX_REDIRECTS + 1) {
            val req = Request.Builder()
                .url(current)
                .header("User-Agent", userAgent?.takeIf { it.isNotBlank() } ?: DESKTOP_UA)
                .header("Accept", "*/*")
                .build()
            return try {
                val resp = client.newCall(req).execute()
                if (resp.code in 300..399) {
                    val loc = resp.header("Location")
                    resp.close()
                    if (loc.isNullOrBlank() || hops >= MAX_REDIRECTS) return null
                    current = java.net.URI(current).resolve(loc).toString()
                    hops++
                    return@repeat
                }
                if (!resp.isSuccessful) {
                    resp.close()
                    return null
                }
                val stream = resp.body?.byteStream() ?: return null.also { resp.close() }
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                var read: Int
                var total = 0L
                while (stream.read(buf).also { read = it } != -1) {
                    total += read
                    if (total > maxBytes) {
                        stream.close(); resp.close(); return null
                    }
                    out.write(buf, 0, read)
                }
                stream.close()
                resp.close()
                out.toByteArray()
            } catch (e: Exception) {
                null
            }
        }
        return null
    }

    /** Ikuti redirect untuk resolver URL pendek (Section 4.6). */
    fun resolveRedirects(client: OkHttpClient, url: String, userAgent: String? = null): String {
        var current = url
        var hops = 0
        repeat(MAX_REDIRECTS + 1) {
            val req = Request.Builder()
                .url(current)
                .header("User-Agent", userAgent?.takeIf { it.isNotBlank() } ?: DESKTOP_UA)
                .header("Accept", "*/*")
                .build()
            try {
                val resp = client.newCall(req).execute()
                if (resp.code in 300..399) {
                    val loc = resp.header("Location")
                    resp.close()
                    if (loc.isNullOrBlank() || hops >= MAX_REDIRECTS) return current
                    current = java.net.URI(current).resolve(loc).toString()
                    hops++
                    return@repeat
                }
                resp.close()
                return current
            } catch (e: Exception) {
                return current
            }
        }
        return current
    }
}
