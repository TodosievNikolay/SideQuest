package com.example.sidequest.data.places

/**
 * Whether the name of a sculpture or mural points to worship or to the dead. The stories are playful, and asking
 * Gemini to be respectful wasn't enough: it still set a joke beside a figure of the Virgin Mary.
 *
 * The map doesn't mark such places, so this knows only common words of the languages around the app's players.
 */
internal fun isSolemnName(name: String): Boolean =
    WORSHIP_AND_WAR.containsMatchIn(name) || isPlaceOfMourning(name)

/**
 * Whether a park or a square itself keeps the memory of victims, like Plac Ofiar Getta in Lublin. An ordinary square
 * may be named after a saint or an uprising, so for those only these words count.
 */
internal fun isPlaceOfMourning(name: String): Boolean = MOURNING.containsMatchIn(name)

/** Beginnings of words, because Polish, Russian and Ukrainian words change their endings. */
private val WORD_STARTS = listOf(
    // Worship
    "krzyż", "krucyfiks", "kaplic", "chryst", "jezus", "maryi", "maryj", "matk\\p{L}* bo[sż]", "boż", "święt",
    "madon", "piet[aà]", "jesus", "je[zž][ií][sš]", "christus", "krist(?:us|a)", "cristo", "crucifi", "saint", "sankt",
    "heilig", "kreuz", "svat", "szent", "buddh", "virgin mary", "our lady", "vierge", "cruceiro", "virgen",
    "nuestra señora", "jungfrau maria", "panna mari",
    "христ", "иисус", "ісус", "распят", "розп'?ят", "свят", "богородиц", "богомат", "божь", "божа",
    "крест", "хрест", "мадонн", "икон", "ікон",
    "дев\\p{L} мари", "дів\\p{L} марі", "победонос", "побідонос",
    // The wars and those who fought in them
    "poleg", "obrońc", "powsta[nń]", "żołnierz", "memorial", "fallen", "soldier", "gefallen",
    "погиб", "загибл", "полегл", "памятн\\p{L}+ доск", "мемориал", "меморіал",
    "геро[йяеїю]", "солдат", "воин", "воїн", "войн", "війн",
)

private val MOURNING_STARTS = listOf(
    "ofiar", "pomordowan", "rozstrzelan", "pamięci", "męczen", "katy[nń]", "gett[aoe]", "umschlagplatz", "cmentarz",
    "victim", "holocaust", "shoah", "martyr", "ghetto", "genocide", "cemetery", "graveyard", "tomb",
    "graves?(?!\\p{L})", "massacre", "opfer", "mahnmal", "friedhof", "hřbitov", "obět", "víctima", "victime", "vittime", "caídos", "caduti",
    "жертв", "памяти", "пам['’`]?яті", "расстрел", "розстріл", "гетто", "холокост", "голокост", "голодомор", "геноцид",
    "кладбищ", "кладовищ", "цвинтар", "блокад",
)

/** Whole words: "Christ" is not Christopher, and "cross" is not a crossing. */
private val WHOLE_WORDS = listOf("christ", "cross", "war", "god", "św", "sv", "st", "santa", "santo", "bóg", "бог")

private val WORSHIP_AND_WAR = Regex(
    "(?<!\\p{L})(?:${WORD_STARTS.joinToString("|")}|(?:${WHOLE_WORDS.joinToString("|")})(?!\\p{L}))",
    RegexOption.IGNORE_CASE,
)
private val MOURNING = Regex("(?<!\\p{L})(?:${MOURNING_STARTS.joinToString("|")})", RegexOption.IGNORE_CASE)
