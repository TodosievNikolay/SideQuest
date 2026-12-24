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
    }
}

val QuestPlace.isSettlementArea: Boolean
    get() = category == QuestPlace.SETTLEMENT_AREA_CATEGORY

/** A single thing to look at rather than a place to walk around. */
internal val QuestPlace.isSight: Boolean
    get() = category == QuestPlace.ARTWORK_CATEGORY || category == QuestPlace.VIEWPOINT_CATEGORY

/** Unlike squares and streets, parks are often unlit. */
internal val QuestPlace.isOftenDark: Boolean
    get() = category == QuestPlace.PARK_CATEGORY

/** Viewpoints are up steep paths and beside drops, and in the dark there is no view either. */
internal val QuestPlace.isForDaylightOnly: Boolean
    get() = category == QuestPlace.VIEWPOINT_CATEGORY
