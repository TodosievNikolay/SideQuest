package com.example.sidequest.data.places

import android.util.Log
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.distanceKm
import com.example.sidequest.domain.adventure.isSettlementArea
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/** What the map and Wikipedia really say about a place, and the [articleUrl] for a player who wants to read on. */
data class PlaceFacts(
    val details: Map<String, String>,
    val articleUrl: String? = null,
    /** Where a photo of the place can be found: its Wikidata item, such as "Q123", or a file on Wikimedia Commons. */
    val wikidataItem: String? = null,
    val photoFile: String? = null,
) {
    /** That a sculpture is of bronze helps the story, but alone it isn't worth telling the player. */
    val worthTelling: Boolean get() = details.keys.any { it !in setOf(KIND, MATERIAL, HEIGHT) }

    companion object {
        const val KIND = "kind"
        const val MATERIAL = "material"
        const val HEIGHT = "height in metres"
        const val ARTICLE = "from its Wikipedia article"
    }
}

/** By id: how much there is to tell or to show about a place, and the places that no walk should lead to. */
class PlaceSurvey(val notable: Map<String, Int> = emptyMap(), val unsuitable: Set<String> = emptySet())

/**
 * Looks up what is known about the stops of a walk. About four in ten mapped sights have a year, an author, an
 * inscription or a Wikipedia article. The story works without them, so a lookup that fails only means no facts.
 */
class PlaceFactsFinder internal constructor(
    private val language: () -> MapLanguage,
    private val mapDetails: suspend (List<QuestPlace>) -> String,
    private val articles: suspend (wiki: String, parameters: List<Pair<String, String>>) -> String,
) {
    constructor(places: PhotonPlacesService = PhotonPlacesService()) :
        this({ MapLanguage.current() }, places::details, ::loadArticles)

    private class ArticleLink(val wiki: String, val title: String)
    private class Article(val text: String, val url: String)

    // Kept, because the stops of a walk are chosen from places that were looked up a moment before.
    private val tagsById = mutableMapOf<String, Map<String, String>>()
    private var failedAtNanos: Long? = null

    /** Looks at all [places] a walk may lead to before it is chosen. Without an answer they are all the same. */
    suspend fun survey(places: List<QuestPlace>): PlaceSurvey {
        val tags = tagsOf(places)
        return PlaceSurvey(
            notable = places.associate { it.id to tags[it.id].orEmpty().notability() }.filterValues { it > 0 },
            unsuitable = places.filter { tags[it.id].orEmpty().isUnsuitable(it) }.map { it.id }.toSet(),
        )
    }

    /** Places with an article or a photo are what a city is known for; an author or a year is at least something. */
    private fun Map<String, String>.notability(): Int = when {
        this["wikidata"]?.let(WIKIDATA_ITEM::matches) == true || articleLink() != null || photoFile() != null -> 2
        PlaceFacts(toDetails()).worthTelling -> 1
        else -> 0
    }

    private fun Map<String, String>.isUnsuitable(place: QuestPlace): Boolean {
        val closed = when (place.category) {
            // They are looked at from the outside anyway.
            QuestPlace.CASTLE_CATEGORY, QuestPlace.GATE_CATEGORY -> false
            in OUTDOORS -> this["access"] in NO_ACCESS || this["access"] in GUESTS_ONLY || this["indoor"] == "yes"
            // A café that the player wished for is for customers, and often inside another building.
            else -> this["access"] in NO_ACCESS
        }
        val about = filterKeys { it == "inscription" || it == "description" || it.startsWith("description:") }.values
        return closed || this["memorial"] in SOLEMN_MEMORIALS || about.any(::isPlaceOfMourning)
    }

    private suspend fun tagsOf(places: List<QuestPlace>): Map<String, Map<String, String>> {
        val unknown = places.filterNot { it.isSettlementArea || it.id in tagsById }.distinctBy { it.id }.take(MAX_LOOKUP)
        val waiting = failedAtNanos?.let { System.nanoTime() - it < RETRY_NANOS } ?: false
        if (unknown.isNotEmpty() && !waiting) {
            val answer = orNothing { parseTags(mapDetails(unknown)) }
            failedAtNanos = if (answer == null) System.nanoTime() else null
            if (tagsById.size > MAX_KEPT) tagsById.clear()
            if (answer != null) unknown.forEach { tagsById[it.id] = answer[it.id].orEmpty() }
        }
        return places.associate { it.id to tagsById[it.id].orEmpty() }
    }

    /** By the id of the place. Places nothing is known about are left out. */
    suspend fun find(stops: List<QuestPlace>): Map<String, PlaceFacts> {
        val places = stops.filterNot { it.isSettlementArea }.distinctBy { it.id }
        if (places.isEmpty()) return emptyMap()
        val tags = tagsOf(places)
        val articles = articles(places, tags)
        return places.associate { place ->
            val article = articles[place.id]
            val about = tags[place.id].orEmpty()
            place.id to PlaceFacts(
                details = about.toDetails() + listOfNotNull(article?.let { PlaceFacts.ARTICLE to it.text }),
                articleUrl = article?.url,
                wikidataItem = about["wikidata"]?.takeIf(WIKIDATA_ITEM::matches),
                photoFile = about.photoFile(),
            )
        }.filterValues { it != NOTHING }
    }

    private fun parseTags(json: String): Map<String, Map<String, String>> =
        (Json.parseToJsonElement(json) as JsonArray).filterIsInstance<JsonObject>().mapNotNull { item ->
            val tags = (item["extratags"] as? JsonObject)?.mapNotNull { (key, value) ->
                (value as? JsonPrimitive)?.contentOrNull?.oneLine()?.takeIf(String::isNotEmpty)?.let { key to it }
            }
            tags?.let { "${item.text("osm_type")}:${item.text("osm_id")}" to it.toMap() }
        }.toMap()

    /** Mappers name the file itself or its page on Commons. A photo from any other site isn't free to show. */
    private fun Map<String, String>.photoFile(): String? = listOfNotNull(this["wikimedia_commons"], this["image"])
        .firstNotNullOfOrNull { value ->
            val (address, name) = COMMONS_FILE.matchEntire(value)?.destructured ?: return@firstNotNullOfOrNull null
            val decoded = if (address.isEmpty()) name else runCatching { URLDecoder.decode(name.replace("+", "%2B"), Charsets.UTF_8.name()) }.getOrNull()
            decoded?.replace('_', ' ')?.trim()?.takeIf { it.isNotEmpty() && '|' !in it }
        }

    private fun Map<String, String>.toDetails(): Map<String, String> = buildMap {
        fun add(name: String, value: String?, maxLength: Int = 120) {
            if (value != null) put(name, value.take(maxLength))
        }
        val tags = this@toDetails
        add(PlaceFacts.KIND, tags["artwork_type"]?.replace('_', ' '))
        add("made by", tags["artist_name"])
        add("architect", tags["architect"])
        add("made or opened in", tags["start_date"])
        add(PlaceFacts.MATERIAL, tags["material"]?.replace('_', ' '))
        add(PlaceFacts.HEIGHT, tags["height"]?.takeIf { it.toDoubleOrNull() != null })
        add("words written on it", tags["inscription"], maxLength = 250)
        add("description", tags["description:${language().nominatim}"] ?: tags["description"], maxLength = 300)
    }

    private suspend fun articles(
        places: List<QuestPlace>,
        tags: Map<String, Map<String, String>>,
    ): Map<String, Article> = coroutineScope {
        places.mapNotNull { place -> tags[place.id]?.articleLink()?.let { place to it } }
            .groupBy { (_, link) -> link.wiki }
            .map { (wiki, links) -> async { orNothing { readArticles(wiki, links) }.orEmpty() } }
            .awaitAll()
            .fold(emptyMap()) { all, some -> all + some }
    }

    /** "uk:Соборна площа (Одеса)", or the same with the language in the name of the tag. */
    private fun Map<String, String>.articleLink(): ArticleLink? {
        val own = "wikipedia:${language().nominatim}"
        val value = this[own]?.let { "${language().nominatim}:$it" } ?: this["wikipedia"] ?: return null
        val wiki = value.substringBefore(':', missingDelimiterValue = "")
        val title = value.substringAfter(':').substringBefore('#').replace('_', ' ').trim()
        // The language becomes a part of the address, so nothing but a language may get there.
        return if (WIKI.matches(wiki) && title.isNotEmpty() && '|' !in title) ArticleLink(wiki, title) else null
    }

    private suspend fun readArticles(wiki: String, links: List<Pair<QuestPlace, ArticleLink>>): Map<String, Article> {
        val playerLanguage = language().nominatim
        val response = Json.parseToJsonElement(
            articles(
                wiki,
                listOf(
                    "action" to "query",
                    "format" to "json",
                    "formatversion" to "2",
                    "redirects" to "1",
                    "prop" to "extracts|coordinates|langlinks",
                    "exintro" to "1",
                    "explaintext" to "1",
                    "exlimit" to "20",
                    "lllang" to playerLanguage,
                    "lllimit" to "20",
                    "titles" to links.map { (_, link) -> link.title }.distinct().joinToString("|"),
                ),
            ),
        ) as JsonObject
        val pages = response.pagesByTitle(links.map { (_, link) -> link.title })
        return links.mapNotNull { (place, link) ->
            val page = pages[link.title] ?: return@mapNotNull null
            val title = page.text("title")
            if (!page.isAbout(place, title)) return@mapNotNull null
            val text = page.text("extract").oneLine().takeIf { it.length >= MIN_ARTICLE_LENGTH } ?: return@mapNotNull null
            val translated = page.objects("langlinks").firstOrNull { it.text("lang") == playerLanguage }?.text("title")
            place.id to Article(
                text = text.take(MAX_ARTICLE_LENGTH),
                url = if (translated.isNullOrBlank()) articleUrl(wiki, title) else articleUrl(playerLanguage, translated),
            )
        }.toMap()
    }

    /**
     * The Atlantes of Odesa link to an article about the hero Telamon, and a statue may link to the person. An
     * article about the place itself says where it is; for a square or a park the same name will do as well.
     */
    private fun JsonObject.isAbout(place: QuestPlace, title: String): Boolean {
        kmTo(place)?.let { return it <= MAX_ARTICLE_DISTANCE_KM }
        return place.category !in setOf(QuestPlace.ARTWORK_CATEGORY, "Monument") &&
            (place.name.stems() intersect title.stems()).isNotEmpty()
    }

    private fun String.stems(): Set<String> = lowercase(Locale.ROOT).split(NOT_LETTERS)
        .filter { it.length >= STEM_LENGTH && it.take(STEM_LENGTH) !in COMMON_STEMS }
        .map { it.take(STEM_LENGTH) }.toSet()

    private companion object {
        val NOTHING = PlaceFacts(emptyMap())

        /** Nominatim answers for up to fifty places at once. */
        const val MAX_LOOKUP = 50
        const val MAX_KEPT = 500
        const val RETRY_NANOS = 15 * 1_000_000_000L
        val OUTDOORS = setOf(
            QuestPlace.PARK_CATEGORY, QuestPlace.SQUARE_CATEGORY, QuestPlace.FOUNTAIN_CATEGORY,
            QuestPlace.ARTWORK_CATEGORY, QuestPlace.VIEWPOINT_CATEGORY,
        )
        val NO_ACCESS = setOf("private", "no")
        val GUESTS_ONLY = setOf("customers", "residents")
        val SOLEMN_MEMORIALS = setOf("war_memorial", "stolperstein", "ghost_bike", "cross", "vehicle_accident")
        val WIKIDATA_ITEM = Regex("Q[0-9]{1,12}")
        val COMMONS_FILE = Regex("(https?://commons\\.(?:m\\.)?wikimedia\\.org/wiki/|)File:([^?#]+)(?:[?#].*)?", RegexOption.IGNORE_CASE)
        const val MIN_ARTICLE_LENGTH = 40
        const val MAX_ARTICLE_LENGTH = 700
        const val STEM_LENGTH = 4
        val WIKI = Regex("[a-z]{2,3}(?:-[a-z]{2,8})?")
        val NOT_LETTERS = Regex("[^\\p{L}\\p{M}]+")

        /** "Square" and "park" in the languages around the players: every other article has them in its title. */
        val COMMON_STEMS = setOf("plac", "park", "skwe", "squa", "площ", "парк", "скве", "майд", "імен", "имен", "imie")
    }
}

/** What is known about a place is a bonus, so a lookup that fails is no reason to stop. */
internal suspend fun <T> orNothing(lookup: suspend () -> T): T? = try {
    lookup()
} catch (error: CancellationException) {
    throw error
} catch (error: Exception) {
    currentCoroutineContext().ensureActive()
    Log.w("AdventureGeneration", "Facts about the places were not looked up: ${error.javaClass.simpleName}")
    null
}

internal fun JsonObject.objects(key: String): List<JsonObject> = (this[key] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

internal fun JsonObject.text(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

/** The pages in an answer of Wikipedia and its sister projects, by the titles that were asked for. */
internal fun JsonObject.pagesByTitle(asked: List<String>): Map<String, JsonObject> {
    val query = this["query"] as? JsonObject ?: return emptyMap()
    val renamed = query.objects("normalized") + query.objects("redirects")
    val pages = query.objects("pages").associateBy { it.text("title") }
    return asked.mapNotNull { title ->
        val actual = renamed.fold(title) { name, step -> if (step.text("from") == name) step.text("to") else name }
        pages[actual]?.let { title to it }
    }.toMap()
}

/** How far from [place] a page says that its subject is; null when it doesn't tell. */
internal fun JsonObject.kmTo(place: QuestPlace): Double? {
    val at = objects("coordinates").firstOrNull()
    val latitude = (at?.get("lat") as? JsonPrimitive)?.doubleOrNull ?: return null
    val longitude = (at["lon"] as? JsonPrimitive)?.doubleOrNull ?: return null
    return distanceKm(latitude, longitude, place.latitude, place.longitude)
}

/** An article about a large park may name a spot at its other end. */
internal const val MAX_ARTICLE_DISTANCE_KM = 3.0

/** Without accents that Wikipedia puts over stressed letters, and in one line. */
internal fun String.oneLine(): String = replace("\u0301", "").replace(Regex("[\\s\\p{Cc}]+"), " ").trim()

private fun articleUrl(wiki: String, title: String): String =
    "https://$wiki.wikipedia.org/wiki/" + URLEncoder.encode(title.replace(' ', '_'), Charsets.UTF_8.name())

private suspend fun loadArticles(wiki: String, parameters: List<Pair<String, String>>): String =
    readHttps("https://$wiki.wikipedia.org/w/api.php", parameters, readTimeoutMillis = 3_000)
