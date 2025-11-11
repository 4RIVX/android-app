package com.example.trailmate

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

object RunAnywhereHelper {
    private const val API_KEY = "YOUR_API_KEY_HERE"  // Get from runanywhere.ai
    private const val BASE_URL = "https://api.runanywhere.ai"

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    suspend fun initialize(context: Context): Boolean = withContext(Dispatchers.IO) {
        try {
            // Initialize RunAnywhere SDK
            // SDK-specific initialization code here
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun generateAIResponse(prompt: String): String = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("prompt", prompt)
                put("model", "on-device")
                put("max_tokens", 150)
                put("temperature", 0.7)
            }

            val requestBody = json.toString()
                .toRequestBody("application/json".toMediaType())

            val request = Request.Builder()
                .url("$BASE_URL/v1/generate")
                .addHeader("Authorization", "Bearer $API_KEY")
                .addHeader("Content-Type", "application/json")
                .post(requestBody)
                .build()

            val response = client.newCall(request).execute()

            if (response.isSuccessful) {
                val responseBody = response.body?.string() ?: ""
                val responseJson = JSONObject(responseBody)
                responseJson.optString("text", "No response from AI")
            } else {
                "AI service error: ${response.code}"
            }
        } catch (e: Exception) {
            "Error: ${e.message ?: "Unknown error"}"
        }
    }

    fun getCoachingAdvice(distance: Float, duration: Float): String {
        val pace = if (duration > 0) distance / (duration / 60) else 0f

        return """
            🏃 Run Analysis:
            Distance: %.2f km
            Duration: %.1f min
            Pace: %.2f km/h
            
            💡 AI Coaching:
            ${generateBasicAdvice(distance, pace)}
        """.trimIndent().format(distance, duration, pace * 60)
    }

    private fun generateBasicAdvice(distance: Float, pace: Float): String {
        return when {
            distance < 1 -> "Great start! Gradually increase distance by 10% each week."
            pace > 12 -> "Excellent speed! Consider interval training for endurance."
            pace < 6 -> "Steady pace maintained. Focus on consistency."
            else -> "Well done! Stay hydrated and stretch after runs."
        }
    }
}
