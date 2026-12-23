package com.example.sidequest.data.places

import com.example.sidequest.BuildConfig
import com.example.sidequest.domain.adventure.QuestCity
import com.example.sidequest.domain.adventure.QuestPlace
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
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

/**
 * Looks up settlements and nearby parks and squares in OpenStreetMap data.
 *
 * Photon is the primary source. When it fails or is too slow, the same lookup falls back to
 * Nominatim, and Photon is skipped for [PHOTON_COOLDOWN_NANOS] so later searches stay fast.
 */
class PhotonPlacesService internal constructor(
    private val responseLoader: (suspend (String, List<Pair<String, String>>) -> String)?,
) {
    constructor() : this(null)

    private val cityCache = LinkedHashMap<String, List<QuestCity>>()
    private val placeCache = LinkedHashMap<String, List<QuestPlace>>()
    private var photonFailedAtNanos: Long? = null

    suspend fun searchCities(query: String): List<QuestCity> = searchCityResults(query).cities

    suspend fun searchCityResults(query: String): CitySearchResult {
        val trimmed = query.trim()
        if (trimmed.length !in 1..100) throw PlaceLookupException(PlaceLookupError.NOT_FOUND)
        val key = trimmed.lowercase(Locale.ROOT)
        return requestMutex.withLock {
            cityCache[key]?.let { return@withLock CitySearchResult(it, isPartial = false) }
            val photonFailure = if (photonCoolingDown()) {
                null
            } else {
                val photon = searchPhotonCities(trimmed)
                if (photon.isNotEmpty() || photon.failure == null) {
                    if (photon.isEmpty()) throw PlaceLookupException(PlaceLookupError.NOT_FOUND)
                    val result = CitySearchResult(photon.cities, isPartial = photon.failure != null)
                    // A retry must be able to recover the group that failed instead of reusing an incomplete cache entry.
                    if (!result.isPartial) cacheCities(key, photon.cities)
                    return@withLock result
                }
                photonFailedAtNanos = System.nanoTime()
                photon.failure
            }
            val fallback = try {
                NominatimResponseParser.cities(load(PlaceSource.NOMINATIM, "search", nominatimCitySearch(trimmed)))
            } catch (error: CancellationException) {
                throw error
            } catch (error: PlaceLookupException) {
                currentCoroutineContext().ensureActive()
                throw photonFailure ?: error
            }
            if (fallback.isEmpty()) throw PlaceLookupException(PlaceLookupError.NOT_FOUND)
            cacheCities(key, fallback)
            CitySearchResult(fallback, isPartial = false)
        }
    }

    /** The mapped settlement at or nearest to a position, for "Use my location". */
    suspend fun settlementAt(latitude: Double, longitude: Double): QuestCity = requestMutex.withLock {
        var photonFailure: PlaceLookupException? = null
        if (!photonCoolingDown()) {
            try {
                val response = load(
                    PlaceSource.PHOTON,
                    "reverse/",
                    listOf(
                        "lat" to latitude.toString(),
                        "lon" to longitude.toString(),
                        "radius" to "20",
                        "limit" to "5",
                        "lang" to "en",
                    ) + SETTLEMENT_TAGS.map { "osm_tag" to it },
                )
                PhotonResponseParser.cities(response).firstOrNull()?.let { return@withLock it }
            } catch (error: CancellationException) {
                throw error
            } catch (error: PlaceLookupException) {
                currentCoroutineContext().ensureActive()
                photonFailedAtNanos = System.nanoTime()
                photonFailure = error
            }
        }
        try {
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
                        "accept-language" to "en",
                    ),
                ),
            ) ?: throw PlaceLookupException(PlaceLookupError.NOT_FOUND)
            reverse.city ?: reverse.settlementQuery?.let { query ->
                NominatimResponseParser.cities(load(PlaceSource.NOMINATIM, "search", nominatimCitySearch(query)))
                    .minByOrNull { distanceKm(latitude, longitude, it.latitude, it.longitude) }
            } ?: throw PlaceLookupException(PlaceLookupError.NOT_FOUND)
        } catch (error: CancellationException) {
            throw error
        } catch (error: PlaceLookupException) {
            currentCoroutineContext().ensureActive()
            throw if (error.reason == PlaceLookupError.NOT_FOUND) error else photonFailure ?: error
        }
    }

    private fun nominatimCitySearch(query: String) = listOf(
        "q" to query,
        "format" to "jsonv2",
        "limit" to "10",
        "addressdetails" to "1",
        "accept-language" to "en",
        "featureType" to "settlement",
    )

    private class PhotonCitySearch(val cities: List<QuestCity>, val failure: PlaceLookupException?) {
        fun isEmpty() = cities.isEmpty()
        fun isNotEmpty() = cities.isNotEmpty()
    }

    private suspend fun searchPhotonCities(trimmed: String): PhotonCitySearch {
        var lookupFailure: PlaceLookupException? = null
        suspend fun matches(vararg tags: String): List<QuestCity> = try {
            PhotonResponseParser.cities(
                load(
                    PlaceSource.PHOTON,
                    "api/",
                    listOf("q" to trimmed, "limit" to "5", "lang" to "en") +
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
        if (lookupFailure?.cause is SocketTimeoutException) return PhotonCitySearch(cityMatches, lookupFailure)
        val settlementMatches = matches("place:town", "place:village", "place:hamlet", "place:municipality")
        // Both groups stay visible: fuzzy cities must not hide a matching village,
        // and numerous namesakes must not hide a major city with an alternate spelling.
        val cities = buildList {
            repeat(5) { index ->
                cityMatches.getOrNull(index)?.let(::add)
                settlementMatches.getOrNull(index)?.let(::add)
            }
        }.distinctBy(QuestCity::id)
        return PhotonCitySearch(cities, lookupFailure)
    }

    private fun cacheCities(key: String, cities: List<QuestCity>) {
        if (cityCache.size >= CACHE_SIZE) cityCache.remove(cityCache.keys.first())
        cityCache[key] = cities
    }

    private fun photonCoolingDown(): Boolean {
        val failedAt = photonFailedAtNanos ?: return false
        return System.nanoTime() - failedAt < PHOTON_COOLDOWN_NANOS
    }

    suspend fun chapterPlaces(city: QuestCity, durationMinutes: Int): List<QuestPlace> {
        val radiusKm = when {
            durationMinutes <= 30 -> 0.5
            durationMinutes <= 60 -> 1.0
            durationMinutes <= 90 -> 1.5
            else -> 2.0
        }
        val key = "${city.id}:${city.latitude}:${city.longitude}:$radiusKm"
        val nearby = requestMutex.withLock {
            placeCache[key]?.let { return@withLock it }
            val result = mappedPlacesNearby(city, radiusKm)
            val places = result.places.ifEmpty {
                listOf(
                    QuestPlace(
                        id = city.id,
                        name = city.name,
                        category = QuestPlace.SETTLEMENT_AREA_CATEGORY,
                        latitude = city.latitude,
                        longitude = city.longitude,
                        sourceUrl = city.sourceUrl,
                    ),
                )
            }
            if (!result.isPartial) {
                if (placeCache.size >= CACHE_SIZE) placeCache.remove(placeCache.keys.first())
                placeCache[key] = places
            }
            places
        }
        // Vary the stops on repeat visits, but order them before the story is written.
        return chapterOrder(city, nearby.shuffled().take(3))
    }

    private data class NearbyPlaces(val places: List<QuestPlace>, val isPartial: Boolean = false)

    private suspend fun mappedPlacesNearby(city: QuestCity, radiusKm: Double): NearbyPlaces {
        var photonFailure: PlaceLookupException? = null
        if (!photonCoolingDown()) {
            try {
                val response = load(
                    PlaceSource.PHOTON,
                    "reverse/",
                    listOf(
                        "lat" to city.latitude.toString(),
                        "lon" to city.longitude.toString(),
                        "radius" to radiusKm.toString(),
                        "limit" to "12",
                        "lang" to "en",
                        "osm_tag" to "leisure:park",
                        "osm_tag" to "place:square",
                    ),
                )
                return NearbyPlaces(PhotonResponseParser.places(response, city, radiusKm))
            } catch (error: CancellationException) {
                throw error
            } catch (error: PlaceLookupException) {
                currentCoroutineContext().ensureActive()
                photonFailedAtNanos = System.nanoTime()
                photonFailure = error
            }
        }
        val latitudeDelta = radiusKm / KM_PER_DEGREE
        val longitudeDelta = radiusKm / (KM_PER_DEGREE * cos(Math.toRadians(city.latitude)).coerceAtLeast(0.01))
        val viewBox = listOf(
            city.longitude - longitudeDelta,
            city.latitude + latitudeDelta,
            city.longitude + longitudeDelta,
            city.latitude - latitudeDelta,
        ).joinToString(",")
        var fallbackFailure: PlaceLookupException? = null
        val places = listOf("park", "square").flatMap { amenity ->
            try {
                NominatimResponseParser.places(
                    load(
                        PlaceSource.NOMINATIM,
                        "search",
                        listOf(
                            "amenity" to amenity,
                            "viewbox" to viewBox,
                            "bounded" to "1",
                            "format" to "jsonv2",
                            "limit" to "12",
                            "accept-language" to "en",
                        ),
                    ),
                    city,
                    radiusKm,
                )
            } catch (error: PlaceLookupException) {
                currentCoroutineContext().ensureActive()
                if (fallbackFailure == null) fallbackFailure = error
                emptyList()
            }
        }.distinctBy(QuestPlace::id)
            .sortedBy { distanceKm(city.latitude, city.longitude, it.latitude, it.longitude) }
            .take(MAX_NEARBY_PLACES)
        // Only a fully successful empty lookup may fall back to the settlement itself.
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
        private const val PHOTON_COOLDOWN_NANOS = 3 * 60 * 1_000_000_000L
        private const val KM_PER_DEGREE = 111.32
        private const val CACHE_SIZE = 24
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
        )
    }.distinctBy(QuestCity::id)

    fun places(json: String, city: QuestCity, radiusKm: Double): List<QuestPlace> =
        features(json).mapNotNull { feature ->
            val properties = feature["properties"] as? JsonObject ?: return@mapNotNull null
            val category = when (properties.text("osm_key") to properties.text("osm_value")) {
                "leisure" to "park" -> "Park"
                "place" to "square" -> "Square"
                else -> return@mapNotNull null
            }
            val country = properties.text("country")
            if (country.isNotBlank() && city.country.isNotBlank() &&
                !country.equals(city.country, ignoreCase = true)
            ) {
                return@mapNotNull null
            }
            val coordinates = feature.coordinates() ?: return@mapNotNull null
            if (distanceKm(city.latitude, city.longitude, coordinates.first, coordinates.second) > radiusKm) {
                return@mapNotNull null
            }
            val source = properties.source() ?: return@mapNotNull null
            val name = properties.text("name").takeIf(String::isNotBlank) ?: return@mapNotNull null
            QuestPlace(
                id = source.first,
                name = name,
                category = category,
                latitude = coordinates.first,
                longitude = coordinates.second,
                sourceUrl = source.second,
            )
        }.distinctBy(QuestPlace::id)
            .sortedBy { distanceKm(city.latitude, city.longitude, it.latitude, it.longitude) }
            .take(MAX_NEARBY_PLACES)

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

/** Nominatim (jsonv2) fallback for the same settlement and park/square lookups. */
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
        )
    }

    fun places(json: String, city: QuestCity, radiusKm: Double): List<QuestPlace> =
        entries(json).mapNotNull { entry ->
            val category = when (entry.text("category") to entry.text("type")) {
                "leisure" to "park" -> "Park"
                "place" to "square" -> "Square"
                else -> return@mapNotNull null
            }
            val coordinates = entry.coordinates() ?: return@mapNotNull null
            if (distanceKm(city.latitude, city.longitude, coordinates.first, coordinates.second) > radiusKm) {
                return@mapNotNull null
            }
            val source = entry.source() ?: return@mapNotNull null
            val name = entry.text("name").takeIf(String::isNotBlank) ?: return@mapNotNull null
            QuestPlace(
                id = source.first,
                name = name,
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

private const val MAX_NEARBY_PLACES = 8

/** Smallest straight-line total from the search point. Street access is up to the maps app. */
internal fun chapterOrder(origin: QuestCity, stops: List<QuestPlace>): List<QuestPlace> {
    require(stops.size in 1..3)
    fun fromOrigin(place: QuestPlace) =
        distanceKm(origin.latitude, origin.longitude, place.latitude, place.longitude)
    fun between(a: QuestPlace, b: QuestPlace) =
        distanceKm(a.latitude, a.longitude, b.latitude, b.longitude)

    if (stops.size == 1) return List(3) { stops.first() }
    if (stops.size == 2) {
        val ordered = stops.sortedBy(::fromOrigin)
        // Keep the finale at the second stop rather than sending the player back to the first.
        return ordered + ordered.last()
    }
    val (a, b, c) = stops
    return listOf(
        listOf(a, b, c), listOf(a, c, b), listOf(b, a, c),
        listOf(b, c, a), listOf(c, a, b), listOf(c, b, a),
    ).minBy { (first, second, third) ->
        fromOrigin(first) + between(first, second) + between(second, third)
    }
}

private fun distanceKm(latitude: Double, longitude: Double, otherLatitude: Double, otherLongitude: Double): Double {
    val latitudeDelta = Math.toRadians(otherLatitude - latitude)
    val longitudeDelta = Math.toRadians(otherLongitude - longitude)
    val a = sin(latitudeDelta / 2) * sin(latitudeDelta / 2) +
        cos(Math.toRadians(latitude)) * cos(Math.toRadians(otherLatitude)) *
        sin(longitudeDelta / 2) * sin(longitudeDelta / 2)
    return 6_371.0 * 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
}
