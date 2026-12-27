package com.example.sidequest.data.places

import androidx.core.text.HtmlCompat
import com.example.sidequest.domain.adventure.PlacePhoto
import com.example.sidequest.domain.adventure.QuestPlace
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * Finds photos of the stops on Wikimedia Commons, so that the player recognises the place on arrival. In big cities
 * about one in three mapped places has one. All of them are free to show together with their author and licence.
 */
class PlacePhotoFinder internal constructor(
    private val ask: suspend (site: String, parameters: List<Pair<String, String>>) -> String,
) {
    constructor() : this(::askWikimedia)

    /** By the id of the place. A place without a photo that is surely its own is left out. */
    suspend fun find(stops: List<QuestPlace>, facts: Map<String, PlaceFacts>): Map<String, PlacePhoto> = orNothing {
        val places = stops.distinctBy { it.id }
        val files = places.mapNotNull { place -> facts[place.id]?.photoFile?.let { place.id to it } }.toMap() +
            filesOfItems(places.filter { facts[it.id]?.photoFile == null }, facts)
        if (files.isEmpty()) return@orNothing emptyMap()
        val photos = photos(files.values.distinct())
        files.mapNotNull { (id, file) -> photos[file]?.let { id to it } }.toMap()
    }.orEmpty()

    /** The main picture of the Wikidata item, unless the item lies elsewhere: a statue may point to the hero it shows. */
    private suspend fun filesOfItems(places: List<QuestPlace>, facts: Map<String, PlaceFacts>): Map<String, String> {
        val items = places.mapNotNull { place -> facts[place.id]?.wikidataItem?.let { place to it } }
        if (items.isEmpty()) return emptyMap()
        val titles = items.map { (_, item) -> item }.distinct()
        val pages = query("www.wikidata.org", titles, "prop" to "pageimages|coordinates", "piprop" to "name").pagesByTitle(titles)
        return items.mapNotNull { (place, item) ->
            val page = pages[item] ?: return@mapNotNull null
            val file = page.text("pageimage").replace('_', ' ')
            val near = page.kmTo(place)?.let { it <= MAX_ARTICLE_DISTANCE_KM } ?: false
            if (near && file.isNotEmpty()) place.id to file else null
        }.toMap()
    }

    private suspend fun photos(files: List<String>): Map<String, PlacePhoto> {
        val titles = files.map { "File:$it" }
        val pages = query(
            "commons.wikimedia.org",
            titles,
            "prop" to "imageinfo",
            "iiprop" to "url|mime|extmetadata",
            "iiurlwidth" to PHOTO_WIDTH,
            "iiextmetadatafilter" to "Artist|Attribution|LicenseShortName",
        ).pagesByTitle(titles)
        return files.mapNotNull { file ->
            pages["File:$file"]?.objects("imageinfo")?.firstOrNull()?.toPhoto()?.let { file to it }
        }.toMap()
    }

    private fun JsonObject.toPhoto(): PlacePhoto? {
        if (text("mime") !in PHOTO_TYPES) return null
        val about = this["extmetadata"] as? JsonObject ?: return null
        fun value(name: String): String = (about[name] as? JsonObject)?.text("value").orEmpty()
        val licence = value("LicenseShortName").oneLine()
        val author = value("Attribution").ifBlank { value("Artist") }.withoutHtml()
        val credit = when {
            NAMED_LICENCE.containsMatchIn(licence) && author.isNotEmpty() -> "$author, $licence"
            FREE_OF_CONDITIONS.containsMatchIn(licence) -> listOf(author, licence).filter { it.isNotEmpty() }.joinToString()
            else -> return null
        }
        return PlacePhoto.of(url = text("thumburl").substringBefore('?'), page = text("descriptionurl"), credit = credit)
    }

    private fun String.withoutHtml(): String {
        val plain = HtmlCompat.fromHtml(this, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().replace('\uFFFC', ' ').oneLine()
            .let { ASSUMED_AUTHOR.find(it)?.groupValues?.get(1) ?: it }
        return if (plain.length > MAX_AUTHOR_LENGTH) plain.take(MAX_AUTHOR_LENGTH - 1).trimEnd() + "…" else plain
    }

    private suspend fun query(site: String, titles: List<String>, vararg parameters: Pair<String, String>): JsonObject =
        Json.parseToJsonElement(
            ask(
                site,
                listOf("action" to "query", "format" to "json", "formatversion" to "2", "titles" to titles.joinToString("|")) +
                    parameters,
            ),
        ) as JsonObject

    private companion object {
        /** One of the widths that Wikimedia keeps ready: sharp on a phone and about 200 KB. */
        const val PHOTO_WIDTH = "960"
        const val MAX_AUTHOR_LENGTH = 80

        /** What Commons writes for its oldest files, where only the uploader is known. */
        val ASSUMED_AUTHOR = Regex("^No machine-readable author provided\\. (.+?) assumed\\b")
        val PHOTO_TYPES = setOf("image/jpeg", "image/png", "image/webp")

        /** Licences that ask to name the author and themselves. */
        val NAMED_LICENCE = Regex("^(?:CC BY(?:-SA)? [0-9]|FAL\\b)")
        val FREE_OF_CONDITIONS = Regex("^(?:CC0|Public domain)", RegexOption.IGNORE_CASE)
    }
}

private suspend fun askWikimedia(site: String, parameters: List<Pair<String, String>>): String =
    readHttps("https://$site/w/api.php", parameters, readTimeoutMillis = 4_000)
