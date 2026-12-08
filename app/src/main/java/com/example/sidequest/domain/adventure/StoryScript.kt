package com.example.sidequest.domain.adventure

/**
 * Catches AI text written in the wrong language. Place names keep their own spelling, so a Russian
 * story may contain Latin names and an English one Cyrillic names: only the dominant script counts.
 */
internal object StoryScript {
    enum class Script { LATIN, CYRILLIC }

    fun expectedFor(storyLanguage: String): Script =
        if (storyLanguage.equals("Russian", ignoreCase = true)) Script.CYRILLIC else Script.LATIN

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

    fun require(texts: List<String>, expected: Script) {
        val actual = dominant(texts) ?: return
        if (actual != expected) {
            throw InvalidAdventureResponseException("The story is not written in the requested language.")
        }
    }

    private const val MIN_LETTERS = 20
}
