package com.example.sidequest.domain.adventure

/** The ending of a finished adventure, written from what the player found in every chapter. */
object EpilogueParser {
    const val FIELD = "ending"

    /** The length AI is asked for; like the chapters, an ending may run somewhat over it. */
    const val ASKED_LENGTH = 450
    const val MAX_LENGTH = ASKED_LENGTH * 3 / 2

    fun validateRequest(quest: QuestProgress) {
        if (quest.adventure.chapters.isEmpty() || !quest.isComplete || quest.isAbandoned) {
            throw InvalidAdventureResponseException("Only a finished adventure has an ending.")
        }
    }

    fun parse(json: String, quest: QuestProgress): String {
        validateRequest(quest)
        val ending = parseResponseObject(json).requiredText(FIELD, MAX_LENGTH)
        // The ending must stay in the language the adventure was written in.
        StoryScript.require(
            listOf(ending),
            StoryScript.dominant(quest.adventure),
            mappedNames = quest.adventure.mappedNames,
        )
        return ending
    }
}
