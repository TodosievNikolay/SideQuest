package com.example.sidequest.domain.adventure

import java.util.UUID
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

class InvalidAdventureResponseException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

object AdventureResponseParser {
    const val CHAPTER_COUNT = 3
    const val MAX_TITLE_LENGTH = 64

    // The model is asked for these lengths but often writes a few words more. Refusing such a text costs the
    // player a second request or the whole adventure, so the app accepts up to half as much again.
    const val ASKED_INTRODUCTION_LENGTH = 220
    const val ASKED_STORY_CONTEXT_LENGTH = 120
    const val ASKED_MISSION_LENGTH = 200
    const val ASKED_COMPLETION_LENGTH = 100
    const val MAX_INTRODUCTION_LENGTH = ASKED_INTRODUCTION_LENGTH * 3 / 2
    const val MAX_STORY_CONTEXT_LENGTH = ASKED_STORY_CONTEXT_LENGTH * 3 / 2
    const val MAX_MISSION_LENGTH = ASKED_MISSION_LENGTH * 3 / 2
    const val MAX_COMPLETION_LENGTH = ASKED_COMPLETION_LENGTH * 3 / 2

    fun parse(
        json: String,
        request: AdventureRequest,
        chapterPlaces: List<QuestPlace> = emptyList(),
    ): Adventure {
        if (request.city != null && chapterPlaces.size != CHAPTER_COUNT) {
            throw InvalidAdventureResponseException("Each city chapter needs a mapped place.")
        }
        val response = parseResponseObject(json)

        val chapterValues = response["chapters"] as? JsonArray
        if (chapterValues == null || chapterValues.size != CHAPTER_COUNT) {
            throw InvalidAdventureResponseException("The adventure must have exactly three chapters.")
        }

        val chapters = chapterValues.mapIndexed { index, value ->
            val chapter = value as? JsonObject
                ?: throw InvalidAdventureResponseException("Each chapter must be a JSON object.")
            AdventureChapter(
                title = chapter.requiredText("title", MAX_TITLE_LENGTH),
                mission = chapter.requiredText("mission", MAX_MISSION_LENGTH),
                completionCriteria = chapter.requiredText("completionCriteria", MAX_COMPLETION_LENGTH).asSentence(),
                storyContext = chapter.requiredText("storyContext", MAX_STORY_CONTEXT_LENGTH),
                place = chapterPlaces.getOrNull(index),
            )
        }
        if (chapters.distinctBy { it.title.lowercase() }.size != CHAPTER_COUNT ||
            chapters.distinctBy { it.mission.lowercase() }.size != CHAPTER_COUNT
        ) {
            throw InvalidAdventureResponseException("Each chapter must have a distinct title and mission.")
        }

        val adventure = Adventure(
            id = UUID.randomUUID().toString(),
            title = response.requiredText("title", MAX_TITLE_LENGTH),
            introduction = response.requiredText("introduction", MAX_INTRODUCTION_LENGTH),
            estimatedDurationMinutes = response.requiredInt("estimatedDurationMinutes", 1..request.durationMinutes),
            estimatedCostPln = response.requiredInt("estimatedCostPln", 0..request.maxBudgetPln),
            chapters = chapters,
            cityName = request.city?.displayName,
        )
        StoryScript.require(
            adventure.narrativeTexts,
            StoryScript.expectedFor(request.storyLanguage),
            mappedNames = adventure.mappedNames,
            otherFields = listOf(adventure.title) + chapters.flatMap { listOf(it.title, it.completionCriteria) },
        )
        return adventure
    }

    private fun JsonObject.requiredInt(key: String, range: IntRange): Int {
        val primitive = this[key] as? JsonPrimitive
        val value = if (primitive?.isString == false) primitive.intOrNull else null
        if (value == null || value !in range) {
            throw InvalidAdventureResponseException("$key must be an integer within the allowed range.")
        }
        return value
    }
}

internal fun parseResponseObject(json: String): JsonObject = try {
    Json.parseToJsonElement(json) as? JsonObject
} catch (error: SerializationException) {
    throw InvalidAdventureResponseException("The response contains invalid JSON.", error)
} ?: throw InvalidAdventureResponseException("The response must be a JSON object.")

/** The model continues the words "Done when" in lower case, but the screen shows the result on a line of its own. */
internal fun String.asSentence(): String =
    replaceFirstChar { it.titlecase() }.let { if (it.last().isLetterOrDigit()) "$it." else it }

internal fun JsonObject.requiredText(key: String, maxLength: Int): String {
    val value = this[key] as? JsonPrimitive
    if (value?.isString != true) {
        throw InvalidAdventureResponseException("$key must be a string.")
    }
    val trimmed = value.content.trim().withInformalCommands().withOpenEyes()
    if (trimmed.isEmpty() || trimmed.length > maxLength) {
        throw InvalidAdventureResponseException("$key has ${trimmed.length} characters, expected 1 to $maxLength.")
    }
    return trimmed
}
