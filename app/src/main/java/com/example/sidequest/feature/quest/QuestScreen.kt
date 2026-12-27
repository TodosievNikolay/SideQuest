package com.example.sidequest.feature.quest

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.example.sidequest.R
import com.example.sidequest.data.quest.DiscoveryDraft
import com.example.sidequest.data.quest.DiscoveryDraftStore
import com.example.sidequest.data.report.AiReportSource
import com.example.sidequest.data.report.chapterReportText
import com.example.sidequest.data.report.endingReportText
import com.example.sidequest.data.report.reportText
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.AdventureRewards
import com.example.sidequest.domain.adventure.DiscoveryAdaptationState
import com.example.sidequest.domain.adventure.DiscoveryChoice
import com.example.sidequest.domain.adventure.isSettlementArea
import com.example.sidequest.domain.adventure.PlaceNote
import com.example.sidequest.domain.adventure.PlayerProgress
import com.example.sidequest.domain.adventure.QuestArtifact
import com.example.sidequest.domain.adventure.QuestDiscovery
import com.example.sidequest.domain.adventure.InterestKind
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.QuestProgress
import com.example.sidequest.feature.profile.titleResource
import com.example.sidequest.feature.report.AiReportControl

@Composable
fun QuestScreen(
    questState: QuestLoadState,
    saving: Boolean,
    saveFailed: Boolean,
    adaptationState: QuestAdaptationState,
    placeChangeState: PlaceChangeState,
    epilogueStatus: EpilogueStatus,
    rewards: AdventureRewards?,
    photoState: PhotoUiState,
    narrationState: NarrationState,
    onToggleNarration: (QuestProgress, Int) -> Unit,
    onStopNarration: () -> Unit,
    onCompleteMission: (String, Int, String, DiscoveryChoice?) -> Unit,
    onAdaptStory: (String, Int) -> Unit,
    onKeepOriginalChapter: (String, Int) -> Unit,
    onChangePlace: (String, Int) -> Unit,
    onWriteEpilogue: (String) -> Unit,
    onPhotoSelected: (String, Int, Uri) -> Unit,
    onAnalyzePhoto: (String, Int, String) -> Unit,
    onRemovePhoto: (String, Int, String) -> Unit,
    onAbandonQuest: (String, Int) -> Unit,
    onRetryLoading: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    earlierNote: PlaceNote? = null,
) {
    val quest = (questState as? QuestLoadState.Ready)?.quest
    val pendingDiscovery = quest?.pendingDiscovery
    key(quest?.adventure?.id, quest?.completedChapters, pendingDiscovery != null, quest?.isAbandoned) {
        Column(
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (quest != null && !quest.isActive) {
                CompletedQuest(quest = quest, rewards = rewards, onBack = onBack) {
                    EpilogueCard(
                        quest = quest,
                        status = epilogueStatus,
                        onWriteEpilogue = onWriteEpilogue,
                        narrationState = narrationState,
                        onToggleNarration = onToggleNarration,
                        onStopNarration = onStopNarration,
                    )
                }
            } else {
                TextButton(onClick = onBack, enabled = !saving) {
                    Text(stringResource(R.string.back))
                }
                val chapter = quest?.currentChapter
                when {
                    questState == QuestLoadState.Loading -> QuestStatus(R.string.quest_loading)
                    questState == QuestLoadState.Failed -> {
                        QuestStatus(R.string.quest_load_error, error = true)
                        OutlinedButton(
                            onClick = onRetryLoading,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.retry_loading)) }
                    }
                    quest == null -> QuestStatus(R.string.no_active_quest)
                    chapter == null -> QuestStatus(R.string.quest_load_error, error = true)
                    pendingDiscovery != null -> PendingDiscovery(
                        quest = quest,
                        discovery = pendingDiscovery,
                        saving = saving,
                        saveFailed = saveFailed,
                        adaptationState = adaptationState,
                        onAdaptStory = onAdaptStory,
                        onKeepOriginalChapter = onKeepOriginalChapter,
                    )
                    else -> CurrentMission(
                        quest = quest,
                        chapter = chapter,
                        earlierNote = earlierNote,
                        saving = saving || adaptationState == QuestAdaptationState.UPDATING,
                        saveFailed = saveFailed,
                        placeChangeState = placeChangeState,
                        onChangePlace = onChangePlace,
                        onCompleteMission = onCompleteMission,
                        photoState = photoState,
                        onPhotoSelected = onPhotoSelected,
                        onAnalyzePhoto = onAnalyzePhoto,
                        onRemovePhoto = onRemovePhoto,
                        narrationState = narrationState,
                        onToggleNarration = onToggleNarration,
                        onStopNarration = onStopNarration,
                    )
                }
                if (quest?.isActive == true) {
                    EndAdventureControl(quest, saving || photoState.savingPhoto, onAbandonQuest)
                }
            }
        }
    }
}

@Composable
private fun CurrentMission(
    quest: QuestProgress,
    chapter: AdventureChapter,
    earlierNote: PlaceNote?,
    saving: Boolean,
    saveFailed: Boolean,
    placeChangeState: PlaceChangeState,
    onChangePlace: (String, Int) -> Unit,
    onCompleteMission: (String, Int, String, DiscoveryChoice?) -> Unit,
    photoState: PhotoUiState,
    onPhotoSelected: (String, Int, Uri) -> Unit,
    onAnalyzePhoto: (String, Int, String) -> Unit,
    onRemovePhoto: (String, Int, String) -> Unit,
    narrationState: NarrationState,
    onToggleNarration: (QuestProgress, Int) -> Unit,
    onStopNarration: () -> Unit,
) {
    // Reading stops once this chapter is done or the screen is left.
    DisposableEffect(Unit) { onDispose { onStopNarration() } }
    val context = LocalContext.current
    val drafts = remember(context) { DiscoveryDraftStore(context) }
    val questId = quest.adventure.id
    val chapterIndex = quest.completedChapters
    var draft by remember(questId, chapterIndex) { mutableStateOf(drafts.read(questId, chapterIndex)) }
    fun updateDraft(updated: DiscoveryDraft) {
        if (updated == draft) return
        draft = updated
        drafts.save(questId, chapterIndex, updated)
    }
    fun updateText(text: String) {
        val bounded = text.take(QuestDiscovery.MAX_TEXT_LENGTH)
        // Never save half of a supplementary character when a paste reaches the limit.
        val safeText = if (bounded.lastOrNull()?.isHighSurrogate() == true) bounded.dropLast(1) else bounded
        updateDraft(draft.copy(text = safeText))
    }
    val discoveryText = draft.text
    val choice = draft.choice
    var pendingDescription by rememberSaveable { mutableStateOf<String?>(null) }
    val hasNextChapter = quest.completedChapters + 1 < quest.adventure.chapters.size
    val validDiscovery = discoveryText.isNotBlank() && (!hasNextChapter || choice != null)
    // The task is about to be replaced, so it can't be completed or read aloud meanwhile.
    val changingPlace = placeChangeState == PlaceChangeState.CHANGING

    // From the second chapter on, the player knows the introduction; it moves below, to the story so far.
    QuestIntroduction(quest, showStory = quest.completedChapters == 0)
    QuestChapterCard(
        label = stringResource(
            R.string.quest_chapter_progress,
            quest.completedChapters + 1,
            quest.adventure.chapters.size,
        ),
        chapter = chapter,
        previousPlace = quest.adventure.chapters.getOrNull(quest.completedChapters - 1)?.place,
        placeAction = {
            PlaceChangeControl(
                state = placeChangeState,
                enabled = !saving && !photoState.savingPhoto,
                onChangePlace = { onChangePlace(quest.adventure.id, quest.completedChapters) },
            )
        },
    )
    earlierNote?.let { FamiliarPlace(it) }
    NarrationControl(
        state = narrationState,
        narrationKey = narrationKey(quest.adventure.id, quest.completedChapters),
        enabled = !changingPlace,
        onToggle = { onToggleNarration(quest, quest.completedChapters) },
    )
    // Right after the task: outdoors nobody wants to scroll for the place to write down what they found.
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = discoveryText,
            onValueChange = { updateText(it) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.your_discovery)) },
            supportingText = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(if (hasNextChapter) R.string.discovery_story_hint else R.string.discovery_final_hint))
                    Text(stringResource(R.string.discovery_character_count, discoveryText.length, QuestDiscovery.MAX_TEXT_LENGTH))
                }
            },
            enabled = !saving,
            minLines = 3,
            maxLines = 5,
        )
        ArtifactPhotoPanel(
            questId = quest.adventure.id,
            chapterIndex = quest.completedChapters,
            artifact = quest.artifacts.firstOrNull { it.chapterIndex == quest.completedChapters },
            photoState = photoState,
            saving = saving || changingPlace,
            onPhotoSelected = onPhotoSelected,
            onAnalyzePhoto = onAnalyzePhoto,
            onRemovePhoto = onRemovePhoto,
            onUseDescription = { description ->
                if (discoveryText.isBlank()) {
                    updateText(description)
                } else if (discoveryText != description) {
                    pendingDescription = description
                }
            },
        )
        pendingDescription?.let { description ->
            AlertDialog(
                onDismissRequest = { pendingDescription = null },
                title = { Text(stringResource(R.string.replace_discovery_title)) },
                text = { Text(stringResource(R.string.replace_discovery_message)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            updateText(description)
                            pendingDescription = null
                        },
                        enabled = !saving,
                    ) { Text(stringResource(R.string.replace_discovery_confirm)) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDescription = null }) {
                        Text(stringResource(R.string.replace_discovery_cancel))
                    }
                },
            )
        }
        if (hasNextChapter) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.discovery_choose_direction),
                    style = MaterialTheme.typography.labelLarge,
                )
                DiscoveryChoice.entries.forEach { option ->
                    FilterChip(
                        selected = choice == option,
                        onClick = { updateDraft(draft.copy(choice = option.takeUnless { it == choice })) },
                        label = { Text(stringResource(option.labelResource())) },
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.mission_xp_reward, PlayerProgress.XP_PER_CHAPTER),
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.labelLarge,
        )
        Button(
            onClick = {
                onCompleteMission(
                    quest.adventure.id,
                    quest.completedChapters,
                    discoveryText.trim(),
                    if (hasNextChapter) choice else null,
                )
            },
            enabled = !saving && !changingPlace && photoState.operation == PhotoOperation.IDLE && validDiscovery,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(stringResource(if (saving) R.string.quest_saving_progress else R.string.complete_mission))
        }
        // A greyed-out button alone doesn't tell what is still missing.
        val missing = when {
            validDiscovery || saving || changingPlace || photoState.operation != PhotoOperation.IDLE -> null
            discoveryText.isNotBlank() -> R.string.complete_needs_direction
            hasNextChapter && choice == null -> R.string.complete_needs_note_and_direction
            else -> R.string.complete_needs_note
        }
        // It always takes the same space: otherwise the choices would move under the finger once it is gone.
        QuestStatus(missing, minLines = 2)
        if (saveFailed) {
            QuestStatus(R.string.quest_progress_error, error = true)
        }
    }
    if (quest.completedChapters > 0) StorySoFar(quest)
    RouteCard(quest.adventure.chapters, RouteProgress(quest.completedChapters, walking = true))
    Column {
        if (chapter.place != null) MappedPlacesNotice()
        AiReportControl(AiReportSource.CHAPTER, quest.adventure.chapterReportText(quest.completedChapters))
    }
}

/** A place the player knows is a chance to compare, not just a repeat. */
@Composable
private fun FamiliarPlace(note: PlaceNote) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.familiar_place, note.adventureTitle),
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            text = stringResource(R.string.familiar_place_note, note.text),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** What the current chapter builds on: the promise of the story and every earlier note, the latest one first. */
@Composable
private fun StorySoFar(quest: QuestProgress) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.story_so_far),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = quest.adventure.introduction,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        quest.discoveries.sortedByDescending(QuestDiscovery::chapterIndex).forEach { discovery ->
            DiscoveryCard(
                label = stringResource(R.string.discovery_chapter, discovery.chapterIndex + 1),
                discovery = discovery,
                showAdaptationOutcome = discovery.chapterIndex == quest.completedChapters - 1,
                photo = quest.artifacts.firstOrNull { it.chapterIndex == discovery.chapterIndex },
            )
        }
    }
}

@Composable
private fun QuestIntroduction(quest: QuestProgress, showStory: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = quest.adventure.title,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Black,
        )
        quest.adventure.cityName?.let { city ->
            Text(
                text = city,
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (showStory) {
            Text(
                text = quest.adventure.introduction,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun PendingDiscovery(
    quest: QuestProgress,
    discovery: QuestDiscovery,
    saving: Boolean,
    saveFailed: Boolean,
    adaptationState: QuestAdaptationState,
    onAdaptStory: (String, Int) -> Unit,
    onKeepOriginalChapter: (String, Int) -> Unit,
) {
    val updating = adaptationState == QuestAdaptationState.UPDATING
    QuestIntroduction(quest)
    Text(
        text = stringResource(R.string.quest_chapter_progress, quest.completedChapters + 1, quest.adventure.chapters.size),
        color = MaterialTheme.colorScheme.secondary,
        style = MaterialTheme.typography.labelLarge,
    )
    DiscoveryCard(label = stringResource(R.string.discovery_saved), discovery = discovery)
    quest.artifacts.firstOrNull { it.chapterIndex == discovery.chapterIndex }?.let { SavedArtifactPhoto(it) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.adaptation_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            when (adaptationState) {
                QuestAdaptationState.UPDATING -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    Text(
                        text = stringResource(R.string.adaptation_updating),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                QuestAdaptationState.FAILED -> QuestStatus(R.string.adaptation_error, error = true)
                QuestAdaptationState.IDLE -> QuestStatus(R.string.adaptation_ready)
            }
            Button(
                onClick = { onAdaptStory(quest.adventure.id, quest.completedChapters) },
                enabled = !saving && !updating,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(if (adaptationState == QuestAdaptationState.FAILED) R.string.adaptation_retry else R.string.adaptation_update))
            }
            OutlinedButton(
                onClick = { onKeepOriginalChapter(quest.adventure.id, quest.completedChapters) },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.adaptation_keep_original))
            }
            if (saveFailed) {
                QuestStatus(R.string.quest_progress_error, error = true)
            }
        }
    }
}

@Composable
private fun DiscoveryCard(
    label: String,
    discovery: QuestDiscovery,
    showAdaptationOutcome: Boolean = false,
    photo: QuestArtifact? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelLarge,
            )
            Text(text = discovery.text, style = MaterialTheme.typography.bodyMedium)
            photo?.let { ArtifactPhotoPreview(it, maxHeight = 120.dp) }
            discovery.choice?.let { choice ->
                Text(
                    text = stringResource(R.string.discovery_direction, stringResource(choice.labelResource())),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (showAdaptationOutcome) {
                val outcome = when (discovery.adaptationState) {
                    DiscoveryAdaptationState.APPLIED -> R.string.adaptation_applied
                    DiscoveryAdaptationState.KEPT_ORIGINAL -> R.string.adaptation_original_kept
                    DiscoveryAdaptationState.PENDING -> null
                }
                outcome?.let { QuestStatus(it) }
            }
        }
    }
}

private fun DiscoveryChoice.labelResource(): Int = when (this) {
    DiscoveryChoice.EXAMINE -> R.string.discovery_choice_examine
    DiscoveryChoice.CONNECT -> R.string.discovery_choice_connect
}

@Composable
private fun CompletedQuest(
    quest: QuestProgress,
    rewards: AdventureRewards?,
    onBack: () -> Unit,
    epilogue: @Composable () -> Unit,
) {
    Text(
        text = stringResource(if (quest.isAbandoned) R.string.quest_ended else R.string.quest_completed),
        modifier = Modifier.semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
        },
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.headlineLarge,
        fontWeight = FontWeight.Black,
    )
    if (quest.isComplete) epilogue()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = quest.adventure.title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            quest.adventure.cityName?.let { city ->
                Text(
                    text = city,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                text = if (quest.isAbandoned) {
                    stringResource(R.string.journal_progress, quest.completedChapters, quest.adventure.chapters.size)
                } else {
                    stringResource(R.string.quest_completed_chapters, quest.adventure.chapters.size)
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(
                    R.string.quest_xp_earned,
                    quest.completedChapters * PlayerProgress.XP_PER_CHAPTER,
                ),
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.titleMedium,
            )
            rewards?.newLevel?.let { Reward(stringResource(R.string.reward_new_level, it)) }
            rewards?.achievements?.forEach {
                Reward(stringResource(R.string.reward_achievement, stringResource(it.titleResource())))
            }
        }
    }
    if (quest.isAbandoned) {
        Text(stringResource(R.string.quest_ended_note), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Button(
        onClick = onBack,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        Text(stringResource(R.string.back))
    }
    if (quest.completedChapters > 0) {
        var sharing by rememberSaveable(quest.adventure.id) { mutableStateOf(false) }
        OutlinedButton(
            onClick = { sharing = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.share_adventure))
        }
        if (sharing) ShareAdventureDialog(quest, onDismiss = { sharing = false })
    }
    if (quest.adventure.chapters.isNotEmpty()) {
        var expanded by rememberSaveable(quest.adventure.id) { mutableStateOf(false) }
        OutlinedButton(
            onClick = { expanded = !expanded },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(stringResource(if (expanded) R.string.hide_saved_story else R.string.show_saved_story))
        }
        if (expanded) {
            Text(quest.adventure.introduction, style = MaterialTheme.typography.bodyMedium)
            RouteCard(quest.adventure.chapters, RouteProgress(quest.completedChapters, walking = false))
            quest.adventure.chapters.forEachIndexed { index, chapter ->
                QuestChapterCard(stringResource(R.string.adventure_chapter_number, index + 1), chapter)
            }
            if (quest.adventure.chapters.any { it.place != null }) MappedPlacesNotice()
            AiReportControl(AiReportSource.SAVED_STORY, quest.adventure.reportText())
        }
    }
    if (quest.discoveries.isNotEmpty()) {
        Text(
            text = stringResource(R.string.quest_discoveries),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        quest.discoveries.sortedBy(QuestDiscovery::chapterIndex).forEach { discovery ->
            DiscoveryCard(
                label = stringResource(R.string.discovery_chapter, discovery.chapterIndex + 1),
                discovery = discovery,
            )
            quest.artifacts.firstOrNull { it.chapterIndex == discovery.chapterIndex }?.let { SavedArtifactPhoto(it) }
        }
    }
    quest.artifacts.filter { artifact -> quest.discoveries.none { it.chapterIndex == artifact.chapterIndex } }
        .forEach { SavedArtifactPhoto(it) }
}

@Composable
private fun Reward(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

/** How the story ended, or a way to have the ending written: it needs a connection and older adventures have none. */
@Composable
private fun EpilogueCard(
    quest: QuestProgress,
    status: EpilogueStatus,
    onWriteEpilogue: (String) -> Unit,
    narrationState: NarrationState,
    onToggleNarration: (QuestProgress, Int) -> Unit,
    onStopNarration: () -> Unit,
) {
    DisposableEffect(Unit) { onDispose { onStopNarration() } }
    val epilogue = quest.epilogue
    val afterLastChapter = quest.adventure.chapters.size
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.ending_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            when {
                epilogue != null -> Text(
                    text = epilogue,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyLarge,
                )
                status == EpilogueStatus.WRITING -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    QuestStatus(R.string.ending_writing)
                }
                else -> {
                    val failed = status == EpilogueStatus.FAILED
                    QuestStatus(if (failed) R.string.ending_failed else R.string.ending_offer, error = failed)
                    Button(
                        onClick = { onWriteEpilogue(quest.adventure.id) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(stringResource(if (failed) R.string.retry_generation else R.string.ending_write)) }
                }
            }
        }
    }
    if (epilogue != null) {
        NarrationControl(
            state = narrationState,
            narrationKey = narrationKey(quest.adventure.id, afterLastChapter),
            enabled = true,
            onToggle = { onToggleNarration(quest, afterLastChapter) },
            playLabel = R.string.ending_read_aloud,
        )
        AiReportControl(AiReportSource.SAVED_STORY, quest.endingReportText())
    }
}

@Composable
private fun EndAdventureControl(
    quest: QuestProgress,
    saving: Boolean,
    onAbandonQuest: (String, Int) -> Unit,
) {
    var showConfirmation by rememberSaveable(quest.adventure.id) { mutableStateOf(false) }
    TextButton(onClick = { showConfirmation = true }, enabled = !saving) {
        Text(stringResource(R.string.end_adventure))
    }
    if (showConfirmation) {
        val context = LocalContext.current
        val hasDraft = remember(quest.adventure.id, quest.completedChapters) {
            DiscoveryDraftStore(context).read(quest.adventure.id, quest.completedChapters) != DiscoveryDraft()
        }
        AlertDialog(
            onDismissRequest = { showConfirmation = false },
            title = { Text(stringResource(R.string.end_adventure_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasDraft) Text(stringResource(R.string.end_adventure_discards_draft))
                    Text(stringResource(R.string.end_adventure_description))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmation = false
                        onAbandonQuest(quest.adventure.id, quest.completedChapters)
                    },
                    enabled = !saving,
                ) { Text(stringResource(R.string.end_adventure)) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmation = false }) {
                    Text(stringResource(R.string.keep_exploring))
                }
            },
        )
    }
}

@Composable
private fun QuestStatus(message: Int?, error: Boolean = false, minLines: Int = 1) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = message?.let { stringResource(it) }.orEmpty(),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = if (error) colors.error else colors.onSurfaceVariant,
        minLines = minLines,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
internal fun QuestChapterCard(
    label: String,
    chapter: AdventureChapter,
    /** Where the player is now, to tell which way the next place lies. */
    previousPlace: QuestPlace? = null,
    showPhoto: Boolean = true,
    placeAction: (@Composable () -> Unit)? = null,
) {
    val storyContext = chapter.storyContext?.takeIf { it.isNotBlank() }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = label,
                    color = MaterialTheme.colorScheme.secondary,
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = chapter.title,
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            chapter.place?.let { place ->
                val placeLabel = if (place.isSettlementArea) {
                    stringResource(R.string.settlement_area_name, place.name)
                } else {
                    place.name
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = placeLabel,
                        color = MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    placeKind(place)?.let { kind ->
                        Text(
                            text = kind,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (place.isSettlementArea) {
                        Text(
                            text = stringResource(R.string.settlement_area_note),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (showPhoto) PlacePhotoView(place, Modifier.padding(top = 4.dp))
                    wayFrom(previousPlace, place)?.let { way ->
                        Text(
                            text = way,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    // A settlement area leaves the spot to the player, so there is nothing to swap.
                    PlaceMapLink(place = place, label = placeLabel, placeAction = placeAction.takeUnless { place.isSettlementArea })
                }
            }
            if (storyContext != null) {
                Text(
                    text = storyContext,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (storyContext != null) {
                    Text(
                        text = stringResource(R.string.chapter_task),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Text(text = chapter.mission, style = MaterialTheme.typography.bodyMedium)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.completion_criteria),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = chapter.completionCriteria,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            chapter.place?.let { AboutPlace(it) }
        }
    }
}

/** What is true about the place, kept apart from the story, with the source it was retold from. */
@Composable
private fun AboutPlace(place: QuestPlace) {
    val fact = place.fact
    val article = place.factUrl
    if (fact == null && article == null) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.about_place),
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.labelLarge,
        )
        if (fact != null) {
            Text(text = fact, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = stringResource(if (article == null) R.string.about_place_map else R.string.about_place_article),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (article != null) ExternalMapLink(label = stringResource(R.string.about_place_read), uri = article)
    }
}

/** What to look for on arrival, when the name alone doesn't tell: "Cat with a tablet" is a sculpture. */
@Composable
private fun placeKind(place: QuestPlace): String? = when (InterestKind.of(place)) {
    InterestKind.FOUNTAIN -> R.string.place_kind_fountain
    InterestKind.VIEWPOINT -> R.string.place_kind_viewpoint
    InterestKind.ARTWORK -> R.string.place_kind_artwork
    InterestKind.CASTLE -> R.string.place_kind_castle
    InterestKind.CITY_GATE -> R.string.place_kind_gate
    InterestKind.BEACH -> R.string.place_kind_beach
    InterestKind.PIER -> R.string.place_kind_pier
    InterestKind.MARINA -> R.string.place_kind_marina
    InterestKind.LIGHTHOUSE -> R.string.place_kind_lighthouse
    InterestKind.CAPE -> R.string.place_kind_cape
    InterestKind.LAKE -> R.string.place_kind_lake
    InterestKind.BRIDGE -> R.string.place_kind_bridge
    InterestKind.HISTORIC_SHIP -> R.string.place_kind_historic_ship
    InterestKind.MONUMENT -> R.string.place_kind_monument
    InterestKind.RUINS -> R.string.place_kind_ruins
    InterestKind.TOWER -> R.string.place_kind_tower
    InterestKind.MILL -> R.string.place_kind_mill
    InterestKind.MUSEUM -> R.string.place_kind_museum
    InterestKind.THEATRE -> R.string.place_kind_theatre
    InterestKind.CINEMA -> R.string.place_kind_cinema
    InterestKind.LIBRARY -> R.string.place_kind_library
    InterestKind.UNIVERSITY -> R.string.place_kind_university
    InterestKind.BOOKSHOP -> R.string.place_kind_bookshop
    InterestKind.CAFE -> R.string.place_kind_cafe
    InterestKind.MARKET -> R.string.place_kind_market
    InterestKind.RAILWAY_STATION -> R.string.place_kind_railway_station
    InterestKind.HISTORIC_VEHICLE -> R.string.place_kind_historic_vehicle
    InterestKind.STADIUM -> R.string.place_kind_stadium
    InterestKind.ZOO -> R.string.place_kind_zoo
    InterestKind.GARDEN -> R.string.place_kind_garden
    InterestKind.NATURE_RESERVE -> R.string.place_kind_nature_reserve
    InterestKind.HILLTOP -> R.string.place_kind_hilltop
    InterestKind.OBSERVATORY -> R.string.place_kind_observatory
    InterestKind.PARK, InterestKind.SQUARE, null -> null
}?.let { stringResource(it) }?.takeUnless { place.name.contains(it, ignoreCase = true) }

@Composable
internal fun MappedPlacesNotice() {
    Column {
        Text(
            text = stringResource(R.string.mapped_places_note),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        ExternalMapLink(
            label = stringResource(R.string.openstreetmap_attribution),
            uri = "https://www.openstreetmap.org/copyright",
        )
    }
}

/** Walking directions through these stops; nothing when there is only one place to go. */
@Composable
internal fun WholeRouteLink(stops: List<QuestPlace>) {
    if (stops.size < 2) return
    ExternalMapLink(
        label = stringResource(R.string.open_whole_route),
        uri = remember(stops) { PlaceLinks.walkingRoute(stops) },
    )
}

/** Lets the player leave out a stop that is closed, fenced off or too hard to reach. */
@Composable
private fun PlaceChangeControl(state: PlaceChangeState, enabled: Boolean, onChangePlace: () -> Unit) {
    var showConfirmation by rememberSaveable { mutableStateOf(false) }
    if (state == PlaceChangeState.CHANGING) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            QuestStatus(R.string.change_place_working)
        }
        return
    }
    TextButton(onClick = { showConfirmation = true }, enabled = enabled) {
        Text(stringResource(R.string.change_place))
    }
    when (state) {
        PlaceChangeState.CHANGED -> QuestStatus(R.string.change_place_done)
        PlaceChangeState.NONE_NEARBY -> QuestStatus(R.string.change_place_none)
        PlaceChangeState.FAILED -> QuestStatus(R.string.change_place_failed, error = true)
        else -> Unit
    }
    if (showConfirmation) {
        AlertDialog(
            onDismissRequest = { showConfirmation = false },
            title = { Text(stringResource(R.string.change_place_title)) },
            text = { Text(stringResource(R.string.change_place_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmation = false
                        onChangePlace()
                    },
                ) { Text(stringResource(R.string.change_place_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmation = false }) {
                    Text(stringResource(R.string.change_place_cancel))
                }
            },
        )
    }
}

/** Opens the place in the phone's maps app for directions, or on openstreetmap.org when there is none. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceMapLink(place: QuestPlace, label: String, placeAction: (@Composable () -> Unit)?) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val mapsAppUri = remember(place, label) { PlaceLinks.mapsApp(place, label) }
    val openStreetMapUri = remember(place) { PlaceLinks.openStreetMap(place) }
    var openFailed by remember(place) { mutableStateOf(false) }
    Column {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                onClick = {
                    // Without a maps app, fall back to the map in a browser.
                    openFailed = !openFirstAvailable(
                        { context.startActivity(Intent(Intent.ACTION_VIEW, mapsAppUri.toUri())) },
                        { uriHandler.openUri(openStreetMapUri) },
                    )
                },
            ) { Text(stringResource(R.string.open_in_maps_app)) }
            placeAction?.invoke()
        }
        if (openFailed) {
            Text(
                text = stringResource(R.string.map_open_error),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Runs the first attempt that finds an app to handle it; false when none did. */
internal fun openFirstAvailable(vararg attempts: () -> Unit): Boolean = attempts.any { attempt ->
    try {
        attempt()
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

@Composable
private fun ExternalMapLink(label: String, uri: String) {
    val uriHandler = LocalUriHandler.current
    var openFailed by remember(uri) { mutableStateOf(false) }
    Column {
        TextButton(
            onClick = { openFailed = !openFirstAvailable({ uriHandler.openUri(uri) }) },
        ) {
            Text(label)
        }
        if (openFailed) {
            Text(
                text = stringResource(R.string.map_open_error),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Reads the current chapter or the ending aloud with the phone's own voice, handy with the phone in a pocket. */
@Composable
private fun NarrationControl(
    state: NarrationState,
    narrationKey: String,
    enabled: Boolean,
    onToggle: () -> Unit,
    playLabel: Int = R.string.narration_play,
) {
    val playing = state.isPlaying(narrationKey)
    val problem = when {
        state.key != narrationKey -> null
        state.status == NarrationStatus.ENGINE_UNAVAILABLE -> R.string.narration_unavailable
        state.status == NarrationStatus.VOICE_MISSING -> R.string.narration_voice_missing
        state.status == NarrationStatus.FAILED -> R.string.narration_failed
        else -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = onToggle,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(stringResource(if (playing) R.string.narration_stop else playLabel)) }
        if (problem != null) {
            Text(
                text = stringResource(problem),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
