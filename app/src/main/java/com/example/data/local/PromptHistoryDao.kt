package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PromptHistoryDao {
    @Query("SELECT * FROM prompt_history ORDER BY createdAtMs DESC LIMIT 50")
    fun observeAll(): Flow<List<PromptHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PromptHistoryEntity): Long

    @Query("DELETE FROM prompt_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM prompt_history")
    suspend fun clearAll()
}
