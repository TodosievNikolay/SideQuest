package com.example.sidequest.feature.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.sidequest.BuildConfig
import com.example.sidequest.R
import com.example.sidequest.core.AppServices
import com.example.sidequest.core.StoryLanguage
import com.example.sidequest.data.report.AiReport
import com.example.sidequest.data.report.AiReportReason
import com.example.sidequest.data.report.AiReportSource
import com.example.sidequest.data.report.limited
import kotlinx.coroutines.launch

/** Reports AI-written [text] to the developer without leaving the app, as Google Play requires. */
@Composable
internal fun AiReportControl(
    source: AiReportSource,
    text: String,
    send: suspend (AiReport) -> Boolean = { AppServices.reports.send(it) },
) {
    var open by rememberSaveable(source, text) { mutableStateOf(false) }
    var sent by rememberSaveable(source, text) { mutableStateOf(false) }
    if (sent) {
        Text(
            text = stringResource(R.string.report_sent),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.bodyMedium,
        )
    } else {
        TextButton(onClick = { open = true }) { Text(stringResource(R.string.report_ai_text)) }
    }
    if (open) {
        AiReportDialog(
            source = source,
            text = text,
            send = send,
            onSent = {
                sent = true
                open = false
            },
            onDismiss = { open = false },
        )
    }
}

@Composable
private fun AiReportDialog(
    source: AiReportSource,
    text: String,
    send: suspend (AiReport) -> Boolean,
    onSent: () -> Unit,
    onDismiss: () -> Unit,
) {
    var reason by rememberSaveable { mutableStateOf<AiReportReason?>(null) }
    var comment by rememberSaveable { mutableStateOf("") }
    // Not saved: a send interrupted by a rotation is simply offered again.
    var sending by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    // On a low screen the message would otherwise appear below the visible part.
    LaunchedEffect(failed) {
        if (failed) scroll.animateScrollTo(scroll.maxValue)
    }

    AlertDialog(
        onDismissRequest = { if (!sending) onDismiss() },
        title = { Text(stringResource(R.string.report_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.report_question))
                Column(Modifier.selectableGroup()) {
                    AiReportReason.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(
                                    selected = reason == option,
                                    enabled = !sending,
                                    role = Role.RadioButton,
                                    onClick = { reason = option },
                                ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = reason == option, onClick = null, enabled = !sending)
                            Text(stringResource(option.labelResource()), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it.limited(AiReport.MAX_COMMENT_LENGTH) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.report_comment)) },
                    enabled = !sending,
                    maxLines = 4,
                )
                Text(
                    text = stringResource(
                        if (source == AiReportSource.PHOTO) R.string.report_contents_photo else R.string.report_contents,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (failed) {
                    Text(
                        text = stringResource(R.string.report_error),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val chosen = reason ?: return@TextButton
                    sending = true
                    failed = false
                    scope.launch {
                        val stored = send(
                            AiReport(source, chosen, text, comment, StoryLanguage.current(), BuildConfig.VERSION_NAME),
                        )
                        sending = false
                        if (stored) onSent() else failed = true
                    }
                },
                enabled = reason != null && !sending,
            ) { Text(stringResource(if (sending) R.string.report_sending else R.string.report_send)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !sending) { Text(stringResource(R.string.report_cancel)) }
        },
    )
}

private fun AiReportReason.labelResource(): Int = when (this) {
    AiReportReason.OFFENSIVE -> R.string.report_reason_offensive
    AiReportReason.UNSAFE -> R.string.report_reason_unsafe
    AiReportReason.WRONG -> R.string.report_reason_wrong
    AiReportReason.OTHER -> R.string.report_reason_other
}
