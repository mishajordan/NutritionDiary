package com.app.nutritiondiary.data

import com.app.nutritiondiary.data.local.dao.UserProfileDao
import com.app.nutritiondiary.data.local.entity.UserProfileEntity
import com.app.nutritiondiary.domain.model.*

class ProfileRepository(private val dao: UserProfileDao) {

    suspend fun saveProfile(profile: UserProfile, targetCalories: Double, userId: Long) {
        val entity = UserProfileEntity(
            userId = userId,
            name = profile.name,
            gender = profile.gender.name,
            age = profile.age,
            heightCm = profile.heightCm,
            weightKg = profile.weightKg,
            activityLevel = profile.activityLevel.name,
            allergies = profile.allergies.joinToString(","),
            preferences = profile.preferences.joinToString(","),
            goal = profile.goal.name,
            targetCalories = targetCalories
        )
        dao.saveProfile(entity)
    }

    suspend fun getProfile(userId: Long): Pair<UserProfile, Double>? {
        val entity = dao.getProfile(userId) ?: return null
        val profile = UserProfile(
            name = entity.name,
            gender = Gender.valueOf(entity.gender),
            age = entity.age,
            heightCm = entity.heightCm,
            weightKg = entity.weightKg,
            activityLevel = ActivityLevel.valueOf(entity.activityLevel),
            allergies = if (entity.allergies.isBlank()) emptyList() else entity.allergies.split(","),
            preferences = if (entity.preferences.isBlank()) emptyList() else entity.preferences.split(","),
            goal = Goal.valueOf(entity.goal)
        )
        return profile to entity.targetCalories
    }

    suspend fun clearProfile(userId: Long) {
        dao.deleteProfile(userId)
    }
}