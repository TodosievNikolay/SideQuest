package com.example.sidequest.feature.report

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.sidequest.R
import com.example.sidequest.core.ui.SideQuestTheme
import com.example.sidequest.data.report.AiReport
import com.example.sidequest.data.report.AiReportReason
import com.example.sidequest.data.report.AiReportSource
import com.example.sidequest.data.report.Feedback
import com.example.sidequest.data.report.FeedbackKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** At some screen sizes Robolectric lays out any dialog with a text field forever, so the size is fixed. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w320dp-h470dp-mdpi")
class AiReportControlTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val reports = mutableListOf<AiReport>()
    private var accept = true

    private fun string(id: Int) = compose.activity.getString(id)

    private fun openDialog() {
        compose.setContent {
            SideQuestTheme {
                AiReportControl(AiReportSource.CHAPTER, "Climb the fence.") { reports += it; accept }
            }
        }
        compose.onNodeWithText(string(R.string.report_ai_text)).performClick()
    }

    @Test
    fun sendsTheTextTheReasonAndTheComment() {
        openDialog()
        compose.onNodeWithText(string(R.string.report_send)).assertIsNotEnabled()
        compose.onNodeWithText(string(R.string.report_reason_unsafe)).performClick()
        compose.onNodeWithText(string(R.string.report_comment)).performScrollTo().performTextInput("The fence is private")
        compose.onNodeWithText(string(R.string.report_send)).assertIsEnabled().performClick()
        compose.waitForIdle()

        val report = reports.single()
        assertEquals(AiReportSource.CHAPTER, report.source)
        assertEquals(AiReportReason.UNSAFE, report.reason)
        assertEquals("Climb the fence.", report.text)
        assertEquals("The fence is private", report.comment)
        compose.onNodeWithText(string(R.string.report_sent)).assertExists()
        compose.onNodeWithText(string(R.string.report_send)).assertDoesNotExist()
        // The same text can't be reported twice by accident.
        compose.onNodeWithText(string(R.string.report_ai_text)).assertDoesNotExist()
    }

    @Test
    fun aFailedReportKeepsWhatThePlayerWroteAndCanBeRetried() {
        accept = false
        openDialog()
        compose.onNodeWithText(string(R.string.report_reason_wrong)).performClick()
        compose.onNodeWithText(string(R.string.report_comment)).performScrollTo().performTextInput("No such statue")
        compose.onNodeWithText(string(R.string.report_send)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(string(R.string.report_error)).assertExists()
        compose.onNodeWithText("No such statue").assertExists()

        accept = true
        compose.onNodeWithText(string(R.string.report_send)).performClick()
        compose.waitForIdle()
        assertEquals(2, reports.size)
        compose.onNodeWithText(string(R.string.report_sent)).assertExists()
    }

    @Test
    fun feedbackNeedsAMessageAndSurvivesClosingTheDialog() {
        val sent = mutableListOf<Feedback>()
        compose.setContent { SideQuestTheme { FeedbackControl { sent += it; true } } }
        fun open() = compose.onNodeWithText(string(R.string.feedback_open)).performClick()
        open()
        compose.onNodeWithText(string(R.string.feedback_idea)).performClick()
        // A kind alone tells the developer nothing.
        compose.onNodeWithText(string(R.string.report_send)).assertIsNotEnabled()
        compose.onNodeWithText(string(R.string.feedback_message)).performScrollTo().performTextInput("More castles")
        compose.onNodeWithText(string(R.string.report_cancel)).performClick()
        open()
        compose.onNodeWithText("More castles").assertExists()
        compose.onNodeWithText(string(R.string.report_send)).assertIsEnabled().performClick()
        compose.waitForIdle()

        assertEquals(FeedbackKind.IDEA to "More castles", sent.single().let { it.kind to it.message })
        assertTrue(sent.single().android.isNotBlank() && sent.single().device.isNotBlank())
        compose.onNodeWithText(string(R.string.feedback_sent)).assertExists()
    }

    @Test
    fun cancelSendsNothing() {
        openDialog()
        compose.onNodeWithText(string(R.string.report_cancel)).performClick()
        compose.waitForIdle()
        assertTrue(reports.isEmpty())
        compose.onNodeWithText(string(R.string.report_ai_text)).assertExists()
    }
}
