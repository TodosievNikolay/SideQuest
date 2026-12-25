package com.example.sidequest.domain.adventure

import java.util.Locale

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
        return parseCurrentChapter(json, quest, quest.currentChapter?.place)
    }

    /** The current chapter rewritten for [place], because the player couldn't reach the first one. */
    fun parseMoved(json: String, quest: QuestProgress, place: QuestPlace): AdventureChapter {
        if (quest.currentChapter == null || quest.pendingDiscovery != null) {
            throw InvalidAdventureResponseException("Only the chapter being played can move to another place.")
        }
        return parseCurrentChapter(json, quest, place)
    }

    private fun parseCurrentChapter(json: String, quest: QuestProgress, place: QuestPlace?): AdventureChapter {
        val response = parseResponseObject(json)

        val chapter = AdventureChapter(
            title = response.requiredText("title", AdventureResponseParser.MAX_TITLE_LENGTH),
            storyContext = response.requiredText("storyContext", AdventureResponseParser.MAX_STORY_CONTEXT_LENGTH),
            mission = response.requiredText("mission", AdventureResponseParser.MAX_MISSION_LENGTH),
            completionCriteria = response.requiredText("completionCriteria", AdventureResponseParser.MAX_COMPLETION_LENGTH).asSentence(),
            place = place,
        )
        // The adapted chapter must stay in the language the adventure was written in.
        val adventure = quest.adventure
        StoryScript.require(
            listOf(chapter.storyContext.orEmpty(), chapter.mission),
            StoryScript.dominant(adventure),
            mappedNames = adventure.mappedNames + listOfNotNull(place?.name),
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
}
