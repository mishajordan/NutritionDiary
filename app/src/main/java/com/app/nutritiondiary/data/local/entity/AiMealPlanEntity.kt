package com.app.nutritiondiary.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ai_meal_plans")
data class AiMealPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val date: String, // "2026-05-20"
    val jsonContent: String, // JSON с MealPlan
    val totalCalories: Int,
    val totalProtein: Double,
    val totalFat: Double,
    val totalCarbs: Double,
    val isSavedToDiary: Boolean = false
)