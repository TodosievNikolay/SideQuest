package com.example.sidequest.data.places

import java.util.Locale

/** The language for settlement and place names, following the app's display language. */
enum class MapLanguage(val nominatim: String) {
    ENGLISH("en"),
    RUSSIAN("ru"),
    ;

    /**
     * Photon has no Russian names. Its local names are readable where streets are signed in Cyrillic;
     * elsewhere they could be in any script, so the English ones are used.
     */
    fun photon(countryCode: String): String =
        if (this == RUSSIAN && countryCode in CYRILLIC_COUNTRIES) "default" else "en"

    /** The same choice for Nominatim, which falls back to the local name after the languages listed. */
    fun nominatimPlaces(countryCode: String): String =
        if (this == RUSSIAN && countryCode !in CYRILLIC_COUNTRIES) "ru,en" else nominatim

    /** For a place whose country wasn't saved: its neighbours are named the way it is. */
    fun photonLike(placeName: String): String = if (this == RUSSIAN && placeName.isCyrillic()) "default" else "en"

    fun nominatimLike(placeName: String): String =
        if (this == RUSSIAN && !placeName.isCyrillic()) "ru,en" else nominatim

    companion object {
        private val CYRILLIC_COUNTRIES =
            setOf("BA", "BG", "BY", "KG", "KZ", "ME", "MK", "MN", "RS", "RU", "TJ", "UA")

        fun current(locale: Locale = Locale.getDefault()): MapLanguage =
            if (locale.language == "ru") RUSSIAN else ENGLISH
    }
}

internal fun String.isCyrillic(): Boolean =
    any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.CYRILLIC }
