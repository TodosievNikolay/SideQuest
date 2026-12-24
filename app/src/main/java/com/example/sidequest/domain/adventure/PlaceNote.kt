package com.example.sidequest.domain.adventure

/** What the player wrote at a place in an earlier adventure. */
data class PlaceNote(val adventureTitle: String, val text: String)

/** The player's last note from the place of the chapter now in progress, when an earlier adventure led there too. */
fun QuestProgress.earlierNoteHere(journal: List<QuestProgress>): PlaceNote? {
    val here = currentChapter?.place?.takeUnless { it.isSettlementArea } ?: return null
    return journal.asSequence()
        .filter { it.adventure.id != adventure.id }
        .sortedByDescending { it.startedAtEpochMillis ?: 0 }
        .flatMap { quest ->
            quest.discoveries.sortedByDescending { it.chapterIndex }
                .filter { quest.adventure.chapters.getOrNull(it.chapterIndex)?.place?.isSamePlaceAs(here) == true }
                .map { PlaceNote(quest.adventure.title, it.text) }
        }
        .firstOrNull()
}
