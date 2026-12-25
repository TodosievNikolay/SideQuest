package com.example.sidequest.data.places

import android.util.Log
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.distanceKm
import com.example.sidequest.domain.adventure.isSettlementArea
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
data class PlaceFacts(val details: Map<String, String>, val articleUrl: String? = null) {
    /** That a sculpture is of bronze helps the story, but alone it isn't worth telling the player. */
    val worthTelling: Boolean get() = details.keys.any { it !in setOf(KIND, MATERIAL, HEIGHT) }

    companion object {
        const val KIND = "kind"
        const val MATERIAL = "material"
        const val HEIGHT = "height in metres"
        const val ARTICLE = "from its Wikipedia article"
    }
}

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

    /** By the id of the place. Places nothing is known about are left out. */
    suspend fun find(stops: List<QuestPlace>): Map<String, PlaceFacts> {
        val places = stops.filterNot { it.isSettlementArea }.distinctBy { it.id }
        if (places.isEmpty()) return emptyMap()
        val tags = orNothing { tagsById(mapDetails(places)) }.orEmpty()
        val articles = articles(places, tags)
        return places.mapNotNull { place ->
            val article = articles[place.id]
            val details = tags[place.id].orEmpty().toDetails() +
                listOfNotNull(article?.let { PlaceFacts.ARTICLE to it.text })
            details.takeIf { it.isNotEmpty() }?.let { place.id to PlaceFacts(it, article?.url) }
        }.toMap()
    }

    private suspend fun <T> orNothing(lookup: suspend () -> T): T? = try {
        lookup()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        currentCoroutineContext().ensureActive()
        Log.w("AdventureGeneration", "Facts about the places were not looked up: ${error.javaClass.simpleName}")
        null
    }

    private fun tagsById(json: String): Map<String, Map<String, String>> =
        (Json.parseToJsonElement(json) as JsonArray).filterIsInstance<JsonObject>().mapNotNull { item ->
            val tags = (item["extratags"] as? JsonObject)?.mapNotNull { (key, value) ->
                (value as? JsonPrimitive)?.contentOrNull?.oneLine()?.takeIf(String::isNotEmpty)?.let { key to it }
            }
            tags?.let { "${item.text("osm_type")}:${item.text("osm_id")}" to it.toMap() }
        }.toMap()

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
        val query = response["query"] as? JsonObject ?: return emptyMap()
        val renamed = query.objects("normalized") + query.objects("redirects")
        val pages = query.objects("pages").associateBy { it.text("title") }
        return links.mapNotNull { (place, link) ->
            val title = renamed.fold(link.title) { name, step -> if (step.text("from") == name) step.text("to") else name }
            val page = pages[title]?.takeIf { it.isAbout(place, title) } ?: return@mapNotNull null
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
        val at = objects("coordinates").firstOrNull()
        val latitude = (at?.get("lat") as? JsonPrimitive)?.doubleOrNull
        val longitude = (at?.get("lon") as? JsonPrimitive)?.doubleOrNull
        if (latitude != null && longitude != null) {
            return distanceKm(latitude, longitude, place.latitude, place.longitude) <= MAX_ARTICLE_DISTANCE_KM
        }
        return place.category !in setOf(QuestPlace.ARTWORK_CATEGORY, "Monument") &&
            (place.name.stems() intersect title.stems()).isNotEmpty()
    }

    private fun String.stems(): Set<String> = lowercase(Locale.ROOT).split(NOT_LETTERS)
        .filter { it.length >= STEM_LENGTH && it.take(STEM_LENGTH) !in COMMON_STEMS }
        .map { it.take(STEM_LENGTH) }.toSet()

    private fun JsonObject.objects(key: String): List<JsonObject> =
        (this[key] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

    private fun JsonObject.text(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private companion object {
        const val MAX_ARTICLE_DISTANCE_KM = 3.0
        const val MIN_ARTICLE_LENGTH = 40
        const val MAX_ARTICLE_LENGTH = 700
        const val STEM_LENGTH = 4
        val WIKI = Regex("[a-z]{2,3}(?:-[a-z]{2,8})?")
        val NOT_LETTERS = Regex("[^\\p{L}\\p{M}]+")

        /** "Square" and "park" in the languages around the players: every other article has them in its title. */
        val COMMON_STEMS = setOf("plac", "park", "skwe", "squa", "площ", "парк", "скве", "майд", "імен", "имен", "imie")
    }
}

/** Without accents that Wikipedia puts over stressed letters, and in one line. */
private fun String.oneLine(): String = replace("\u0301", "").replace(Regex("[\\s\\p{Cc}]+"), " ").trim()

private fun articleUrl(wiki: String, title: String): String =
    "https://$wiki.wikipedia.org/wiki/" + URLEncoder.encode(title.replace(' ', '_'), Charsets.UTF_8.name())

private suspend fun loadArticles(wiki: String, parameters: List<Pair<String, String>>): String =
    readHttps("https://$wiki.wikipedia.org/w/api.php", parameters, readTimeoutMillis = 3_000)
