package com.app.nutritiondiary.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.app.nutritiondiary.data.local.entity.DiaryEntryEntity

@Dao
interface DiaryDao {
    @Insert
    suspend fun addEntry(entry: DiaryEntryEntity)

    @Query("""
    SELECT * FROM diary_entries 
    WHERE date = :dayStart AND userId = :userId 
    ORDER BY 
        CASE mealType
            WHEN 'BREAKFAST' THEN 1
            WHEN 'LUNCH' THEN 2
            WHEN 'DINNER' THEN 3
            WHEN 'SNACK' THEN 4
            ELSE 5
        END,
        id ASC
""")
    suspend fun getEntriesForDay(dayStart: Long, userId: Long): List<DiaryEntryEntity>

    @Query("DELETE FROM diary_entries WHERE id = :entryId AND userId = :userId")
    suspend fun deleteEntry(entryId: Int, userId: Long)

    @Query("""
        SELECT SUM(d.caloriesPer100g * e.grams / 100.0) as totalCalories,
               SUM(d.proteinPer100g * e.grams / 100.0) as totalProtein,
               SUM(d.fatPer100g * e.grams / 100.0) as totalFat,
               SUM(d.carbsPer100g * e.grams / 100.0) as totalCarbs
        FROM diary_entries e
        JOIN dishes d ON e.dishId = d.id
        WHERE e.date = :dayStart AND e.userId = :userId
    """)
    suspend fun getDayStats(dayStart: Long, userId: Long): DayStats?

    @Query("DELETE FROM diary_entries WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: Long)

    @Query("""
    SELECT COUNT(*) 
    FROM diary_entries 
    WHERE date = :dayStart AND userId = :userId
""")
    suspend fun getEntriesCountForDay(dayStart: Long, userId: Long): Int

    data class DayStats(
        val totalCalories: Double?,
        val totalProtein: Double?,
        val totalFat: Double?,
        val totalCarbs: Double?
    )
}