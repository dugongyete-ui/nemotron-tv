package com.nemotron.tv.player

import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.data.repo.M3uParser

/** Badge kualitas (Section 4.8). */
object QualityBadge {
    fun of(channel: Channel): String = M3uParser.qualityBadge(channel.name, channel.drmType ?: channel.licenseKey)
}
