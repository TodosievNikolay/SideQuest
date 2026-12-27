package com.example.sidequest.domain.adventure

data class QuestPlace(
    val id: String,
    val name: String,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val sourceUrl: String,
    /** What is really known about the place, retold in the language of the adventure. Never a part of the story. */
    val fact: String? = null,
    /** The Wikipedia article about the place. */
    val factUrl: String? = null,
    // One photo in three columns, because the journal keeps them; see [photo].
    val photoUrl: String? = null,
    val photoPage: String? = null,
    val photoCredit: String? = null,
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

/** A photo of a place on Wikimedia Commons. Its licence asks to show the [credit] and a way to its [page] next to it. */
data class PlacePhoto(val url: String, val page: String, val credit: String) {
    companion object {
        private val PICTURE = Regex("https://[a-z]+\\.wikimedia\\.org/.+")
        private val PAGE = Regex("https://commons\\.wikimedia\\.org/wiki/.+")

        /** Null unless everything is there and leads to Wikimedia. */
        fun of(url: String?, page: String?, credit: String?): PlacePhoto? =
            if (url != null && page != null && !credit.isNullOrBlank() && PICTURE.matches(url) && PAGE.matches(page)) {
                PlacePhoto(url, page, credit)
            } else {
                null
            }
    }
}

val QuestPlace.photo: PlacePhoto? get() = PlacePhoto.of(photoUrl, photoPage, photoCredit)

fun QuestPlace.withPhoto(photo: PlacePhoto?): QuestPlace =
    copy(photoUrl = photo?.url, photoPage = photo?.page, photoCredit = photo?.credit)

val QuestPlace.isSettlementArea: Boolean
    get() = category == QuestPlace.SETTLEMENT_AREA_CATEGORY

/** Maps often split one square into several objects, so the name counts as well when they lie close together. */
fun QuestPlace.isSamePlaceAs(other: QuestPlace): Boolean = id == other.id ||
    (plainName == other.plainName &&
        distanceKm(latitude, longitude, other.latitude, other.longitude) < SAME_PLACE_KM)

private const val SAME_PLACE_KM = 0.5

/** "Парк ім. 700-річчя Львова" and "Парк 700-річчя Львова" are two outlines of one park. */
internal val QuestPlace.plainName: String
    get() = NAME_WORDS.findAll(name.lowercase()).map { it.value }.filterNot { it in NAMED_AFTER }.joinToString(" ")
        .ifEmpty { name.lowercase() }

private val NAME_WORDS = Regex("[\\p{L}\\p{M}\\p{N}]+")
private val NAMED_AFTER = setOf("im", "imienia", "им", "имени", "ім", "імені")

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
