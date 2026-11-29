package com.nemotron.tv.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class StreamKind { DIRECT, YOUTUBE, UNPLAYABLE }

@Entity(tableName = "channels")
data class Channel(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var name: String = "",
    var sortName: String = "",
    var tvgId: String? = null,
    var category: String = "",
    var logoUrl: String? = null,
    var streamUrl: String = "",
    var streamKind: String = StreamKind.DIRECT.name,
    var userAgent: String? = null,
    var referer: String? = null,
    var origin: String? = null,
    var extraHeadersJson: String? = null,
    var drmType: String? = null,
    var licenseKey: String? = null,
    var sourceId: String = "",
    var updatedAt: Long = System.currentTimeMillis()
) {
    fun kind(): StreamKind = try {
        StreamKind.valueOf(streamKind)
    } catch (e: Exception) {
        StreamKind.DIRECT
    }

    fun isFavoriteCategory(): Boolean = category.equals("FAVORIT", ignoreCase = true)
}
