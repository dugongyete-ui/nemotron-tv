package com.nemotron.tv.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sources")
data class SourceState(
    @PrimaryKey var sourceId: String,
    var url: String = "",
    var kind: String = "",
    var lastStatus: String = "",
    var lastCheckedMs: Long = 0
)
