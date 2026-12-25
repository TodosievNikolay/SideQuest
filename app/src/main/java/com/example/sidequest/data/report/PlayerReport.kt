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

/** Something the player sends to the developer: one document in the project's Firestore database. */
sealed interface PlayerReport {
    /** Each collection has its own rules in firestore.rules. */
    val collection: String

    /** The document in the shape Firestore's REST API expects. Keep the limits in step with firestore.rules. */
    fun toFirestoreDocument(createdAt: String): JsonObject
}

private fun firestoreDocument(createdAt: String, vararg strings: Pair<String, String>): JsonObject = buildJsonObject {
    putJsonObject("fields") {
        strings.forEach { (name, value) -> putJsonObject(name) { put("stringValue", value) } }
        putJsonObject("createdAt") { put("timestampValue", createdAt) }
    }
}

/** A player's complaint about AI-written text. It carries nothing that identifies the player or phone. */
data class AiReport(
    val source: AiReportSource,
    val reason: AiReportReason,
    val text: String,
    val comment: String,
    val language: String,
    val appVersion: String,
) : PlayerReport {
    override val collection get() = "aiReports"

    override fun toFirestoreDocument(createdAt: String): JsonObject = firestoreDocument(
        createdAt,
        "source" to source.name,
        "reason" to reason.name,
        "text" to text.trim().limited(MAX_TEXT_LENGTH),
        "comment" to comment.trim().limited(MAX_COMMENT_LENGTH),
        "language" to language,
        "appVersion" to appVersion,
    )

    companion object {
        const val MAX_TEXT_LENGTH = 6_000
        const val MAX_COMMENT_LENGTH = 500
    }
}

/** What the message is about. The names are stored and checked by firestore.rules. */
enum class FeedbackKind { PROBLEM, IDEA, OTHER }

/** A message about the app itself. The phone's model and Android version help to repeat a problem. */
data class Feedback(
    val kind: FeedbackKind,
    val message: String,
    val language: String,
    val appVersion: String,
    val android: String,
    val device: String,
) : PlayerReport {
    override val collection get() = "feedback"

    override fun toFirestoreDocument(createdAt: String): JsonObject = firestoreDocument(
        createdAt,
        "kind" to kind.name,
        "message" to message.trim().limited(MAX_MESSAGE_LENGTH),
        "language" to language,
        "appVersion" to appVersion,
        "android" to android.limited(MAX_DEVICE_LENGTH),
        "device" to device.limited(MAX_DEVICE_LENGTH),
    )

    companion object {
        const val MAX_MESSAGE_LENGTH = 2_000
        const val MAX_DEVICE_LENGTH = 100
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
    listOfNotNull(title, place?.name, storyContext, mission, completionCriteria, place?.fact)
        .filter(String::isNotBlank)
        .joinToString("\n")
