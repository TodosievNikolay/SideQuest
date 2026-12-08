package com.example.sidequest.feature.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sidequest.R
import com.example.sidequest.domain.adventure.QuestProgress
import com.example.sidequest.feature.quest.QuestJournalState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun JournalScreen(
    journalState: QuestJournalState,
    onOpenQuest: (String) -> Unit,
    onDeleteQuest: (String) -> Unit,
    deleteFailed: Boolean,
    onBack: () -> Unit,
    onRetryLoading: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Kept by id so the confirmation survives rotation and disappears if the adventure does.
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(
        modifier = modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back_to_home)) }
                Text(
                    text = stringResource(R.string.adventure_journal),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = stringResource(R.string.journal_description),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (deleteFailed) {
                    Text(
                        text = stringResource(R.string.journal_delete_error),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        when (journalState) {
            QuestJournalState.Loading -> item { Text(stringResource(R.string.journal_loading)) }
            QuestJournalState.Failed -> item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.journal_error), color = MaterialTheme.colorScheme.error)
                    OutlinedButton(
                        onClick = onRetryLoading,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.retry_loading)) }
                }
            }
            is QuestJournalState.Ready -> {
                if (journalState.quests.isEmpty()) item { Text(stringResource(R.string.journal_empty)) }
                items(journalState.quests, key = { it.adventure.id }) { quest ->
                    JournalQuestCard(
                        quest = quest,
                        onOpenQuest = onOpenQuest,
                        onDelete = { pendingDeleteId = quest.adventure.id },
                    )
                }
            }
        }
    }

    val pendingDelete = (journalState as? QuestJournalState.Ready)?.quests
        ?.firstOrNull { it.adventure.id == pendingDeleteId }
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text(stringResource(R.string.journal_delete_title)) },
            text = { Text(stringResource(R.string.journal_delete_message, pendingDelete.adventure.title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteId = null
                        onDeleteQuest(pendingDelete.adventure.id)
                    },
                ) { Text(stringResource(R.string.journal_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) {
                    Text(stringResource(R.string.journal_delete_cancel))
                }
            },
        )
    }
}

@Composable
private fun JournalQuestCard(quest: QuestProgress, onOpenQuest: (String) -> Unit, onDelete: () -> Unit) {
    Card(
        onClick = { onOpenQuest(quest.adventure.id) },
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(start = 20.dp, top = 20.dp, end = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(when {
                        quest.isComplete -> R.string.journal_status_completed
                        quest.isAbandoned -> R.string.journal_status_ended
                        else -> R.string.journal_status_active
                    }),
                    color = MaterialTheme.colorScheme.secondary,
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = quest.adventure.title,
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                quest.adventure.cityName?.let { city ->
                    Text(city, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    text = stringResource(R.string.journal_progress, quest.completedChapters, quest.adventure.chapters.size),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.journal_collections, quest.discoveries.size, quest.artifacts.size),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                val timestamp = quest.completedAtEpochMillis ?: quest.abandonedAtEpochMillis ?: quest.startedAtEpochMillis
                Text(
                    text = formatQuestDate(timestamp) ?: stringResource(R.string.journal_date_unknown),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.journal_open_adventure),
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
                val deleteDescription = stringResource(R.string.journal_delete_for, quest.adventure.title)
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.semantics { contentDescription = deleteDescription },
                ) { Text(stringResource(R.string.journal_delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

private fun formatQuestDate(timestamp: Long?): String? = timestamp?.takeIf { it > 0 }?.let {
    try {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()))
    } catch (_: java.time.DateTimeException) {
        null
    }
}
