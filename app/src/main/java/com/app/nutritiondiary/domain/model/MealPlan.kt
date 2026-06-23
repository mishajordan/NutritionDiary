package com.app.nutritiondiary.domain.model

data class MealPlan(
    val breakfast: List<MealItem>,
    val lunch: List<MealItem>,
    val dinner: List<MealItem>,
    val snacks: List<MealItem>
)

data class MealItem(
    val name: String,
    val calories: Int,
    val protein: Double,
    val fat: Double,
    val carbs: Double,
    val grams: Int = 100
)