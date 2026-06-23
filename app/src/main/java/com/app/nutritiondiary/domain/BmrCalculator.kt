package com.app.nutritiondiary.domain

import com.app.nutritiondiary.domain.model.Gender
import com.app.nutritiondiary.domain.model.UserProfile

object BmrCalculator {
    fun calculateBmr(profile: UserProfile): Double {
        val base = 10 * profile.weightKg + 6.25 * profile.heightCm - 5 * profile.age
        return when (profile.gender) {
            Gender.MALE -> base + 5
            Gender.FEMALE -> base - 161
        }
    }

    fun calculateTdee(profile: UserProfile): Double {
        return calculateBmr(profile) * profile.activityLevel.multiplier
    }

    fun calculateTargetCalories(profile: UserProfile): Double {
        val tdee = calculateTdee(profile)
        val rawTarget = tdee + profile.goal.calorieDelta
        // Ограничиваем разумным диапазоном (800–5000 ккал)
        return rawTarget.coerceIn(800.0, 5000.0)
    }
}