package com.example.sidequest.core

import com.example.sidequest.domain.adventure.AdventureMood
import com.example.sidequest.domain.adventure.AdventureParty
import com.example.sidequest.domain.adventure.AdventureRequest
import com.example.sidequest.domain.adventure.QuestCity
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** The adventure options the player chose last time, restored when they plan the next one. */
data class SavedSetup(
    val durationMinutes: Int,
    val mood: AdventureMood,
    val party: AdventureParty,
    val interests: String,
) {
    companion object {
        fun from(request: AdventureRequest) = SavedSetup(
            durationMinutes = request.durationMinutes,
            mood = request.mood,
            party = request.party,
            interests = request.interests,
        )
    }
}

/** JSON encoding for values kept in SharedPreferences; unreadable data decodes to null. */
internal object SetupMemoryCodec {
    fun encodeCity(city: QuestCity): String = buildJsonObject {
        put("id", city.id)
        put("name", city.name)
        put("region", city.region)
        put("country", city.country)
        put("latitude", city.latitude)
        put("longitude", city.longitude)
        put("sourceUrl", city.sourceUrl)
        put("countryCode", city.countryCode)
    }.toString()

    fun decodeCity(json: String): QuestCity? {
        val root = parse(json) ?: return null
        val latitude = root.number("latitude")?.takeIf { it.isFinite() && it in -90.0..90.0 } ?: return null
        val longitude = root.number("longitude")?.takeIf { it.isFinite() && it in -180.0..180.0 } ?: return null
        val id = root.text("id")?.takeIf(String::isNotBlank) ?: return null
        val name = root.text("name")?.takeIf(String::isNotBlank) ?: return null
        val sourceUrl = root.text("sourceUrl")?.takeIf { it.startsWith("https://www.openstreetmap.org/") }
            ?: return null
        return QuestCity(
            id = id,
            name = name,
            region = root.text("region").orEmpty(),
            country = root.text("country").orEmpty(),
            latitude = latitude,
            longitude = longitude,
            sourceUrl = sourceUrl,
            countryCode = root.text("countryCode").orEmpty(),
        )
    }

    fun encodeSetup(setup: SavedSetup): String = buildJsonObject {
        put("durationMinutes", setup.durationMinutes)
        put("mood", setup.mood.name)
        put("party", setup.party.name)
        put("interests", setup.interests)
    }.toString()

    fun decodeSetup(json: String): SavedSetup? {
        val root = parse(json) ?: return null
        val duration = (root["durationMinutes"] as? JsonPrimitive)?.intOrNull
            ?.takeIf { it in AdventureRequest.DURATIONS } ?: return null
        val mood = AdventureMood.entries.firstOrNull { it.name == root.text("mood") } ?: return null
        val party = AdventureParty.entries.firstOrNull { it.name == root.text("party") } ?: return null
        return SavedSetup(
            durationMinutes = duration,
            mood = mood,
            party = party,
            interests = root.text("interests").orEmpty().take(AdventureRequest.MAX_INTERESTS_LENGTH),
        )
    }

    private fun parse(json: String): JsonObject? = try {
        Json.parseToJsonElement(json) as? JsonObject
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.number(key: String): Double? =
        (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
}
