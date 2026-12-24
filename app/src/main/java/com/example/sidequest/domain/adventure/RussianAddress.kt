package com.example.sidequest.domain.adventure

/**
 * Stories speak to the player as "ты", but Gemini sometimes slips into "придумай имя и запишите его". This turns such
 * commands into the informal form. A text that says "вы" is left as it is: there the same words may not be commands
 * ("вы помните"), and changing half of the sentence would only make it worse.
 */
internal fun String.withInformalCommands(): String =
    if (FORMAL_PRONOUN.containsMatchIn(this)) this else FORMAL_COMMAND.replace(this) { it.value.informal() }

private fun String.informal(): String = when {
    !endsWith("сь") -> dropLast(2)
    // остановитесь → остановись, but прислушайтесь → прислушайся and приготовьтесь → приготовься
    this[length - 5] == 'и' -> dropLast(4) + "сь"
    else -> dropLast(4) + "ся"
}

private val FORMAL_PRONOUN = Regex("(?<!\\p{L})(?:вы|вас|вам|вами|ваш\\p{L}*)(?!\\p{L})", RegexOption.IGNORE_CASE)

/**
 * Verbs in -ите and -ьте are listed, because nouns end the same way ("на граните"). Words in -йте are nearly always
 * commands, apart from short ones such as "на сайте".
 */
private val FORMAL_COMMAND = Regex(
    "(?<!\\p{L})(?:\\p{L}{4,}(?<!инса|диза)йте(?:сь)?|(?:" + listOf(
        "(?:за|о|на|под|пере|пропис|вы|в)?пишите", "(?:най|прой|обой|подой|вый|зай|перей|дой|отой|и)дите", "отыщите", "поищите", "ищите",
        "выберите", "соберите", "подберите", "уберите", "(?:по|о|рас|за|при|в|)смотрите(?:сь)?", "сравните", "оцените",
        "остановитесь", "объясните", "определите", "назовите", "загляните", "поднимите(?:сь)?", "решите", "вернитесь",
        "покажите", "(?:рас|под|)скажите", "положите", "сложите", "держитесь", "начните", "закончите", "завершите", "обратите",
        "возьмите", "прочтите", "нанесите", "шепните", "прошепчите", "замрите", "помните", "повторите", "изобразите", "сочините",
        "встаньте", "сядьте", "отметьте", "представьте", "поставьте", "проверьте", "приготовьте(?:сь)?", "составьте", "ответьте",
    ).joinToString("|") + "))(?!\\p{L})",
    RegexOption.IGNORE_CASE,
)
