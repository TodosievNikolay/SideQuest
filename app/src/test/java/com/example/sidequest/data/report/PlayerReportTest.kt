package com.example.sidequest.data.report

import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerReportTest {
    private val report = AiReport(
        source = AiReportSource.CHAPTER,
        reason = AiReportReason.UNSAFE,
        text = "  Story text  ",
        comment = " It sends me onto a road. ",
        language = "English",
        appVersion = "1.0.9",
    )

    private val feedback = Feedback(
        FeedbackKind.IDEA, "  More castles, please ", "English", "1.0.17", android = "16", device = "Google Pixel 8",
    )

    private fun fields(report: PlayerReport) =
        report.toFirestoreDocument("2026-12-23T10:00:00Z").getValue("fields").jsonObject

    private fun string(report: PlayerReport, name: String) =
        fields(report).getValue(name).jsonObject.getValue("stringValue").jsonPrimitive.content

    @Test
    fun documentHoldsOnlyTheReport() {
        assertEquals(
            setOf("source", "reason", "text", "comment", "language", "appVersion", "createdAt"),
            fields(report).keys,
        )
        assertEquals("CHAPTER", string(report, "source"))
        assertEquals("UNSAFE", string(report, "reason"))
        assertEquals("Story text", string(report, "text"))
        assertEquals("It sends me onto a road.", string(report, "comment"))
        assertEquals(
            "2026-12-23T10:00:00Z",
            fields(report).getValue("createdAt").jsonObject.getValue("timestampValue").jsonPrimitive.content,
        )
    }

    @Test
    fun feedbackHoldsTheMessageAndThePhoneButNothingAboutThePlayer() {
        assertEquals(
            setOf("kind", "message", "language", "appVersion", "android", "device", "createdAt"), fields(feedback).keys,
        )
        assertEquals("IDEA", string(feedback, "kind"))
        assertEquals("More castles, please", string(feedback, "message"))
        assertEquals("Google Pixel 8", string(feedback, "device"))
        val long = feedback.copy(message = "a".repeat(Feedback.MAX_MESSAGE_LENGTH + 1), device = "b".repeat(300))
        assertEquals(Feedback.MAX_MESSAGE_LENGTH, string(long, "message").length)
        assertEquals(Feedback.MAX_DEVICE_LENGTH, string(long, "device").length)
    }

    @Test
    fun longTextIsCutWithoutBreakingACharacter() {
        val long = report.copy(text = "a".repeat(AiReport.MAX_TEXT_LENGTH - 1) + "🙂🙂", comment = "b".repeat(900))
        assertEquals(AiReport.MAX_TEXT_LENGTH - 1, string(long, "text").length)
        assertEquals(AiReport.MAX_COMMENT_LENGTH, string(long, "comment").length)
    }

    @Test
    fun firestoreRulesAcceptEverythingTheAppCanSend() {
        // Unit tests run in the app module; the rules live at the repository root.
        val rules = File("../firestore.rules").readText()
        AiReportSource.entries.forEach { assertTrue("$it", "'$it'" in rules) }
        AiReportReason.entries.forEach { assertTrue("$it", "'$it'" in rules) }
        fields(report).keys.forEach { assertTrue(it, "'$it'" in rules) }
        assertTrue("isText(report.text, 1, ${AiReport.MAX_TEXT_LENGTH})" in rules)
        assertTrue("isText(report.comment, 0, ${AiReport.MAX_COMMENT_LENGTH})" in rules)
        FeedbackKind.entries.forEach { assertTrue("$it", "'$it'" in rules) }
        fields(feedback).keys.forEach { assertTrue(it, "'$it'" in rules) }
        assertTrue("isText(feedback.message, 1, ${Feedback.MAX_MESSAGE_LENGTH})" in rules)
        assertTrue("isText(feedback.device, 1, ${Feedback.MAX_DEVICE_LENGTH})" in rules)
        listOf(report, feedback).forEach { assertTrue(it.collection, "match /${it.collection}/" in rules) }
    }

    @Test
    fun chapterReportHasTheIntroductionAndOnlyThatChapter() {
        val adventure = Adventure(
            id = "id", title = "Title", introduction = "Intro", estimatedDurationMinutes = 30, estimatedCostPln = 0,
            chapters = List(3) { AdventureChapter("Chapter $it", "Mission $it", "Done $it", "Story $it") },
        )
        assertEquals("Title\n\nIntro\n\nChapter 1\nStory 1\nMission 1\nDone 1", adventure.chapterReportText(1))
        assertTrue("Mission 2" in adventure.reportText())
        assertEquals("Title\n\nIntro", adventure.chapterReportText(9))
    }

    @Test
    fun sendsToTheReportsCollectionWithTheAppCheckToken() = runBlocking {
        val calls = mutableListOf<Triple<String, String, String>>()
        val sender = ReportSender(
            projectId = { "demo" },
            appCheckToken = { "token" },
            post = { url, token, body -> calls += Triple(url, token, body); 200 },
            now = { Instant.parse("2026-12-23T10:00:00Z") },
        )
        assertTrue(sender.send(report))
        val (url, token, body) = calls.single()
        assertEquals("https://firestore.googleapis.com/v1/projects/demo/databases/(default)/documents/aiReports", url)
        assertEquals("token", token)
        assertEquals(report.toFirestoreDocument("2026-12-23T10:00:00Z"), Json.parseToJsonElement(body))
        assertTrue(sender.send(feedback))
        assertTrue(calls.last().first.endsWith("/documents/feedback"))
    }

    @Test
    fun anythingButAStoredReportIsAFailure() = runBlocking {
        fun sender(project: String? = "demo", post: suspend (String, String, String) -> Int) =
            ReportSender(projectId = { project }, appCheckToken = { "token" }, post = post, warn = {})
        assertFalse(sender { _, _, _ -> 403 }.send(report))
        assertFalse(sender { _, _, _ -> throw java.io.IOException("offline") }.send(report))
        assertFalse(sender(project = null) { _, _, _ -> 200 }.send(report))
    }
}
