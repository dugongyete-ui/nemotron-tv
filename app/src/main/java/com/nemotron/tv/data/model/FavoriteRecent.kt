package com.nemotron.tv.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorites")
data class Favorite(
    @PrimaryKey var name: String
)

@Entity(tableName = "recents")
data class Recent(
    @PrimaryKey var name: String,
    var playedAt: Long = 0
)
