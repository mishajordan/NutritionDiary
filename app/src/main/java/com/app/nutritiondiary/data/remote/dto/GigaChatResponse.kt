package com.app.nutritiondiary.data.remote.dto

data class GigaChatResponse(
    val choices: List<GigaChatChoice>
)

data class GigaChatChoice(
    val message: GigaChatMessage
)