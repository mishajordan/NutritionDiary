package com.app.nutritiondiary.data.remote.dto

data class ReplaceMealResponse (
    val name: String,
    val calories: Int,
    val protein: Double,
    val fat: Double,
    val carbs: Double,
    val grams: Int = 100
)