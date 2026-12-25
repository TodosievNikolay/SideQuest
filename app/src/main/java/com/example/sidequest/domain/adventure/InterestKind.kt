package com.example.sidequest.domain.adventure

/**
 * A kind of mapped place that can answer the player's interests. Gemini chooses the kinds, so the names are part of
 * the prompt. [category] is what the story and the chapter call such a place, and [osmTags] find it on the map.
 *
 * A [crowded] kind is searched on its own: a harbour has dozens of piers that would push the one beach out of a
 * shared answer. Kinds that are [daylightOnly] are unlit, closed in the evening or risky in the dark.
 */
enum class InterestKind(
    val category: String,
    val osmTags: List<String>,
    val crowded: Boolean = false,
    val daylightOnly: Boolean = false,
) {
    BEACH("Beach", listOf("natural:beach")),
    PIER("Pier", listOf("man_made:pier"), crowded = true),
    MARINA("Marina", listOf("leisure:marina")),
    LIGHTHOUSE("Lighthouse", listOf("man_made:lighthouse")),
    CAPE("Cape", listOf("natural:cape"), daylightOnly = true),
    LAKE("Lake or pond", listOf("natural:water"), crowded = true, daylightOnly = true),
    BRIDGE("Bridge", listOf("man_made:bridge"), crowded = true),
    HISTORIC_SHIP("Historic ship", listOf("historic:ship")),
    CASTLE(QuestPlace.CASTLE_CATEGORY, listOf("historic:castle"), daylightOnly = true),
    CITY_GATE(QuestPlace.GATE_CATEGORY, listOf("historic:city_gate")),
    MONUMENT("Monument", listOf("historic:monument")),
    RUINS("Ruins", listOf("historic:ruins", "historic:archaeological_site"), daylightOnly = true),
    TOWER("Tower", listOf("man_made:tower", "man_made:water_tower")),
    MILL("Mill", listOf("man_made:windmill", "man_made:watermill")),
    MUSEUM("Museum", listOf("tourism:museum"), crowded = true),
    THEATRE("Theatre", listOf("amenity:theatre")),
    CINEMA("Cinema", listOf("amenity:cinema")),
    LIBRARY("Library", listOf("amenity:library"), crowded = true),
    UNIVERSITY("University", listOf("amenity:university"), crowded = true),
    BOOKSHOP("Bookshop", listOf("shop:books"), crowded = true),
    CAFE("Café", listOf("amenity:cafe"), crowded = true),
    MARKET("Market", listOf("amenity:marketplace")),
    RAILWAY_STATION("Railway station", listOf("railway:station")),
    HISTORIC_VEHICLE("Historic vehicle", listOf("historic:locomotive", "historic:aircraft", "historic:vehicle")),
    STADIUM("Stadium", listOf("leisure:stadium")),
    ZOO("Zoo or aquarium", listOf("tourism:zoo", "tourism:aquarium")),
    GARDEN("Garden", listOf("leisure:garden"), crowded = true, daylightOnly = true),
    NATURE_RESERVE("Nature reserve", listOf("leisure:nature_reserve"), daylightOnly = true),
    HILLTOP("Hilltop", listOf("natural:peak"), daylightOnly = true),
    OBSERVATORY("Observatory or planetarium", listOf("man_made:observatory", "amenity:planetarium")),
    ARTWORK(QuestPlace.ARTWORK_CATEGORY, listOf("tourism:artwork"), crowded = true),
    VIEWPOINT(QuestPlace.VIEWPOINT_CATEGORY, listOf("tourism:viewpoint"), daylightOnly = true),
    PARK(QuestPlace.PARK_CATEGORY, listOf("leisure:park"), crowded = true),
    SQUARE(QuestPlace.SQUARE_CATEGORY, listOf("place:square"), crowded = true),
    FOUNTAIN(QuestPlace.FOUNTAIN_CATEGORY, listOf("amenity:fountain"), crowded = true),
    ;

    companion object {
        fun of(place: QuestPlace): InterestKind? = entries.firstOrNull { it.category == place.category }
    }
}

/**
 * What came of the player's [interests]: the stops chosen for them, and how far from the centre the walk starts.
 * When the map or Gemini didn't answer, nothing was [searched], and the preview must not say that nothing exists.
 */
data class InterestMatch(
    val interests: String,
    val stopIds: Set<String>,
    val startKm: Double,
    val searched: Boolean = true,
)
