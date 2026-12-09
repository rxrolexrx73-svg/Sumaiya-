package com.byarthokobi.dsboly.ai

import android.graphics.Bitmap
import android.util.Base64
import com.byarthokobi.dsboly.data.ChatMessageEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

data class AIResponseResult(
    val spokenText: String,
    val actionJson: JSONObject?
)

class GeminiBrainService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun generateResponse(
        apiKey: String,
        userMessage: String,
        activeVoice: String,
        memories: String,
        recentChats: List<ChatMessageEntity>,
        attachedImage: Bitmap? = null
    ): AIResponseResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext AIResponseResult(
                "দয়া করে Settings থেকে আপনার Gemini API Key সেট করুন, তারপর আমি আপনার সাথে কথা বলতে পারব।",
                null
            )
        }

        try {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
            val systemInstruction = PersonaPrompt.buildSystemPrompt(activeVoice, memories)

            val contentsArray = JSONArray()

            // আগের কথোপকথনের প্রসঙ্গ (Context) যুক্ত করা
            recentChats.takeLast(8).forEach { chat ->
                val role = if (chat.sender == "USER") "user" else "model"
                contentsArray.put(JSONObject().apply {
                    put("role", role)
                    put("parts", JSONArray().put(JSONObject().put("text", chat.message)))
                })
            }

            // বর্তমান মেসেজ এবং ছবি (যদি থাকে)
            val currentParts = JSONArray()
            currentParts.put(JSONObject().put("text", userMessage))

            if (attachedImage != null) {
                val stream = ByteArrayOutputStream()
                attachedImage.compress(Bitmap.CompressFormat.JPEG, 80, stream)
                val base64Image = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
                currentParts.put(JSONObject().apply {
                    put("inline_data", JSONObject().apply {
                        put("mime_type", "image/jpeg")
                        put("data", base64Image)
                    })
                })
            }

            contentsArray.put(JSONObject().apply {
                put("role", "user")
                put("parts", currentParts)
            })

            val requestBodyJson = JSONObject().apply {
                put("system_instruction", JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
                })
                put("contents", contentsArray)
                // লাইভ ইন্টারনেট সার্চ (আবহাওয়া ও সাম্প্রতিক তথ্যের জন্য)
                put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            }

            val request = Request.Builder()
                .url(url)
                .post(requestBodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                return@withContext AIResponseResult(
                    "দুঃখিত, সার্ভারে সংযোগ করতে সমস্যা হচ্ছে। আপনার ইন্টারনেট বা API Key পরীক্ষা করুন।",
                    null
                )
            }

            val jsonResponse = JSONObject(responseBody)
            val rawText = jsonResponse
                .getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")

            parseResponseAndAction(rawText)
        } catch (e: Exception) {
            AIResponseResult("একটি কারিগরি ত্রুটি হয়েছে: ${e.localizedMessage}", null)
        }
    }

    private fun parseResponseAndAction(rawText: String): AIResponseResult {
        val regex = Regex("<ACTION>(.*?)</ACTION>", RegexOption.DOT_MATCHES_ALL)
        val match = regex.find(rawText)
        val cleanText = rawText.replace(regex, "").trim()

        val actionObj = try {
            match?.groupValues?.get(1)?.let { JSONObject(it) }
        } catch (e: Exception) {
            null
        }
        return AIResponseResult(cleanText, actionObj)
    }
}
