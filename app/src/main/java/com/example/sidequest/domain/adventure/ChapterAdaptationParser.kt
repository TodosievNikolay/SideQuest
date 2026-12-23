package com.example.sidequest.domain.adventure

import java.util.Locale
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

object ChapterAdaptationParser {
    fun validateRequest(quest: QuestProgress) {
        val chapterCount = AdventureResponseParser.CHAPTER_COUNT
        val discovery = quest.pendingDiscovery
        if (quest.adventure.chapters.size != chapterCount || quest.completedChapters !in 1 until chapterCount ||
            discovery == null || discovery.chapterIndex != quest.completedChapters - 1 ||
            discovery.adaptationState != DiscoveryAdaptationState.PENDING || discovery.choice == null ||
            quest.discoveries.count { it.adaptationState == DiscoveryAdaptationState.PENDING } != 1 ||
            quest.discoveries.distinctBy { it.chapterIndex }.size != quest.discoveries.size ||
            quest.discoveries.any {
                it.chapterIndex !in 0 until quest.completedChapters ||
                    it.text.trim().length !in 1..QuestDiscovery.MAX_TEXT_LENGTH
            }
        ) {
            throw InvalidAdventureResponseException("A saved discovery must be waiting for the next chapter.")
        }
    }

    fun parse(json: String, quest: QuestProgress): AdventureChapter {
        validateRequest(quest)
        val response = try {
            Json.parseToJsonElement(json) as? JsonObject
        } catch (error: SerializationException) {
            throw InvalidAdventureResponseException("The chapter response contains invalid JSON.", error)
        } ?: throw InvalidAdventureResponseException("The chapter response must be an object.")

        val chapter = AdventureChapter(
            title = response.requiredText("title", AdventureResponseParser.MAX_TITLE_LENGTH),
            storyContext = response.requiredText("storyContext", AdventureResponseParser.MAX_STORY_CONTEXT_LENGTH),
            mission = response.requiredText("mission", AdventureResponseParser.MAX_MISSION_LENGTH),
            completionCriteria = response.requiredText("completionCriteria", AdventureResponseParser.MAX_COMPLETION_LENGTH),
            place = quest.currentChapter?.place,
        )
        // The adapted chapter must stay in the language the adventure was written in.
        val adventure = quest.adventure
        StoryScript.require(
            listOf(chapter.storyContext.orEmpty(), chapter.mission),
            StoryScript.dominant(adventure),
            mappedNames = adventure.mappedNames,
            otherFields = listOf(chapter.title, chapter.completionCriteria),
        )
        if (chapter == quest.currentChapter) {
            throw InvalidAdventureResponseException("The next chapter must respond to the saved discovery.")
        }
        val otherChapters = quest.adventure.chapters.filterIndexed { index, _ -> index != quest.completedChapters }
        if (otherChapters.any {
                it.title.lowercase(Locale.ROOT) == chapter.title.lowercase(Locale.ROOT) ||
                    it.mission.lowercase(Locale.ROOT) == chapter.mission.lowercase(Locale.ROOT)
            }
        ) {
            throw InvalidAdventureResponseException("The next chapter needs a distinct title and mission.")
        }
        return chapter
    }

    private fun JsonObject.requiredText(key: String, maxLength: Int): String {
        val value = this[key] as? JsonPrimitive
        if (value?.isString != true) {
            throw InvalidAdventureResponseException("$key must be a string.")
        }
        val text = value.content.trim()
        if (text.isEmpty() || text.length > maxLength) {
            throw InvalidAdventureResponseException("$key has ${text.length} characters, expected 1 to $maxLength.")
        }
        return text
    }
}
