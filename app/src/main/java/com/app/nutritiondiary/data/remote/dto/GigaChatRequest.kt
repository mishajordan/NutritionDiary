package com.app.nutritiondiary.data.remote.dto

data class GigaChatRequest(
    val model: String = "GigaChat",
    val messages: List<GigaChatMessage>,
    val temperature: Double = 0.1,
    val max_tokens: Int = 1500
)

data class GigaChatMessage(
    val role: String,
    val content: String
)