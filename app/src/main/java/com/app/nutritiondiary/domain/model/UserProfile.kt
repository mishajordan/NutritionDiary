package com.app.nutritiondiary.domain.model

enum class Gender { MALE, FEMALE }

enum class ActivityLevel(val multiplier: Double, val label: String) {
    SEDENTARY(1.2, "Сидячий образ жизни"),
    LIGHT(1.375, "Лёгкая активность (1-3 раза в неделю)"),
    MODERATE(1.55, "Умеренная активность (3-5 раза в неделю)"),
    ACTIVE(1.725, "Высокая активность (6-7 раза в неделю)"),
    EXTREME(1.9, "Экстремальная активность")
}

enum class Goal(val calorieDelta: Int, val label: String) {
    LOSE_WEIGHT(-500, "Похудение"),
    MAINTAIN(0, "Поддержание веса"),
    GAIN_MUSCLE(300, "Набор мышечной массы")
}

data class UserProfile(
    val name: String,
    val gender: Gender,
    val age: Int,
    val heightCm: Int,
    val weightKg: Double,
    val activityLevel: ActivityLevel,
    val allergies: List<String>,
    val preferences: List<String>,
    val goal: Goal
)