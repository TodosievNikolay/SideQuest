package com.example.sidequest.domain.adventure

data class QuestPlace(
    val id: String,
    val name: String,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val sourceUrl: String,
) {
    companion object {
        const val SETTLEMENT_AREA_CATEGORY = "Settlement area"
        const val PARK_CATEGORY = "Park"
        const val SQUARE_CATEGORY = "Square"
        const val FOUNTAIN_CATEGORY = "Fountain"
        const val VIEWPOINT_CATEGORY = "Viewpoint"
        const val ARTWORK_CATEGORY = "Artwork"
        const val CASTLE_CATEGORY = "Castle"
        const val GATE_CATEGORY = "City gate"
    }
}

val QuestPlace.isSettlementArea: Boolean
    get() = category == QuestPlace.SETTLEMENT_AREA_CATEGORY

/** Maps often split one square into several objects, so the name counts as well when they lie close together. */
fun QuestPlace.isSamePlaceAs(other: QuestPlace): Boolean = id == other.id ||
    (name.equals(other.name, ignoreCase = true) &&
        distanceKm(latitude, longitude, other.latitude, other.longitude) < SAME_PLACE_KM)

private const val SAME_PLACE_KM = 0.5

/** What every walk may lead to. The other kinds are searched only for the player's interests. */
internal val QuestPlace.isOrdinaryStop: Boolean
    get() = isSight || isSettlementArea ||
        category in setOf(QuestPlace.PARK_CATEGORY, QuestPlace.SQUARE_CATEGORY, QuestPlace.FOUNTAIN_CATEGORY)

/** A single thing to look at rather than a place to walk around. */
internal val QuestPlace.isSight: Boolean
    get() = when (category) {
        QuestPlace.ARTWORK_CATEGORY, QuestPlace.VIEWPOINT_CATEGORY,
        QuestPlace.CASTLE_CATEGORY, QuestPlace.GATE_CATEGORY -> true
        else -> false
    }

/** Unlike squares and streets, parks are often unlit. */
internal val QuestPlace.isOftenDark: Boolean
    get() = category == QuestPlace.PARK_CATEGORY

/** Viewpoints and castles are often up steep, unlit paths, and in the dark there is little to see from there either. */
internal val QuestPlace.isForDaylightOnly: Boolean
    get() = InterestKind.of(this)?.daylightOnly == true
