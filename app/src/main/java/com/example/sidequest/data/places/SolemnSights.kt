package com.example.sidequest.data.places

/**
 * Whether the name of a sculpture or mural points to worship or to the dead. The stories are playful, and asking
 * Gemini to be respectful wasn't enough: it still set a joke beside a figure of the Virgin Mary.
 *
 * The map doesn't mark such places, so this knows only common words of the languages around the app's players.
 */
internal fun isSolemnName(name: String): Boolean = SOLEMN_WORDS.containsMatchIn(name)

/** Beginnings of words, because Polish, Russian and Ukrainian words change their endings. */
private val WORD_STARTS = listOf(
    // Worship
    "krzyż", "krucyfiks", "kaplic", "chryst", "jezus", "maryi", "maryj", "matk\\p{L}* bo[sż]", "boż", "święt",
    "madonn", "piet[aà]", "jesus", "christus", "crucifi", "saint", "sankt", "heilig", "kreuz", "buddh",
    "virgin mary", "our lady", "cruceiro", "virgen", "nuestra señora",
    "христ", "иисус", "ісус", "распят", "розп'?ят", "свят", "богородиц", "богомат", "божь", "божа",
    "крест", "хрест", "мадонн", "икон", "ікон",
    "дев\\p{L} мари", "дів\\p{L} марі", "победонос", "побідонос",
    // The dead and the wars
    "poleg", "ofiar", "pamięci", "męczen", "obrońc", "powsta[nń]", "żołnierz", "katy[nń]",
    "getta", "ghetto", "memorial", "victim", "holocaust", "shoah", "martyr", "fallen", "soldier", "tomb", "grave",
    "opfer", "gefallen", "mahnmal",
    "жертв", "погиб", "загибл", "полегл", "памяти", "памятн\\p{L}+ доск", "мемориал", "пам['’`]?яті", "меморіал",
    "геро[йяеїю]", "солдат", "воин", "воїн", "войн", "війн", "холокост", "голокост", "голодомор",
)

/** Whole words: "Christ" is not Christopher, and "cross" is not a crossing. */
private val WHOLE_WORDS = listOf("christ", "cross", "war", "god", "św", "st", "bóg", "бог")

private val SOLEMN_WORDS = Regex(
    "(?<!\\p{L})(?:${WORD_STARTS.joinToString("|")}|(?:${WHOLE_WORDS.joinToString("|")})(?!\\p{L}))",
    RegexOption.IGNORE_CASE,
)
