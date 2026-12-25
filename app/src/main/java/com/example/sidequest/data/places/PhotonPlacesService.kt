package com.example.sidequest.data.places

import com.example.sidequest.BuildConfig
import com.example.sidequest.domain.adventure.InterestKind
import com.example.sidequest.domain.adventure.QuestCity
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.distanceKm
import com.example.sidequest.domain.adventure.isCyrillic
import com.example.sidequest.domain.adventure.isForDaylightOnly
import com.example.sidequest.domain.adventure.isOrdinaryStop
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import kotlin.math.cos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

enum class PlaceLookupError { NOT_FOUND, NETWORK, UNAVAILABLE }

class PlaceLookupException(val reason: PlaceLookupError, cause: Throwable? = null) :
    Exception("Place lookup failed: ${reason.name}", cause)

data class CitySearchResult(val cities: List<QuestCity>, val isPartial: Boolean)

private enum class PlaceSource(val endpoint: String, val testPrefix: String, val readTimeoutMillis: Int) {
    PHOTON("https://photon.komoot.io", "", 5_000),
    NOMINATIM("https://nominatim.openstreetmap.org", "nominatim/", 8_000),
}

/** What to look for around a city, in the words of each source. Photon answers for a whole group at once. */
private enum class PlaceGroup(val photonTags: List<String>, val nominatimAmenities: List<String>) {
    /** Most mapped fountains have no name, so they aren't worth a separate request to Nominatim. */
    WALKS(listOf("leisure:park", "place:square", "amenity:fountain"), listOf("park", "square")),

    /** Searched apart from the first group: some old towns have dozens of sculptures that would crowd out the parks. */
    SIGHTS(
        listOf("tourism:artwork", "tourism:viewpoint", "historic:castle", "historic:city_gate"),
        listOf("artwork", "viewpoint", "castle"),
    ),
}

private val PLACE_CATEGORIES =
    InterestKind.entries.flatMap { kind -> kind.osmTags.map { it to kind.category } }.toMap()

private val NUDIST_BEACH = Regex("nud[iy]s|natur[iy]s|нуди[сз]|натури[сз]|\\bfkk\\b", RegexOption.IGNORE_CASE)

/**
 * The kind of place, or null for one that is no use as a stop. A sight with a house number belongs to a building:
 * such sculptures are often indoors and such viewpoints on a roof with an entrance fee, so they are left out.
 */
private fun placeCategory(key: String, value: String, name: String, houseNumber: String): String? =
    when (val category = PLACE_CATEGORIES["$key:$value"]) {
        QuestPlace.ARTWORK_CATEGORY -> category.takeUnless { houseNumber.isNotBlank() || isSolemnName(name) }
        QuestPlace.VIEWPOINT_CATEGORY -> category.takeUnless { houseNumber.isNotBlank() }
        InterestKind.MONUMENT.category -> category.takeUnless { isSolemnName(name) }
        // "Quay 21" and "10-11" are berths, not places to walk to.
        InterestKind.PIER.category -> category.takeUnless { name.any(Char::isDigit) }
        InterestKind.BEACH.category -> category.takeUnless { NUDIST_BEACH.containsMatchIn(name) }
        QuestPlace.PARK_CATEGORY, InterestKind.GARDEN.category ->
            category.takeUnless { isPlaceOfMourning(name) || isInstitution(name) }
        else -> category.takeUnless { isPlaceOfMourning(name) }
    }

/**
 * Looks up settlements and nearby parks, squares and sights in OpenStreetMap data.
 *
 * Photon tolerates typos but barely knows Russian names; Nominatim knows names in every language but needs
 * exact spelling. Each search starts with the source that suits it and asks the other one when the first
 * fails or finds nothing. A source that failed is asked last for [COOLDOWN_NANOS] so later searches stay fast.
 */
class PhotonPlacesService internal constructor(
    private val language: () -> MapLanguage = { MapLanguage.ENGLISH },
    private val responseLoader: (suspend (String, List<Pair<String, String>>) -> String)?,
) {
    constructor() : this({ MapLanguage.current() }, null)

    private val cityCache = LinkedHashMap<String, List<QuestCity>>()
    private val placeCache = LinkedHashMap<String, List<QuestPlace>>()
    private val failedAtNanos = mutableMapOf<PlaceSource, Long>()

    suspend fun searchCities(query: String): List<QuestCity> = searchCityResults(query).cities

    suspend fun searchCityResults(query: String): CitySearchResult {
        val trimmed = query.trim()
        if (trimmed.length !in 1..100) throw PlaceLookupException(PlaceLookupError.NOT_FOUND)
        val language = language()
        val key = "$language:${trimmed.lowercase(Locale.ROOT)}"
        return requestMutex.withLock {
            cityCache[key]?.let { return@withLock CitySearchResult(it, isPartial = false) }
            val result = firstFound(
                if (trimmed.isCyrillic() || language == MapLanguage.RUSSIAN) PlaceSource.NOMINATIM else PlaceSource.PHOTON,
            ) { source ->
                when (source) {
                    PlaceSource.PHOTON -> searchPhotonCities(trimmed, language)
                    PlaceSource.NOMINATIM -> CitySearchResult(searchNominatimCities(trimmed, language), isPartial = false)
                }.takeIf { it.cities.isNotEmpty() }
            }
            val named = result.copy(cities = result.cities.withDistrictsForNamesakes())
            // A retry must be able to recover the group that failed instead of reusing an incomplete cache entry.
            if (!named.isPartial) cacheCities(key, named.cities)
            named
        }
    }

    /** Asks both sources in turn, [preferred] first, until one finds something. */
    private suspend fun <T : Any> firstFound(preferred: PlaceSource, lookup: suspend (PlaceSource) -> T?): T {
        var failure: PlaceLookupException? = null
        var nominatimFoundNothing = false
        for (source in PlaceSource.entries.sortedWith(compareBy({ coolingDown(it) }, { it != preferred }))) {
            try {
                lookup(source)?.let { return it }
                if (source == PlaceSource.NOMINATIM) nominatimFoundNothing = true
            } catch (error: PlaceLookupException) {
                currentCoroutineContext().ensureActive()
                failedAtNanos[source] = System.nanoTime()
                if (failure == null) failure = error
            }
        }
        // Nominatim searches the complete map, so its empty answer counts even when Photon failed.
        throw failure?.takeUnless { nominatimFoundNothing } ?: PlaceLookupException(PlaceLookupError.NOT_FOUND)
    }

    /** The mapped settlement at or nearest to a position, for "Use my location". */
    suspend fun settlementAt(latitude: Double, longitude: Double): QuestCity = requestMutex.withLock {
        val language = language()
        firstFound(if (language == MapLanguage.RUSSIAN) PlaceSource.NOMINATIM else PlaceSource.PHOTON) { source ->
            when (source) {
                PlaceSource.PHOTON -> photonSettlementAt(latitude, longitude, language)
                PlaceSource.NOMINATIM -> nominatimSettlementAt(latitude, longitude, language)
            }
        }
    }

    private suspend fun photonSettlementAt(latitude: Double, longitude: Double, language: MapLanguage): QuestCity? =
        PhotonResponseParser.cities(
            load(
                PlaceSource.PHOTON,
                "reverse/",
                listOf(
                    "lat" to latitude.toString(),
                    "lon" to longitude.toString(),
                    "radius" to "20",
                    "limit" to "5",
                    "lang" to language.photon(countryCode = ""),
                ) + SETTLEMENT_TAGS.map { "osm_tag" to it },
            ),
        ).firstOrNull()

    private suspend fun nominatimSettlementAt(latitude: Double, longitude: Double, language: MapLanguage): QuestCity? {
        val reverse = NominatimResponseParser.reverse(
            load(
                PlaceSource.NOMINATIM,
                "reverse",
                listOf(
                    "lat" to latitude.toString(),
                    "lon" to longitude.toString(),
                    "zoom" to "10",
                    "format" to "jsonv2",
                    "addressdetails" to "1",
                    "accept-language" to language.nominatim,
                ),
            ),
        ) ?: return null
        return reverse.city ?: reverse.settlementQuery?.let { query ->
            searchNominatimCities(query, language)
                .minByOrNull { distanceKm(latitude, longitude, it.latitude, it.longitude) }
        }
    }

    private suspend fun searchNominatimCities(query: String, language: MapLanguage): List<QuestCity> =
        NominatimResponseParser.cities(
            load(
                PlaceSource.NOMINATIM,
                "search",
                listOf(
                    "q" to query,
                    "format" to "jsonv2",
                    "limit" to "10",
                    "addressdetails" to "1",
                    "accept-language" to language.nominatim,
                    "featureType" to "settlement",
                ),
            ),
        ).withoutTwins()

    private suspend fun searchPhotonCities(trimmed: String, language: MapLanguage): CitySearchResult {
        var lookupFailure: PlaceLookupException? = null
        suspend fun matches(vararg tags: String): List<QuestCity> = try {
            PhotonResponseParser.cities(
                load(
                    PlaceSource.PHOTON,
                    "api/",
                    listOf("q" to trimmed, "limit" to "5", "lang" to language.photon(countryCode = "")) +
                        tags.map { "osm_tag" to it },
                ),
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: PlaceLookupException) {
            currentCoroutineContext().ensureActive()
            if (lookupFailure == null) lookupFailure = error
            emptyList()
        }
        val cityMatches = matches("place:city")
        // A timeout means Photon is overloaded: waiting out a second request only delays the fallback.
        lookupFailure?.takeIf { it.cause is SocketTimeoutException }?.let { throw it }
        val settlementMatches = matches("place:town", "place:village", "place:hamlet", "place:municipality")
        // Both groups stay visible: fuzzy cities must not hide a matching village,
        // and numerous namesakes must not hide a major city with an alternate spelling.
        val cities = buildList {
            repeat(5) { index ->
                cityMatches.getOrNull(index)?.let(::add)
                settlementMatches.getOrNull(index)?.let(::add)
            }
        }.distinctBy(QuestCity::id).withoutTwins()
        if (cities.isEmpty()) lookupFailure?.let { throw it }
        return CitySearchResult(cities, isPartial = lookupFailure != null)
    }

    private fun cacheCities(key: String, cities: List<QuestCity>) {
        if (cityCache.size >= CACHE_SIZE) cityCache.remove(cityCache.keys.first())
        cityCache[key] = cities
    }

    private fun coolingDown(source: PlaceSource): Boolean {
        val failedAt = failedAtNanos[source] ?: return false
        return System.nanoTime() - failedAt < COOLDOWN_NANOS
    }

    /**
     * The stops for three chapters. With [wanted], places for the player's interests with the best match first, the
     * walk goes to them, even to the other end of the city, and ordinary stops only fill the gaps.
     */
    suspend fun chapterPlaces(
        city: QuestCity,
        durationMinutes: Int,
        dark: Boolean = false,
        earlierStops: List<QuestPlace> = emptyList(),
        wanted: List<QuestPlace> = emptyList(),
    ): List<QuestPlace> {
        val area = interestArea(
            city, wanted.filterNot { dark && it.isForDaylightOnly }, durationMinutes, earlierStops,
        )
        val center = area.firstOrNull()?.takeIf { city.kmTo(it) > searchRadiusKm(durationMinutes) }
            ?.asCenter(city.country, city.countryCode) ?: city
        val nearby = try {
            nearbyStops(center, durationMinutes)
        } catch (error: PlaceLookupException) {
            currentCoroutineContext().ensureActive()
            if (area.isEmpty()) throw error
            emptyList()
        }.ifEmpty {
            // A real place for the player's interests is better than the middle of the map.
            if (area.isEmpty()) listOf(city.asArea()) else emptyList()
        }
        // Vary the stops on repeat visits, but order them before the story is written.
        return withContext(Dispatchers.Default) {
            chapterOrder(
                city,
                pickStops(center, nearby, durationMinutes, dark = dark, earlierStops = earlierStops, wanted = area),
            )
        }
    }

    private suspend fun nearbyStops(center: QuestCity, durationMinutes: Int): List<QuestPlace> {
        val radiusKm = searchRadiusKm(durationMinutes)
        val language = language()
        val key = "$language:${center.id}:${center.latitude}:${center.longitude}:$radiusKm"
        return requestMutex.withLock {
            placeCache[key]?.let { return@withLock it }
            val result = stopsNearby(
                center, radiusKm, language.photon(center.countryCode), language.nominatimPlaces(center.countryCode),
            )
            if (!result.isPartial) cachePlaces(key, result.places)
            result.places
        }
    }

    /**
     * Places in and around the city for the player's interests: first those with one of the [words] in the name,
     * then the ones of these [kinds], nearest first. They are searched much farther than ordinary stops, because the
     * sea is rarely in the middle of a city. What was found before Photon failed is returned; if that is nothing,
     * Nominatim is asked, and if that fails too, the failure is thrown.
     */
    suspend fun interestPlaces(
        city: QuestCity,
        kinds: List<InterestKind>,
        words: List<String> = emptyList(),
        radiusKm: Double = INTEREST_RADIUS_KM,
    ): List<QuestPlace> {
        val language = language()
        val photonLanguage = language.photon(city.countryCode)
        var failure: PlaceLookupException? = null
        suspend fun cached(what: String, search: suspend () -> List<QuestPlace>): List<QuestPlace> {
            val key = "$language:${city.id}:${city.latitude}:${city.longitude}:$radiusKm:$what"
            placeCache[key]?.let { return it }
            // One failure is enough: the player would wait for every other search to fail as well.
            if (coolingDown(PlaceSource.PHOTON)) {
                failure = failure ?: PlaceLookupException(PlaceLookupError.UNAVAILABLE)
                return emptyList()
            }
            return try {
                search().also { cachePlaces(key, it) }
            } catch (error: PlaceLookupException) {
                currentCoroutineContext().ensureActive()
                failedAtNanos[PlaceSource.PHOTON] = System.nanoTime()
                failure = error
                emptyList()
            }
        }
        val (crowded, others) = kinds.distinct().partition { it.crowded }
        val groups = (listOf(others) + crowded.take(MAX_CROWDED_KINDS).map { listOf(it) }).filter { it.isNotEmpty() }
        return requestMutex.withLock {
            val named = words.take(MAX_INTEREST_WORDS).flatMap { word ->
                cached("word $word") { photonPlacesNamed(word, city, radiusKm, photonLanguage) }
            }
            val ofKind = groups.flatMap { group ->
                val tags = group.flatMap { it.osmTags }
                cached(tags.joinToString()) {
                    photonPlaces(tags, city, radiusKm, photonLanguage, limit = MAX_PHOTON_PLACES)
                }
            }
            val found = (named.sortedBy(city::kmTo) + ofKind.sortedBy(city::kmTo)).distinctBy { it.id }
            if (found.isNotEmpty() || failure == null) return found

            // Nominatim answers for one word or one kind at a time, so it is asked only for the best of them.
            val nominatimLanguage = language.nominatimPlaces(city.countryCode)
            val queries = words.take(1) +
                kinds.take(MAX_FALLBACK_KINDS).map { "[${it.osmTags.first().replace(':', '=')}]" }
            val fallback = mutableListOf<QuestPlace>()
            try {
                queries.forEach { query ->
                    val key = "$nominatimLanguage:${city.id}:${city.latitude}:${city.longitude}:$radiusKm:$query"
                    fallback += placeCache[key] ?: nominatimPlaces(
                        "q" to query, city, radiusKm, nominatimLanguage, limit = MAX_NOMINATIM_PLACES,
                    ).nearestTo(city, MAX_NOMINATIM_PLACES).also { cachePlaces(key, it) }
                }
            } catch (error: PlaceLookupException) {
                currentCoroutineContext().ensureActive()
                if (fallback.isEmpty()) throw error
            }
            fallback.distinctBy { it.id }
        }
    }

    private suspend fun photonPlacesNamed(
        word: String,
        city: QuestCity,
        radiusKm: Double,
        photonLanguage: String,
    ): List<QuestPlace> {
        val latitudeDelta = radiusKm / KM_PER_DEGREE
        val longitudeDelta = latitudeDelta / cos(Math.toRadians(city.latitude)).coerceAtLeast(0.01)
        val response = load(
            PlaceSource.PHOTON,
            "api/",
            listOf(
                "q" to word,
                "lat" to city.latitude.toString(),
                "lon" to city.longitude.toString(),
                "bbox" to listOf(
                    city.longitude - longitudeDelta, city.latitude - latitudeDelta,
                    city.longitude + longitudeDelta, city.latitude + latitudeDelta,
                ).joinToString(","),
                "limit" to MAX_PHOTON_PLACES.toString(),
                "lang" to photonLanguage,
            ) + InterestKind.entries.flatMap { it.osmTags }.map { it.substringBefore(':') }.distinct()
                // Every street is a "place" on this map, and most shops only borrow the word.
                .filterNot { it == "place" || it == "shop" }.map { "osm_tag" to it },
        )
        return PhotonResponseParser.places(response, city, radiusKm, MAX_PHOTON_PLACES)
    }

    private fun cachePlaces(key: String, places: List<QuestPlace>) {
        if (placeCache.size >= CACHE_SIZE) placeCache.remove(placeCache.keys.first())
        placeCache[key] = places
    }

    private fun QuestCity.asArea() = QuestPlace(
        id = id,
        name = name,
        category = QuestPlace.SETTLEMENT_AREA_CATEGORY,
        latitude = latitude,
        longitude = longitude,
        sourceUrl = sourceUrl,
    )

    private fun QuestPlace.asCenter(country: String = "", countryCode: String = "") = QuestCity(
        id = id,
        name = name,
        region = "",
        country = country,
        latitude = latitude,
        longitude = longitude,
        sourceUrl = sourceUrl,
        countryCode = countryCode,
    )

    /**
     * Another stop near [unreachable], preferably on the way to [next]; null when none is mapped that is
     * neither [inAdventure] already nor turned down before.
     */
    suspend fun replacementPlace(
        unreachable: QuestPlace,
        next: QuestPlace?,
        durationMinutes: Int,
        inAdventure: Collection<QuestPlace>,
        rejectedIds: Set<String>,
        dark: Boolean = false,
    ): QuestPlace? {
        val radiusKm = searchRadiusKm(durationMinutes).coerceAtLeast(MIN_REPLACEMENT_RADIUS_KM)
        val center = unreachable.asCenter()
        val language = language()
        val sameKind = InterestKind.of(unreachable)?.takeUnless { unreachable.isOrdinaryStop }?.osmTags.orEmpty()
        val nearby = requestMutex.withLock {
            stopsNearby(
                center, radiusKm, language.photonLike(unreachable.name), language.nominatimLike(unreachable.name),
                extraTags = sameKind,
            )
        }
        val replacement = pickReplacement(unreachable, next, nearby.places, inAdventure, rejectedIds, dark)
        // "Nothing else nearby" has to come from a complete answer; otherwise it's worth trying again.
        if (replacement == null && nearby.isPartial) throw PlaceLookupException(PlaceLookupError.UNAVAILABLE)
        return replacement
    }

    private fun searchRadiusKm(durationMinutes: Int): Double = when {
        durationMinutes <= 30 -> 0.5
        durationMinutes <= 60 -> 1.0
        durationMinutes <= 90 -> 1.5
        else -> 2.0
    }

    private data class NearbyPlaces(val places: List<QuestPlace>, val isPartial: Boolean = false)

    /** Sights are a bonus: a failed search for them never spoils an answer that already has parks and squares. */
    private suspend fun stopsNearby(
        city: QuestCity,
        radiusKm: Double,
        photonLanguage: String,
        nominatimLanguage: String,
        extraTags: List<String> = emptyList(),
    ): NearbyPlaces {
        var photonFailure: PlaceLookupException? = null
        suspend fun photonPlaces(tags: List<String>): List<QuestPlace>? {
            if (coolingDown(PlaceSource.PHOTON)) return null
            return try {
                photonPlaces(tags, city, radiusKm, photonLanguage)
            } catch (error: CancellationException) {
                throw error
            } catch (error: PlaceLookupException) {
                currentCoroutineContext().ensureActive()
                failedAtNanos[PlaceSource.PHOTON] = System.nanoTime()
                photonFailure = error
                null
            }
        }

        val walks = photonPlaces(PlaceGroup.WALKS.photonTags)?.let { NearbyPlaces(it) }
            ?: nominatimPlacesNearby(PlaceGroup.WALKS, city, radiusKm, nominatimLanguage, photonFailure)
        val sights = photonPlaces(PlaceGroup.SIGHTS.photonTags)?.let { NearbyPlaces(it) }
            // Nominatim takes a second for each kind, which is worth it only when there is nowhere to go yet.
            ?: if (walks.isPartial || walks.places.size >= 2) {
                NearbyPlaces(emptyList())
            } else {
                try {
                    nominatimPlacesNearby(PlaceGroup.SIGHTS, city, radiusKm, nominatimLanguage, photonFailure)
                } catch (_: PlaceLookupException) {
                    currentCoroutineContext().ensureActive()
                    NearbyPlaces(emptyList(), isPartial = true)
                }
            }
        val extra = if (extraTags.isEmpty()) emptyList() else photonPlaces(extraTags).orEmpty()
        return NearbyPlaces(
            places = (extra + walks.places + sights.places).distinctBy { it.name.lowercase(Locale.ROOT) },
            isPartial = walks.isPartial || sights.isPartial,
        )
    }

    private suspend fun photonPlaces(
        tags: List<String>,
        center: QuestCity,
        radiusKm: Double,
        photonLanguage: String,
        limit: Int = MAX_NEARBY_PLACES,
    ): List<QuestPlace> {
        val response = load(
            PlaceSource.PHOTON,
            "reverse/",
            listOf(
                "lat" to center.latitude.toString(),
                "lon" to center.longitude.toString(),
                "radius" to radiusKm.toString(),
                "limit" to MAX_PHOTON_PLACES.toString(),
                "lang" to photonLanguage,
            ) + tags.map { "osm_tag" to it },
        )
        return PhotonResponseParser.places(response, center, radiusKm, limit)
            .filter { place -> InterestKind.of(place)?.osmTags.orEmpty().any { it in tags } }
    }

    private suspend fun nominatimPlaces(
        query: Pair<String, String>,
        center: QuestCity,
        radiusKm: Double,
        nominatimLanguage: String,
        limit: Int,
    ): List<QuestPlace> {
        val latitudeDelta = radiusKm / KM_PER_DEGREE
        val longitudeDelta = radiusKm / (KM_PER_DEGREE * cos(Math.toRadians(center.latitude)).coerceAtLeast(0.01))
        val viewBox = listOf(
            center.longitude - longitudeDelta,
            center.latitude + latitudeDelta,
            center.longitude + longitudeDelta,
            center.latitude - latitudeDelta,
        ).joinToString(",")
        val response = load(
            PlaceSource.NOMINATIM,
            "search",
            listOf(
                query,
                "viewbox" to viewBox,
                "bounded" to "1",
                "format" to "jsonv2",
                "limit" to limit.toString(),
                "addressdetails" to "1",
                "accept-language" to nominatimLanguage,
            ),
        )
        return NominatimResponseParser.places(response, center, radiusKm)
    }

    private suspend fun nominatimPlacesNearby(
        group: PlaceGroup,
        city: QuestCity,
        radiusKm: Double,
        nominatimLanguage: String,
        photonFailure: PlaceLookupException?,
    ): NearbyPlaces {
        var fallbackFailure: PlaceLookupException? = null
        val places = group.nominatimAmenities.flatMap { amenity ->
            try {
                nominatimPlaces("amenity" to amenity, city, radiusKm, nominatimLanguage, limit = 20)
                    .filter { it.isOrdinaryStop }
            } catch (error: PlaceLookupException) {
                currentCoroutineContext().ensureActive()
                if (fallbackFailure == null) fallbackFailure = error
                emptyList()
            }
        }.nearestTo(city)
        // Only a fully successful empty lookup counts as "nothing here".
        if (places.isEmpty()) {
            fallbackFailure?.let { throw photonFailure ?: it }
        }
        return NearbyPlaces(places, isPartial = fallbackFailure != null)
    }

    private suspend fun load(
        source: PlaceSource,
        path: String,
        parameters: List<Pair<String, String>>,
    ): String {
        responseLoader?.let { return it(source.testPrefix + path, parameters) }
        // Nominatim's rules allow one request a second, and Photon refuses about the seventh quick one in a row.
        val waitMillis = 1_000L - (System.nanoTime() - lastRequestNanos) / 1_000_000L
        if (waitMillis > 0) delay(waitMillis)
        lastRequestNanos = System.nanoTime()
        return try {
            withContext(Dispatchers.IO) {
                val query = parameters.joinToString("&") { (key, value) ->
                    "$key=${URLEncoder.encode(value, Charsets.UTF_8.name())}"
                }
                val connection = URL("${source.endpoint}/$path?$query").openConnection() as HttpsURLConnection
                try {
                    connection.connectTimeout = 5_000
                    connection.readTimeout = source.readTimeoutMillis
                    connection.instanceFollowRedirects = false
                    connection.setRequestProperty("Accept", "application/json")
                    connection.setRequestProperty("User-Agent", "SideQuest/${BuildConfig.VERSION_NAME} (https://github.com/TodosievNikolay/SideQuest)")
                    if (connection.responseCode != HttpsURLConnection.HTTP_OK ||
                        connection.contentLengthLong > MAX_RESPONSE_BYTES
                    ) {
                        throw PlaceLookupException(PlaceLookupError.UNAVAILABLE)
                    }
                    val coroutineContext = currentCoroutineContext()
                    connection.inputStream.use { input ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(8_192)
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count == -1) break
                            if (output.size() + count > MAX_RESPONSE_BYTES) {
                                throw PlaceLookupException(PlaceLookupError.UNAVAILABLE)
                            }
                            output.write(buffer, 0, count)
                        }
                        coroutineContext.ensureActive()
                        output.toString(Charsets.UTF_8.name())
                    }
                } finally {
                    connection.disconnect()
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: IOException) {
            currentCoroutineContext().ensureActive()
            throw PlaceLookupException(PlaceLookupError.NETWORK, error)
        }
    }

    companion object {
        private const val MAX_RESPONSE_BYTES = 1_048_576
        private val SETTLEMENT_TAGS =
            listOf("place:city", "place:town", "place:village", "place:hamlet", "place:municipality")
        private const val COOLDOWN_NANOS = 3 * 60 * 1_000_000_000L
        private const val KM_PER_DEGREE = 111.32
        private const val CACHE_SIZE = 24
        private const val MIN_REPLACEMENT_RADIUS_KM = 1.0

        /** Far enough for the beaches of Gdańsk or Odesa, and still a trip by public transport. */
        internal const val INTEREST_RADIUS_KM = 12.0

        /** From Los Angeles to Santa Monica, or from Rome to Ostia. Only for what isn't found any closer. */
        internal const val FAR_INTEREST_RADIUS_KM = 25.0
        private const val MAX_CROWDED_KINDS = 3
        private const val MAX_INTEREST_WORDS = 2
        private const val MAX_PHOTON_PLACES = 50
        private const val MAX_FALLBACK_KINDS = 4
        private const val MAX_NOMINATIM_PLACES = 40
        private val requestMutex = Mutex()
        private var lastRequestNanos = 0L
    }
}

internal object PhotonResponseParser {
    fun cities(json: String): List<QuestCity> = features(json).mapNotNull { feature ->
        val properties = feature["properties"] as? JsonObject ?: return@mapNotNull null
        if (properties.text("osm_key") != "place" ||
            properties.text("osm_value") !in setOf("city", "town", "village", "hamlet", "municipality")
        ) {
            return@mapNotNull null
        }
        val coordinates = feature.coordinates() ?: return@mapNotNull null
        val source = properties.source() ?: return@mapNotNull null
        val name = properties.text("name").takeIf(String::isNotBlank) ?: return@mapNotNull null
        val country = properties.text("country")
        QuestCity(
            id = source.first,
            name = name,
            region = properties.text("state").ifBlank { properties.text("county") },
            country = country,
            latitude = coordinates.first,
            longitude = coordinates.second,
            sourceUrl = source.second,
            countryCode = properties.text("countrycode").uppercase(Locale.ROOT),
            districts = listOf(properties.text("county")),
        )
    }.distinctBy(QuestCity::id)

    fun places(json: String, city: QuestCity, radiusKm: Double, limit: Int = MAX_NEARBY_PLACES): List<QuestPlace> {
        val features = features(json)
        val home = if (city.countryCode.isBlank() && city.country.isBlank()) {
            city.copy(countryCode = countryCodeAt(city, features))
        } else {
            city
        }
        return features.mapNotNull { feature ->
            val properties = feature["properties"] as? JsonObject ?: return@mapNotNull null
            val category = placeCategory(
                properties.text("osm_key"), properties.text("osm_value"),
                properties.text("name"), properties.text("housenumber"),
            ) ?: return@mapNotNull null
            if (properties.isAbroadFrom(home)) return@mapNotNull null
            val coordinates = feature.coordinates() ?: return@mapNotNull null
            if (distanceKm(city.latitude, city.longitude, coordinates.first, coordinates.second) > radiusKm) {
                return@mapNotNull null
            }
            val source = properties.source() ?: return@mapNotNull null
            val name = properties.text("name").takeIf(String::isNotBlank) ?: return@mapNotNull null
            QuestPlace(
                id = source.first,
                name = name.asTitle(),
                category = category,
                latitude = coordinates.first,
                longitude = coordinates.second,
                sourceUrl = source.second,
            )
        }.nearestTo(city, limit)
    }

    /** A search around a stop doesn't know its country, but the nearest mapped place, often the stop itself, does. */
    private fun countryCodeAt(center: QuestCity, features: List<JsonObject>): String = features
        .mapNotNull { feature ->
            val code = (feature["properties"] as? JsonObject)?.text("countrycode").orEmpty()
            feature.coordinates()?.takeIf { code.isNotBlank() }?.let { code to it }
        }
        .minByOrNull { (_, at) -> distanceKm(center.latitude, center.longitude, at.first, at.second) }
        ?.first.orEmpty()

    /** Country names depend on the language, so they are compared only for a city saved without its code. */
    private fun JsonObject.isAbroadFrom(city: QuestCity): Boolean {
        val (here, there) = if (city.countryCode.isNotBlank()) {
            city.countryCode to text("countrycode")
        } else {
            city.country to text("country")
        }
        return here.isNotBlank() && there.isNotBlank() && !here.equals(there, ignoreCase = true)
    }

    private fun features(json: String): List<JsonObject> {
        val root = try {
            Json.parseToJsonElement(json) as? JsonObject
        } catch (error: SerializationException) {
            throw PlaceLookupException(PlaceLookupError.UNAVAILABLE, error)
        }
        val features = root?.get("features") as? JsonArray
            ?: throw PlaceLookupException(PlaceLookupError.UNAVAILABLE)
        return features.mapNotNull { it as? JsonObject }
    }

    private fun JsonObject.coordinates(): Pair<Double, Double>? {
        val geometry = this["geometry"] as? JsonObject ?: return null
        if (geometry.text("type") != "Point") return null
        val values = geometry["coordinates"] as? JsonArray ?: return null
        if (values.size != 2) return null
        val longitude = (values[0] as? JsonPrimitive)?.doubleOrNull ?: return null
        val latitude = (values[1] as? JsonPrimitive)?.doubleOrNull ?: return null
        if (!latitude.isFinite() || !longitude.isFinite() ||
            latitude !in -90.0..90.0 || longitude !in -180.0..180.0
        ) {
            return null
        }
        return latitude to longitude
    }

    private fun JsonObject.source(): Pair<String, String>? {
        val type = when (text("osm_type")) {
            "N" -> "node"
            "W" -> "way"
            "R" -> "relation"
            else -> return null
        }
        val id = (this["osm_id"] as? JsonPrimitive)?.longOrNull?.takeIf { it > 0 } ?: return null
        return "$type:$id" to "https://www.openstreetmap.org/$type/$id"
    }

    private fun JsonObject.text(key: String): String =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
}

/** Nominatim (jsonv2) fallback for the same settlement and place lookups. */
internal object NominatimResponseParser {
    private val settlementTypes = setOf("city", "town", "village", "hamlet", "municipality")

    fun cities(json: String): List<QuestCity> = entries(json).mapNotNull(::city).distinctBy(QuestCity::id).take(10)

    /**
     * A `/reverse` answer is one object, or `{"error": …}` where nothing is mapped. It may be a district or
     * municipality instead of the settlement itself; then [ReverseResult.settlementQuery] names the
     * settlement from the address so a normal search can find it.
     */
    fun reverse(json: String): ReverseResult? {
        val root = try {
            Json.parseToJsonElement(json) as? JsonObject
        } catch (error: SerializationException) {
            throw PlaceLookupException(PlaceLookupError.UNAVAILABLE, error)
        } ?: throw PlaceLookupException(PlaceLookupError.UNAVAILABLE)
        if (root.containsKey("error")) return null
        val address = root["address"] as? JsonObject
        val settlementName = address?.let { parts ->
            listOf("city", "town", "village", "hamlet").map { parts.text(it) }.firstOrNull(String::isNotBlank)
        }
        val query = settlementName?.let { name ->
            listOf(name, address?.text("state").orEmpty(), address?.text("country").orEmpty())
                .filter(String::isNotBlank)
                .joinToString(", ")
        }
        return ReverseResult(city = city(root), settlementQuery = query)
    }

    data class ReverseResult(val city: QuestCity?, val settlementQuery: String?)

    private fun city(entry: JsonObject): QuestCity? {
        if (entry.text("addresstype") !in settlementTypes) return null
        val coordinates = entry.coordinates() ?: return null
        val source = entry.source() ?: return null
        val name = entry.text("name").takeIf(String::isNotBlank) ?: return null
        val address = entry["address"] as? JsonObject
        return QuestCity(
            id = source.first,
            name = name,
            region = address?.text("state").orEmpty().ifBlank { address?.text("county").orEmpty() },
            country = address?.text("country").orEmpty(),
            latitude = coordinates.first,
            longitude = coordinates.second,
            sourceUrl = source.second,
            countryCode = address?.text("country_code").orEmpty().uppercase(Locale.ROOT),
            districts = listOf(address?.text("county").orEmpty(), address?.text("municipality").orEmpty()),
        )
    }

    fun places(json: String, city: QuestCity, radiusKm: Double): List<QuestPlace> =
        entries(json).mapNotNull { entry ->
            val houseNumber = (entry["address"] as? JsonObject)?.text("house_number").orEmpty()
            val category = placeCategory(entry.text("category"), entry.text("type"), entry.text("name"), houseNumber)
                ?: return@mapNotNull null
            val coordinates = entry.coordinates() ?: return@mapNotNull null
            if (distanceKm(city.latitude, city.longitude, coordinates.first, coordinates.second) > radiusKm) {
                return@mapNotNull null
            }
            val source = entry.source() ?: return@mapNotNull null
            val name = entry.text("name").takeIf(String::isNotBlank) ?: return@mapNotNull null
            QuestPlace(
                id = source.first,
                name = name.asTitle(),
                category = category,
                latitude = coordinates.first,
                longitude = coordinates.second,
                sourceUrl = source.second,
            )
        }.distinctBy(QuestPlace::id)

    private fun entries(json: String): List<JsonObject> {
        val root = try {
            Json.parseToJsonElement(json) as? JsonArray
        } catch (error: SerializationException) {
            throw PlaceLookupException(PlaceLookupError.UNAVAILABLE, error)
        } ?: throw PlaceLookupException(PlaceLookupError.UNAVAILABLE)
        return root.mapNotNull { it as? JsonObject }
    }

    private fun JsonObject.coordinates(): Pair<Double, Double>? {
        val latitude = text("lat").toDoubleOrNull() ?: return null
        val longitude = text("lon").toDoubleOrNull() ?: return null
        if (!latitude.isFinite() || !longitude.isFinite() ||
            latitude !in -90.0..90.0 || longitude !in -180.0..180.0
        ) {
            return null
        }
        return latitude to longitude
    }

    private fun JsonObject.source(): Pair<String, String>? {
        val type = text("osm_type").takeIf { it in setOf("node", "way", "relation") } ?: return null
        val id = (this["osm_id"] as? JsonPrimitive)?.longOrNull?.takeIf { it > 0 } ?: return null
        return "$type:$id" to "https://www.openstreetmap.org/$type/$id"
    }

    private fun JsonObject.text(key: String): String =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
}

/** For each of the two groups. Enough for a city's players to keep getting new stops. */
private const val MAX_NEARBY_PLACES = 24
private const val TWIN_DISTANCE_KM = 30.0

/** Some places are mapped as "парк Шевченко"; as a heading and in stories the name starts with a capital. */
private fun String.asTitle(): String = replaceFirstChar { it.titlecase() }

/**
 * The closest places first. Maps often split one square into several objects; those count as one place. In the longer
 * lists for the player's interests the kind matters too: a café called "Lion" must not hide the sculpture of a lion.
 */
private fun List<QuestPlace>.nearestTo(city: QuestCity, limit: Int = MAX_NEARBY_PLACES): List<QuestPlace> =
    distinctBy(QuestPlace::id)
        .sortedBy { distanceKm(city.latitude, city.longitude, it.latitude, it.longitude) }
        .distinctBy { it.name.lowercase(Locale.ROOT) to it.category.takeIf { limit > MAX_NEARBY_PLACES } }
        .take(limit)

/**
 * Two villages with one name in one region look the same in the list, so the district is added to them, and
 * the smaller area as well when they share the district.
 */
private fun List<QuestCity>.withDistrictsForNamesakes(): List<QuestCity> =
    (0..1).fold(this) { cities, level ->
        val sameNames = cities.groupingBy { it.displayName.lowercase() }.eachCount()
        cities.map { city ->
            val district = city.districts.getOrNull(level).orEmpty()
            if (district.isBlank() || sameNames.getValue(city.displayName.lowercase()) == 1) {
                city
            } else {
                city.copy(region = listOf(district, city.region).filter(String::isNotBlank).distinct().joinToString(", "))
            }
        }
    }

/** Drops a repeat of the same settlement mapped as two objects, but keeps distant namesakes. */
private fun List<QuestCity>.withoutTwins(): List<QuestCity> = fold(emptyList()) { kept, city ->
    val isTwin = kept.any {
        it.displayName.equals(city.displayName, ignoreCase = true) &&
            distanceKm(it.latitude, it.longitude, city.latitude, city.longitude) < TWIN_DISTANCE_KM
    }
    if (isTwin) kept else kept + city
}
