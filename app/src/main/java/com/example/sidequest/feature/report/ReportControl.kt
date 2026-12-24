package com.example.sidequest.feature.report

import androidx.annotation.StringRes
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
import com.example.sidequest.R
import com.example.sidequest.data.report.limited
import kotlinx.coroutines.launch

/** The words of one kind of message to the developer. [contents] tells exactly what is sent. */
internal class ReportTexts<T : Enum<T>>(
    @param:StringRes val open: Int,
    @param:StringRes val title: Int,
    @param:StringRes val question: Int,
    val options: Map<T, Int>,
    @param:StringRes val message: Int,
    @param:StringRes val contents: Int,
    @param:StringRes val sent: Int,
    @param:StringRes val error: Int,
)

/** A button with a dialog that sends the chosen option and a message. [key] is what the message is about. */
@Composable
internal fun <T : Enum<T>> ReportControl(
    key: Any,
    texts: ReportTexts<T>,
    maxLength: Int,
    messageRequired: Boolean,
    send: suspend (T, String) -> Boolean,
) {
    var open by rememberSaveable(key) { mutableStateOf(false) }
    var sent by rememberSaveable(key) { mutableStateOf(false) }
    // Kept here, so that a tap beside the dialog doesn't throw away what was written.
    var choice by rememberSaveable(key) { mutableStateOf<T?>(null) }
    var message by rememberSaveable(key) { mutableStateOf("") }
    if (sent) {
        Text(
            text = stringResource(texts.sent),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.bodyMedium,
        )
    } else {
        TextButton(onClick = { open = true }) { Text(stringResource(texts.open)) }
    }
    if (open) {
        ReportDialog(
            texts = texts,
            choice = choice,
            onChoose = { choice = it },
            message = message,
            onMessageChange = { message = it.limited(maxLength) },
            messageRequired = messageRequired,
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
private fun <T : Enum<T>> ReportDialog(
    texts: ReportTexts<T>,
    choice: T?,
    onChoose: (T) -> Unit,
    message: String,
    onMessageChange: (String) -> Unit,
    messageRequired: Boolean,
    send: suspend (T, String) -> Boolean,
    onSent: () -> Unit,
    onDismiss: () -> Unit,
) {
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
        title = { Text(stringResource(texts.title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(texts.question))
                Column(Modifier.selectableGroup()) {
                    texts.options.forEach { (option, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(
                                    selected = choice == option,
                                    enabled = !sending,
                                    role = Role.RadioButton,
                                    onClick = { onChoose(option) },
                                ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = choice == option, onClick = null, enabled = !sending)
                            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                OutlinedTextField(
                    value = message,
                    onValueChange = onMessageChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(texts.message)) },
                    enabled = !sending,
                    minLines = if (messageRequired) 3 else 1,
                    maxLines = if (messageRequired) 6 else 4,
                )
                Text(
                    text = stringResource(texts.contents),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (failed) {
                    Text(
                        text = stringResource(texts.error),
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
                    val chosen = choice ?: return@TextButton
                    sending = true
                    failed = false
                    scope.launch {
                        val stored = send(chosen, message)
                        sending = false
                        if (stored) onSent() else failed = true
                    }
                },
                enabled = choice != null && (!messageRequired || message.isNotBlank()) && !sending,
            ) { Text(stringResource(if (sending) R.string.report_sending else R.string.report_send)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !sending) { Text(stringResource(R.string.report_cancel)) }
        },
    )
}
