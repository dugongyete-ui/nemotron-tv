package com.nemotron.tv.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.data.model.EpgProgramme
import com.nemotron.tv.data.model.Favorite
import com.nemotron.tv.data.model.Recent
import com.nemotron.tv.data.model.SourceState

@Dao
interface SourceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(states: List<SourceState>)

    @Query("SELECT * FROM sources")
    suspend fun getAll(): List<SourceState>

    @Query("DELETE FROM sources")
    suspend fun clear()
}

@Dao
interface FavoriteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(favorite: Favorite)

    @Query("DELETE FROM favorites WHERE name = :name")
    suspend fun delete(name: String)

    @Query("SELECT * FROM favorites")
    suspend fun getAll(): List<Favorite>
}

@Dao
interface RecentDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(recent: Recent)

    @Query("SELECT * FROM recents ORDER BY playedAt DESC LIMIT 20")
    suspend fun getAll(): List<Recent>

    @Query("DELETE FROM recents WHERE name NOT IN (SELECT name FROM recents ORDER BY playedAt DESC LIMIT 20)")
    suspend fun trim()
}

@Dao
interface MiscDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(channels: List<Channel>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProgrammes(programmes: List<EpgProgramme>)
}
