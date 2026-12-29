package com.example.sidequest.feature.generator

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sidequest.R
import com.example.sidequest.data.billing.QuotaStatus
import com.example.sidequest.data.report.AiReportSource
import com.example.sidequest.data.report.reportText
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.InterestMatch
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.stops
import com.example.sidequest.feature.quest.MappedPlacesNotice
import com.example.sidequest.feature.quest.PlacePhotoStrip
import com.example.sidequest.feature.quest.QuestChapterCard
import com.example.sidequest.feature.quest.RouteCard
import com.example.sidequest.feature.report.AiReportControl
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdventurePreviewScreen(
    adventure: Adventure,
    onBack: () -> Unit,
    onStartQuest: () -> Unit,
    startingQuest: Boolean,
    startFailed: Boolean,
    quota: QuotaStatus,
    /** Generates a new adventure from the same setup; null when there is no setup to repeat. */
    onGenerateAnother: (() -> Unit)?,
    /** Set while another adventure is being written to replace this one. */
    regenerating: GenerationStage?,
    regenerationError: AdventureGenerationError?,
    onCancelRegeneration: () -> Unit,
    onOpenPremium: () -> Unit,
    modifier: Modifier = Modifier,
    afterSunset: Boolean = false,
) {
    BackHandler(enabled = regenerating != null, onBack = onCancelRegeneration)
    val stops = remember(adventure) { adventure.chapters.stops }
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        TextButton(onClick = onBack, enabled = !startingQuest && regenerating == null) {
            Text(stringResource(R.string.edit_adventure_options))
        }
        Text(
            text = adventure.title,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Black,
        )
        adventure.cityName?.let { city ->
            Text(
                text = city,
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Text(
            text = adventure.introduction,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        PlacePhotoStrip(stops)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Estimate(
                text = stringResource(R.string.estimated_duration_minutes, adventure.estimatedDurationMinutes),
            )
            val cost = if (adventure.estimatedCostPln == 0) {
                stringResource(R.string.estimated_cost_free)
            } else {
                stringResource(R.string.estimated_cost_pln, adventure.estimatedCostPln)
            }
            Estimate(text = cost)
        }
        // Before starting: where the walk leads, and the way to check it on a real map.
        RouteCard(adventure.chapters)
        adventure.interestMatch?.let { InterestNote(it, stops) }
        if (afterSunset) {
            Text(
                text = stringResource(R.string.walk_after_sunset),
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onStartQuest,
                enabled = !startingQuest && regenerating == null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(stringResource(if (startingQuest) R.string.quest_starting else R.string.start_quest))
            }
            if (startFailed) {
                Text(
                    text = stringResource(R.string.quest_start_error),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (regenerationError != null) {
                val errorMessage = when (regenerationError) {
                    AdventureGenerationError.LIMIT_REACHED -> R.string.generation_quota_error
                    else -> regenerationError.messageResource()
                }
                Text(
                    text = stringResource(errorMessage),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (regenerating != null) {
                GenerationProgress(regenerating, stringResource(R.string.cancel_regeneration), onCancelRegeneration)
            } else if (onGenerateAnother != null && quota.canGenerate) {
                OutlinedButton(
                    onClick = onGenerateAnother,
                    enabled = !startingQuest,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.generate_another)) }
                if (!quota.unlimited && !quota.premium) {
                    Text(
                        text = if (quota.gift) {
                            stringResource(R.string.generate_another_gift_note, quota.remaining, quota.limit)
                        } else {
                            stringResource(R.string.generate_another_weekly_note)
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else if (onGenerateAnother != null) {
                // The button just being gone wouldn't say why, or until when.
                Text(
                    text = stringResource(
                        if (quota.premium) R.string.quota_premium_exhausted else R.string.generate_another_later,
                        quota.resetText().orEmpty(),
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (!quota.premium) {
                    OutlinedButton(
                        onClick = onOpenPremium,
                        enabled = !startingQuest,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.premium_get)) }
                }
            }
        }
        adventure.chapters.forEachIndexed { index, chapter ->
            QuestChapterCard(
                label = stringResource(R.string.adventure_chapter_number, index + 1),
                chapter = chapter,
                // They are all at the top of this screen.
                showPhoto = false,
            )
        }
        if (adventure.chapters.any { it.place != null }) {
            MappedPlacesNotice()
        }
        AiReportControl(AiReportSource.PREVIEW, adventure.reportText())
    }
}

/** Shows that the interests were heard, or honestly that the map has nothing for them. */
@Composable
private fun InterestNote(match: InterestMatch, stops: List<QuestPlace>) {
    val interests = match.interests.let { if (it.length > 60) it.take(59).trimEnd() + "…" else it }
    val names = stops.filter { it.id in match.stopIds }.joinToString { it.name }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = when {
                names.isNotEmpty() -> stringResource(R.string.interests_found, interests, names)
                match.searched -> stringResource(R.string.interests_only_in_story, interests)
                else -> stringResource(R.string.interests_not_searched, interests)
            },
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (names.isNotEmpty() && match.startKm >= 2) {
            Text(
                text = stringResource(
                    R.string.walk_starts_away, String.format(Locale.getDefault(), "%.1f", match.startKm),
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Estimate(text: String) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
