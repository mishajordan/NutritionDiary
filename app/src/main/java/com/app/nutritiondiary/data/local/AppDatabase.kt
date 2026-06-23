package com.app.nutritiondiary.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.app.nutritiondiary.data.InitialData
import com.app.nutritiondiary.data.local.dao.*
import com.app.nutritiondiary.data.local.entity.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        UserEntity::class,
        UserProfileEntity::class,
        DiaryEntryEntity::class,
        DishEntity::class,
        ChatMessageEntity::class,
        AiMealPlanEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun userProfileDao(): UserProfileDao
    abstract fun diaryDao(): DiaryDao
    abstract fun dishDao(): DishDao
    abstract fun chatDao(): ChatDao
    abstract fun aiMealPlanDao(): AiMealPlanDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "nutrition_diary_db"
                )
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            // Заполняем блюда сразу при создании базы
                            CoroutineScope(Dispatchers.IO).launch {
                                INSTANCE?.dishDao()?.let { dao ->
                                    InitialData.dishes.forEach { dao.insertDish(it) }
                                }
                            }
                        }
                    })
                    .fallbackToDestructiveMigration(true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}