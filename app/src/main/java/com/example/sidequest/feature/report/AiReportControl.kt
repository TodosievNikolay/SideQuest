package com.example.sidequest.feature.report

import androidx.compose.runtime.Composable
import com.example.sidequest.BuildConfig
import com.example.sidequest.R
import com.example.sidequest.core.AppServices
import com.example.sidequest.core.StoryLanguage
import com.example.sidequest.data.report.AiReport
import com.example.sidequest.data.report.AiReportReason
import com.example.sidequest.data.report.AiReportSource

/** Reports AI-written [text] to the developer without leaving the app, as Google Play requires. */
@Composable
internal fun AiReportControl(
    source: AiReportSource,
    text: String,
    send: suspend (AiReport) -> Boolean = { AppServices.reports.send(it) },
) = ReportControl(
    key = source.name + text,
    texts = ReportTexts(
        open = R.string.report_ai_text,
        title = R.string.report_title,
        question = R.string.report_question,
        options = mapOf(
            AiReportReason.OFFENSIVE to R.string.report_reason_offensive,
            AiReportReason.UNSAFE to R.string.report_reason_unsafe,
            AiReportReason.WRONG to R.string.report_reason_wrong,
            AiReportReason.OTHER to R.string.report_reason_other,
        ),
        message = R.string.report_comment,
        contents = if (source == AiReportSource.PHOTO) R.string.report_contents_photo else R.string.report_contents,
        sent = R.string.report_sent,
        error = R.string.report_error,
    ),
    maxLength = AiReport.MAX_COMMENT_LENGTH,
    messageRequired = false,
) { reason, comment ->
    send(AiReport(source, reason, text, comment, StoryLanguage.current(), BuildConfig.VERSION_NAME))
}
