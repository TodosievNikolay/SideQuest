package com.example.sidequest.feature.generator

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.core.content.ContextCompat
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.sidequest.R
import com.example.sidequest.core.SavedSetup
import com.example.sidequest.core.StoryLanguage
import com.example.sidequest.data.billing.QuotaStatus
import java.text.DateFormat
import java.util.Date
import com.example.sidequest.domain.adventure.AdventureMood
import com.example.sidequest.domain.adventure.AdventureParty
import com.example.sidequest.domain.adventure.AdventureRequest
import com.example.sidequest.domain.adventure.QuestCity

private val MoodLabels = mapOf(
    AdventureMood.ADVENTURE to R.string.mood_adventure,
    AdventureMood.CHILL to R.string.mood_chill,
    AdventureMood.DISCOVERY to R.string.mood_discovery,
    AdventureMood.SOCIAL to R.string.mood_social,
)

@Composable
fun AdventureSetupScreen(
    state: AdventureGenerationState,
    onGenerate: (AdventureRequest) -> Unit,
    onCancelGeneration: () -> Unit,
    onBack: () -> Unit,
    citySearchState: CitySearchState,
    selectedCity: QuestCity?,
    onSearchCity: (String) -> Unit,
    onSelectCity: (QuestCity) -> Unit,
    onCityQueryChanged: () -> Unit,
    onUseLocation: () -> Unit,
    onLocationDenied: () -> Unit,
    quota: QuotaStatus,
    onOpenPremium: () -> Unit,
    modifier: Modifier = Modifier,
    savedSetup: SavedSetup? = null,
) {
    var durationMinutes by rememberSaveable { mutableIntStateOf(savedSetup?.durationMinutes ?: 60) }
    var mood by rememberSaveable { mutableStateOf(savedSetup?.mood ?: AdventureMood.ADVENTURE) }
    var isGroup by rememberSaveable { mutableStateOf(savedSetup?.party == AdventureParty.GROUP) }
    var interests by rememberSaveable { mutableStateOf(savedSetup?.interests.orEmpty()) }
    var cityQuery by rememberSaveable { mutableStateOf("") }
    // A city from last time, a search or the location is settled: the search only comes back when asked for.
    var changingCity by rememberSaveable(selectedCity?.id) { mutableStateOf(false) }
    val cityFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val generating = state is AdventureGenerationState.Loading
    val lookupBusy = citySearchState == CitySearchState.Loading || citySearchState == CitySearchState.Locating
    val failure = state as? AdventureGenerationState.Failed

    val scroll = rememberScrollState()
    // The progress is taller than the button it replaces, which stands at the very bottom.
    LaunchedEffect(generating) {
        if (generating) scroll.animateScrollTo(scroll.maxValue)
    }

    Column(
        modifier = modifier
            .verticalScroll(scroll)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TextButton(onClick = onBack) {
            Text(stringResource(R.string.back_to_home))
        }
        Text(
            text = stringResource(R.string.adventure_setup),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Black,
        )
        if (selectedCity != null && !changingCity) {
            SelectedCity(selectedCity, enabled = !generating, onChange = {
                // Empty, because a new name would otherwise be typed next to the old one. The city stays chosen meanwhile.
                cityQuery = ""
                changingCity = true
            })
        } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LaunchedEffect(Unit) { if (changingCity) cityFocus.requestFocus() }
            OutlinedTextField(
                value = cityQuery,
                onValueChange = {
                    cityQuery = it.take(100)
                    onCityQueryChanged()
                },
                modifier = Modifier.fillMaxWidth().focusRequester(cityFocus),
                label = { Text(stringResource(R.string.city)) },
                supportingText = { Text(stringResource(R.string.city_search_hint)) },
                enabled = !generating,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onSearch = {
                        if (cityQuery.isNotBlank() && !generating && !lookupBusy) {
                            focusManager.clearFocus()
                            onSearchCity(cityQuery.trim())
                        }
                    },
                ),
                singleLine = true,
            )
            OutlinedButton(
                onClick = {
                    focusManager.clearFocus()
                    onSearchCity(cityQuery.trim())
                },
                enabled = cityQuery.isNotBlank() && !generating && !lookupBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(if (citySearchState == CitySearchState.Loading) R.string.finding_city else R.string.find_city))
            }
            val context = LocalContext.current
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission(),
            ) { granted -> if (granted) onUseLocation() else onLocationDenied() }
            TextButton(
                onClick = {
                    focusManager.clearFocus()
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) onUseLocation() else permissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                },
                enabled = !generating && !lookupBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                if (citySearchState == CitySearchState.Locating) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(end = 8.dp).size(18.dp),
                        strokeWidth = 2.dp,
                    )
                }
                Text(stringResource(if (citySearchState == CitySearchState.Locating) R.string.locating else R.string.use_my_location))
            }
            Text(
                text = stringResource(R.string.location_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            if (selectedCity != null) {
                Text(
                    text = stringResource(R.string.selected_city, selectedCity.displayName),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.secondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            when (citySearchState) {
                is CitySearchState.Found -> {
                    if (citySearchState.isPartial && selectedCity == null) {
                        Text(
                            text = stringResource(R.string.city_partial_results),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (selectedCity == null) {
                        citySearchState.cities.forEach { city ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    focusManager.clearFocus()
                                    onSelectCity(city)
                                },
                                label = { Text(city.displayName) },
                                enabled = !generating,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                is CitySearchState.Failed -> Text(
                    text = stringResource(citySearchState.error.messageResource()),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                else -> Unit
            }
        }
        SetupChoices(label = stringResource(R.string.available_time)) {
            AdventureRequest.DURATIONS.forEach { minutes ->
                FilterChip(
                    selected = durationMinutes == minutes,
                    onClick = { durationMinutes = minutes },
                    label = { Text(stringResource(R.string.duration_minutes, minutes)) },
                    enabled = !generating,
                )
            }
        }
        SetupChoices(label = stringResource(R.string.mood)) {
            MoodLabels.forEach { (option, label) ->
                FilterChip(
                    selected = mood == option,
                    onClick = { mood = option },
                    label = { Text(stringResource(label)) },
                    enabled = !generating,
                )
            }
        }
        SetupChoices(label = stringResource(R.string.companions)) {
            FilterChip(
                selected = !isGroup,
                onClick = { isGroup = false },
                label = { Text(stringResource(R.string.play_solo)) },
                enabled = !generating,
            )
            FilterChip(
                selected = isGroup,
                onClick = { isGroup = true },
                label = { Text(stringResource(R.string.play_in_group)) },
                enabled = !generating,
            )
        }
        OutlinedTextField(
            value = interests,
            onValueChange = { interests = it.take(AdventureRequest.MAX_INTERESTS_LENGTH) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.optional_interests)) },
            supportingText = { Text(stringResource(R.string.interests_hint)) },
            enabled = !generating,
            maxLines = 3,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val limitReached = !quota.canGenerate
            if (failure != null && failure.error != AdventureGenerationError.LIMIT_REACHED) {
                Text(
                    text = stringResource(failure.error.messageResource()),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (state is AdventureGenerationState.Loading) {
                GenerationProgress(state.stage, stringResource(R.string.generation_cancel), onCancelGeneration)
                return@Column
            }
            QuotaNotice(quota = quota, onOpenPremium = onOpenPremium)
            Button(
                onClick = {
                    if (selectedCity != null) {
                        focusManager.clearFocus()
                        onGenerate(
                            AdventureRequest(
                                durationMinutes = durationMinutes,
                                mood = mood,
                                party = if (isGroup) AdventureParty.GROUP else AdventureParty.SOLO,
                                maxBudgetPln = 0,
                                interests = interests.trim(),
                                city = selectedCity,
                                storyLanguage = StoryLanguage.current(),
                            ),
                        )
                    }
                },
                enabled = selectedCity != null && !lookupBusy && !limitReached,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                val label = when {
                    limitReached -> R.string.generate_adventure
                    failure != null -> R.string.retry_generation
                    else -> R.string.generate_adventure
                }
                Text(stringResource(label))
            }
            // A greyed-out button alone doesn't tell what is still missing.
            if (selectedCity == null && !limitReached) {
                Text(
                    text = stringResource(R.string.generate_needs_city),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun SelectedCity(city: QuestCity, enabled: Boolean, onChange: () -> Unit) {
    // Next to a button in large text, the name would be squeezed into a few letters per line.
    val largeText = LocalDensity.current.fontScale > 1.3f
    val changeButton = @Composable {
        TextButton(onClick = onChange, enabled = enabled) { Text(stringResource(R.string.change_city)) }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 8.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_city), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.secondary)
                Text(
                    text = city.displayName,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (!largeText) changeButton()
            }
            if (largeText) changeButton()
        }
    }
}

private fun CitySearchError.messageResource(): Int = when (this) {
    CitySearchError.NOT_FOUND -> R.string.city_not_found
    CitySearchError.NETWORK -> R.string.city_network_error
    CitySearchError.UNAVAILABLE -> R.string.city_unavailable
    CitySearchError.LOCATION_UNAVAILABLE -> R.string.location_unavailable
    CitySearchError.LOCATION_DENIED -> R.string.location_denied
    CitySearchError.LOCATION_NOT_FOUND -> R.string.location_not_found
}

internal fun AdventureGenerationError.messageResource(): Int = when (this) {
    AdventureGenerationError.UNAVAILABLE -> R.string.generation_unavailable
    AdventureGenerationError.NETWORK -> R.string.generation_network_error
    AdventureGenerationError.TIMED_OUT -> R.string.generation_timeout_error
    AdventureGenerationError.BUSY -> R.string.generation_busy_error
    AdventureGenerationError.QUOTA -> R.string.generation_quota_error
    AdventureGenerationError.INVALID_RESPONSE -> R.string.generation_invalid_response
    AdventureGenerationError.BLOCKED -> R.string.generation_blocked_error
    AdventureGenerationError.CITY_NOT_FOUND -> R.string.city_places_not_found
    AdventureGenerationError.CITY_NETWORK -> R.string.city_places_network_error
    AdventureGenerationError.CITY_UNAVAILABLE -> R.string.city_unavailable
    AdventureGenerationError.UNKNOWN -> R.string.generation_unknown_error
    // The notice about the limit says when the next adventure opens.
    AdventureGenerationError.LIMIT_REACHED -> R.string.generation_quota_error
}

/** When the next adventure opens, or null when nothing is counted. */
@Composable
internal fun QuotaStatus.resetText(): String? = nextResetAtMillis?.let { resetAt ->
    remember(resetAt) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(resetAt))
    }
}

@Composable
private fun QuotaNotice(quota: QuotaStatus, onOpenPremium: () -> Unit) {
    val resetText = quota.resetText()
    val message = when {
        quota.unlimited -> stringResource(R.string.quota_unlimited_testing)
        quota.premium && quota.canGenerate -> null
        quota.premium -> stringResource(R.string.quota_premium_exhausted, resetText.orEmpty())
        quota.gift -> stringResource(R.string.quota_gift_remaining, quota.remaining, quota.limit)
        quota.canGenerate -> stringResource(R.string.quota_weekly_ready)
        resetText != null -> stringResource(R.string.quota_free_exhausted_until, resetText)
        else -> stringResource(R.string.quota_free_exhausted)
    }
    if (message != null) {
        Text(
            text = message,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            // Waiting for the next one is the usual state of the free plan, not a failure.
            color = if (quota.canGenerate) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    if (!quota.premium && !quota.unlimited) {
        val upgradeLabel = if (quota.canGenerate) R.string.premium_unlock_more else R.string.premium_get
        if (quota.canGenerate) {
            TextButton(onClick = onOpenPremium) { Text(stringResource(upgradeLabel)) }
        } else {
            Button(
                onClick = onOpenPremium,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(upgradeLabel)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupChoices(label: String, content: @Composable () -> Unit) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            content()
        }
    }
}
