package com.example.sidequest.core

import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.util.Log
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.sidequest.MainActivity
import com.example.sidequest.R

/** Screens the launcher icon's long-press menu opens. Static ones are declared in res/xml/shortcuts.xml. */
enum class AppShortcut(val action: String) {
    NEW_ADVENTURE("io.github.todosievnikolay.sidequest.action.NEW_ADVENTURE"),
    CONTINUE_ADVENTURE("io.github.todosievnikolay.sidequest.action.CONTINUE_ADVENTURE"),
    JOURNAL("io.github.todosievnikolay.sidequest.action.OPEN_JOURNAL"),
    ;

    companion object {
        fun fromIntent(intent: Intent?): AppShortcut? = entries.firstOrNull { it.action == intent?.action }
    }
}

object AppShortcuts {
    private const val CONTINUE_ID = "continue_adventure"

    /** Offers the adventure in progress on the launcher icon, or removes the entry when there is none. */
    fun showContinue(context: Context, adventureInProgress: Boolean) {
        try {
            if (!adventureInProgress) {
                ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(CONTINUE_ID))
                return
            }
            val labels = launcherLanguage(context)
            val shortcut = ShortcutInfoCompat.Builder(context, CONTINUE_ID)
                .setShortLabel(labels.getString(R.string.shortcut_continue_short))
                .setLongLabel(labels.getString(R.string.shortcut_continue_long))
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_continue))
                .setIntent(Intent(context, MainActivity::class.java).setAction(AppShortcut.CONTINUE_ADVENTURE.action))
                .setRank(0)
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        } catch (error: RuntimeException) {
            // Shortcuts are a convenience: a locked user or a launcher that refuses them must not break the app.
            Log.w("AppShortcuts", "Could not update the continue shortcut (${error.javaClass.simpleName})")
        }
    }

    // The launcher shows the static shortcuts in the phone's language, even when the app has its own; match it.
    private fun launcherLanguage(context: Context): Context {
        val configuration = Configuration(context.resources.configuration)
        // Per-app languages exist from Android 13, where only LocaleManager reports the phone's own.
        configuration.setLocales(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.getSystemService(LocaleManager::class.java).systemLocales
            } else {
                Resources.getSystem().configuration.locales
            },
        )
        return context.createConfigurationContext(configuration)
    }
}
