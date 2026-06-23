package com.app.nutritiondiary.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val role: String,      // "user" или "assistant"
    val content: String,
    val timestamp: Long = System.currentTimeMillis()
)