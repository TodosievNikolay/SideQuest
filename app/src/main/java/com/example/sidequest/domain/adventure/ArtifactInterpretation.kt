package com.example.sidequest.domain.adventure

data class ArtifactInterpretation(
    val description: String,
    val inferenceSource: AiInferenceSource,
    val modelVersion: String? = null,
)

enum class OnDeviceAvailability { AVAILABLE, DOWNLOADABLE, DOWNLOADING, UNAVAILABLE, UNKNOWN }

class InvalidArtifactInterpretationException(message: String) : Exception(message)

object ArtifactInterpretationParser {
    fun parse(
        text: String,
        inferenceSource: AiInferenceSource,
        modelVersion: String? = null,
    ): ArtifactInterpretation {
        val description = text.trim()
        if (description.isBlank() || description.length > QuestArtifact.MAX_ANALYSIS_LENGTH ||
            description.startsWith("```") || description.startsWith('{') || description.startsWith('[')
        ) {
            throw InvalidArtifactInterpretationException("The image description must be short plain text.")
        }
        return ArtifactInterpretation(description, inferenceSource, modelVersion)
    }
}
