package com.example.sidequest.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sidequest.R
import com.example.sidequest.core.ui.Brand
import com.example.sidequest.core.ui.SideQuestTheme
import com.example.sidequest.domain.adventure.CityPlaces
import com.example.sidequest.domain.adventure.PlayerProgress
import com.example.sidequest.domain.adventure.QuestProgress
import com.example.sidequest.feature.places.Thumbnail
import com.example.sidequest.feature.places.pictures
import com.example.sidequest.feature.places.placesSummary
import com.example.sidequest.feature.quest.QuestLoadState
import com.example.sidequest.feature.quest.placeIcon

@Composable
fun HomeScreen(
    onStartAdventure: () -> Unit,
    onContinueAdventure: () -> Unit,
    questState: QuestLoadState,
    onOpenJournal: () -> Unit,
    onOpenProfile: () -> Unit,
    onRetryLoading: () -> Unit,
    places: List<CityPlaces>,
    onOpenPlaces: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = questState as? QuestLoadState.Ready
    val active = ready?.quest?.takeIf { it.isActive }
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Brand(Modifier.weight(1f))
            TextButton(
                onClick = onOpenProfile,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface),
            ) {
                Icon(painterResource(R.drawable.ic_profile), null, Modifier.size(20.dp))
                Text(stringResource(R.string.home_profile), Modifier.padding(start = 8.dp))
            }
        }
        AdventureCard(questState, active, onStartAdventure, onContinueAdventure, onRetryLoading)
        if (ready != null) ExplorerProgress(ready.player)
        if (places.isNotEmpty()) PlacesCard(places, onOpenPlaces)
        Surface(
            onClick = onOpenJournal,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = colors.surfaceContainerLow,
        ) {
            Row(
                Modifier.padding(18.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_journal), null, tint = colors.secondary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.adventure_journal),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        stringResource(if (ready != null && ready.quest == null) R.string.journal_empty else R.string.journal_description),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Icon(painterResource(R.drawable.ic_next), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
            }
        }
        if (active == null && ready?.quest != null) {
            Surface(
                onClick = onContinueAdventure,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = colors.surfaceContainerLow,
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(R.string.last_adventure),
                        color = colors.secondary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(ready.quest.adventure.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.view_last_adventure),
                        color = colors.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

/** The latest places as a row of pictures; the whole card opens all of them. */
@Composable
private fun PlacesCard(cities: List<CityPlaces>, onOpenPlaces: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val latest = remember(cities) {
        cities.flatMap { it.places }.sortedByDescending { it.visits.first().atEpochMillis ?: 0L }.take(PLACES_SHOWN)
    }
    Surface(
        onClick = onOpenPlaces,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceContainerLow,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.places_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(placesSummary(cities), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                Icon(painterResource(R.drawable.ic_next), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                latest.forEach { visited ->
                    Thumbnail(
                        visited.pictures, placeIcon(visited.place),
                        Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp)),
                    )
                }
                // One or two places keep the size they will have among others.
                repeat(PLACES_SHOWN - latest.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private const val PLACES_SHOWN = 4

/** The evening river stays dark in the light theme too, so everything on the card uses the dark colours. */
@Composable
private fun AdventureCard(
    questState: QuestLoadState,
    active: QuestProgress?,
    onStartAdventure: () -> Unit,
    onContinueAdventure: () -> Unit,
    onRetryLoading: () -> Unit,
) = SideQuestTheme(darkTheme = true) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF19342C),
        contentColor = colors.onSurface,
    ) {
        Column {
            Image(
                painterResource(R.drawable.river_walk),
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().aspectRatio(360f / 126f),
                contentScale = ContentScale.FillWidth,
            )
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (active != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_city), null, Modifier.size(18.dp), tint = colors.secondary)
                        val progress = stringResource(
                            R.string.quest_chapter_progress,
                            active.completedChapters + 1,
                            active.adventure.chapters.size,
                        )
                        Text(
                            listOfNotNull(active.adventure.cityName, progress).joinToString("  ·  "),
                            color = colors.secondary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                Text(
                    text = active?.adventure?.title ?: stringResource(R.string.home_headline),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Black,
                )
                when (questState) {
                    QuestLoadState.Loading -> Text(stringResource(R.string.quest_loading))
                    QuestLoadState.Failed -> {
                        Text(
                            stringResource(R.string.quest_load_error),
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            color = colors.error,
                        )
                        OutlinedButton(onClick = onRetryLoading, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.retry_loading))
                        }
                    }
                    is QuestLoadState.Ready -> {
                        val subtitle = when {
                            active == null -> stringResource(R.string.home_description)
                            active.pendingDiscovery != null -> stringResource(R.string.discovery_saved)
                            else -> active.currentChapter?.title
                        }
                        if (subtitle != null) {
                            Text(subtitle, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                        }
                        Button(
                            onClick = if (active == null) onStartAdventure else onContinueAdventure,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        ) {
                            Text(
                                stringResource(if (active == null) R.string.start_adventure else R.string.continue_adventure),
                                modifier = Modifier.weight(1f, fill = false),
                                fontWeight = FontWeight.Bold,
                            )
                            Icon(painterResource(R.drawable.ic_arrow), null, Modifier.padding(start = 10.dp).size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExplorerProgress(player: PlayerProgress) {
    val colors = MaterialTheme.colorScheme
    val fraction = 1f - player.xpToNextLevel.toFloat() / PlayerProgress.XP_PER_LEVEL
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.home_level, player.level),
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.home_xp, player.totalXp),
                color = colors.secondary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(colors.outlineVariant)) {
            Box(Modifier.fillMaxWidth(fraction).height(7.dp).background(colors.secondary, CircleShape))
        }
        Text(
            text = stringResource(R.string.xp_to_next_level, player.xpToNextLevel),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
