package com.example.sidequest.data.report

import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.QuestProgress
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Where the player saw the text. The names are stored in reports and checked by firestore.rules. */
enum class AiReportSource { PREVIEW, CHAPTER, SAVED_STORY, PHOTO }

/** Why the player reports it. The names are stored in reports and checked by firestore.rules. */
enum class AiReportReason { OFFENSIVE, UNSAFE, WRONG, OTHER }

/** A player's complaint about AI-written text. It carries nothing that identifies the player or phone. */
data class AiReport(
    val source: AiReportSource,
    val reason: AiReportReason,
    val text: String,
    val comment: String,
    val language: String,
    val appVersion: String,
) {
    /** The document in the shape Firestore's REST API expects. Keep the limits in step with firestore.rules. */
    fun toFirestoreDocument(createdAt: String): JsonObject = buildJsonObject {
        putJsonObject("fields") {
            fun string(name: String, value: String) = putJsonObject(name) { put("stringValue", value) }
            string("source", source.name)
            string("reason", reason.name)
            string("text", text.trim().limited(MAX_TEXT_LENGTH))
            string("comment", comment.trim().limited(MAX_COMMENT_LENGTH))
            string("language", language)
            string("appVersion", appVersion)
            putJsonObject("createdAt") { put("timestampValue", createdAt) }
        }
    }

    companion object {
        const val MAX_TEXT_LENGTH = 6_000
        const val MAX_COMMENT_LENGTH = 500
    }
}

/** Cuts without leaving half of a supplementary character at the end. */
internal fun String.limited(maxLength: Int): String {
    val cut = take(maxLength)
    return if (cut.lastOrNull()?.isHighSurrogate() == true) cut.dropLast(1) else cut
}

internal fun Adventure.reportText(): String =
    (listOf(title, introduction) + chapters.map { it.reportText() }).joinToString("\n\n")

/** One chapter with the introduction it continues, so the report can be judged on its own. */
internal fun Adventure.chapterReportText(chapterIndex: Int): String =
    (listOf(title, introduction) + listOfNotNull(chapters.getOrNull(chapterIndex)?.reportText())).joinToString("\n\n")

/** The ending with the introduction whose problem it resolves. */
internal fun QuestProgress.endingReportText(): String =
    listOfNotNull(adventure.title, adventure.introduction, epilogue).joinToString("\n\n")

private fun AdventureChapter.reportText(): String =
    listOfNotNull(title, place?.name, storyContext, mission, completionCriteria)
        .filter(String::isNotBlank)
        .joinToString("\n")
