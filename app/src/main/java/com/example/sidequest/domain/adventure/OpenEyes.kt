package com.example.sidequest.domain.adventure

/**
 * Listening tasks tempt Gemini to write "close your eyes for a minute", which is a bad idea in a street, and even more
 * so alone in the evening. The instructions forbid it, but the backup model does it anyway, so the app rewords it.
 */
internal fun String.withOpenEyes(): String = REWORDINGS.fold(this) { text, (closedEyes, wording) ->
    closedEyes.replace(text) { match ->
        // The time between the verb and "eyes" stays: "закрой на минуту глаза" becomes "замри на минуту".
        val reworded = wording + match.groupValues.getOrElse(1) { "" }
        if (match.value.first().isUpperCase()) reworded.replaceFirstChar { it.titlecase() } else reworded
    }
}

private const val FOR_A_WHILE = "(?:\\s+на(?:\\s+\\p{L}+){1,2})?"

private fun wording(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

private val REWORDINGS = listOf(
    wording("(?<!\\p{L})(?<!не )(?:за|при)крой($FOR_A_WHILE)\\s+глаза(?!\\p{L})") to "замри",
    wording("(?<!\\p{L})(?<!не )(?:за|при)крыв($FOR_A_WHILE)\\s+глаза(?!\\p{L})") to "стоя на месте",
    wording("(?<!\\p{L})(?<!не )зажмурься(?!\\p{L})") to "замри",
    wording("(?<!\\p{L})с (?:за|при)крытыми глазами(?!\\p{L})") to "в тишине",
    wording("(?<!\\p{L})(?<!not )(?<!n['’]t )(?<!never )(?:close|shut) your eyes(?!\\p{L})") to "stand still",
    wording("(?<!\\p{L})(?<!not )(?<!without )(?:closing|shutting) your eyes(?!\\p{L})") to "standing still",
    wording("(?<!\\p{L})with (?:your eyes (?:closed|shut)|eyes (?:closed|shut)|closed eyes)(?!\\p{L})") to "in silence",
)
