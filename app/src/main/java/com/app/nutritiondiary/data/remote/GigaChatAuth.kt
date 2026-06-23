package com.app.nutritiondiary.data.remote

import com.app.nutritiondiary.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

object GigaChatAuth {

    private const val AUTH_URL = "https://ngw.devices.sberbank.ru:9443/api/v2/oauth"

    private val clientId: String
        get() = BuildConfig.GIGACHAT_CLIENT_ID

    private val clientSecret: String
        get() = BuildConfig.GIGACHAT_CLIENT_SECRET

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun getAccessToken(): String = withContext(Dispatchers.IO) {
        if (clientId.isBlank() || clientSecret.isBlank()) {
            throw IllegalStateException(
                "Не заданы GIGACHAT_CLIENT_ID и GIGACHAT_CLIENT_SECRET в local.properties"
            )
        }

        val credentials = "$clientId:$clientSecret"
        val base64Credentials = android.util.Base64.encodeToString(
            credentials.toByteArray(Charsets.UTF_8),
            android.util.Base64.NO_WRAP
        )

        val request = Request.Builder()
            .url(AUTH_URL)
            .post(
                FormBody.Builder()
                    .add("scope", "GIGACHAT_API_PERS")
                    .build()
            )
            .header("Authorization", "Basic $base64Credentials")
            .header("RqUID", UUID.randomUUID().toString())
            .header("Content-Type", "application/x-www-form-urlencoded")
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string()
            ?: throw Exception("Пустой ответ от сервера авторизации")

        if (!response.isSuccessful) {
            throw Exception("Ошибка авторизации: ${response.code} - $responseBody")
        }

        val json = JSONObject(responseBody)
        json.getString("access_token")
    }
}
