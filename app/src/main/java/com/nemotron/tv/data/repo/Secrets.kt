package com.nemotron.tv.data.repo

import android.util.Base64
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Endpoint #1 sampai #4 dilindungi gate User-Agent.
 * UA disimpan ter-obfuscate (Base64 + XOR 0x5A) dan didekode saat runtime.
 */
object Secrets {

    private const val ENC_UA =
        "OTU3dDI7NDc7PTV0Lix6dXoANS8ODHcVPDwzOTM7NncbKip6chYzNC8iYXobND4oNTM+emtqc3oZMig1Nz91a2lsdGp0anRq"

    fun secretUserAgent(): String {
        return try {
            val raw = Base64.decode(ENC_UA, Base64.NO_WRAP)
            val out = ByteArray(raw.size)
            for (i in raw.indices) out[i] = ((raw[i].toInt() xor 0x5A) and 0xFF).toByte()
            String(out, Charsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
    }

    fun isProtectedSource(url: String): Boolean {
        return url.startsWith("https://master-gohanma.pages.dev")
    }

    /** OkHttp client terpisah untuk sumber terproteksi (Section 4.2). */
    fun protectedClient(): OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    /** Client umum untuk sumber lain. */
    fun generalClient(): OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()
}
