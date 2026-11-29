package com.nemotron.tv.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.nemotron.tv.BuildConfig
import com.nemotron.tv.data.repo.PlaylistFetcher
import com.nemotron.tv.data.repo.Secrets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Standby video "SIARAN BELUM TERSEDIA" (Section 4.11):
 * 1. Loop STANDBY_VIDEO_PRIMARY fullscreen; gagal unduh -> STANDBY_VIDEO_FALLBACK;
 *    keduanya gagal -> panel teks (overlay ditangani UI).
 * 2. Preload ke cacheDir/standby.mp4 (ukuran > 100 KB), pola tulis atomik .tmp + rename.
 * 3. Loop dengan Player.REPEAT_MODE_ONE.
 */
@UnstableApi
object StandbyManager {

    private var player: ExoPlayer? = null

    fun cacheFile(context: Context): File = File(context.cacheDir, "standby.mp4")

    /** Preload setelah app start: unduh sekali ke cache. */
    suspend fun preload(context: Context): Boolean = withContext(Dispatchers.IO) {
        val file = cacheFile(context)
        if (file.exists() && file.length() > 100 * 1024) return@withContext true
        val bytes = PlaylistFetcher.download(
            Secrets.generalClient(),
            BuildConfig.STANDBY_VIDEO_PRIMARY
        ) ?: PlaylistFetcher.download(
            Secrets.generalClient(),
            BuildConfig.STANDBY_VIDEO_FALLBACK
        ) ?: return@withContext false
        if (bytes.size <= 100 * 1024) return@withContext false
        return@withContext try {
            val tmp = File(context.cacheDir, "standby.mp4.tmp")
            tmp.outputStream().use { it.write(bytes) }
            file.delete()
            tmp.renameTo(file)
        } catch (e: Exception) {
            false
        }
    }

    fun isReady(context: Context): Boolean {
        val file = cacheFile(context)
        return file.exists() && file.length() > 100 * 1024
    }

    /** Player looping video standby (file cache), fallback ke URL remote. */
    fun getLoopingPlayer(context: Context): ExoPlayer? {
        player?.let {
            it.repeatMode = Player.REPEAT_MODE_ONE
            return it
        }
        return try {
            val item: MediaItem? = if (isReady(context)) {
                MediaItem.fromUri(android.net.Uri.fromFile(cacheFile(context)))
            } else null

            val exo = ExoPlayer.Builder(context.applicationContext).build()
            if (item != null) {
                exo.setMediaItem(item)
            } else {
                // Fallback streaming langsung tanpa cache
                exo.setMediaItem(MediaItem.fromUri(BuildConfig.STANDBY_VIDEO_PRIMARY))
            }
            exo.repeatMode = Player.REPEAT_MODE_ONE
            exo.playWhenReady = true
            exo.prepare()
            player = exo
            exo
        } catch (e: Exception) {
            null
        }
    }

    fun release() {
        player?.release()
        player = null
    }
}
