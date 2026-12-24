package com.example.sidequest.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

internal val SideQuestDarkColors = darkColorScheme(
    primary = Color(0xFFFFCA76),
    onPrimary = Color(0xFF251707),
    secondary = Color(0xFF91D6C1),
    onSecondary = Color(0xFF073529),
    secondaryContainer = Color(0xFF234537),
    onSecondaryContainer = Color(0xFFC0ECDD),
    background = Color(0xFF101713),
    onBackground = Color(0xFFF2F4ED),
    surface = Color(0xFF101713),
    onSurface = Color(0xFFF2F4ED),
    surfaceContainerLowest = Color(0xFF0B110D),
    surfaceContainerLow = Color(0xFF19241D),
    // Menus, dialogs and switches: without these Material's violet defaults show through.
    surfaceContainer = Color(0xFF1D2922),
    surfaceContainerHigh = Color(0xFF24322A),
    surfaceContainerHighest = Color(0xFF2C3B32),
    surfaceVariant = Color(0xFF29362D),
    onSurfaceVariant = Color(0xFFBBC9BC),
    outline = Color(0xFF819186),
    outlineVariant = Color(0xFF34473B),
)

/** For walks in daylight. Green takes over the buttons and amber the labels, because pale amber text is unreadable on white. */
internal val SideQuestLightColors = lightColorScheme(
    primary = Color(0xFF1B5E48),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF7F4D00),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDFAE),
    onSecondaryContainer = Color(0xFF2B1800),
    background = Color(0xFFF7F8F2),
    onBackground = Color(0xFF161D18),
    surface = Color(0xFFF7F8F2),
    onSurface = Color(0xFF161D18),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEAEFE6),
    surfaceContainer = Color(0xFFE5EBE1),
    surfaceContainerHigh = Color(0xFFF0F4EC),
    surfaceContainerHighest = Color(0xFFDBE3D8),
    surfaceVariant = Color(0xFFDBE3D8),
    onSurfaceVariant = Color(0xFF414D44),
    outline = Color(0xFF6B786E),
    outlineVariant = Color(0xFFBECABF),
)

@Composable
fun SideQuestTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) SideQuestDarkColors else SideQuestLightColors, content = content)
}
