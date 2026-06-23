package com.app.nutritiondiary.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.app.nutritiondiary.data.local.entity.AiMealPlanEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AiMealPlanDao {
    @Insert
    suspend fun insert(plan: AiMealPlanEntity): Long

    @Query("SELECT * FROM ai_meal_plans WHERE date = :date AND userId = :userId LIMIT 1")
    suspend fun getByDate(date: String, userId: Long): AiMealPlanEntity?

    @Query("SELECT * FROM ai_meal_plans WHERE userId = :userId ORDER BY date DESC")
    fun getAllForUser(userId: Long): Flow<List<AiMealPlanEntity>>

    @Query("UPDATE ai_meal_plans SET isSavedToDiary = 1 WHERE id = :id")
    suspend fun markAsSaved(id: Long)

    @Query("DELETE FROM ai_meal_plans WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: Long)

    @Query("DELETE FROM ai_meal_plans WHERE date = :date AND userId = :userId")
    suspend fun deleteByDate(date: String, userId: Long)
}