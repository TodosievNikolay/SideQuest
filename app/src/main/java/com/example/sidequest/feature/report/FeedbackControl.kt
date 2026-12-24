package com.example.sidequest.feature.report

import android.os.Build
import androidx.compose.runtime.Composable
import com.example.sidequest.BuildConfig
import com.example.sidequest.R
import com.example.sidequest.core.AppServices
import com.example.sidequest.core.StoryLanguage
import com.example.sidequest.data.report.Feedback
import com.example.sidequest.data.report.FeedbackKind

/** A message to the developer about the app itself, without an account or an email app. */
@Composable
internal fun FeedbackControl(send: suspend (Feedback) -> Boolean = { AppServices.reports.send(it) }) = ReportControl(
    key = "feedback",
    texts = ReportTexts(
        open = R.string.feedback_open,
        title = R.string.feedback_title,
        question = R.string.feedback_question,
        options = mapOf(
            FeedbackKind.PROBLEM to R.string.feedback_problem,
            FeedbackKind.IDEA to R.string.feedback_idea,
            FeedbackKind.OTHER to R.string.feedback_other,
        ),
        message = R.string.feedback_message,
        contents = R.string.feedback_contents,
        sent = R.string.feedback_sent,
        error = R.string.feedback_error,
    ),
    maxLength = Feedback.MAX_MESSAGE_LENGTH,
    messageRequired = true,
) { kind, message ->
    send(
        Feedback(
            kind = kind,
            message = message,
            language = StoryLanguage.current(),
            appVersion = BuildConfig.VERSION_NAME,
            android = Build.VERSION.RELEASE,
            device = "${Build.MANUFACTURER} ${Build.MODEL}",
        ),
    )
}
