package com.example.sidequest.core.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SideQuestThemeTest {
    @Test
    fun textIsReadableOnEveryBackgroundInBothThemes() {
        mapOf("light" to SideQuestLightColors, "dark" to SideQuestDarkColors).forEach { (theme, colors) ->
            colors.textPairs().forEach { (name, pair) ->
                val contrast = contrast(pair.first, pair.second)
                assertTrue("$name in the $theme theme has contrast $contrast", contrast >= 4.5)
            }
        }
    }

    @Test
    fun onlyTheDefaultFollowsThePhone() {
        assertEquals(listOf(true, false), listOf(true, false).map(ThemeMode.SYSTEM::isDark))
        assertEquals(listOf(false, false), listOf(true, false).map(ThemeMode.LIGHT::isDark))
        assertEquals(listOf(true, true), listOf(true, false).map(ThemeMode.DARK::isDark))
    }

    private fun ColorScheme.textPairs(): Map<String, Pair<Color, Color>> {
        val backgrounds = mapOf("screen" to surface, "card" to surfaceContainerLow, "dialog" to surfaceContainerHigh)
        val texts = mapOf(
            "text" to onSurface, "hint" to onSurfaceVariant, "button" to primary, "label" to secondary, "error" to error,
        )
        return backgrounds.flatMap { (background, back) ->
            texts.map { (text, front) -> "$text on $background" to (front to back) }
        }.toMap() + mapOf(
            "filled button" to (onPrimary to primary),
            "selected chip" to (onSecondaryContainer to secondaryContainer),
        )
    }

    private fun contrast(a: Color, b: Color): Double {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05) / (dark + 0.05)
    }
}
