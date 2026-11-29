package com.nemotron.tv.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.data.repo.PlaylistFetcher
import com.nemotron.tv.data.repo.Secrets
import com.nemotron.tv.data.repo.UrlResolver
import com.nemotron.tv.data.repo.YouTubeExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * PlayerManager (Section 4.8):
 * - Header per-channel, DRM Widevine/ClearKey, buffer 1000/2000/15000/50000
 * - Urutan percobaan: URL utama -> URL resolved -> alternatif -> standby (Section 4.11)
 * - Singleton agar rotasi tidak me-restart stream (Section 5.4)
 */
@UnstableApi
object PlayerManager {

    private const val MAX_RETRIES = 2
    private const val STANDBY_RETRY_INTERVAL_MS = 30_000L
    private const val STANDBY_MAX_RETRY = 5

    private val mainHandler = Handler(Looper.getMainLooper())

    var currentChannel: Channel? = null
        private set

    var player: ExoPlayer? = null
        private set

    var inStandby: Boolean = false
        private set

    val statusListeners = mutableListOf<(String) -> Unit>()

    private var retryAttempt = 0
    private var resolvedUrl: String? = null
    private var triedResolved = false
    private var triedAlternatives = false
    private var standbyRetryCount = 0
    private var standbyRetryRunnable: Runnable? = null
    private var contextRef: Context? = null

    fun notifyStatus(status: String) {
        mainHandler.post {
            statusListeners.toList().forEach { it(status) }
        }
    }

    /** Main entry: putar channel dengan rantai fallback. */
    fun play(context: Context, channel: Channel) {
        contextRef = context.applicationContext
        release()
        inStandby = false
        standbyRetryCount = 0
        retryAttempt = 0
        triedResolved = false
        triedAlternatives = false
        resolvedUrl = null
        currentChannel = channel
        notifyStatus("MENGHUBUNGKAN")
        CoroutineScope(Dispatchers.IO).launch {
            val url = resolveStreamUrl(channel)
            withContext(Dispatchers.Main) {
                if (url == null) {
                    enterStandby(context)
                } else {
                    buildAndStart(context, channel, url)
                }
            }
        }
    }

    /** Resolve URL sesuai StreamKind (Section 4.6, 4.7). */
    private fun resolveStreamUrl(channel: Channel): String? {
        return try {
            when (channel.kind().name) {
                "YOUTUBE" -> {
                    val vid = YouTubeExtractor.videoIdFrom(channel.streamUrl)
                    vid?.let { YouTubeExtractor.extract(it) }
                }
                "UNPLAYABLE" -> null
                else -> {
                    if (UrlResolver.needsResolve(channel.streamUrl)) {
                        val r = UrlResolver.resolve(channel.streamUrl)
                        resolvedUrl = r.url
                        if (r.playable) r.url else null
                    } else {
                        channel.streamUrl
                    }
                }
            }
        } catch (e: Exception) {
            channel.streamUrl.takeIf { it.startsWith("http") }
        }
    }

    private fun buildAndStart(context: Context, channel: Channel, url: String) {
        try {
            // Widevine via MediaItem DRM config; ClearKey via fixed session manager (di exoSetup)
            val mimeType = guessMimeType(url)
            val mediaItem = MediaItem.Builder().setUri(url).apply {
                mimeType?.let { setMimeType(it) }
                if (DrmHelper.isWidevine(channel)) {
                    val drmCfg = MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
                        .setLicenseUri(channel.licenseKey ?: "")
                        .setLicenseRequestHeaders(
                            ChannelHeaders.mapFor(channel)
                                .filterKeys { !it.equals("Accept", true) }
                        )
                        .setMultiSession(true)
                        .build()
                    setDrmConfiguration(drmCfg)
                }
            }.build()

            exoSetup(mediaItem)
        } catch (e: Exception) {
            onError()
        }
    }

    private fun exoSetup(mediaItem: MediaItem) {
        val context = contextRef ?: return
        try {
            val headers = ChannelHeaders.mapFor(currentChannel ?: return)
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent(ChannelHeaders.userAgentFor(currentChannel ?: return))
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(20_000)
            if (headers.isNotEmpty()) httpFactory.setDefaultRequestProperties(headers)

            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(15_000, 50_000, 1_000, 2_000)
                .build()

            val mediaSourceFactory = DefaultMediaSourceFactory(httpFactory)
            val drmManager = DrmHelper.buildSessionManager(currentChannel ?: return)
            if (DrmHelper.isClearKey(currentChannel ?: return) && drmManager != null) {
                mediaSourceFactory.setDrmSessionManagerProvider { _ -> drmManager }
            }

            val exo = ExoPlayer.Builder(context.applicationContext)
                .setMediaSourceFactory(mediaSourceFactory)
                .setLoadControl(loadControl)
                .build()
            exo.setMediaItem(mediaItem)
            exo.addListener(playerListener)
            exo.prepare()
            exo.playWhenReady = true
            player = exo
        } catch (e: Exception) {
            onError()
        }
    }

    private fun guessMimeType(url: String): String? = when {
        url.contains(".m3u8", true) || url.contains("m3u8", true) -> "application/x-mpegURL"
        url.contains(".mpd", true) -> "application/dash+xml"
        else -> null
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            when (state) {
                Player.STATE_BUFFERING -> if (!inStandby) notifyStatus("MENGHUBUNGKAN")
                Player.STATE_READY -> if (!inStandby) notifyStatus("LIVE")
                Player.STATE_IDLE -> {}
                Player.STATE_ENDED -> onError()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            onError()
        }
    }

    /** Rantai percobaan kegagalan: retry -> resolved -> alternatif -> standby. */
    private fun onError() {
        val context = contextRef ?: return
        val channel = currentChannel ?: return
        if (inStandby) return

        // 1. Retry URL sama
        if (retryAttempt < MAX_RETRIES) {
            retryAttempt++
            notifyStatus("MENYAMBUNG ULANG $retryAttempt/$MAX_RETRIES")
            val url = player?.currentMediaItem?.localConfiguration?.uri?.toString() ?: channel.streamUrl
            mainHandler.postDelayed({
                if (!inStandby && currentChannel === channel) {
                    buildAndStart(context, channel, url)
                }
            }, 1500)
            return
        }

        // 2. URL hasil resolver (bila berbeda dan belum dicoba)
        if (!triedResolved && resolvedUrl != null && resolvedUrl != channel.streamUrl) {
            triedResolved = true
            retryAttempt = 0
            buildAndStart(context, channel, resolvedUrl!!)
            return
        }

        // 3. Alternatif channel sama (sumber berbeda)
        if (!triedAlternatives) {
            triedAlternatives = true
            CoroutineScope(Dispatchers.IO).launch {
                val alt = try {
                    com.nemotron.tv.data.repo.SourceManager.get(context)
                        .alternatives(channel).firstOrNull()
                } catch (e: Exception) {
                    null
                }
                withContext(Dispatchers.Main) {
                    if (alt != null && currentChannel === channel && !inStandby) {
                        play(context, alt)
                    } else {
                        enterStandby(context)
                    }
                }
            }
            return
        }

        // 4. Standby
        enterStandby(context)
    }

    /** Standby video looping + auto-retry 30 detik maks 5x (Section 4.11). */
    fun enterStandby(context: Context) {
        if (inStandby) return
        inStandby = true
        notifyStatus("SIARAN BELUM TERSEDIA")
        release()

        // Auto-retry pertama
        val channel = currentChannel
        if (channel != null) {
            scheduleStandbyRetry(context, channel)
        }
    }

    private fun scheduleStandbyRetry(context: Context, channel: Channel) {
        if (!inStandby || currentChannel !== channel) return
        if (standbyRetryCount >= STANDBY_MAX_RETRY) return
        val r = Runnable { doStandbyRetry(context, channel) }
        standbyRetryRunnable = r
        mainHandler.postDelayed(r, STANDBY_RETRY_INTERVAL_MS)
    }

    private fun doStandbyRetry(context: Context, channel: Channel) {
        if (!inStandby || currentChannel !== channel) return
        if (standbyRetryCount >= STANDBY_MAX_RETRY) return
        standbyRetryCount++
        retryAttempt = 0
        triedResolved = false
        triedAlternatives = false
        CoroutineScope(Dispatchers.IO).launch {
            val url = resolveStreamUrlChecked(channel)
            withContext(Dispatchers.Main) {
                if (url != null && inStandby && currentChannel === channel) {
                    // Stream hidup lagi: keluar standby dan putar
                    inStandby = false
                    notifyStatus("MENGHUBUNGKAN")
                    buildAndStart(context, channel, url)
                } else if (inStandby && currentChannel === channel) {
                    scheduleStandbyRetry(context, channel)
                }
            }
        }
    }

    private fun resolveStreamUrlChecked(channel: Channel): String? = try {
        when (channel.kind().name) {
            "YOUTUBE" -> {
                val vid = YouTubeExtractor.videoIdFrom(channel.streamUrl)
                vid?.let { YouTubeExtractor.extract(it) }
            }
            "UNPLAYABLE" -> null
            else -> {
                if (UrlResolver.needsResolve(channel.streamUrl)) {
                    val r = UrlResolver.resolve(channel.streamUrl)
                    resolvedUrl = r.url
                    if (r.playable) r.url else null
                } else channel.streamUrl
            }
        }
    } catch (e: Exception) {
        null
    }

    /** Keluar standby (contoh: stream kembali hidup). */
    fun exitStandby() {
        inStandby = false
        standbyRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        standbyRetryRunnable = null
    }

    /** Tombol ganti server: putar alternatif berikutnya. */
    fun switchToAlternative(context: Context) {
        val channel = currentChannel ?: return
        CoroutineScope(Dispatchers.IO).launch {
            val alts = try {
                com.nemotron.tv.data.repo.SourceManager.get(context).alternatives(channel)
            } catch (e: Exception) {
                emptyList()
            }
            withContext(Dispatchers.Main) {
                val alt = alts.firstOrNull()
                if (alt != null) {
                    play(context, alt)
                } else {
                    // Tak ada alternatif: retry dari awal
                    play(context, channel)
                }
            }
        }
    }

    fun pause() {
        player?.pause()
    }

    fun resume() {
        player?.play()
    }

    fun isPlaying(): Boolean = player?.isPlaying == true

    fun release() {
        standbyRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        standbyRetryRunnable = null
        player?.removeListener(playerListener)
        try {
            player?.release()
        } catch (e: Exception) {
        }
        player = null
    }
}
