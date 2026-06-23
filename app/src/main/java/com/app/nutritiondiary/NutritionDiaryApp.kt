package com.app.nutritiondiary

import android.app.Application
import com.app.nutritiondiary.data.local.AppDatabase

class NutritionDiaryApp : Application() {
    companion object {
        lateinit var database: AppDatabase
            private set
    }

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getDatabase(this)
    }
}