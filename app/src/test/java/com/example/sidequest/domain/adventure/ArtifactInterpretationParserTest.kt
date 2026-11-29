package com.example.sidequest.domain.adventure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ArtifactInterpretationParserTest {
    @Test
    fun preservesTheReportedInferenceSourceAndModelVersion() {
        val interpretation = ArtifactInterpretationParser.parse("  A blue crescent on a pale surface.  ", AiInferenceSource.ON_DEVICE, "nano-v4-fast")

        assertEquals("A blue crescent on a pale surface.", interpretation.description)
        assertEquals(AiInferenceSource.ON_DEVICE, interpretation.inferenceSource)
        assertEquals("nano-v4-fast", interpretation.modelVersion)
    }

    @Test
    fun keepsCloudResultsLabelledAsCloud() {
        val interpretation = ArtifactInterpretationParser.parse("Three parallel lines appear on a stone surface.", AiInferenceSource.CLOUD)

        assertEquals(AiInferenceSource.CLOUD, interpretation.inferenceSource)
        assertEquals(null, interpretation.modelVersion)
    }

    @Test
    fun rejectsEmptyOversizedAndStructuredResponsesInsteadOfTruncatingThem() {
        listOf("", " \n ", "a".repeat(301), "```text\nA blue crescent.\n```", "{\"description\":\"A blue crescent\"}", "[\"A blue crescent\"]").forEach { text ->
            assertThrows(InvalidArtifactInterpretationException::class.java) {
                ArtifactInterpretationParser.parse(text, AiInferenceSource.CLOUD)
            }
        }
    }

    @Test
    fun acceptsTheFullDescriptionLimit() {
        val text = "a".repeat(QuestArtifact.MAX_ANALYSIS_LENGTH)
        assertEquals(text, ArtifactInterpretationParser.parse(text, AiInferenceSource.CLOUD).description)
    }
}
