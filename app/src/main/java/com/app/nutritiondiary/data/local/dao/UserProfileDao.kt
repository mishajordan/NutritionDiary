package com.app.nutritiondiary.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.app.nutritiondiary.data.local.entity.UserProfileEntity

@Dao
interface UserProfileDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveProfile(profile: UserProfileEntity)

    @Query("SELECT * FROM user_profile WHERE userId = :userId")
    suspend fun getProfile(userId: Long): UserProfileEntity?

    @Query("DELETE FROM user_profile WHERE userId = :userId")
    suspend fun deleteProfile(userId: Long)
}