package com.app.nutritiondiary.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val userId: Long,
    val name: String,
    val gender: String,
    val age: Int,
    val heightCm: Int,
    val weightKg: Double,
    val activityLevel: String,
    val allergies: String,
    val preferences: String,
    val goal: String,
    val targetCalories: Double
)
