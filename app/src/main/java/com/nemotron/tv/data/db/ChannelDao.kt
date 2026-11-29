package com.nemotron.tv.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nemotron.tv.data.model.Channel

@Dao
interface ChannelDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(channels: List<Channel>)

    @Query("SELECT * FROM channels ORDER BY sortName COLLATE NOCASE ASC")
    suspend fun getAll(): List<Channel>

    @Query("SELECT * FROM channels WHERE LOWER(name) LIKE '%' || :q || '%' OR LOWER(category) LIKE '%' || :q || '%' ORDER BY sortName COLLATE NOCASE ASC")
    suspend fun search(q: String): List<Channel>

    @Query("SELECT * FROM channels WHERE LOWER(sortName) = LOWER(:name) ORDER BY sourceId ASC")
    suspend fun findAlternatives(name: String): List<Channel>

    @Query("SELECT * FROM channels WHERE category = :category COLLATE NOCASE ORDER BY sortName COLLATE NOCASE ASC")
    suspend fun byCategory(category: String): List<Channel>

    @Query("DELETE FROM channels")
    suspend fun clear()
}
