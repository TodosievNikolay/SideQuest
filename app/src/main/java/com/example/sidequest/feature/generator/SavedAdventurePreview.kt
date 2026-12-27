package com.example.sidequest.feature.generator

import com.example.sidequest.core.SavedSetup
import com.example.sidequest.core.SetupMemoryCodec
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureRequest
import com.example.sidequest.domain.adventure.AdventureResponseParser
import com.example.sidequest.domain.adventure.InterestMatch
import com.example.sidequest.domain.adventure.PlacePhoto
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.photo
import com.example.sidequest.domain.adventure.withPhoto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Only the last successful result and its inputs belong in the Android task's saved state. */
internal data class SavedAdventurePreview(val adventure: Adventure, val request: AdventureRequest) {
    fun encode(): String? {
        val city = request.city ?: return null
        if (adventure.chapters.any { it.place == null }) return null
        return buildJsonObject {
            put("city", SetupMemoryCodec.encodeCity(city))
            put("setup", SetupMemoryCodec.encodeSetup(SavedSetup.from(request)))
            put("maxBudgetPln", request.maxBudgetPln)
            put("language", request.storyLanguage)
            put("id", adventure.id)
            put("title", adventure.title)
            put("introduction", adventure.introduction)
            put("estimatedDurationMinutes", adventure.estimatedDurationMinutes)
            put("estimatedCostPln", adventure.estimatedCostPln)
            adventure.interestMatch?.let { match ->
                putJsonArray("interestStops") { match.stopIds.forEach { add(it) } }
                put("startKm", match.startKm)
                put("interestsSearched", match.searched)
            }
            putJsonArray("chapters") {
                adventure.chapters.forEach { chapter ->
                    val place = requireNotNull(chapter.place)
                    addJsonObject {
                        put("title", chapter.title)
                        put("storyContext", chapter.storyContext)
                        put("mission", chapter.mission)
                        put("completionCriteria", chapter.completionCriteria)
                        put("placeId", place.id)
                        put("name", place.name)
                        put("category", place.category)
                        put("latitude", place.latitude)
                        put("longitude", place.longitude)
                        put("sourceUrl", place.sourceUrl)
                        place.fact?.let { put("fact", it) }
                        place.factUrl?.let { put("factUrl", it) }
                        place.photo?.let {
                            put("photoUrl", it.url)
                            put("photoPage", it.page)
                            put("photoCredit", it.credit)
                        }
                    }
                }
            }
        }.toString().takeIf { it.length <= MAX_CHARS }
    }

    companion object {
        private const val MAX_CHARS = 24_576
        private val WIKIPEDIA = Regex("^https://[a-z-]+\\.wikipedia\\.org/wiki/")

        fun decode(encoded: String): SavedAdventurePreview? {
            if (encoded.length > MAX_CHARS) return null
            return try {
                val root = Json.parseToJsonElement(encoded).jsonObject
                val city = SetupMemoryCodec.decodeCity(root.text("city")) ?: return null
                val setup = SetupMemoryCodec.decodeSetup(root.text("setup")) ?: return null
                val request = AdventureRequest(
                    durationMinutes = setup.durationMinutes,
                    mood = setup.mood,
                    party = setup.party,
                    maxBudgetPln = root.getValue("maxBudgetPln").jsonPrimitive.int,
                    interests = setup.interests,
                    city = city,
                    storyLanguage = root.text("language"),
                )
                val places = root.getValue("chapters").jsonArray.map { chapter ->
                    val item = chapter.jsonObject
                    QuestPlace(
                        id = item.text("placeId"),
                        name = item.text("name"),
                        category = item.text("category"),
                        latitude = item.getValue("latitude").jsonPrimitive.double.also { require(it in -90.0..90.0) },
                        longitude = item.getValue("longitude").jsonPrimitive.double.also { require(it in -180.0..180.0) },
                        sourceUrl = item.text("sourceUrl").also { require(it.startsWith("https://www.openstreetmap.org/")) },
                        fact = if ("fact" in item) item.text("fact") else null,
                        factUrl = if ("factUrl" in item) item.text("factUrl").also { require(WIKIPEDIA.containsMatchIn(it)) } else null,
                    ).withPhoto(
                        if ("photoUrl" in item) {
                            requireNotNull(PlacePhoto.of(item.text("photoUrl"), item.text("photoPage"), item.text("photoCredit")))
                        } else {
                            null
                        },
                    )
                }
                // Recheck the same duration, cost, chapter and language constraints as a fresh response.
                val adventure = AdventureResponseParser.parse(encoded, request, places).copy(
                    id = root.text("id"),
                    interestMatch = (root["interestStops"] as? JsonArray)?.let { ids ->
                        InterestMatch(
                            interests = request.interests,
                            stopIds = ids.map { it.jsonPrimitive.content }.toSet(),
                            startKm = root.getValue("startKm").jsonPrimitive.double,
                            searched = root.getValue("interestsSearched").jsonPrimitive.boolean,
                        )
                    },
                )
                SavedAdventurePreview(adventure, request)
            } catch (_: Exception) {
                // Discard damaged or incompatible saved state without preventing a new setup.
                null
            }
        }

        private fun JsonObject.text(name: String): String {
            val value = getValue(name) as JsonPrimitive
            require(value.isString && value.content.isNotBlank())
            return value.content
        }
    }
}
