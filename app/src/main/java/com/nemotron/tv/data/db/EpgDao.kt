package com.nemotron.tv.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nemotron.tv.data.model.EpgProgramme

@Dao
interface EpgDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(programmes: List<EpgProgramme>)

    @Query("SELECT * FROM epg WHERE channelId = :channelId AND startMs <= :now AND endMs > :now LIMIT 1")
    suspend fun now(channelId: String, now: Long): EpgProgramme?

    @Query("SELECT * FROM epg WHERE channelId = :channelId AND startMs >= :now ORDER BY startMs ASC LIMIT 1")
    suspend fun next(channelId: String, now: Long): EpgProgramme?

    @Query("DELETE FROM epg")
    suspend fun clear()
}
