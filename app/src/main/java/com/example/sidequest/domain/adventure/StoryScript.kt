package com.example.sidequest.domain.adventure

import java.lang.Character.UnicodeScript

internal val Adventure.narrativeTexts: List<String>
    get() = listOf(introduction) + chapters.flatMap { listOfNotNull(it.storyContext, it.mission) }

internal val Adventure.mappedNames: List<String>
    get() = listOfNotNull(cityName) + chapters.mapNotNull { it.place?.name }

/**
 * Checks the overall language and isolated damaged words separately. A Russian story can quote
 * foreign words, and mapped names keep the spelling supplied by the map.
 */
internal object StoryScript {
    enum class Script { LATIN, CYRILLIC }

    fun expectedFor(storyLanguage: String): Script =
        if (storyLanguage.equals("Russian", ignoreCase = true)) Script.CYRILLIC else Script.LATIN

    // Older saves have no language field. Read them without applying new validation rules.
    fun dominant(adventure: Adventure): Script? {
        val words = mappedWords(adventure.mappedNames)
        return dominant(adventure.narrativeTexts.map { it.withoutMapWords(words) })
    }

    /** The script most letters use, or null when the text has too few letters to tell. */
    fun dominant(texts: List<String>): Script? {
        var latin = 0
        var cyrillic = 0
        texts.forEach { text ->
            text.forEach { char ->
                when (Character.UnicodeScript.of(char.code)) {
                    Character.UnicodeScript.LATIN -> latin++
                    Character.UnicodeScript.CYRILLIC -> cyrillic++
                    else -> Unit
                }
            }
        }
        if (latin + cyrillic < MIN_LETTERS) return null
        return if (cyrillic > latin) Script.CYRILLIC else Script.LATIN
    }

    fun require(
        texts: List<String>,
        expected: Script?,
        mappedNames: List<String> = emptyList(),
        otherFields: List<String> = emptyList(),
    ) {
        val words = mappedWords(mappedNames)
        fun checked(text: String): String {
            if ('\uFFFD' in text) throw InvalidAdventureResponseException("Damaged character in story text.")
            return text.withoutMapWords(words, validate = true)
        }
        // Titles and criteria are checked for corruption but do not determine narrative language.
        otherFields.forEach { checked(it) }
        val actual = dominant(texts.map(::checked)) ?: return
        if (expected != null && actual != expected) {
            throw InvalidAdventureResponseException("The story is not written in the requested language.")
        }
    }

    private fun mappedWords(names: List<String>): Set<String> =
        names.flatMap { name -> WORD.findAll(name).map { it.value.lowercase() } }.toSet()

    private fun String.withoutMapWords(words: Set<String>, validate: Boolean = false): String =
        WORD.replace(this) { match ->
            val word = match.value
            when {
                word.lowercase() in words -> " "
                validate && isBrokenWord(word) -> throw InvalidAdventureResponseException("Mixed alphabets in a story word.")
                else -> word
            }
        }

    private fun isBrokenWord(word: String): Boolean {
        var previous: UnicodeScript? = null
        var previousFragment = false
        for (part in word.split('-', '\u2010', '\u2011')) {
            val scripts = mutableSetOf<UnicodeScript>()
            var letters = 0
            var offset = 0
            while (offset < part.length) {
                val codePoint = part.codePointAt(offset)
                offset += Character.charCount(codePoint)
                if (!Character.isLetter(codePoint)) continue
                val script = UnicodeScript.of(codePoint)
                if (script == UnicodeScript.COMMON || script == UnicodeScript.INHERITED) continue
                letters++
                scripts += script
            }
            // Some languages naturally combine scripts, e.g. Japanese kanji and kana.
            if (scripts.size > 1 && scripts.any { it in STORY_SCRIPTS }) return true
            val current = scripts.singleOrNull()
            val fragment = letters == 1 && !Character.isUpperCase(part.codePointAt(0))
            // Keep full compounds and initials (IT-парк, X-фактор), reject a stray letter as in кто-ق.
            if (previous != null && current != null && previous != current &&
                (previous in STORY_SCRIPTS || current in STORY_SCRIPTS) && (previousFragment || fragment)
            ) return true
            previous = current
            previousFragment = fragment
        }
        return false
    }

    private val WORD = Regex("""\p{L}[\p{L}\p{M}]*(?:[-‐‑]\p{L}[\p{L}\p{M}]*)*""")
    private val STORY_SCRIPTS = setOf(UnicodeScript.LATIN, UnicodeScript.CYRILLIC)
    private const val MIN_LETTERS = 20
}
