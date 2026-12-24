package com.example.sidequest.domain.adventure

import java.text.Normalizer
import java.util.Locale

data class QuestCity(
    val id: String,
    val name: String,
    val region: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val sourceUrl: String,
    /** ISO 3166-1 alpha-2, in capitals; blank for a city saved before 1.0.11. */
    val countryCode: String = "",
    /** From larger to smaller areas around it. Only tells namesakes in the search results apart; not saved. */
    val districts: List<String> = emptyList(),
) {
    val displayName: String
        get() = listOf(name, region, country)
            .filter(String::isNotBlank)
            .distinctBy(String::lowercase)
            .joinToString(", ")

    private fun isNamedIn(query: String): Boolean {
        val text = query.simplified()
        val ownName = name.simplified()
        return text.startsWith(ownName) && text.getOrNull(ownName.length)?.isLetterOrDigit() != true
    }

    private fun String.simplified(): String =
        Normalizer.normalize(trim(), Normalizer.Form.NFD).replace(ACCENTS, "").lowercase(Locale.ROOT)

    companion object {
        private val ACCENTS = Regex("\\p{Mn}+")

        /**
         * The city that needs no confirmation: the best match and the only one named as in [query]. Similar names
         * may follow it, but a namesake leaves the choice to the player.
         */
        fun obviousMatch(cities: List<QuestCity>, query: String): QuestCity? =
            cities.filter { it.isNamedIn(query) }.singleOrNull()?.takeIf { it == cities.first() }
    }
}

internal fun String.isCyrillic(): Boolean =
    any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.CYRILLIC }
