package com.example.sidequest.core

import java.util.Locale

/** The language AI-written story text should use, following the app's display language. */
object StoryLanguage {
    fun current(locale: Locale = Locale.getDefault()): String = when (locale.language) {
        "ru" -> "Russian"
        else -> "English"
    }
}
