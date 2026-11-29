package com.example.sidequest.domain.adventure

data class QuestArtifact(
    val id: String,
    val chapterIndex: Int,
    val relativePath: String,
    val analysis: String? = null,
    val inferenceSource: AiInferenceSource? = null,
    val createdAtEpochMillis: Long,
    val modelVersion: String? = null,
) {
    companion object {
        const val MAX_ANALYSIS_LENGTH = 300
        const val MAX_MODEL_VERSION_LENGTH = 160
    }
}

enum class AiInferenceSource { CLOUD, ON_DEVICE }
