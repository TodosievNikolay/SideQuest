package com.example.sidequest.data.ai

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig

/** One short question to Gemini with an answer in JSON. */
internal fun interface QuickModel {
    suspend fun ask(instructions: String, schema: Schema, prompt: String): String
}

/** Answers the same way every time, usually within a second. */
internal val QuickGemini = QuickModel { instructions, schema, prompt ->
    requestAdventureWithFallback(
        // The first request after the start of the app may take several seconds.
        prompt, backupAfterMillis = 3_000L, timeoutMillis = 12_000L, models = QUICK_QUESTION_MODELS,
    ) { modelName, timeoutMillis, message ->
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 512
                temperature = 0f
            },
            safetySettings = StorySafetySettings,
            systemInstruction = content { text(instructions) },
            requestOptions = RequestOptions(timeoutInMillis = timeoutMillis),
        ).generateContent(message).text.orEmpty()
    }
}
