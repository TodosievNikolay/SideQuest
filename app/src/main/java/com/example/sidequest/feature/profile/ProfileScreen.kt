package com.example.sidequest.feature.profile

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sidequest.BuildConfig
import com.example.sidequest.R
import com.example.sidequest.core.ExternalLinks
import com.example.sidequest.core.ui.ThemeMode
import com.example.sidequest.data.billing.GenerationQuota
import com.example.sidequest.domain.adventure.Achievement
import com.example.sidequest.domain.adventure.ExplorerProfile
import com.example.sidequest.domain.adventure.OnDeviceAvailability
import com.example.sidequest.feature.quest.PhotoUiState
import com.example.sidequest.feature.quest.QuestJournalState
import com.example.sidequest.feature.report.FeedbackControl

@Composable
fun ProfileScreen(
    journalState: QuestJournalState,
    photoState: PhotoUiState,
    onRefreshAiStatus: () -> Unit,
    onDownloadModel: () -> Unit,
    onBack: () -> Unit,
    onRetryLoading: () -> Unit,
    premium: Boolean,
    crashReportsEnabled: Boolean,
    onCrashReportsChange: (Boolean) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onOpenPremium: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.back_to_home)) }
        Text(
            text = stringResource(R.string.explorer_profile),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Black,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilterChip(
                selected = !showSettings,
                onClick = { showSettings = false },
                label = { Text(stringResource(R.string.profile_overview)) },
            )
            FilterChip(
                selected = showSettings,
                onClick = { showSettings = true },
                label = { Text(stringResource(R.string.settings)) },
            )
        }
        if (showSettings) {
            SettingsCard(premium, crashReportsEnabled, onCrashReportsChange, themeMode, onThemeModeChange, onOpenPremium)
            val onDeviceRelevant = photoState.modelDownloading || photoState.modelDownloadFailed ||
                photoState.availability == OnDeviceAvailability.AVAILABLE ||
                photoState.availability == OnDeviceAvailability.DOWNLOADABLE ||
                photoState.availability == OnDeviceAvailability.DOWNLOADING
            if (onDeviceRelevant) OnDeviceModelCard(photoState, onRefreshAiStatus, onDownloadModel)
            return@Column
        }
        when (journalState) {
            QuestJournalState.Loading -> Text(stringResource(R.string.journal_loading))
            QuestJournalState.Failed -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.journal_error), color = MaterialTheme.colorScheme.error)
                OutlinedButton(
                    onClick = onRetryLoading,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.retry_loading)) }
            }
            is QuestJournalState.Ready -> {
                ProfileStatistics(journalState.profile)
                Text(
                    text = stringResource(
                        R.string.profile_achievements, journalState.profile.achievements.size, Achievement.entries.size,
                    ),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Achievement.entries.forEach { achievement ->
                    AchievementCard(
                        achievement,
                        unlocked = achievement in journalState.profile.achievements,
                        progress = journalState.profile.progressTo(achievement),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileStatistics(profile: ExplorerProfile) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ProfileStat(stringResource(R.string.player_level), profile.player.level.toString())
            ProfileStat(stringResource(R.string.player_xp), profile.player.totalXp.toString())
            ProfileStat(stringResource(R.string.profile_adventures), profile.totalAdventures.toString())
            ProfileStat(stringResource(R.string.profile_completed_quests), profile.completedQuests.toString())
            ProfileStat(stringResource(R.string.profile_completed_missions), profile.completedMissions.toString())
            ProfileStat(stringResource(R.string.profile_places), profile.places.toString())
            ProfileStat(stringResource(R.string.profile_discoveries), profile.discoveries.toString())
            ProfileStat(stringResource(R.string.profile_photos), profile.artifacts.toString())
            ProfileStat(
                stringResource(R.string.profile_weekly_streak),
                pluralStringResource(R.plurals.period_weeks, profile.weeklyStreak, profile.weeklyStreak),
            )
        }
    }
}

@Composable
private fun ProfileStat(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
    }
}

internal fun Achievement.titleResource(): Int = when (this) {
    Achievement.FIRST_QUEST -> R.string.achievement_first_quest
    Achievement.THREE_QUESTS -> R.string.achievement_three_quests
    Achievement.FIVE_DISCOVERIES -> R.string.achievement_five_discoveries
    Achievement.FIRST_PHOTO -> R.string.achievement_first_photo
    Achievement.THREE_CITIES -> R.string.achievement_three_cities
    Achievement.THREE_WEEK_STREAK -> R.string.achievement_three_week_streak
    Achievement.FIVE_PHOTOS -> R.string.achievement_five_photos
    Achievement.TEN_QUESTS -> R.string.achievement_ten_quests
    Achievement.TEN_PLACES -> R.string.achievement_ten_places
    Achievement.FIVE_KINDS -> R.string.achievement_five_kinds
    Achievement.THIRTY_PLACES -> R.string.achievement_thirty_places
}

@Composable
private fun AchievementCard(achievement: Achievement, unlocked: Boolean, progress: Int) {
    val title = achievement.titleResource()
    val description = when (achievement) {
        Achievement.FIRST_QUEST -> R.string.achievement_first_quest_description
        Achievement.THREE_QUESTS -> R.string.achievement_three_quests_description
        Achievement.FIVE_DISCOVERIES -> R.string.achievement_five_discoveries_description
        Achievement.FIRST_PHOTO -> R.string.achievement_first_photo_description
        Achievement.THREE_CITIES -> R.string.achievement_three_cities_description
        Achievement.THREE_WEEK_STREAK -> R.string.achievement_three_week_streak_description
        Achievement.FIVE_PHOTOS -> R.string.achievement_five_photos_description
        Achievement.TEN_QUESTS -> R.string.achievement_ten_quests_description
        Achievement.TEN_PLACES -> R.string.achievement_ten_places_description
        Achievement.FIVE_KINDS -> R.string.achievement_five_kinds_description
        Achievement.THIRTY_PLACES -> R.string.achievement_thirty_places_description
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(if (unlocked) R.string.achievement_unlocked else R.string.achievement_locked),
                color = if (unlocked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
            )
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(description), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            // With nothing done yet the description says it all, and one step has no halfway.
            if (!unlocked && progress > 0 && achievement.goal > 1) AchievementProgress(progress, achievement.goal)
        }
    }
}

@Composable
private fun AchievementProgress(done: Int, goal: Int) {
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(colors.outlineVariant)) {
            Box(Modifier.fillMaxWidth(done.toFloat() / goal).height(6.dp).background(colors.secondary, CircleShape))
        }
        Text(
            stringResource(R.string.achievement_progress, done, goal),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun OnDeviceModelCard(photoState: PhotoUiState, onRefresh: () -> Unit, onDownload: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.on_device_model_title), style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold)
            Text(
                text = stringResource(when (photoState.availability) {
                    OnDeviceAvailability.AVAILABLE -> R.string.on_device_available
                    OnDeviceAvailability.DOWNLOADABLE -> R.string.on_device_downloadable
                    OnDeviceAvailability.DOWNLOADING -> R.string.on_device_downloading
                    OnDeviceAvailability.UNAVAILABLE -> R.string.on_device_unavailable
                    OnDeviceAvailability.UNKNOWN -> R.string.on_device_unknown
                }),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(stringResource(R.string.on_device_source_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (photoState.modelDownloading) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.on_device_downloading), style = MaterialTheme.typography.bodyMedium)
            }
            if (photoState.modelDownloadFailed) {
                Text(stringResource(R.string.on_device_download_error), color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium)
            }
            if (photoState.availability == OnDeviceAvailability.DOWNLOADABLE) {
                Button(
                    onClick = onDownload,
                    enabled = !photoState.modelDownloading,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.download_on_device_model)) }
            }
            OutlinedButton(
                onClick = onRefresh,
                enabled = !photoState.modelDownloading,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.refresh_ai_status)) }
        }
    }
}

@Composable
private fun SettingsCard(
    premium: Boolean,
    crashReportsEnabled: Boolean,
    onCrashReportsChange: (Boolean) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onOpenPremium: () -> Unit,
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) AppLanguagePicker()
            ThemePicker(themeMode, onThemeModeChange)
            Text(
                text = when {
                    premium -> stringResource(R.string.premium_active)
                    BuildConfig.UNLIMITED_GENERATIONS -> stringResource(R.string.quota_unlimited_testing)
                    else -> stringResource(R.string.premium_free_plan, GenerationQuota.GIFT_ADVENTURES)
                },
                color = if (premium) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (premium) {
                OutlinedButton(
                    onClick = { ExternalLinks.open(context, ExternalLinks.manageSubscription) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.premium_manage)) }
            } else if (!BuildConfig.UNLIMITED_GENERATIONS) {
                Button(
                    onClick = onOpenPremium,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.premium_get)) }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = crashReportsEnabled, onValueChange = onCrashReportsChange, role = Role.Switch),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.crash_reports_title), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.crash_reports_description), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = crashReportsEnabled, onCheckedChange = null)
            }
            FeedbackControl()
            TextButton(onClick = { ExternalLinks.open(context, ExternalLinks.PRIVACY_POLICY) }) {
                Text(stringResource(R.string.privacy_policy))
            }
            TextButton(onClick = { ExternalLinks.open(context, ExternalLinks.TERMS_OF_USE) }) {
                Text(stringResource(R.string.terms_of_use))
            }
            Text(
                text = stringResource(R.string.app_version, BuildConfig.VERSION_NAME),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemePicker(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    Text(
        stringResource(R.string.profile_theme),
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeMode.entries.forEach { mode ->
            FilterChip(
                selected = mode == selected,
                onClick = { if (mode != selected) onSelect(mode) },
                label = {
                    Text(
                        stringResource(
                            when (mode) {
                                ThemeMode.SYSTEM -> R.string.profile_theme_system
                                ThemeMode.LIGHT -> R.string.profile_theme_light
                                ThemeMode.DARK -> R.string.profile_theme_dark
                            },
                        ),
                    )
                },
            )
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppLanguagePicker() {
    val manager = LocalContext.current.getSystemService(LocaleManager::class.java) ?: return
    val selectedLocales = manager.applicationLocales
    val current = if (selectedLocales.isEmpty) "" else selectedLocales[0].language
    Text(
        stringResource(R.string.profile_language),
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            "" to R.string.profile_language_system,
            "en" to R.string.profile_language_english,
            "ru" to R.string.profile_language_russian,
        ).forEach { (tag, label) ->
            FilterChip(
                selected = current == tag,
                onClick = {
                    if (current != tag) manager.applicationLocales = LocaleList.forLanguageTags(tag)
                },
                label = { Text(stringResource(label)) },
            )
        }
    }
}
