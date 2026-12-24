package com.example.sidequest.core.ui

import android.app.UiModeManager
import android.content.Context
import android.graphics.Color
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable

/** The player's choice in the settings. */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    ;

    fun isDark(systemInDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemInDark
        LIGHT -> false
        DARK -> true
    }

    /** Lets Android draw the launch screen in the chosen theme too, before the app itself runs. */
    fun applyToLaunchScreen(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        context.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(
            when (this) {
                SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                LIGHT -> UiModeManager.MODE_NIGHT_NO
                DARK -> UiModeManager.MODE_NIGHT_YES
            },
        )
    }
}

/** System bar icons and the window behind the content have to match a theme that may differ from the phone's. */
internal fun ComponentActivity.applyWindowTheme(dark: Boolean) {
    val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
    enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    val background = if (dark) SideQuestDarkColors.background else SideQuestLightColors.background
    window.setBackgroundDrawable(background.toArgb().toDrawable())
}
