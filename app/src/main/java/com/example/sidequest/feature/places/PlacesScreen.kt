package com.example.sidequest.feature.places

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sidequest.R
import com.example.sidequest.core.ui.shortDate
import com.example.sidequest.domain.adventure.CityPlaces
import com.example.sidequest.domain.adventure.PlaceVisit
import com.example.sidequest.domain.adventure.VisitedPlace
import com.example.sidequest.feature.quest.AboutPlace
import com.example.sidequest.feature.quest.ArtifactPhotoPreview
import com.example.sidequest.feature.quest.MappedPlacesNotice
import com.example.sidequest.feature.quest.PlaceMapLink
import com.example.sidequest.feature.quest.PlacePhotoView
import com.example.sidequest.feature.quest.QuestJournalState
import com.example.sidequest.feature.quest.placeIcon
import com.example.sidequest.feature.quest.placeKind

/** Everywhere the player has been, and after a tap everything the app and the player know about one place. */
@Composable
fun PlacesScreen(
    journalState: QuestJournalState,
    onOpenQuest: (String) -> Unit,
    onBack: () -> Unit,
    onRetryLoading: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cities = (journalState as? QuestJournalState.Ready)?.places.orEmpty()
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val gridState = rememberLazyGridState()
    val selected = cities.firstNotNullOfOrNull { city ->
        city.places.firstOrNull { it.place.id == selectedId }?.let { city to it }
    }
    if (selected != null) {
        BackHandler { selectedId = null }
        val (city, visited) = selected
        PlaceDetails(visited, city.cityName, onOpenQuest = onOpenQuest, onBack = { selectedId = null }, modifier = modifier)
    } else {
        PlaceGrid(journalState, cities, gridState, onSelect = { selectedId = it }, onBack, onRetryLoading, modifier)
    }
}

@Composable
private fun PlaceGrid(
    journalState: QuestJournalState,
    cities: List<CityPlaces>,
    gridState: LazyGridState,
    onSelect: (String) -> Unit,
    onBack: () -> Unit,
    onRetryLoading: () -> Unit,
    modifier: Modifier,
) {
    // Large text needs wider cards, down to one in a row.
    val cardWidth = 145.dp * LocalDensity.current.fontScale.coerceIn(1f, 2f)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(cardWidth),
        state = gridState,
        modifier = modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back_to_home)) }
                Text(
                    text = stringResource(R.string.places_title),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Black,
                )
                when {
                    journalState == QuestJournalState.Loading -> Text(stringResource(R.string.places_loading))
                    journalState == QuestJournalState.Failed -> {
                        Text(stringResource(R.string.journal_error), color = MaterialTheme.colorScheme.error)
                        OutlinedButton(onClick = onRetryLoading, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.retry_loading))
                        }
                    }
                    cities.isEmpty() -> Text(stringResource(R.string.places_empty))
                    else -> Text(placesSummary(cities), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        cities.forEach { city ->
            item(key = "city:${city.places.first().place.id}", span = { GridItemSpan(maxLineSpan) }) {
                CityHeading(city.cityName ?: stringResource(R.string.places_without_city))
            }
            items(city.places, key = { it.place.id }) { visited -> PlaceCard(visited) { onSelect(visited.place.id) } }
        }
    }
}

/** The region and the country only tell cities with the same name apart. */
@Composable
private fun CityHeading(name: String) {
    Column(Modifier.padding(top = 8.dp).semantics(mergeDescendants = true) { heading() }) {
        Text(name.substringBefore(", "), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        val region = name.substringAfter(", ", missingDelimiterValue = "")
        if (region.isNotEmpty()) {
            Text(region, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** "12 places · 3 cities" */
@Composable
internal fun placesSummary(cities: List<CityPlaces>): String {
    val places = cities.sumOf { it.places.size }
    val named = cities.count { it.cityName != null }
    return listOfNotNull(
        pluralStringResource(R.plurals.places_count, places, places),
        if (named > 0) pluralStringResource(R.plurals.cities_count, named, named) else null,
    ).joinToString(" · ")
}

@Composable
private fun PlaceCard(visited: VisitedPlace, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column {
            Thumbnail(visited.pictures, placeIcon(visited.place), Modifier.fillMaxWidth().aspectRatio(4f / 3f))
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = visited.place.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    // Cards in one row stay equally high.
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = visitsText(visited),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A place that keeps coming back says so; otherwise the date tells more. */
@Composable
private fun visitsText(visited: VisitedPlace): String {
    val visits = visited.visits.size
    val date = shortDate(visited.visits.first().atEpochMillis)
    return if (visits > 1 || date == null) pluralStringResource(R.plurals.visits_count, visits, visits) else date
}

@Composable
private fun PlaceDetails(
    visited: VisitedPlace,
    cityName: String?,
    onOpenQuest: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    val place = visited.place
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.places_back)) }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = place.name,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
            )
            Text(
                text = listOfNotNull(cityName, placeKind(place)).joinToString(" · "),
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        PlacePhotoView(place)
        AboutPlace(place)
        PlaceMapLink(place, place.name)
        Text(
            text = stringResource(R.string.places_visits),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        visited.visits.forEach { visit -> VisitCard(visit) { onOpenQuest(visit.questId) } }
        MappedPlacesNotice()
    }
}

@Composable
private fun VisitCard(visit: PlaceVisit, onOpenQuest: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            shortDate(visit.atEpochMillis)?.let { date ->
                Text(date, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge)
            }
            Text(visit.adventureTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            visit.notes.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            visit.photos.forEach { ArtifactPhotoPreview(it) }
            TextButton(onClick = onOpenQuest) { Text(stringResource(R.string.journal_open_adventure)) }
        }
    }
}
