package com.nemotron.tv.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.data.model.EpgProgramme
import com.nemotron.tv.data.model.Favorite
import com.nemotron.tv.data.model.Recent
import com.nemotron.tv.data.model.SourceState

@Database(
    entities = [Channel::class, Favorite::class, Recent::class, EpgProgramme::class, SourceState::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun channelDao(): ChannelDao
    abstract fun epgDao(): EpgDao
    abstract fun sourceDao(): SourceDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun recentDao(): RecentDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "nemotron.db")
                .fallbackToDestructiveMigration()
                .build()
                .also { instance = it }
        }
    }
}
