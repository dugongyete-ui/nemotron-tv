package com.nemotron.tv.data.model

import androidx.room.Entity

@Entity(tableName = "epg", primaryKeys = ["channelId", "startMs"])
data class EpgProgramme(
    var channelId: String = "",
    var startMs: Long = 0,
    var endMs: Long = 0,
    var title: String = "",
    var desc: String = ""
)
