package com.app.nutritiondiary.data.local.dao

import androidx.room.*
import com.app.nutritiondiary.data.local.entity.DishEntity

@Dao
interface DishDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDish(dish: DishEntity)

    @Query("SELECT * FROM dishes ORDER BY name")
    suspend fun getAllDishes(): List<DishEntity>

    @Query("SELECT * FROM dishes WHERE category = :category")
    suspend fun getDishesByCategory(category: String): List<DishEntity>

    @Query("SELECT * FROM dishes WHERE type = :type")
    suspend fun getDishesByType(type: String): List<DishEntity>

    @Query("SELECT * FROM dishes WHERE isForAiGeneration = 1")
    suspend fun getAiGenerationDishes(): List<DishEntity>

    @Query("SELECT * FROM dishes WHERE id = :id")
    suspend fun getDishById(id: Int): DishEntity?

    @Query("SELECT * FROM dishes WHERE name = :name LIMIT 1")
    suspend fun getDishByName(name: String): DishEntity?

    @Query("DELETE FROM dishes")
    suspend fun clearAll()
}