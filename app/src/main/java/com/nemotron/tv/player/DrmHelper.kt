package com.nemotron.tv.player

import android.util.Base64
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManager
import androidx.media3.exoplayer.drm.ExoMediaDrm
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback
import androidx.media3.exoplayer.drm.MediaDrmCallback
import com.nemotron.tv.data.model.Channel
import java.util.UUID

/**
 * DRM helper (Section 4.8):
 * - ClearKey kid:key hex -> JWK JSON -> MediaDrmCallback lokal
 * - Widevine URL lisensi -> HttpMediaDrmCallback
 */
@UnstableApi
object DrmHelper {

    private val clearKeyPattern = Regex("^[0-9a-fA-F]{32}:[0-9a-fA-F]{32}$")

    fun isClearKey(channel: Channel): Boolean =
        channel.drmType == "clearkey" || (channel.licenseKey?.matches(clearKeyPattern) == true)

    fun isWidevine(channel: Channel): Boolean =
        channel.drmType == "widevine" ||
            (channel.licenseKey?.startsWith("http", true) == true && !isClearKey(channel))

    fun hasDrm(channel: Channel): Boolean = isClearKey(channel) || isWidevine(channel)

    fun hexToBase64Url(hex: String): String {
        val len = hex.length / 2
        val data = ByteArray(len)
        for (i in 0 until len) {
            val hi = Character.digit(hex[i * 2], 16)
            val lo = Character.digit(hex[i * 2 + 1], 16)
            data[i] = ((hi shl 4) + lo).toByte()
        }
        return Base64.encodeToString(data, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    /** Callback ClearKey lokal: langsung melayani JWK JSON tanpa server lisensi. */
    private class LocalClearKeyCallback(private val jwk: String) : MediaDrmCallback {
        override fun executeKeyRequest(uuid: UUID, request: ExoMediaDrm.KeyRequest): ByteArray {
            return jwk.toByteArray(Charsets.UTF_8)
        }

        override fun executeProvisionRequest(uuid: UUID, request: ExoMediaDrm.ProvisionRequest): ByteArray {
            throw UnsupportedOperationException("ClearKey lokal tidak butuh provisioning")
        }
    }

    /** Bangun DrmSessionManager bila channel ber-DRM, selain itu null. */
    fun buildSessionManager(channel: Channel): DrmSessionManager? {
        return when {
            isClearKey(channel) -> {
                val licenseKey = channel.licenseKey ?: return null
                val parts = licenseKey.split(":")
                if (parts.size != 2) return null
                val jwk = """{"keys":[{"kty":"oct","k":"${hexToBase64Url(parts[1])}","kid":"${hexToBase64Url(parts[0])}"}],"type":"temporary"}"""
                DefaultDrmSessionManager.Builder()
                    .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                    .setMultiSession(false)
                    .build(LocalClearKeyCallback(jwk))
            }
            isWidevine(channel) -> {
                val licenseUrl = channel.licenseKey ?: return null
                val httpFactory = DefaultHttpDataSource.Factory()
                    .setUserAgent(ChannelHeaders.userAgentFor(channel))
                    .setAllowCrossProtocolRedirects(true)
                    .setConnectTimeoutMs(15_000)
                    .setReadTimeoutMs(20_000)
                val headers = ChannelHeaders.mapFor(channel)
                    .filterKeys { it.equals("Accept", true).not() }
                if (headers.isNotEmpty()) httpFactory.setDefaultRequestProperties(headers)
                val callback = HttpMediaDrmCallback(licenseUrl, httpFactory)
                DefaultDrmSessionManager.Builder()
                    .setUuidAndExoMediaDrmProvider(C.WIDEVINE_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                    .setMultiSession(true)
                    .build(callback)
            }
            else -> null
        }
    }

    /** UUID scheme Widevine untuk konfigurasi MediaItem. */
    fun widevineUuid(): UUID = C.WIDEVINE_UUID
}
