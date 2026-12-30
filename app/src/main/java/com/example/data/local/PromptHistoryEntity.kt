package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "prompt_history")
data class PromptHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val createdAtMs: Long,
    val userPromptHi: String,
    val videoName: String?,
    val videoResolution: String?,
    val categoryTagsCsv: String,
    val resultJson: String,
    val hadVideoInput: Boolean,
    val analysisSourceLabel: String
)
