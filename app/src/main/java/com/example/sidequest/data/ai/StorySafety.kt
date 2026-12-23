package com.example.sidequest.data.ai

import com.google.firebase.ai.type.FinishReason
import com.google.firebase.ai.type.HarmBlockThreshold
import com.google.firebase.ai.type.HarmCategory
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.SafetySetting

/** Set explicitly for every cloud request: recent Gemini models don't block these categories by default. */
internal val StorySafetySettings: List<SafetySetting> = listOf(
    HarmCategory.HARASSMENT,
    HarmCategory.HATE_SPEECH,
    HarmCategory.SEXUALLY_EXPLICIT,
    HarmCategory.DANGEROUS_CONTENT,
).map { SafetySetting(it, HarmBlockThreshold.MEDIUM_AND_ABOVE) }

/** True when the filters stopped the request or its answer, as opposed to a cut-off or damaged answer. */
internal fun Throwable.isBlockedBySafetyFilter(): Boolean = when (this) {
    is PromptBlockedException -> true
    is ResponseStoppedException -> response.candidates.firstOrNull()?.finishReason in blockedReasons
    else -> false
}

private val blockedReasons = setOf(
    FinishReason.SAFETY,
    FinishReason.PROHIBITED_CONTENT,
    FinishReason.BLOCKLIST,
    FinishReason.SPII,
)
