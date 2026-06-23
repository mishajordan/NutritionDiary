package com.app.nutritiondiary.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "diary_entries")
data class DiaryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val userId: Long,
    val date: Long, // timestamp начала дня
    val dishId: Int,
    val grams: Double,
    val mealType: String // BREAKFAST, LUNCH, DINNER, SNACK
)