package com.app.nutritiondiary.data.remote

import com.app.nutritiondiary.data.remote.dto.GigaChatRequest
import com.app.nutritiondiary.data.remote.dto.GigaChatResponse
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

interface GigaChatApi {

    @POST("api/v1/chat/completions")
    suspend fun generateMealPlan(
        @Header("Authorization") token: String,
        @Body request: GigaChatRequest
    ): GigaChatResponse
}