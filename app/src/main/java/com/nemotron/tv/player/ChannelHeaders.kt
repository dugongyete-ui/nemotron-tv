package com.nemotron.tv.player

import com.google.gson.reflect.TypeToken
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.data.repo.PlaylistFetcher
import com.google.gson.Gson

/**
 * Header per-channel (Section 4.8):
 * UA channel (fallback Chrome desktop), Referer/Origin/Cookie/header ekstra, header Accept selalu ada.
 */
object ChannelHeaders {

    private val gson = Gson()

    fun mapFor(channel: Channel): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        map["Accept"] = "*/*"
        channel.userAgent?.takeIf { it.isNotBlank() }?.let { map["User-Agent"] = it }
        channel.referer?.takeIf { it.isNotBlank() }?.let { map["Referer"] = it }
        channel.origin?.takeIf { it.isNotBlank() }?.let { map["Origin"] = it }
        channel.extraHeadersJson?.takeIf { it.isNotBlank() }?.let { json ->
            try {
                val type = object : TypeToken<Map<String, String>>() {}.type
                val extra: Map<String, String> = gson.fromJson(json, type)
                extra.forEach { (k, v) ->
                    if (k.isNotBlank() && v.isNotBlank() &&
                        !k.equals("user-agent", true) && !k.equals("accept-encoding", true)
                    ) {
                        map[k] = v
                    }
                }
            } catch (e: Exception) {
                // header JSON korup: abaikan
            }
        }
        return map
    }

    fun userAgentFor(channel: Channel): String {
        return channel.userAgent?.takeIf { it.isNotBlank() } ?: PlaylistFetcher.DESKTOP_UA
    }
}
