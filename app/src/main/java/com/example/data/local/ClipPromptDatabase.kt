package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PromptHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ClipPromptDatabase : RoomDatabase() {
    abstract fun promptHistoryDao(): PromptHistoryDao

    companion object {
        @Volatile
        private var instance: ClipPromptDatabase? = null

        fun getInstance(context: Context): ClipPromptDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ClipPromptDatabase::class.java,
                    "clip_prompt_cache.db"
                ).build().also { instance = it }
            }
        }
    }
}
