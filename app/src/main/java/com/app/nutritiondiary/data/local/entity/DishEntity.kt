package com.app.nutritiondiary.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "dishes")
data class DishEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val caloriesPer100g: Double,
    val proteinPer100g: Double,
    val fatPer100g: Double,
    val carbsPer100g: Double,
    val category: String,      // "breakfast", "lunch", "dinner", "snack", "drink"
    val type: String,          // "meat", "fish", "garnish", "vegetable", "fruit", "dairy", "nuts", "oil", "bread", "snack", "drink", "breakfast"
    val allergens: String,     // "молоко,орехи" или пусто
    val unit: String = "г",    // "г" или "шт"
    val isForAiGeneration: Boolean = true
)